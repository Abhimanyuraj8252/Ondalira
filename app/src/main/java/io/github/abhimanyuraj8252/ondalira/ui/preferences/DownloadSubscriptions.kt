// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.abhimanyuraj8252.ondalira.domain.download.LinkDownloadCoordinator
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.core.context.GlobalContext

@Serializable
data class DownloadSubscription(
  val id: String,
  val url: String,
  val label: String,
  val formatPresetId: String = "best_video",
  val wifiOnly: Boolean = true,
  val enabled: Boolean = true,
  val lastCheckedMs: Long = 0L,
  val lastStatus: String = "Not checked yet",
  val seenEntryIds: Set<String> = emptySet(),
  val lastNewCount: Int = 0,
  val enqueueOnFirstPoll: Boolean = false,
)

data class SubscriptionFeedEntry(
  val id: String,
  val title: String,
  val mediaUrl: String,
)

data class SubscriptionPollResult(
  val updated: DownloadSubscription,
  val newlyEnqueued: List<SubscriptionFeedEntry>,
)

enum class SubscriptionSchedule(val label: String, val intervalHours: Long?) {
  OFF("Off", null),
  EVERY_6H("6h", 6L),
  EVERY_12H("12h", 12L),
  DAILY("Daily", 24L),
}

/**
 * Pure, XXE-safe parser for RSS 2.0, Atom, JSON Feed 1.x, and simple line/M3U media feeds.
 * Safe to run on JVM unit tests without Android XML dependencies.
 */
object SubscriptionFeedParser {
  private val itemBlockRegex = Regex("""<(item|entry)\b[^>]*>([\s\S]*?)</\1>""", RegexOption.IGNORE_CASE)
  private val titleRegex = Regex("""<title[^>]*>(?:<!\[CDATA\[([\s\S]*?)]]>|([^<]*))</title>""", RegexOption.IGNORE_CASE)
  private val guidRegex = Regex("""<(?:guid|id)[^>]*>(?:<!\[CDATA\[([\s\S]*?)]]>|([^<]*))</(?:guid|id)>""", RegexOption.IGNORE_CASE)
  private val enclosureAttrRegex = Regex("""<enclosure\b[^>]*\burl\s*=\s*["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
  private val linkHrefRegex = Regex("""<link\b([^>]*)>""", RegexOption.IGNORE_CASE)
  private val hrefAttrRegex = Regex("""\bhref\s*=\s*["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
  private val relAttrRegex = Regex("""\brel\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
  private val textLinkRegex = Regex("""<link[^>]*>(https?://[^<\s]+)</link>""", RegexOption.IGNORE_CASE)

  private fun decodeEntities(raw: String): String =
    raw
      .replace("&amp;", "&")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&quot;", "\"")
      .replace("&#39;", "'")
      .trim()

  fun parseEntries(body: String): List<SubscriptionFeedEntry> {
    val trimmed = body.trim()
    if (trimmed.isEmpty()) return emptyList()
    if (trimmed.startsWith("{")) return parseJsonFeed(trimmed)
    val xmlEntries = parseXmlFeed(trimmed)
    if (xmlEntries.isNotEmpty()) return xmlEntries
    return parseLineOrM3uFeed(trimmed)
  }

  private fun parseXmlFeed(xml: String): List<SubscriptionFeedEntry> {
    val out = mutableListOf<SubscriptionFeedEntry>()
    for (match in itemBlockRegex.findAll(xml)) {
      val block = match.groupValues[2]
      val titleMatch = titleRegex.find(block)
      val title =
        decodeEntities(
          titleMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotEmpty() }
            ?: titleMatch?.groupValues?.getOrNull(2).orEmpty(),
        )
      val guidMatch = guidRegex.find(block)
      val guid =
        decodeEntities(
          guidMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotEmpty() }
            ?: guidMatch?.groupValues?.getOrNull(2).orEmpty(),
        )
      val enclosure = enclosureAttrRegex.find(block)?.groupValues?.getOrNull(1)?.let(::decodeEntities)
      var linkHref: String? = null
      if (enclosure == null) {
        var fallbackHref: String? = null
        for (lm in linkHrefRegex.findAll(block)) {
          val attrs = lm.groupValues[1]
          val href = hrefAttrRegex.find(attrs)?.groupValues?.getOrNull(1)?.let(::decodeEntities) ?: continue
          val rel = relAttrRegex.find(attrs)?.groupValues?.getOrNull(1)?.lowercase().orEmpty()
          if (rel == "enclosure") {
            linkHref = href
            break
          }
          if (fallbackHref == null) fallbackHref = href
        }
        if (linkHref == null) linkHref = fallbackHref
      }
      val textLink = if (enclosure == null && linkHref == null) {
        textLinkRegex.find(block)?.groupValues?.getOrNull(1)?.let(::decodeEntities)
      } else null
      val mediaUrl = enclosure ?: linkHref ?: textLink ?: continue
      val id = guid.ifBlank { mediaUrl }
      out += SubscriptionFeedEntry(
        id = id,
        title = title.ifBlank { mediaUrl.substringAfterLast('/').substringBefore('?') },
        mediaUrl = mediaUrl,
      )
    }
    return out.distinctBy { it.id }.take(200)
  }

  private fun parseJsonFeed(text: String): List<SubscriptionFeedEntry> =
    runCatching {
      val root = Json.parseToJsonElement(text) as? JsonObject ?: return emptyList()
      val items = (root["items"] as? JsonArray) ?: (root["entries"] as? JsonArray) ?: return emptyList()
      items.mapNotNull { el ->
        val obj = el.jsonObject
        val id = obj["id"]?.jsonPrimitive?.content?.trim().orEmpty()
        val title = obj["title"]?.jsonPrimitive?.content?.trim().orEmpty()
        val attachmentUrl =
          (obj["attachments"] as? JsonArray)
            ?.firstOrNull()
            ?.jsonObject
            ?.get("url")
            ?.jsonPrimitive
            ?.content
            ?.trim()
        val url = attachmentUrl ?: obj["url"]?.jsonPrimitive?.content?.trim() ?: return@mapNotNull null
        if (!url.startsWith("https://", true) && !url.startsWith("http://", true)) return@mapNotNull null
        SubscriptionFeedEntry(
          id = id.ifBlank { url },
          title = title.ifBlank { url.substringAfterLast('/').substringBefore('?') },
          mediaUrl = url,
        )
      }.distinctBy { it.id }.take(200)
    }.getOrDefault(emptyList())

  private fun parseLineOrM3uFeed(text: String): List<SubscriptionFeedEntry> {
    var pendingTitle = ""
    val out = mutableListOf<SubscriptionFeedEntry>()
    for (raw in text.lineSequence()) {
      val line = raw.trim()
      if (line.isEmpty()) continue
      if (line.startsWith("#EXTINF", ignoreCase = true)) {
        pendingTitle = line.substringAfter(',', "").trim()
        continue
      }
      if (line.startsWith("#")) continue
      if (line.startsWith("https://", true) || line.startsWith("http://", true)) {
        val title = pendingTitle.ifBlank { line.substringAfterLast('/').substringBefore('?') }
        out += SubscriptionFeedEntry(id = line, title = title, mediaUrl = line)
        pendingTitle = ""
      }
    }
    return out.distinctBy { it.id }.take(200)
  }
}

object SubscriptionPoller {
  const val MAX_SEEN_IDS = 500
  const val MAX_FEED_BYTES = 4L * 1024L * 1024L

