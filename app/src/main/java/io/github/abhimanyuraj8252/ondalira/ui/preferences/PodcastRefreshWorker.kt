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
import java.util.concurrent.TimeUnit
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

data class RetentionRecommendation(
  val feedUrl: String,
  val feedTitle: String,
  val episodesToQueue: List<PodcastEpisode>,
  val skippedDueToBudget: Int,
  val estimatedTotalBytes: Long,
)

object PodcastRetentionPlanner {
  /** Conservative estimate when feed enclosures omit Content-Length (~28 MB per episode). */
  const val DEFAULT_EPISODE_ESTIMATE_BYTES = 28L * 1024L * 1024L

  /**
   * Computes which unplayed episodes should be retained per feed without exceeding [storageBudgetBytes].
   * Never deletes personal files or marks anything removed automatically.
   */
  fun planRetainedEpisodes(
    feeds: List<PodcastFeed>,
    storageBudgetBytes: Long,
    estimatePerEpisodeBytes: Long = DEFAULT_EPISODE_ESTIMATE_BYTES,
  ): List<RetentionRecommendation> {
    var remainingBudget = storageBudgetBytes.coerceAtLeast(0L)
    val safeEstimate = estimatePerEpisodeBytes.coerceAtLeast(1L)
    return feeds.map { feed ->
      val candidates = feed.episodes.filterNot { it.played }.take(feed.retainNextN.coerceIn(0, 20))
      val queued = mutableListOf<PodcastEpisode>()
      var skipped = 0
      var estimatedBytes = 0L
      for (ep in candidates) {
        if (remainingBudget >= safeEstimate) {
          queued += ep
          remainingBudget -= safeEstimate
          estimatedBytes += safeEstimate
        } else {
          skipped++
        }
      }
      RetentionRecommendation(
        feedUrl = feed.url,
        feedTitle = feed.title,
        episodesToQueue = queued,
        skippedDueToBudget = skipped,
        estimatedTotalBytes = estimatedBytes,
      )
    }
  }
}

enum class PodcastRefreshSchedule(val label: String, val intervalHours: Long?) {
  OFF("Off", null),
  EVERY_6H("6h", 6L),
  EVERY_12H("12h", 12L),
  DAILY("Daily", 24L),
}

object PodcastRefreshScheduler {
  private const val WORK_NAME = "ondalira_podcast_refresh"
  private const val PREFS = "ondalira_podcasts"
  private const val KEY_INTERVAL = "refresh_interval_hours"
  private const val KEY_WIFI_ONLY = "refresh_wifi_only"

  fun getSchedule(context: Context): PodcastRefreshSchedule {
    val hours = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_INTERVAL, 0L)
    return PodcastRefreshSchedule.entries.firstOrNull { (it.intervalHours ?: 0L) == hours } ?: PodcastRefreshSchedule.OFF
  }

  fun isWifiOnly(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_WIFI_ONLY, true)

  fun apply(context: Context, schedule: PodcastRefreshSchedule, wifiOnly: Boolean) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putLong(KEY_INTERVAL, schedule.intervalHours ?: 0L)
      .putBoolean(KEY_WIFI_ONLY, wifiOnly)
      .apply()
    val manager = WorkManager.getInstance(context)
    val hours = schedule.intervalHours
    if (hours == null) {
      manager.cancelUniqueWork(WORK_NAME)
      return
    }
    val constraints =
      Constraints.Builder()
        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .build()
    val request =
      PeriodicWorkRequestBuilder<PodcastRefreshWorker>(hours, TimeUnit.HOURS)
        .setConstraints(constraints)
        .build()
    manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
  }
}

class PodcastRefreshWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
  override suspend fun doWork(): Result {
    val prefs = applicationContext.getSharedPreferences("ondalira_podcasts", Context.MODE_PRIVATE)
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    val raw = prefs.getString("feeds_json", "[]") ?: "[]"
    val feeds =
      runCatching { json.decodeFromString(ListSerializer(PodcastFeed.serializer()), raw) }
        .getOrDefault(emptyList())
    if (feeds.isEmpty()) return Result.success()

    val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
    val now = System.currentTimeMillis()
    var anyUpdated = false
    val updated =
      feeds.map { feed ->
        if (!feed.autoRefresh) return@map feed
        val fetched =
          runCatching {
            val req = Request.Builder().url(feed.url).header("User-Agent", "Ondalira Podcast/1.0").get().build()
            client.newCall(req).execute().use { res ->
              if (!res.isSuccessful) error("HTTP ${res.code}")
              val source = res.body.source()
              require(!source.request(4L * 1024 * 1024 + 1)) { "Feed exceeds 4 MiB" }
              FeedParsers.parseRssFeed(res.body.string(), feed.url)
            }
          }.getOrNull() ?: return@map feed
        val playedIds = feed.episodes.filter { it.played }.map { it.id }.toSet()
        anyUpdated = true
        feed.copy(
          title = fetched.title.ifBlank { feed.title },
          episodes = fetched.episodes.map { ep -> ep.copy(played = ep.id in playedIds) },
          lastRefreshedMs = now,
        )
      }
    if (anyUpdated) {
      prefs.edit().putString("feeds_json", json.encodeToString(ListSerializer(PodcastFeed.serializer()), updated)).apply()
    }
    return Result.success()
  }
}
