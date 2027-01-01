// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase
import io.github.abhimanyuraj8252.ondalira.domain.download.LinkDownloadCoordinator
import io.github.abhimanyuraj8252.ondalira.domain.media.model.Video
import io.github.abhimanyuraj8252.ondalira.repository.MediaFileRepository
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackItem
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackSession
import io.github.abhimanyuraj8252.ondalira.ui.player.resolveUri
import io.github.abhimanyuraj8252.ondalira.utils.media.CopyPasteOps
import io.github.abhimanyuraj8252.ondalira.utils.permission.PermissionUtils
import java.io.File
import java.net.URI
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.core.context.GlobalContext

/**
 * Host capabilities behind the plugin permissions (increments 2-3; all 20
 * enforced, see [PluginPermissionBroker]). Read capabilities are real
 * host-built snapshots placed in the script ctx at invocation time (the JS
 * sandbox has no synchronous host callback, so there is no fake live API);
 * write capabilities are mediated commands returned by the script, validated
 * here and applied by the host to the existing player session / queue /
 * download engine / library. Async capabilities (files.pick, files.export,
 * library.edit, tools.run) enqueue a [PluginPendingRequest] that a host
 * surface confirms with the user before anything happens.
 * Every entry point is broker-gated: manifest declaration + user grant +
 * enabled, otherwise a clear deny error. Snapshot entry counts are bounded
 * result budgets (with totalCount/truncated reported), not package caps.
 */

// ── Snapshot DTOs (serialized into ctx) ─────────────────────────────────────

@Serializable
internal data class PluginPlayerSnapshot(
  val paused: Boolean = true,
  val speed: Double = 1.0,
  val queueIndex: Int = -1,
  val queueSize: Int = 0,
)

@Serializable
internal data class PluginQueueItemSnapshot(
  val index: Int,
  val title: String,
  val uri: String,
  val durationSeconds: Int? = null,
  val current: Boolean = false,
)

@Serializable
internal data class PluginLibraryItemSnapshot(
  val title: String,
  val uri: String,
  val durationMs: Long,
  val sizeBytes: Long,
  val mimeType: String,
  val isAudio: Boolean,
)

@Serializable
internal data class PluginLibrarySnapshot(
  val totalCount: Int = 0,
  val truncated: Boolean = false,
  val items: List<PluginLibraryItemSnapshot> = emptyList(),
)

@Serializable
internal data class PluginSubtitleTrackSnapshot(
  val id: Int,
  val title: String,
  val language: String,
  val codec: String,
  val selected: Boolean,
  val external: Boolean,
)

@Serializable
internal data class PluginSubtitlesSnapshot(
  val currentText: String = "",
  val tracks: List<PluginSubtitleTrackSnapshot> = emptyList(),
)

@Serializable
internal data class PluginDownloadSnapshot(
  val title: String,
  val fileName: String,
  val status: String,
  val progress: Int,
  val totalBytes: Long,
  val source: String,
  val isAudio: Boolean,
)

@Serializable
internal data class PluginDownloadsSnapshot(
  val totalCount: Int = 0,
  val truncated: Boolean = false,
  val items: List<PluginDownloadSnapshot> = emptyList(),
)

// ── Mediated write commands (returned by the script) ────────────────────────

/**
 * One mediated host command. Ops by permission:
 * player.control    — play, pause, togglePause, seekTo (positionMs),
 *                     seekBy (offsetMs), setSpeed (speed)
 * queue.write       — queueAdd (uri, title, next), queueRemove (index),
 *                     queueMove (fromIndex, toIndex)
 * downloads.enqueue — downloadEnqueue (url, title)
 * subtitles.write   — subtitleAdd (uri file/content, or content+fileName),
 *                     subtitleSelect (trackId; 0 = off)
 * files.pick        — filePick (mimeType) -> pending SAF picker request
 * files.export      — fileExport (content+fileName+mimeType, or uri of a
 *                     library item + fileName) -> pending SAF export request
 * library.edit      — libraryRename (uri, newName), libraryDelete (uri),
 *                     libraryMove (uri, destinationPath) -> pending
 *                     user-confirmation request; uri must be a library item
 * ui.theme          — themeSet (accent, surface), themeClear
 * tools.run         — toolRun (toolId) -> pending confirmation request
 */
