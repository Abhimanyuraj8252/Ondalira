/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.domain.lyrics

import kotlinx.coroutines.CancellationException

/**
 * Contract for on-device speech alignment (e.g. a Whisper plugin) that
 * produces the transcript [LyricsOffsetMatcher] anchors against.
 *
 * Owner-confirmed model policy — this contract encodes it, the UI
 * (worker G) renders it:
 * - **No model weights are bundled in the APK.** The model is an
 *   optional download, offered with its size shown the first time the
 *   user taps Auto-Fix / Smart Align.
 * - **Download starts only on that explicit user tap** — never
 *   silently in the background, never on app start or track load.
 *   [AlignmentModelController.requestDownload] refuses a request that
 *   is not marked user-initiated.
 * - After download it works **fully offline**.
 * - The user can **delete the model** at any time to free storage
 *   ([AlignmentModelStore.deleteModel]).
 * - Download/alignment **failure or cancellation never crashes**:
 *   every operation returns [Result] (cancellation still propagates as
 *   [CancellationException], per structured concurrency).
 * - **Tap-to-Sync stays available regardless** of model state; nothing
 *   here gates the manual path.
 *
 * This file is the hook only: no engine, weights or native library
 * ship with it. A plugin (or a future built-in module) registers an
 * engine + model store through [LyricsAlignmentRegistry].
 */

/** What the user is offered before any download: name and exact size up front. */
data class AlignmentModelInfo(
  val id: String,
  val displayName: String,
  /** Download size in bytes, shown to the user before they tap download. */
  val sizeBytes: Long,
  val version: String,
  /** Expected SHA-256 of the downloaded file; verified before first use. */
  val sha256: String? = null,
) {
  val sizeMegabytes: Double get() = sizeBytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
}

/** Lifecycle of the optional alignment model, as the UI should present it. */
sealed interface AlignmentModelState {
  /** Not on device. UI offers the download with [AlignmentModelInfo.sizeBytes] shown. */
  data class NotDownloaded(
    val info: AlignmentModelInfo,
  ) : AlignmentModelState

  /** User-initiated download in flight; [progress] is 0f..1f when known. */
  data class Downloading(
    val info: AlignmentModelInfo,
    val downloadedBytes: Long,
    val progress: Float?,
  ) : AlignmentModelState

  /** On device and verified; alignment works offline from here. */
  data class Ready(
    val info: AlignmentModelInfo,
    val localPath: String,
  ) : AlignmentModelState

  /** Download/verify/delete failed or was cancelled. Retry is a fresh user tap. */
  data class Failed(
    val info: AlignmentModelInfo,
    val reason: String,
    val retryable: Boolean = true,
  ) : AlignmentModelState

  /** No engine/model is registered at all (no plugin installed). */
  data object Unavailable : AlignmentModelState
}

/**
 * Storage side of the model lifecycle, implemented by the plugin /
 * download module. Implementations must:
 * - download only when [downloadModel] is called (the controller
 *   guarantees that call traces back to an explicit user tap),
 * - verify [AlignmentModelInfo.sha256] when present before reporting
 *   [AlignmentModelState.Ready], deleting a corrupt partial file,
 * - make [deleteModel] actually free the storage,
 * - return failures as [Result.failure], never throw (except
 *   [CancellationException]).
 */
interface AlignmentModelStore {
  val info: AlignmentModelInfo

  /** Current on-device state, without starting any work. */
  suspend fun currentState(): AlignmentModelState

  /** Downloads the model, reporting progress; user-initiated only (see controller). */
  suspend fun downloadModel(onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit): Result<String>

  /** Removes the model file(s), freeing storage. Safe to call when absent. */
  suspend fun deleteModel(): Result<Unit>
}

/** Transcription side: audio in, bounded transcript segments out. */
interface LyricsAlignmentEngine {
  val id: String

  /**
   * Transcribes [audioPath] with the already-downloaded model at
   * [modelPath]. Implementations run on a background dispatcher, cap
   * segment count/text, and return failures instead of throwing
   * (except [CancellationException]). No network: offline by design.
   */
  suspend fun transcribe(
    audioPath: String,
    modelPath: String,
    languageHint: String? = null,
  ): Result<List<TranscriptSegment>>
}

/** Free-memory snapshot the guard decides on; probed on Android, faked in tests. */
data class AlignmentMemorySnapshot(
  val availableBytes: Long,
  val lowMemory: Boolean,
)

object AlignmentMemoryGuard {
  /** Alignment stays off below this much free memory (model + decoder working set). */
  const val MIN_FREE_BYTES: Long = 350L * 1024 * 1024

  fun canRun(snapshot: AlignmentMemorySnapshot): Boolean =
    !snapshot.lowMemory && snapshot.availableBytes >= MIN_FREE_BYTES
}

/**
 * Guarded native-library loading for an engine's `.so`. The library is
 * part of the downloaded plugin/model package, never bundled weights;
 * a missing or incompatible library disables alignment instead of
 * crashing the player.
 */
object NativeAlignmentLibrary {
  private val SAFE_NAME = Regex("[A-Za-z0-9_.-]+")

  @Volatile
  private var loadedName: String? = null

  val isLoaded: Boolean get() = loadedName != null

  /**
   * Loads [libraryName] (bare name, no path) once. Returns false —
   * never throws — for an unsafe name, a missing library, or a link
   * error, so callers can fall back to Tap-to-Sync.
   */
  fun tryLoad(libraryName: String): Boolean {
    if (!SAFE_NAME.matches(libraryName) || libraryName.contains("..")) return false
    if (loadedName == libraryName) return true
    return try {
      System.loadLibrary(libraryName)
      loadedName = libraryName
      true
    } catch (_: UnsatisfiedLinkError) {
      false
    } catch (_: SecurityException) {
      false
    } catch (_: Exception) {
      false
    }
  }
}

