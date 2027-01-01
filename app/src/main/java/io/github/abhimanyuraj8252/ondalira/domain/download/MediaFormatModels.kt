// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.domain.download

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class ResolvedMediaFormat(
  val formatId: String,
  val label: String,
  val container: String = "",
  val vcodec: String = "",
  val acodec: String = "",
  val width: Int = 0,
  val height: Int = 0,
  val fps: Double = 0.0,
  val hdr: String = "",
  val bitrateKbps: Int = 0,
  val language: String = "",
  val filesizeBytes: Long = 0L,
  val selector: String = formatId,
) {
  val isAudioOnly: Boolean get() = height == 0 && (vcodec.isBlank() || vcodec == "none") && acodec.isNotBlank() && acodec != "none"

  fun summaryLine(): String =
    buildList {
      if (height > 0) add("${height}p" + if (fps >= 48) "${fps.toInt()}" else "")
      if (hdr.isNotBlank() && hdr.uppercase() != "SDR") add(hdr.uppercase())
      if (container.isNotBlank()) add(container.uppercase())
      if (vcodec.isNotBlank() && vcodec != "none") add(vcodec.substringBefore('.'))
      if (acodec.isNotBlank() && acodec != "none") add(acodec.substringBefore('.'))
      if (bitrateKbps > 0) add("${bitrateKbps} kbps")
      if (language.isNotBlank()) add(language.lowercase())
      if (filesizeBytes > 0L) add(formatBytes(filesizeBytes))
    }.joinToString(" · ").ifBlank { label }
}

data class ResolvedPlaylistEntry(
  val id: String,
  val title: String,
  val url: String,
  val durationSec: Long = 0L,
)

data class ResolvedMediaInfo(
  val title: String,
  val url: String,
  val isPlaylist: Boolean = false,
  val formats: List<ResolvedMediaFormat> = emptyList(),
  val entries: List<ResolvedPlaylistEntry> = emptyList(),
  val note: String = "",
)

/**
 * Pure JVM-testable parser for yt-dlp `--dump-single-json` / `--dump-json` output.
 */
object MediaProbeParser {
  private val json = Json { ignoreUnknownKeys = true }

  fun parseYtdlpJson(rawJson: String, fallbackUrl: String): ResolvedMediaInfo {
    val root = json.parseToJsonElement(rawJson).jsonObject
    val title = root["title"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: fallbackUrl
    val entriesArray = root["entries"] as? JsonArray
    if (entriesArray != null) {
      val parsedEntries =
        entriesArray.mapIndexedNotNull { index, element ->
          val obj = element as? JsonObject ?: return@mapIndexedNotNull null
          val id = obj["id"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: "entry_$index"
          val entryTitle = obj["title"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: "Item ${index + 1}"
          val rawUrl = obj["webpage_url"]?.jsonPrimitive?.content ?: obj["url"]?.jsonPrimitive?.content ?: return@mapIndexedNotNull null
          val entryUrl =
            when {
              rawUrl.startsWith("http://", true) || rawUrl.startsWith("https://", true) -> rawUrl
              rawUrl.matches(Regex("[A-Za-z0-9_-]{11}")) -> "https://www.youtube.com/watch?v=$rawUrl"
              else -> rawUrl
            }
          val duration = obj["duration"]?.jsonPrimitive?.doubleOrNull?.toLong() ?: 0L
          ResolvedPlaylistEntry(id = id, title = entryTitle, url = entryUrl, durationSec = duration)
        }.take(200)
      return ResolvedMediaInfo(
        title = title,
        url = fallbackUrl,
        isPlaylist = true,
        entries = parsedEntries,
        note = "${parsedEntries.size} playlist items found",
      )
    }

    val formatsArray = root["formats"] as? JsonArray
    val parsedFormats =
      formatsArray.orEmpty().mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val formatId = obj["format_id"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val ext = obj["ext"]?.jsonPrimitive?.content.orEmpty()
        val vcodec = obj["vcodec"]?.jsonPrimitive?.content.orEmpty()
        val acodec = obj["acodec"]?.jsonPrimitive?.content.orEmpty()
        if (ext == "mhtml" || (vcodec == "none" && acodec == "none")) return@mapNotNull null
        val width = obj["width"]?.jsonPrimitive?.intOrNull ?: 0
        val height = obj["height"]?.jsonPrimitive?.intOrNull ?: 0
        val fps = obj["fps"]?.jsonPrimitive?.doubleOrNull ?: 0.0
        val hdr = obj["dynamic_range"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val tbr = obj["tbr"]?.jsonPrimitive?.doubleOrNull?.toInt()
          ?: obj["abr"]?.jsonPrimitive?.doubleOrNull?.toInt()
          ?: 0
        val lang = obj["language"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val size = obj["filesize"]?.jsonPrimitive?.longOrNull
          ?: obj["filesize_approx"]?.jsonPrimitive?.longOrNull
          ?: 0L
        val hasVideo = vcodec.isNotBlank() && vcodec != "none"
        val hasAudio = acodec.isNotBlank() && acodec != "none"
        // Pair video-only streams with bestaudio so downloads stay playable out of the box.
        val selector = if (hasVideo && !hasAudio) "$formatId+bestaudio/best" else formatId
        val label =
          when {
            hasVideo && height > 0 -> "${height}p ${ext.uppercase()} ($formatId)"
            hasAudio -> "Audio ${ext.uppercase()} ($formatId)"
            else -> "${ext.uppercase()} ($formatId)"
          }
        ResolvedMediaFormat(
          formatId = formatId,
          label = label,
          container = ext,
          vcodec = vcodec,
          acodec = acodec,
          width = width,
          height = height,
          fps = fps,
          hdr = hdr,
          bitrateKbps = tbr,
          language = lang,
          filesizeBytes = size,
          selector = selector,
        )
      }.sortedWith(compareByDescending<ResolvedMediaFormat> { it.height }.thenByDescending { it.bitrateKbps })
        .take(40)

    return ResolvedMediaInfo(
      title = title,
      url = fallbackUrl,
      isPlaylist = false,
      formats = parsedFormats,
      note = if (parsedFormats.isEmpty()) "No individual format list reported" else "${parsedFormats.size} formats reported",
    )
  }
}