@Serializable
internal data class PluginHostCommand(
  val op: String,
  val positionMs: Long? = null,
  val offsetMs: Long? = null,
  val speed: Double? = null,
  val uri: String? = null,
  val title: String? = null,
  val next: Boolean = false,
  val index: Int? = null,
  val fromIndex: Int? = null,
  val toIndex: Int? = null,
  val url: String? = null,
  val fileName: String? = null,
  val content: String? = null,
  val mimeType: String? = null,
  val trackId: Int? = null,
  val newName: String? = null,
  val destinationPath: String? = null,
  val accent: String? = null,
  val surface: String? = null,
  val toolId: String? = null,
  val method: String? = null,
  val headers: Map<String, String> = emptyMap(),
  val body: String? = null,
)

internal object PluginHostCapabilities {
  // Bounded snapshot result budgets; totals/truncation are reported to the plugin.
  const val MAX_LIBRARY_SNAPSHOT_ITEMS = 500
  const val MAX_DOWNLOAD_SNAPSHOT_ITEMS = 200
  const val MAX_QUEUE_SNAPSHOT_ITEMS = 500
  const val MAX_COMMANDS_PER_INVOCATION = 64
  const val MAX_PANEL_LINES = 50

  private val playerControlOps =
    setOf("play", "pause", "togglePause", "seekTo", "seekBy", "setSpeed")
  private val queueWriteOps = setOf("queueAdd", "queueRemove", "queueMove")
  private val queueUriSchemes = setOf("file", "content", "http", "https")

  /** Mirrors the player's accepted subtitle extensions (PlayerViewModel). */
  val subtitleExtensions =
    setOf(
      "srt", "vtt", "ass", "ssa", "sub", "idx", "sup", "xml", "ttml", "dfxp",
      "itt", "ebu", "imsc", "usf", "sbv", "srv1", "srv2", "srv3", "json",
      "sami", "smi", "mpl", "pjs", "stl", "rt", "psb", "cap", "scc", "vttx",
      "lrc", "krc", "txt", "pgs",
    )

  fun permissionForOp(op: String): String? =
    when (op) {
      in playerControlOps -> "player.control"
      in queueWriteOps -> "queue.write"
      "downloadEnqueue" -> "downloads.enqueue"
      "subtitleAdd", "subtitleSelect" -> "subtitles.write"
      "filePick" -> "files.pick"
      "fileExport" -> "files.export"
      "libraryRename", "libraryDelete", "libraryMove" -> "library.edit"
      "themeSet", "themeClear" -> "ui.theme"
      "toolRun" -> "tools.run"
      "network.request" -> "network.request"
      else -> null
    }

  /** Whitelisted in-app tool IDs a plugin may request (tools.run). */
  fun whitelistedToolIds(): Set<String> = ToolsHubCatalog.all.map { it.id }.toSet()

  fun toolTitle(toolId: String): String? =
    ToolsHubCatalog.all.firstOrNull { it.id == toolId }?.title

  /**
   * Pure URL validation for downloads.enqueue: http/https with a real host,
   * no embedded credentials, no whitespace/control characters. Routing
   * (direct vs yt-dlp vs unsupported) stays with [LinkDownloadCoordinator].
   */
  fun validateDownloadUrl(raw: String?): Result<String> =
    runCatching {
      val url = raw?.trim().orEmpty()
      require(url.isNotEmpty() && url.length <= 2048) { "downloadEnqueue needs a url." }
      require(url.none { it.isISOControl() || it.isWhitespace() }) {
        "downloadEnqueue url contains whitespace or control characters."
      }
      val uri = URI(url)
      require(uri.scheme?.lowercase() in setOf("http", "https")) {
        "downloadEnqueue only accepts http/https urls."
      }
      require(!uri.host.isNullOrBlank()) { "downloadEnqueue url has no host." }
      require(uri.userInfo == null) { "downloadEnqueue url must not embed credentials." }
      url
    }

  private fun isSafeFileName(name: String?): Boolean {
    val value = name?.trim().orEmpty()
    return value.isNotEmpty() && value.length <= 160 && value != "." && value != ".." &&
      value.none { it == '/' || it == '\\' || it.isISOControl() }
  }

  private fun isSafeMimeType(mime: String?): Boolean {
    val value = mime?.trim().orEmpty()
    return value.matches(Regex("^[A-Za-z0-9.+-]+/[A-Za-z0-9.+-]+$")) ||
      value.matches(Regex("^[A-Za-z0-9.+-]+/\\*$")) || value == "*/*"
  }