  fun formatForPreset(presetId: String): LinkDownloadCoordinator.Format =
    when (presetId) {
      "data_saver" -> LinkDownloadCoordinator.Format.MOBILE
      "audio_only" -> LinkDownloadCoordinator.Format.AUDIO
      "compat_mp4" -> LinkDownloadCoordinator.Format.MP4
      else -> LinkDownloadCoordinator.Format.AUTO
    }

  /**
   * Fetches feed content, diffs against [DownloadSubscription.seenEntryIds], and enqueues
   * genuinely new entries with the configured per-source format preset.
   */
  suspend fun pollSubscription(
    sub: DownloadSubscription,
    nowMs: Long,
    fetchFeed: suspend (String) -> String,
    enqueueItem: (url: String, title: String, format: LinkDownloadCoordinator.Format) -> Boolean,
    validator: (String) -> String? = DownloadSubscriptionStore::validateUrl,
  ): SubscriptionPollResult {
    val safeUrl = validator(sub.url)
      ?: return SubscriptionPollResult(
        updated = sub.copy(lastCheckedMs = nowMs, lastStatus = "Invalid HTTPS URL", lastNewCount = 0),
        newlyEnqueued = emptyList(),
      )
    val body =
      try {
        fetchFeed(safeUrl)
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (err: Exception) {
        return SubscriptionPollResult(
          updated = sub.copy(
            lastCheckedMs = nowMs,
            lastStatus = "Offline / error: ${err.message?.take(48) ?: "timeout"}",
            lastNewCount = 0,
          ),
          newlyEnqueued = emptyList(),
        )
      }
    val entries = SubscriptionFeedParser.parseEntries(body)
    if (entries.isEmpty()) {
      return SubscriptionPollResult(
        updated = sub.copy(lastCheckedMs = nowMs, lastStatus = "No feed entries found", lastNewCount = 0),
        newlyEnqueued = emptyList(),
      )
    }

    val isInitialSeed = sub.seenEntryIds.isEmpty() && !sub.enqueueOnFirstPoll
    val freshEntries = if (isInitialSeed) emptyList() else entries.filterNot { it.id in sub.seenEntryIds }
    val format = formatForPreset(sub.formatPresetId)
    val queued = mutableListOf<SubscriptionFeedEntry>()
    var failedCount = 0
    for (entry in freshEntries) {
      val ok = runCatching { enqueueItem(entry.mediaUrl, entry.title, format) }.getOrDefault(false)
      if (ok) queued += entry else failedCount++
    }
    val mergedSeen = (entries.map { it.id } + sub.seenEntryIds).distinct().take(MAX_SEEN_IDS).toSet()
    val status =
      when {
        isInitialSeed -> "Tracked ${mergedSeen.size} baseline items (auto-queue ready)"
        queued.isNotEmpty() && failedCount == 0 -> "${queued.size} new queued · ${mergedSeen.size} tracked"
        queued.isNotEmpty() -> "${queued.size} queued, $failedCount failed · ${mergedSeen.size} tracked"
        failedCount > 0 -> "$failedCount new failed to queue · ${mergedSeen.size} tracked"
        else -> "Up to date · ${mergedSeen.size} tracked"
      }
    return SubscriptionPollResult(
      updated = sub.copy(
        lastCheckedMs = nowMs,
        lastStatus = status,
        seenEntryIds = mergedSeen,
        lastNewCount = queued.size,
      ),
      newlyEnqueued = queued,
    )
  }
}

object DownloadSubscriptionStore {
  private const val PREFS = "ondalira_download_templates"
  private const val KEY_SUBS = "subscriptions_json"
  private const val KEY_INTERVAL = "sub_interval_hours"
  private const val KEY_WIFI = "sub_wifi_only"
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

