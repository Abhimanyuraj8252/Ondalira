/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.domain.download

import android.net.Uri
import io.github.abhimanyuraj8252.ondalira.BuildConfig
import io.github.abhimanyuraj8252.ondalira.ui.player.ytdlp.YtdlpManager
import io.github.abhimanyuraj8252.ondalira.utils.media.HttpUtils

/**
 * Routes a link download to the right engine: plain HTTP(S) files go through the
 * queue-based engine, while HLS/DASH manifests and extractor sites (YouTube, ...)
 * go through the bundled yt-dlp runtime which muxes segments into a single file.
 */
class LinkDownloadCoordinator(
  private val downloadManager: AppDownloadManager,
  private val ytdlpEngine: YtdlpDownloadEngine,
) {
  enum class Format(val label: String, val selector: String?) {
    AUTO("Best available", null),
    MOBILE("Up to 480p", "best[height<=480][vcodec!=none][acodec!=none]"),
    AUDIO("Audio only", "bestaudio[ext=m4a]/bestaudio"),
    MP4("MP4 with audio", "best[ext=mp4][vcodec!=none][acodec!=none]"),
  }

  enum class Route { DIRECT, YTDLP, UNSUPPORTED }

  fun routeFor(url: String): Route {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return Route.UNSUPPORTED
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return Route.UNSUPPORTED
    val path = uri.path?.lowercase().orEmpty()
    return when {
      HttpUtils.isDirectRadioUrl(uri) -> Route.UNSUPPORTED
      !BuildConfig.ENABLE_YTDLP ->
        if (path.endsWith(".m3u8") || path.endsWith(".mpd") || !HttpUtils.isDirectMediaUrl(uri)) {
          Route.UNSUPPORTED
        } else {
          Route.DIRECT
        }
      // Manifests play directly in mpv but need yt-dlp to be downloaded as one file.
      path.endsWith(".m3u8") || path.endsWith(".mpd") -> Route.YTDLP
      YtdlpManager.requiresYtdlp(url) -> Route.YTDLP
      else -> Route.DIRECT
    }
  }

  /** Queues the link; returns the chosen route or UNSUPPORTED when nothing was queued. */
  fun enqueue(
    url: String,
    title: String?,
    format: Format = Format.AUTO,
    customFormatSelector: String? = null,
  ): Route {
    val route = routeFor(url)
    val directory = downloadManager.locations.linksDir()
    val displayTitle = title?.takeIf { it.isNotBlank() } ?: fileNameFromUrl(url).substringBeforeLast('.')

    when (route) {
      Route.DIRECT -> {
        val fileName = fileNameFromUrl(url)
        downloadManager.enqueueVideo(
          url = url,
          directory = directory,
          fileName = fileName,
          meta =
            DownloadMetadata(
              source = DownloadSources.LINK,
              title = displayTitle,
              sourceUrl = url,
            ),
        )
      }
      Route.YTDLP -> {
        val isYouTube = runCatching { HttpUtils.isYouTubeUrl(Uri.parse(url)) }.getOrDefault(false)
        val effectiveSelector =
          customFormatSelector?.takeIf { it.isNotBlank() }
            ?: format.selector
            ?: YOUTUBE_DOWNLOAD_FORMAT.takeIf { isYouTube }
        ytdlpEngine.enqueue(
          url = url,
          title = displayTitle,
          directory = directory,
          formatSelector = effectiveSelector,
          mergeSeparateStreams = customFormatSelector.isNullOrBlank() && isYouTube && format == Format.AUTO,
        )
      }
      Route.UNSUPPORTED -> {}
    }
    return route
  }

  /** Probes a direct HTTP(S) media link via HEAD to report real content type and size. */
  fun probeDirectLink(url: String): Result<ResolvedMediaInfo> =
    runCatching {
      val client =
        okhttp3.OkHttpClient.Builder()
          .callTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
          .followRedirects(true)
          .build()
      val req = okhttp3.Request.Builder().url(url).head().build()
      client.newCall(req).execute().use { res ->
        require(res.isSuccessful) { "HTTP ${res.code}" }
        val mime = res.header("Content-Type").orEmpty().substringBefore(';').trim()
        val length = res.header("Content-Length")?.toLongOrNull() ?: 0L
        val acceptRanges = res.header("Accept-Ranges").equals("bytes", ignoreCase = true)
        val container = fileNameFromUrl(url).substringAfterLast('.', mime.substringAfter('/', "bin"))
        val fmt =
          ResolvedMediaFormat(
            formatId = "direct",
            label = "Original ($container)",
            container = container,
            filesizeBytes = length,
            selector = "direct",
          )
        ResolvedMediaInfo(
          title = fileNameFromUrl(url).substringBeforeLast('.'),
          url = res.request.url.toString(),
          isPlaylist = false,
          formats = listOf(fmt),
          note = buildString {
            append(if (mime.isBlank()) "Direct file" else mime)
            if (acceptRanges) append(" · Resumable")
          },
        )
      }
    }

  companion object {
    private const val YOUTUBE_DOWNLOAD_FORMAT =
      "bestvideo[vcodec^=avc1]/bestvideo,bestaudio[ext=m4a]/bestaudio"
    private val MEDIA_EXTENSION_REGEX = Regex("""\.[a-z0-9]{2,5}$""", RegexOption.IGNORE_CASE)

    fun fileNameFromUrl(url: String): String {
      val lastSegment =
        runCatching { Uri.parse(url).lastPathSegment }
          .getOrNull()
          ?.takeIf { it.isNotBlank() }
          ?: "download"
      val sanitized = DownloadLocations.sanitizeName(Uri.decode(lastSegment))
      return if (MEDIA_EXTENSION_REGEX.containsMatchIn(sanitized)) sanitized else "$sanitized.mp4"
    }
  }
}