  /**
   * Pure validation of a command batch against the broker and parameter
   * ranges. Failure message is the clear deny/error shown to the user.
   */
  fun validateCommands(bundle: InstalledBundleV2, commands: List<PluginHostCommand>): Result<Unit> =
    runCatching {
      require(commands.size <= MAX_COMMANDS_PER_INVOCATION) {
        "Too many host commands in one invocation (max $MAX_COMMANDS_PER_INVOCATION)."
      }
      require(commands.count { it.op == "network.request" } <= 1) {
        "Only one network.request per invocation."
      }
      for (command in commands) {
        val permission = permissionForOp(command.op)
          ?: error("Unsupported host command '${command.op}'.")
        val decision = PluginPermissionBroker.check(bundle, permission)
        if (decision is PluginPermissionBroker.Decision.Denied) error(decision.reason)
        when (command.op) {
          "seekTo" -> require((command.positionMs ?: -1L) >= 0L) {
            "seekTo needs positionMs >= 0."
          }
          "seekBy" -> require(command.offsetMs != null && command.offsetMs != 0L) {
            "seekBy needs a non-zero offsetMs."
          }
          "setSpeed" -> require(
            command.speed != null && command.speed.isFinite() && command.speed in 0.1..8.0,
          ) { "setSpeed needs speed in 0.1..8.0." }
          "queueAdd" -> {
            val uri = command.uri?.trim().orEmpty()
            val scheme = uri.substringBefore("://", "").lowercase()
            require(uri.isNotEmpty() && uri.none { it.isISOControl() } && scheme in queueUriSchemes) {
              "queueAdd needs a file/content/http/https uri."
            }
            require((command.title?.length ?: 0) <= 200) { "queueAdd title too long." }
          }
          "queueRemove" -> require((command.index ?: -1) >= 0) {
            "queueRemove needs index >= 0."
          }
          "queueMove" -> require((command.fromIndex ?: -1) >= 0 && (command.toIndex ?: -1) >= 0) {
            "queueMove needs fromIndex/toIndex >= 0."
          }
          "downloadEnqueue" -> {
            validateDownloadUrl(command.url).exceptionOrNull()?.let { throw it }
            require((command.title?.length ?: 0) <= 200) { "downloadEnqueue title too long." }
          }
          "subtitleAdd" -> {
            val hasUri = !command.uri.isNullOrBlank()
            val hasContent = command.content != null
            require(hasUri xor hasContent) {
              "subtitleAdd needs exactly one of uri or content."
            }
            if (hasUri) {
              // No http(s): mpv fetching a subtitle URL would be a network
              // bridge by the back door. Local/picked files only.
              val uri = command.uri.trim()
              val scheme = uri.substringBefore("://", "").lowercase()
              require(scheme in setOf("file", "content")) {
                "subtitleAdd uri must be a file/content uri."
              }
              val ext = uri.substringBefore('?').substringAfterLast('.', "").lowercase()
              require(ext in subtitleExtensions || scheme == "content") {
                "subtitleAdd uri is not a subtitle file."
              }
            } else {
              require(isSafeFileName(command.fileName)) {
                "subtitleAdd content needs a safe fileName."
              }
              require(
                command.fileName!!.substringAfterLast('.', "").lowercase() in subtitleExtensions,
              ) { "subtitleAdd fileName must end with a subtitle extension." }
              require(command.content!!.isNotEmpty()) { "subtitleAdd content is empty." }
            }
            require((command.title?.length ?: 0) <= 120) { "subtitleAdd title too long." }
          }
          "subtitleSelect" -> require((command.trackId ?: -1) >= 0) {
            "subtitleSelect needs trackId >= 0 (0 = off)."
          }
          "filePick" -> require(command.mimeType == null || isSafeMimeType(command.mimeType)) {
            "filePick mimeType is invalid."
          }
          "fileExport" -> {
            val hasUri = !command.uri.isNullOrBlank()
            val hasContent = command.content != null
            require(hasUri xor hasContent) {
              "fileExport needs exactly one of uri (library item) or content."
            }
            require(isSafeFileName(command.fileName)) {
              "fileExport needs a safe fileName."
            }
            require(command.mimeType == null || isSafeMimeType(command.mimeType)) {
              "fileExport mimeType is invalid."
            }
          }
          "libraryRename" -> {
            require(!command.uri.isNullOrBlank()) { "libraryRename needs a library item uri." }
            require(isSafeFileName(command.newName)) { "libraryRename newName is invalid." }
          }
          "libraryDelete" -> require(!command.uri.isNullOrBlank()) {
            "libraryDelete needs a library item uri."
          }
          "libraryMove" -> {
            require(!command.uri.isNullOrBlank()) { "libraryMove needs a library item uri." }
            val dest = command.destinationPath?.trim().orEmpty()
            require(dest.startsWith("/") && dest.none { it.isISOControl() }) {
              "libraryMove destinationPath must be an absolute library folder path."
            }
          }
          "themeSet" -> {
            require(command.accent != null && PluginThemeStore.isValidHexColor(command.accent)) {
              "themeSet accent must be #RRGGBB or #AARRGGBB."
            }
            require(command.surface == null || PluginThemeStore.isValidHexColor(command.surface)) {
              "themeSet surface must be #RRGGBB or #AARRGGBB."
            }
          }
          "themeClear" -> Unit
          "toolRun" -> require(command.toolId != null && command.toolId in whitelistedToolIds()) {
            "toolRun toolId '${command.toolId}' is not a whitelisted tool."
          }
          "network.request" -> PluginNetworkBridge.validate(
            bundle,
            PluginNetworkRequest(command.url.orEmpty(), command.method ?: "GET", command.headers, command.body),
          ).getOrThrow()
        }
      }
    }