  /** Validates that a subscription URL is clean HTTPS without embedded credentials. */
  fun validateUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "https") return null
    if (uri.host.isNullOrBlank()) return null
    if (!uri.userInfo.isNullOrBlank()) return null
    return trimmed
  }

  fun load(context: Context): List<DownloadSubscription> {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SUBS, "[]") ?: "[]"
    return runCatching { json.decodeFromString(ListSerializer(DownloadSubscription.serializer()), raw) }
      .getOrDefault(emptyList())
  }

  fun save(context: Context, list: List<DownloadSubscription>) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_SUBS, json.encodeToString(ListSerializer(DownloadSubscription.serializer()), list))
      .apply()
  }

  /** Exports subscriptions without any embedded secrets or runtime timestamps. */
  fun exportCredentialFreeJson(list: List<DownloadSubscription>): String {
    val sanitized =
      list.mapNotNull { sub ->
        val safeUrl = validateUrl(sub.url) ?: return@mapNotNull null
        sub.copy(url = safeUrl, lastCheckedMs = 0L, lastStatus = "Exported", lastNewCount = 0)
      }
    return json.encodeToString(ListSerializer(DownloadSubscription.serializer()), sanitized)
  }

  fun getSchedule(context: Context): SubscriptionSchedule {
    val hours = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_INTERVAL, 0L)
    return SubscriptionSchedule.entries.firstOrNull { (it.intervalHours ?: 0L) == hours } ?: SubscriptionSchedule.OFF
  }

  fun isWifiOnly(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_WIFI, true)

  fun applySchedule(context: Context, schedule: SubscriptionSchedule, wifiOnly: Boolean) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putLong(KEY_INTERVAL, schedule.intervalHours ?: 0L)
      .putBoolean(KEY_WIFI, wifiOnly)
      .apply()
    val wm = WorkManager.getInstance(context)
    val hours = schedule.intervalHours
    if (hours == null) {
      wm.cancelUniqueWork("ondalira_download_subscriptions")
      return
    }
    val constraints =
      Constraints.Builder()
        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .build()
    val req =
      PeriodicWorkRequestBuilder<DownloadSubscriptionWorker>(hours, TimeUnit.HOURS)
        .setConstraints(constraints)
        .build()
    wm.enqueueUniquePeriodicWork("ondalira_download_subscriptions", ExistingPeriodicWorkPolicy.UPDATE, req)
  }

  suspend fun pollAllNow(
    context: Context,
    coordinator: LinkDownloadCoordinator? = GlobalContext.getOrNull()?.getOrNull(),
  ): Pair<List<DownloadSubscription>, Int> {
    val subs = load(context)
    if (subs.isEmpty()) return emptyList<DownloadSubscription>() to 0
    val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).followRedirects(true).build()
    val now = System.currentTimeMillis()
    var totalQueued = 0
    val updated =
      subs.map { sub ->
        if (!sub.enabled) return@map sub
        val poll =
          SubscriptionPoller.pollSubscription(
            sub = sub,
            nowMs = now,
            fetchFeed = { url ->
              val req = Request.Builder().url(url).header("User-Agent", "Ondalira Subscriptions/1.0").get().build()
              client.newCall(req).execute().use { res ->
                val finalUrl = res.request.url.toString()
                require(validateUrl(finalUrl) != null) { "Blocked redirect to non-HTTPS URL" }
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val source = res.body.source()
                require(!source.request(SubscriptionPoller.MAX_FEED_BYTES + 1)) { "Feed exceeds 4 MiB" }
                res.body.string()
              }
            },
            enqueueItem = { mediaUrl, title, format ->
              if (coordinator == null) false
              else coordinator.enqueue(mediaUrl, title, format) != LinkDownloadCoordinator.Route.UNSUPPORTED
            },
          )
        totalQueued += poll.newlyEnqueued.size
        poll.updated
      }
    save(context, updated)
    return updated to totalQueued
  }
}

class DownloadSubscriptionWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
  override suspend fun doWork(): Result {
    DownloadSubscriptionStore.pollAllNow(applicationContext)
    return Result.success()
  }
}