/** Why alignment can or cannot run right now, for the UI to render honestly. */
sealed interface AlignmentAvailability {
  data class Ready(
    val engine: LyricsAlignmentEngine,
    val modelPath: String,
  ) : AlignmentAvailability

  /** Engine exists but the model is not downloaded; UI offers the sized download. */
  data class NeedsModelDownload(
    val info: AlignmentModelInfo,
  ) : AlignmentAvailability

  /** Model present (or not) but free memory is too low; retry later, Tap-to-Sync meanwhile. */
  data object BlockedLowMemory : AlignmentAvailability

  /** No plugin/engine registered. */
  data object NoEngine : AlignmentAvailability
}

/**
 * Plugin hook: an alignment module registers its engine + model store
 * here; core and UI only ever resolve through [availability]. Nothing
 * registers by default, so a build without the plugin simply reports
 * [AlignmentAvailability.NoEngine] and Tap-to-Sync carries on.
 */
object LyricsAlignmentRegistry {
  @Volatile
  private var engine: LyricsAlignmentEngine? = null

  @Volatile
  private var modelStore: AlignmentModelStore? = null

  fun register(
    engine: LyricsAlignmentEngine,
    modelStore: AlignmentModelStore,
  ) {
    this.engine = engine
    this.modelStore = modelStore
  }

  fun unregister() {
    engine = null
    modelStore = null
  }

  fun registeredEngine(): LyricsAlignmentEngine? = engine

  fun registeredModelStore(): AlignmentModelStore? = modelStore

  /** Resolves availability without starting a download or any heavy work. */
  suspend fun availability(memory: AlignmentMemorySnapshot): AlignmentAvailability {
    val currentEngine = engine ?: return AlignmentAvailability.NoEngine
    val store = modelStore ?: return AlignmentAvailability.NoEngine
    if (!AlignmentMemoryGuard.canRun(memory)) return AlignmentAvailability.BlockedLowMemory
    val state =
      try {
        store.currentState()
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        AlignmentModelState.NotDownloaded(store.info)
      }
    return when (state) {
      is AlignmentModelState.Ready -> AlignmentAvailability.Ready(currentEngine, state.localPath)
      is AlignmentModelState.NotDownloaded -> AlignmentAvailability.NeedsModelDownload(state.info)
      is AlignmentModelState.Downloading -> AlignmentAvailability.NeedsModelDownload(state.info)
      is AlignmentModelState.Failed -> AlignmentAvailability.NeedsModelDownload(state.info)
      AlignmentModelState.Unavailable -> AlignmentAvailability.NoEngine
    }
  }
}

/**
 * Owns the model state transitions so every UI surface shows the same
 * truth, and enforces the download policy in one place:
 * [requestDownload] only proceeds for an explicit user tap, progress
 * is clamped, and failure/cancel/delete land in a presentable state
 * instead of an exception. The actual bytes move in [store].
 */
class AlignmentModelController(
  private val store: AlignmentModelStore,
) {
  @Volatile
  var state: AlignmentModelState = AlignmentModelState.NotDownloaded(store.info)
    private set

  /** Refreshes [state] from disk (e.g. on opening the Auto-Fix sheet). Starts no download. */
  suspend fun refresh(): AlignmentModelState {
    state =
      try {
        store.currentState()
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (error: Exception) {
        AlignmentModelState.Failed(store.info, error.message ?: "Model check failed")
      }
    return state
  }

  /**
   * Starts the download **only** when [userInitiated] is true (the
   * user tapped the sized download option). A background/implicit
   * request is refused and changes nothing.
   */
  suspend fun requestDownload(userInitiated: Boolean): AlignmentModelState {
    if (!userInitiated) return state
    if (state is AlignmentModelState.Downloading || state is AlignmentModelState.Ready) return state
    state = AlignmentModelState.Downloading(store.info, downloadedBytes = 0L, progress = 0f)
    state =
      try {
        val downloadedState: AlignmentModelState =
          store.downloadModel { downloaded, total ->
            val progress =
              if (total > 0L) {
                (downloaded.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
              } else {
                null
              }
            state =
              AlignmentModelState.Downloading(
                info = store.info,
                downloadedBytes = downloaded.coerceAtLeast(0L),
                progress = progress,
              )
          }.fold(
            onSuccess = { path -> AlignmentModelState.Ready(store.info, path) },
            onFailure = { error ->
              AlignmentModelState.Failed(store.info, error.message ?: "Download failed")
            },
          )
        downloadedState
      } catch (cancelled: CancellationException) {
        // Cancelled by the user: back to a clean offer, no partial state.
        state = AlignmentModelState.NotDownloaded(store.info)
        throw cancelled
      } catch (error: Exception) {
        AlignmentModelState.Failed(store.info, error.message ?: "Download failed")
      }
    return state
  }

  /** Deletes the model to free storage; lands back on the download offer. */
  suspend fun deleteModel(): AlignmentModelState {
    state =
      try {
        val deletedState: AlignmentModelState =
          store.deleteModel().fold(
            onSuccess = { AlignmentModelState.NotDownloaded(store.info) },
            onFailure = { error ->
              AlignmentModelState.Failed(store.info, error.message ?: "Delete failed")
            },
          )
        deletedState
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (error: Exception) {
        AlignmentModelState.Failed(store.info, error.message ?: "Delete failed")
      }
    return state
  }
}