  /**
   * Applies a validated command batch. Re-checks the broker (defense in
   * depth); a host refusal (queue index out of range, unsupported download
   * route, non-library URI, ...) is a clear error, never a crash. Async ops
   * (files.pick/export, library.edit, tools.run) only enqueue a pending
   * request here; the user-confirmation surface executes them later.
   */
  suspend fun applyCommands(
    context: Context,
    bundle: InstalledBundleV2,
    commands: List<PluginHostCommand>,
  ): Result<Unit> =
    runCatching {
      validateCommands(bundle, commands).getOrThrow()
      for (command in commands) {
        when (command.op) {
          "play" -> PlaybackSession.setPropertyBoolean("pause", false)
          "pause" -> PlaybackSession.setPropertyBoolean("pause", true)
          "togglePause" -> check(PlaybackSession.togglePause() != null) {
            "Player is not ready."
          }
          "seekTo" -> PlaybackSession.command(
            "seek", (command.positionMs!! / 1000.0).toString(), "absolute+exact",
          )
          "seekBy" -> PlaybackSession.command(
            "seek", (command.offsetMs!! / 1000.0).toString(), "relative+exact",
          )
          "setSpeed" -> PlaybackSession.setPropertyDouble("speed", command.speed!!)
          "queueAdd" -> {
            val item = PlaybackItem.fromUri(
              uri = command.uri!!.trim(),
              title = command.title?.trim()?.takeIf { it.isNotEmpty() },
            )
            val ok =
              if (command.next) {
                PlaybackSession.insertQueueItemsNext(listOf(item))
              } else {
                PlaybackSession.appendQueueItems(listOf(item))
              }
            check(ok) { "Queue refused the new item." }
          }
          "queueRemove" -> check(PlaybackSession.removeQueueItem(command.index!!)) {
            "Queue remove refused (index out of range or protected queue)."
          }
          "queueMove" -> check(
            PlaybackSession.moveQueueItem(command.fromIndex!!, command.toIndex!!),
          ) { "Queue move refused (index out of range or protected queue)." }
          "downloadEnqueue" -> enqueueDownload(command)
          "subtitleAdd" -> addSubtitle(context, bundle, command)
          "subtitleSelect" -> selectSubtitle(command.trackId!!)
          "filePick" -> PluginPendingRequests.enqueue(
            bundle,
            PluginPendingRequest(
              kind = PluginPendingKind.FILE_PICK,
              pluginId = bundle.manifest.id,
              pluginName = bundle.manifest.name,
              mimeType = command.mimeType?.trim()?.takeIf { it.isNotEmpty() } ?: "*/*",
            ),
          ).getOrThrow()
          "fileExport" -> enqueueExport(context, bundle, command)
          "libraryRename", "libraryDelete", "libraryMove" ->
            enqueueLibraryEdit(context, bundle, command)
          "themeSet" -> PluginThemeStore.apply(
            context,
            bundle,
            PluginThemeTokens(
              pluginId = bundle.manifest.id,
              accentHex = command.accent!!.trim(),
              surfaceHex = command.surface?.trim()?.takeIf { it.isNotEmpty() },
            ),
          ).getOrThrow()
          "themeClear" -> PluginThemeStore.clear(context, bundle).getOrThrow()
          "network.request" -> PluginNetworkBridge.execute(
            bundle,
            PluginNetworkRequest(command.url.orEmpty(), command.method ?: "GET", command.headers, command.body),
          )
          "toolRun" -> PluginPendingRequests.enqueue(
            bundle,
            PluginPendingRequest(
              kind = PluginPendingKind.TOOL_RUN,
              pluginId = bundle.manifest.id,
              pluginName = bundle.manifest.name,
              title = toolTitle(command.toolId!!).orEmpty(),
              toolId = command.toolId,
            ),
          ).getOrThrow()
        }
      }
    }

