// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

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
)

enum class SubscriptionSchedule(val label: String, val intervalHours: Long?) {
  OFF("Off", null),
  EVERY_6H("6h", 6L),
  EVERY_12H("12h", 12L),
  DAILY("Daily", 24L),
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
        sub.copy(url = safeUrl, lastCheckedMs = 0L, lastStatus = "Exported")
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
}

class DownloadSubscriptionWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
  override suspend fun doWork(): Result {
    val subs = DownloadSubscriptionStore.load(applicationContext)
    if (subs.isEmpty()) return Result.success()
    val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).followRedirects(false).build()
    val now = System.currentTimeMillis()
    val updated =
      subs.map { sub ->
        if (!sub.enabled) return@map sub
        val safeUrl = DownloadSubscriptionStore.validateUrl(sub.url)
        if (safeUrl == null) {
          return@map sub.copy(lastCheckedMs = now, lastStatus = "Invalid HTTPS URL")
        }
        val status =
          runCatching {
            val req = Request.Builder().url(safeUrl).head().build()
            client.newCall(req).execute().use { res ->
              when {
                res.isSuccessful -> "Reachable (HTTP ${res.code})"
                res.isRedirect -> "Redirected (review link)"
                else -> "Unavailable (HTTP ${res.code})"
              }
            }
          }.getOrElse { err -> "Offline / error: ${err.message?.take(48) ?: "timeout"}" }
        sub.copy(lastCheckedMs = now, lastStatus = status)
      }
    DownloadSubscriptionStore.save(applicationContext, updated)
    return Result.success()
  }
}