  /** downloads.enqueue via the existing link-download routing/engine. */
  private fun enqueueDownload(command: PluginHostCommand) {
    val url = validateDownloadUrl(command.url).getOrThrow()
    val coordinator = GlobalContext.get().get<LinkDownloadCoordinator>()
    val route = coordinator.enqueue(url, command.title?.trim()?.takeIf { it.isNotEmpty() })
    check(route != LinkDownloadCoordinator.Route.UNSUPPORTED) {
      "Download refused: this link type is not downloadable."
    }
  }

  /**
   * subtitles.write add: file/content URI resolved the same way the player
   * resolves picked subtitles, or inline text written to the plugin's
   * private cache dir (never an arbitrary path) and added from there.
   */
  private fun addSubtitle(context: Context, bundle: InstalledBundleV2, command: PluginHostCommand) {
    val title = command.title?.trim()?.takeIf { it.isNotEmpty() }
    val mpvPath: String
    val displayName: String
    if (command.content != null) {
      val safePlugin = bundle.manifest.id.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(80)
      val dir = File(File(context.cacheDir, "ondalira_plugin_subtitles"), safePlugin)
      dir.mkdirs()
      val file = File(dir, command.fileName!!.trim())
      // fileName was validated as a bare name; keep the write inside dir.
      check(file.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
        "subtitleAdd fileName escapes the plugin cache."
      }
      file.writeText(command.content, Charsets.UTF_8)
      mpvPath = file.absolutePath
      displayName = title ?: file.name
    } else {
      val uri = Uri.parse(command.uri!!.trim())
      displayName = title ?: uri.lastPathSegment?.substringAfterLast('/') ?: "subtitle.srt"
      require(displayName.substringAfterLast('.', "").lowercase() in subtitleExtensions) {
        "subtitleAdd uri is not a subtitle file."
      }
      mpvPath = uri.resolveUri(context)
        ?: error("subtitleAdd uri could not be opened by the host.")
    }
    check(PlaybackSession.addSubtitleTrack(mpvPath, "select", displayName)) {
      "Player refused the subtitle (not ready or unreadable subtitle file)."
    }
  }

  /** subtitles.write select: existing mpv sid path; 0 turns subtitles off. */
  private fun selectSubtitle(trackId: Int) {
    if (trackId > 0) {
      val known = subtitlesSnapshot().tracks.any { it.id == trackId }
      check(known) { "subtitleSelect trackId $trackId is not a current subtitle track." }
    }
    PlaybackSession.setPropertyInt("sid", trackId)
  }

  /** Library item lookup by exact URI; the only URIs library.edit/export accept. */
  suspend fun libraryItemForUri(context: Context, uri: String): Video? =
    MediaFileRepository.getAllVideos(context).firstOrNull { it.uri.toString() == uri.trim() }

  private suspend fun enqueueExport(
    context: Context,
    bundle: InstalledBundleV2,
    command: PluginHostCommand,
  ) {
    val sourceTitle =
      if (command.uri != null) {
        val item = libraryItemForUri(context, command.uri)
          ?: error("fileExport uri is not a library item; only library items can be exported.")
        item.title
      } else {
        ""
      }
    PluginPendingRequests.enqueue(
      bundle,
      PluginPendingRequest(
        kind = PluginPendingKind.FILE_EXPORT,
        pluginId = bundle.manifest.id,
        pluginName = bundle.manifest.name,
        uri = command.uri?.trim(),
        title = sourceTitle,
        fileName = command.fileName!!.trim(),
        mimeType = command.mimeType?.trim()?.takeIf { it.isNotEmpty() } ?: "application/octet-stream",
        content = command.content,
      ),
    ).getOrThrow()
  }

  /**
   * library.edit: strict scope — the URI must be a current library item,
   * rename keeps the original extension, move destination must be an
   * existing library folder. Execution waits for user confirmation.
   */
  private suspend fun enqueueLibraryEdit(
    context: Context,
    bundle: InstalledBundleV2,
    command: PluginHostCommand,
  ) {
    val videos = MediaFileRepository.getAllVideos(context)
    val item = videos.firstOrNull { it.uri.toString() == command.uri!!.trim() }
      ?: error("${command.op} uri is not a library item; only library items can be edited.")
    val kind =
      when (command.op) {
        "libraryRename" -> {
          val oldExt = item.displayName.substringAfterLast('.', "").lowercase()
          val newExt = command.newName!!.substringAfterLast('.', "").lowercase()
          require(oldExt.isEmpty() || newExt == oldExt) {
            "libraryRename must keep the original extension (.$oldExt)."
          }
          PluginPendingKind.LIBRARY_RENAME
        }
        "libraryDelete" -> PluginPendingKind.LIBRARY_DELETE
        else -> {
          val dest = File(command.destinationPath!!.trim()).canonicalPath
          val libraryFolders =
            videos.mapNotNull { File(it.path).parentFile?.canonicalPath }.toSet()
          require(dest in libraryFolders) {
            "libraryMove destinationPath is not an existing library folder."
          }
          require(File(item.path).parentFile?.canonicalPath != dest) {
            "libraryMove destination is the item's current folder."
          }
          PluginPendingKind.LIBRARY_MOVE
        }
      }
    PluginPendingRequests.enqueue(
      bundle,
      PluginPendingRequest(
        kind = kind,
        pluginId = bundle.manifest.id,
        pluginName = bundle.manifest.name,
        uri = item.uri.toString(),
        title = item.displayName,
        newName = command.newName?.trim(),
        destinationPath = command.destinationPath?.trim(),
      ),
    ).getOrThrow()
  }

  // ── Pending-request execution (called by the confirmation surface) ───────
  // Creation was broker-gated; the user's explicit confirm/pick tap on a
  // surface naming the plugin and exact operation is the authorization to
  // execute. The bundle must still be installed and declare the permission
  // (an "Allow once" grant is consumed by the creating invocation, so
  // enabled/grant are not re-required here — the confirm tap replaces them).

  private fun requireStillDeclared(context: Context, request: PluginPendingRequest) {
    val bundle =
      PluginBundleV2Store.all(context).firstOrNull { it.manifest.id == request.pluginId }
        ?: error("Plugin ${request.pluginId} is no longer installed.")
    require(request.kind.permission in bundle.manifest.permissions) {
      "Plugin ${request.pluginId} no longer declares '${request.kind.permission}'."
    }
  }

  /** Executes a confirmed library rename/delete/move via existing host ops. */
  suspend fun executeLibraryEdit(context: Context, request: PluginPendingRequest): Result<Unit> =
    runCatching {
      requireStillDeclared(context, request)
      val item = libraryItemForUri(context, request.uri.orEmpty())
        ?: error("Library item no longer exists.")
      when (request.kind) {
        PluginPendingKind.LIBRARY_RENAME ->
          PermissionUtils.StorageOps.renameVideo(context, item, request.newName.orEmpty())
            .getOrThrow()
        PluginPendingKind.LIBRARY_DELETE -> {
          val (deleted, failed) = PermissionUtils.StorageOps.deleteVideos(context, listOf(item))
          check(deleted == 1 && failed == 0) { "Delete failed for ${item.displayName}." }
        }
        PluginPendingKind.LIBRARY_MOVE ->
          CopyPasteOps.moveFiles(context, listOf(item), request.destinationPath.orEmpty())
            .getOrThrow()
        else -> error("Not a library edit request.")
      }
      PluginActivityLog.record(context, request.pluginId, "library.edit", request.describe())
    }

  /** Writes a confirmed export to the SAF destination the user chose. */
  suspend fun executeExport(
    context: Context,
    request: PluginPendingRequest,
    destination: Uri,
  ): Result<Unit> =
    runCatching {
      requireStillDeclared(context, request)
      val output = context.contentResolver.openOutputStream(destination, "wt")
        ?: error("Could not open the chosen export location.")
      output.use { out ->
        if (request.content != null) {
          out.write(request.content.toByteArray(Charsets.UTF_8))
        } else {
          // Re-validate library scope at write time, then stream-copy.
          val item = libraryItemForUri(context, request.uri.orEmpty())
            ?: error("Library item no longer exists.")
          val input = context.contentResolver.openInputStream(item.uri)
            ?: error("Could not open the library item to export.")
          input.use { it.copyTo(out, 64 * 1024) }
        }
      }
      PluginActivityLog.record(context, request.pluginId, "files.export", request.describe())
    }

  /** Delivers a picked file: persistable read grant + ctx.pickedFile store. */
  fun deliverPick(context: Context, request: PluginPendingRequest, uri: Uri): Result<Unit> =
    runCatching {
      requireStillDeclared(context, request)
      try {
        context.contentResolver.takePersistableUriPermission(
          uri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
      } catch (_: Throwable) {
        // Best-effort: a non-persistable grant still allows the immediate read.
      }
      var name = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
      var size = -1L
      context.contentResolver
        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0) name = cursor.getString(nameIdx).orEmpty()
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
          }
        }
      PluginPickResultStore.write(
        context.filesDir,
        request.pluginId,
        PluginPickedFile(
          uri = uri.toString(),
          name = name.take(200),
          mimeType = context.contentResolver.getType(uri).orEmpty(),
          sizeBytes = size,
          pickedAtMs = System.currentTimeMillis(),
        ),
      )
      PluginActivityLog.record(context, request.pluginId, "files.pick", "Picked $name")
    }

  // ── Snapshots ─────────────────────────────────────────────────────────────

  fun playerSnapshot(): PluginPlayerSnapshot {
    val queue = PlaybackSession.queue.value
    return PluginPlayerSnapshot(
      paused = PlaybackSession.state.value.paused,
      speed = PlaybackSession.getPropertyDouble("speed") ?: 1.0,
      queueIndex = queue.currentIndex,
      queueSize = queue.items.size,
    )
  }

  fun queueSnapshot(): List<PluginQueueItemSnapshot> {
    val queue = PlaybackSession.queue.value
    return queue.items.take(MAX_QUEUE_SNAPSHOT_ITEMS).mapIndexed { index, item ->
      PluginQueueItemSnapshot(
        index = index,
        title = item.title.orEmpty(),
        uri = item.originalUri,
        durationSeconds = item.durationSeconds,
        current = index == queue.currentIndex,
      )
    }
  }

  suspend fun librarySnapshot(context: Context): PluginLibrarySnapshot {
    val videos = MediaFileRepository.getAllVideos(context)
    return PluginLibrarySnapshot(
      totalCount = videos.size,
      truncated = videos.size > MAX_LIBRARY_SNAPSHOT_ITEMS,
      items = videos.take(MAX_LIBRARY_SNAPSHOT_ITEMS).map { video ->
        PluginLibraryItemSnapshot(
          title = video.title,
          uri = video.uri.toString(),
          durationMs = video.duration,
          sizeBytes = video.size,
          mimeType = video.mimeType,
          isAudio = video.isAudio,
        )
      },
    )
  }

  fun subtitlesSnapshot(): PluginSubtitlesSnapshot {
    val count = PlaybackSession.getPropertyInt("track-list/count") ?: 0
    val tracks = (0 until count).mapNotNull { index ->
      if (PlaybackSession.getPropertyString("track-list/$index/type") != "sub") {
        return@mapNotNull null
      }
      PluginSubtitleTrackSnapshot(
        id = PlaybackSession.getPropertyInt("track-list/$index/id") ?: index,
        title = PlaybackSession.getPropertyString("track-list/$index/title").orEmpty(),
        language = PlaybackSession.getPropertyString("track-list/$index/lang").orEmpty(),
        codec = PlaybackSession.getPropertyString("track-list/$index/codec").orEmpty(),
        selected = PlaybackSession.getPropertyBoolean("track-list/$index/selected") == true,
        external = PlaybackSession.getPropertyBoolean("track-list/$index/external") == true,
      )
    }
    return PluginSubtitlesSnapshot(
      currentText = PlaybackSession.getPropertyString("sub-text").orEmpty().take(500),
      tracks = tracks,
    )
  }

  /** Downloads for the active profile; URLs/headers are never exposed. */
  suspend fun downloadsSnapshot(profileId: String): PluginDownloadsSnapshot {
    val db = GlobalContext.get().get<OndaliraDatabase>()
    val items = db.downloadItemDao().getAll(profileId)
    return PluginDownloadsSnapshot(
      totalCount = items.size,
      truncated = items.size > MAX_DOWNLOAD_SNAPSHOT_ITEMS,
      items = items.take(MAX_DOWNLOAD_SNAPSHOT_ITEMS).map { item ->
        PluginDownloadSnapshot(
          title = item.title,
          fileName = item.fileName,
          status = item.status,
          progress = item.progress,
          totalBytes = item.totalBytes,
          source = item.source,
          isAudio = item.isAudio,
        )
      },
    )
  }
}

// ── settings.own: plugin-scoped declared settings ───────────────────────────

/**
 * Host storage for manifest-declared plugin settings. Values live in
 * filesDir/ondalira_plugin_settings/<pluginId>.json, separate from
 * storage.private KV. Only declared keys with matching types are accepted;
 * undeclared keys are a clear error. Defaults come from the manifest.
 */
internal object PluginSettingsStore {
  private val json = Json { ignoreUnknownKeys = true }

  private fun sanitize(segment: String): String =
    segment.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(80).ifBlank { "default" }

  private fun fileFor(baseDir: File, pluginId: String): File =
    File(File(baseDir, "ondalira_plugin_settings"), "${sanitize(pluginId)}.json")

  /** Stored values merged over manifest defaults; only declared keys returned. */
  fun read(baseDir: File, manifest: PluginManifestV2): Map<String, String> {
    val file = fileFor(baseDir, manifest.id)
    val stored =
      if (file.isFile) {
        runCatching {
          json.decodeFromString<Map<String, String>>(file.readText(Charsets.UTF_8))
        }.getOrDefault(emptyMap())
      } else {
        emptyMap()
      }
    return manifest.settings.associate { spec ->
      spec.key to (stored[spec.key] ?: spec.defaultValue)
    }
  }

  fun applyMutations(
    baseDir: File,
    manifest: PluginManifestV2,
    setEntries: Map<String, String>,
  ): Result<Map<String, String>> =
    runCatching {
      val specs = manifest.settings.associateBy { it.key }
      for ((key, value) in setEntries) {
        val spec = specs[key]
          ?: error("Undeclared setting '$key' for ${manifest.id}; declare it in the manifest.")
        validateValue(spec, value)
      }
      val next = read(baseDir, manifest).toMutableMap()
      next.putAll(setEntries)
      val target = fileFor(baseDir, manifest.id)
      target.parentFile?.mkdirs()
      target.writeText(json.encodeToString(next as Map<String, String>), Charsets.UTF_8)
      next.toMap()
    }

  fun validateValue(spec: PluginSettingSpec, value: String) {
    when (spec.type) {
      "boolean" -> require(value == "true" || value == "false") {
        "Setting '${spec.key}' must be true or false."
      }
      "number" -> require(value.toDoubleOrNull()?.isFinite() == true) {
        "Setting '${spec.key}' must be a number."
      }
      else -> require(value.length <= 1000 && value.none { it.isISOControl() }) {
        "Setting '${spec.key}' is too long or contains control characters."
      }
    }
  }
}

// ── ui.panel: panel content rendered in the player chapters drawer ──────────

internal data class PluginPanelContent(
  val pluginId: String,
  val title: String,
  val lines: List<String>,
)

internal object PluginPanelState {
  private val _content = MutableStateFlow<PluginPanelContent?>(null)
  val content: StateFlow<PluginPanelContent?> = _content.asStateFlow()

  /** Broker-gated publish; deny is a clear error result. */
  fun publish(bundle: InstalledBundleV2, title: String, lines: List<String>): Result<Unit> =
    runCatching {
      val decision = PluginPermissionBroker.check(bundle, "ui.panel")
      if (decision is PluginPermissionBroker.Decision.Denied) error(decision.reason)
      val cleanLines = lines
        .take(PluginHostCapabilities.MAX_PANEL_LINES)
        .map { it.take(200).filterNot { ch -> ch.isISOControl() } }
      _content.value = PluginPanelContent(bundle.manifest.id, title.take(80), cleanLines)
    }

  fun clear() {
    _content.value = null
  }
}
