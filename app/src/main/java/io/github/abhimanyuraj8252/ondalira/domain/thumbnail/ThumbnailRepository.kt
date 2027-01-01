/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.domain.thumbnail

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.util.LruCache
import io.github.abhimanyuraj8252.ondalira.BuildConfig
import io.github.abhimanyuraj8252.ondalira.data.network.client.NetworkMimeTypes
import io.github.abhimanyuraj8252.ondalira.data.network.proxy.NetworkStreamingProxy
import io.github.abhimanyuraj8252.ondalira.domain.archive.ZipArchiveMedia
import io.github.abhimanyuraj8252.ondalira.domain.media.model.Video
import io.github.abhimanyuraj8252.ondalira.domain.network.NetworkConnection
import io.github.abhimanyuraj8252.ondalira.domain.network.NetworkImageRepository
import io.github.abhimanyuraj8252.ondalira.preferences.ThumbnailGenerator
import io.github.abhimanyuraj8252.ondalira.preferences.ThumbnailMode
import io.github.abhimanyuraj8252.ondalira.repository.NetworkRepository
import io.github.abhimanyuraj8252.ondalira.ui.player.resolveLocalPath
import io.github.abhimanyuraj8252.ondalira.utils.media.CueSheet
import io.github.abhimanyuraj8252.ondalira.utils.memory.BitmapMemoryCache
import `is`.xyz.mpv.FastThumbnails
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.koin.java.KoinJavaComponent
import java.nio.file.Files
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write
import kotlin.math.max
import kotlin.math.roundToInt

private const val NETWORK_THUMBNAIL_FAILURE_RETRY_MS = 30_000L

// Short enough that a visible card's bounded retry loop recovers from a transient decoder
// failure in the same visit; long enough that a broken file is not re-decoded on every scroll.
private const val LOCAL_THUMBNAIL_FAILURE_RETRY_MS = 20_000L
private const val RESOLVED_PATH_TTL_MS = 60_000L
private const val AUDIO_ARTWORK_SMALL_TIER_PX = 256

// Audio artwork is cached at the smallest tier that covers the card; larger cards use their own size.
private val AUDIO_ARTWORK_TIERS_PX = listOf(AUDIO_ARTWORK_SMALL_TIER_PX, MAX_THUMBNAIL_SIZE, 1024, 2048, 4096)

private val LOWER_HEX_DIGITS = "0123456789abcdef".toCharArray()

// Same text as joinToString { "%02x".format(it) } (cache file names depend on it), without a
// Formatter per byte on every disk-cache lookup.
private fun ByteArray.toLowerHex(): String {
  val chars = CharArray(size * 2)
  for (index in indices) {
    val value = this[index].toInt() and 0xff
    chars[index * 2] = LOWER_HEX_DIGITS[value ushr 4]
    chars[index * 2 + 1] = LOWER_HEX_DIGITS[value and 0x0f]
  }
  return String(chars)
}

class ThumbnailRepository(
  private val context: Context,
) {
  internal val artworkContext: Context get() = context
  private val appearancePreferences by lazy {
    KoinJavaComponent.get<io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences>(
      io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences::class.java,
    )
  }
  private val browserPreferences by lazy {
    KoinJavaComponent.get<io.github.abhimanyuraj8252.ondalira.preferences.BrowserPreferences>(
      io.github.abhimanyuraj8252.ondalira.preferences.BrowserPreferences::class.java,
    )
  }
  private val networkRepository by lazy {
    KoinJavaComponent.get<NetworkRepository>(NetworkRepository::class.java)
  }
  private val networkImageRepository by lazy {
    KoinJavaComponent.get<NetworkImageRepository>(NetworkImageRepository::class.java)
  }

  private val lowMemory = io.github.abhimanyuraj8252.ondalira.utils.device.DevicePerformance.isLowEnd
  private val memoryCache = BitmapMemoryCache<String>(heapDivisor = 8, maxSizeMiB = if (lowMemory) 16 else 48)
  private val localDiskDir = File(context.filesDir, "thumbnails/local").apply { mkdirs() }
  private val networkDiskDir = File(context.filesDir, "thumbnails/network").apply { mkdirs() }
  private val diskCacheLock = ReentrantReadWriteLock()
  private val _cacheRevision = MutableStateFlow(0L)
  val cacheRevision = _cacheRevision.asStateFlow()
  /**
   * A generation shared by every surface showing the same video (list card, folder preview,
   * playlist, prefetch). The work lives in [repositoryScope], never in one caller's scope:
   * previously the first caller owned the Deferred, so pausing folder prefetch on scroll — or
   * one card leaving composition — cancelled the shared work and every still-visible waiter
   * died with it and never retried, leaving a permanent letter placeholder. Waiters are
   * refcounted instead: the work is cancelled only when the last waiter leaves, which keeps
   * offscreen work from piling up behind the generation semaphore during a fling.
   */
  private class SharedOperation(
    val deferred: Deferred<Bitmap?>,
  ) {
    var waiters = 0
  }

  private val ongoingOperations = ConcurrentHashMap<String, SharedOperation>()
  private val ongoingOperationsLock = Any()
  private val diskVideoBaseKeyCache = LruCache<String, String>(if (lowMemory) 1024 else 4096)

  // Lets composition reuse keys already computed on worker threads.
  private val resolvedThumbnailKeys = LruCache<String, String>(4096)

  // A thumbnail request builds memory and disk keys, then may check sidecar art or decode.
  // All those steps used to re-query MediaStore for the same indexed URI.
  private data class PathVersion(val uri: Uri, val path: String, val size: Long, val modified: Long)
  private data class ResolvedPath(val path: String, val resolvedAt: Long)
  private val resolvedContentPaths = LruCache<PathVersion, ResolvedPath>(2048)
  private val pathResolutionLocks = Array(64) { Any() }

  private data class ResolvedMetadata(
    val size: Long,
    val dateModified: Long,
    val duration: Long,
  )

  private data class MetadataVersion(val source: String, val size: Long, val modified: Long, val duration: Long)
  private data class CachedMetadata(val metadata: ResolvedMetadata, val resolvedAt: Long)
  private val localMetadataCache = LruCache<MetadataVersion, CachedMetadata>(2048)
  private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val maxConcurrentFolders = if (lowMemory) 1 else 3

  private class WorkLimits(
    val parallelism: Int,
    cachedReadParallelism: Int,
  ) {
    val generation = Semaphore(parallelism)

    // Cached JPEG decoding is CPU/memory work too; Dispatchers.IO alone allows dozens at once.
    val cachedReads = Semaphore(cachedReadParallelism)
  }

  @Volatile private var workLimits =
    WorkLimits(thumbnailParallelism(lowMemory), thumbnailCachedReadParallelism(lowMemory))

  private val networkGenerationSemaphore = Semaphore(1)
  private val maxFolderBatchSize = if (lowMemory) 4 else 12

  private data class FolderState(
    val signature: String,
    @Volatile var nextIndex: Int = 0,
  )

  private val folderStates = ConcurrentHashMap<String, FolderState>()
  private val folderJobs = ConcurrentHashMap<String, Job>()

  // Throttle transient failures while still allowing remote files to recover during this process.
  private val networkThumbnailFailedAt = LruCache<String, Long>(512)

  // Bounded, versioned negative cache: a broken local file must not be decoded on every scroll.
  private val localThumbnailFailedAt = LruCache<String, Long>(256)

  private val _thumbnailReadyKeys =
    MutableSharedFlow<String>(
      extraBufferCapacity = 256,
    )
  val thumbnailReadyKeys: SharedFlow<String> = _thumbnailReadyKeys.asSharedFlow()

  init {
    // One-time purge of pre-v3 local thumbnails. Entries written before the folder-artwork fix
    // can contain a generic folder image served as many videos' thumbnail; their hashed file
    // names cannot be told apart from valid entries, so the whole local cache regenerates once
    // (audio covers included — they re-extract from their own files). The file list is captured
    // now, before any v3 entry can be written, and only those names are deleted.
    val prefs = context.getSharedPreferences("ondalira_thumbnail_cache", Context.MODE_PRIVATE)
    if (!prefs.getBoolean("video_thumb_v3_purged", false)) {
      val staleFiles = localDiskDir.listFiles()?.toList().orEmpty()
      repositoryScope.launch {
        staleFiles.forEach { file ->
          val deleted = runCatching { file.delete() }.getOrDefault(false)
          if (!deleted) file.deleteOnExit()
        }
        prefs.edit().putBoolean("video_thumb_v3_purged", true).apply()
      }
    }
  }

  /**
   * Join the in-flight generation for [key], or start it in [repositoryScope]. Cancelling one
   * waiter only detaches that waiter; the shared work is cancelled when its last waiter leaves.
   */
  private suspend fun awaitSharedOperation(
    key: String,
    create: () -> Deferred<Bitmap?>,
  ): Bitmap? {
    val operation =
      synchronized(ongoingOperationsLock) {
        val existing = ongoingOperations[key]
        if (existing != null && !existing.deferred.isCancelled) {
          existing.also { it.waiters++ }
        } else {
          SharedOperation(create()).also {
            it.waiters = 1
            ongoingOperations[key] = it
          }
        }
      }
    operation.deferred.start()
    try {
      return operation.deferred.await()
    } finally {
      synchronized(ongoingOperationsLock) {
        operation.waiters--
        if (operation.waiters <= 0) {
          if (ongoingOperations[key] === operation) ongoingOperations.remove(key)
          if (!operation.deferred.isCompleted) operation.deferred.cancel()
        }
      }
    }
  }

  suspend fun getThumbnail(
    video: Video,
    widthPx: Int,
    heightPx: Int,
  ): Bitmap? =
    withContext(Dispatchers.IO) {
      val (revision, generator) =
        diskCacheLock.read {
          cacheRevision.value to
            browserPreferences.thumbnailGenerator.get()
        }
      val key = workLimits.cachedReads.withPermit { thumbnailKey(video, widthPx, heightPx, generator) }
      val operationKey = "$key|revision:$revision"

      if (isNetworkUrl(video.path) && !isNetworkThumbnailAllowed(video.path)) {
        return@withContext null
      }

      // A near-black video frame cached by an older build must not be served again: cards hide
      // it as a placeholder, so it would look like generation never ran. Evict and regenerate.
      // Audio covers may legitimately be near-black artwork and are never rejected.
      val rejectNearBlack = !isAudioArtwork(video)
      synchronized(memoryCache) {
        val hit = memoryCache.get(key)
        if (hit != null && rejectNearBlack && isNearBlackThumbnail(hit)) {
          memoryCache.remove(key)
          null
        } else {
          hit
        }
      }?.let { return@withContext it }

      awaitSharedOperation(operationKey) {
        repositoryScope.async(start = CoroutineStart.LAZY) {
          if (revision != cacheRevision.value) return@async null
          readCachedThumbnail(video, widthPx, heightPx, generator, key)?.let { cached ->
            diskCacheLock.read {
              if (revision != cacheRevision.value) return@async null
              synchronized(memoryCache) { memoryCache.put(key, cached) }
            }
            _thumbnailReadyKeys.tryEmit(key)
            return@async cached
          }

          // Check disk first so a valid thumbnail remains usable even after an earlier failure.
          // The key includes file identity and thumbnail settings, so edits/mode changes retry.
          val artworkTier = audioArtworkTier(video, widthPx, heightPx)
          val diskKey = diskCacheKey(video, generator, artworkTier)
          val localFailureKey = if (isNetworkUrl(video.path)) null else diskKey
          if (localFailureKey != null && hasRecentLocalThumbnailFailure(localFailureKey)) {
            return@async null
          }

          val generated =
            when {
              isHttpUrl(video.path) ->
                networkGenerationSemaphore.withPermit {
                  getOrCreateNetworkVideoThumbnail(video, widthPx, heightPx)
                }
              isNetworkUrl(video.path) -> null
              else ->
                workLimits.generation.withPermit {
                  generateLocalThumbnail(video, widthPx, heightPx, generator, artworkTier)
                }
            } ?: run {
              // Cancellation is not a decoder failure and must never poison the cache.
              currentCoroutineContext().ensureActive()
              if (localFailureKey != null) {
                synchronized(localThumbnailFailedAt) {
                  localThumbnailFailedAt.put(localFailureKey, SystemClock.elapsedRealtime())
                }
              }
              return@async null
            }

          // Last line of defence: a near-black video frame is never written to disk or memory.
          // Once cached it hides behind the placeholder forever and no source is ever retried.
          if (rejectNearBlack && isNearBlackThumbnail(generated)) {
            generated.recycle()
            currentCoroutineContext().ensureActive()
            if (localFailureKey != null) {
              synchronized(localThumbnailFailedAt) {
                localThumbnailFailedAt.put(localFailureKey, SystemClock.elapsedRealtime())
              }
            }
            return@async null
          }

          currentCoroutineContext().ensureActive()
          if (localFailureKey != null) {
            synchronized(localThumbnailFailedAt) { localThumbnailFailedAt.remove(localFailureKey) }
          }
          // Audio art is generated at its cache tier; store that before scaling to this request.
          writeBitmapToDisk(diskKey, generated, isNetworkUrl(video.path), revision)
          val bitmap = scaleBitmap(generated, widthPx, heightPx)
          bitmap.prepareToDraw()
          diskCacheLock.read {
            if (revision != cacheRevision.value) return@async null
            synchronized(memoryCache) { memoryCache.put(key, bitmap) }
          }
          _thumbnailReadyKeys.tryEmit(key)
          bitmap
        }
      }
    }

  private fun hasRecentLocalThumbnailFailure(key: String): Boolean =
    synchronized(localThumbnailFailedAt) {
      val failedAt = localThumbnailFailedAt.get(key) ?: return@synchronized false
      val recent = SystemClock.elapsedRealtime() - failedAt < LOCAL_THUMBNAIL_FAILURE_RETRY_MS
      if (!recent) localThumbnailFailedAt.remove(key)
      recent
    }

  suspend fun getCachedThumbnail(
    video: Video,
    widthPx: Int,
    heightPx: Int,
    generator: ThumbnailGenerator = browserPreferences.thumbnailGenerator.get(),
  ): Bitmap? = readCachedThumbnail(video, widthPx, heightPx, generator, null)

  private suspend fun readCachedThumbnail(
    video: Video,
    widthPx: Int,
    heightPx: Int,
    generator: ThumbnailGenerator,
    resolvedKey: String?,
  ): Bitmap? =
    withContext(Dispatchers.IO) {
      val revision = diskCacheLock.read { cacheRevision.value }
      workLimits.cachedReads.withPermit {
        if (isNetworkUrl(video.path) && !isNetworkThumbnailAllowed(video.path)) {
          return@withPermit null
        }

        // Recheck after acquiring a permit: another request may have populated memory meanwhile.
        val key = resolvedKey ?: thumbnailKey(video, widthPx, heightPx, generator)
        val rejectNearBlack = !isAudioArtwork(video)
        synchronized(memoryCache) {
          val hit = memoryCache.get(key)
          if (hit != null && rejectNearBlack && isNearBlackThumbnail(hit)) {
            memoryCache.remove(key)
            null
          } else {
            hit
          }
        }?.let { return@withPermit it }

        val isNetwork = isNetworkUrl(video.path)
        val artworkTier = audioArtworkTier(video, widthPx, heightPx)
        val fullColor = artworkTier > 0
        var decoded =
          readBitmapFromDisk(
            diskCacheKey(video, generator, artworkTier),
            isNetwork,
            widthPx,
            heightPx,
            fullColor,
            rejectNearBlack,
          )
        if (decoded == null && !isNetwork) {
          if (video.duration > 0L) {
            decoded =
              readBitmapFromDisk(
                diskCacheKey(video.copy(duration = 0L), generator, artworkTier),
                false,
                widthPx,
                heightPx,
                fullColor,
                rejectNearBlack,
              )
          } else {
            val canonical = canonicalLocalPath(video)
            val resolvedDur = resolveLocalMetadata(video, canonical).duration
            if (resolvedDur > 0L) {
              decoded =
                readBitmapFromDisk(
                  diskCacheKey(video.copy(duration = resolvedDur), generator, artworkTier),
                  false,
                  widthPx,
                  heightPx,
                  fullColor,
                )
            }
          }
        }
        if (decoded == null) return@withPermit null

        val scaled = scaleBitmap(decoded, widthPx, heightPx)
        currentCoroutineContext().ensureActive()
        scaled.prepareToDraw()
        diskCacheLock.read {
          if (revision != cacheRevision.value) return@withPermit null
          synchronized(memoryCache) { memoryCache.put(key, scaled) }
        }
        scaled
      }
    }

  /** Cheap cold-start gate for Folder/Tree roots: do not enumerate folder contents
   * when there are no cached thumbnails to display. Call from a worker thread. */
  fun hasLocalCachedThumbnails(): Boolean =
    try {
      Files.newDirectoryStream(localDiskDir.toPath()).use { it.iterator().hasNext() }
    } catch (_: java.io.IOException) {
      false
    } catch (_: java.nio.file.DirectoryIteratorException) {
      false
    }

  fun getThumbnailFromMemory(
    video: Video,
    widthPx: Int,
    heightPx: Int,
  ): Bitmap? {
    if (isNetworkUrl(video.path) && !isNetworkThumbnailAllowed(video.path)) {
      return null
    }

    return peekThumbnailFromMemory(video, widthPx, heightPx)
  }

  /** Publish the new generator only after the old cache has been removed. */
  suspend fun setThumbnailGenerator(generator: ThumbnailGenerator) =
    withContext(Dispatchers.IO) {
      if (browserPreferences.thumbnailGenerator.get() != generator) resetThumbnailCache(generator)
    }

  fun clearThumbnailCache() = resetThumbnailCache()

  private fun resetThumbnailCache(generator: ThumbnailGenerator? = null) =
    diskCacheLock.write {
      folderJobs.values.forEach { it.cancel() }
      folderJobs.clear()
      folderStates.clear()
      synchronized(ongoingOperationsLock) {
        ongoingOperations.values.forEach { it.deferred.cancel() }
        ongoingOperations.clear()
      }
      // Cancelled native work can still hold its old permit until its decoder returns.
      workLimits = WorkLimits(thumbnailParallelism(lowMemory), thumbnailCachedReadParallelism(lowMemory))
      diskVideoBaseKeyCache.evictAll()
      resolvedThumbnailKeys.evictAll()
      resolvedContentPaths.evictAll()
      localMetadataCache.evictAll()
      networkThumbnailFailedAt.evictAll()
      synchronized(localThumbnailFailedAt) { localThumbnailFailedAt.evictAll() }

      synchronized(memoryCache) {
        memoryCache.evictAll()
      }

      try {
        listOf(
          File(context.cacheDir, "thumbnails"),
          File(context.filesDir, "thumbnails"),
          File(context.cacheDir, "remote_images"),
          File(context.cacheDir, "network_images"),
        ).forEach(::deleteCacheDirectory)
        check(localDiskDir.mkdirs() || localDiskDir.isDirectory) {
          "Unable to recreate thumbnail cache directory: ${localDiskDir.absolutePath}"
        }
        check(networkDiskDir.mkdirs() || networkDiskDir.isDirectory) {
          "Unable to recreate thumbnail cache directory: ${networkDiskDir.absolutePath}"
        }
        // NetworkImageRepository owns this directory but is a Koin singleton, so its mkdirs() only
        // ever ran once at construction. Recreate it here or every network image load silently fails
        // until the process restarts.
        File(context.cacheDir, "network_images").mkdirs()
        if (generator != null) browserPreferences.thumbnailGenerator.set(generator)
      } finally {
        // Visible song/video/folder covers and playback artwork discard their own retained bitmaps.
        _cacheRevision.value += 1L
      }
    }

  private fun deleteCacheDirectory(directory: File) {
    if (directory.exists() && !directory.deleteRecursively()) {
      error("Unable to clear cache directory: ${directory.absolutePath}")
    }
  }

  fun startFolderThumbnailGeneration(
    folderId: String,
    videos: List<Video>,
    widthPx: Int,
    heightPx: Int,
  ) {
    val videoSequence = videos.asSequence()
    val filteredVideos =
      (
        if (appearancePreferences.showNetworkThumbnails.get()) {
          videoSequence
        } else {
          videoSequence.filterNot { isNetworkUrl(it.path) }
        }
      ).take(maxFolderBatchSize)
        .toList()

    if (filteredVideos.isEmpty()) {
      return
    }

    folderJobs.entries.removeAll { !it.value.isActive }

    if (folderJobs.size >= maxConcurrentFolders && !folderJobs.containsKey(folderId)) {
      folderJobs.entries.firstOrNull()?.let { (oldestId, job) ->
        job.cancel()
        folderJobs.remove(oldestId)
        folderStates.remove(oldestId)
      }
    }

    val signature = folderSignature(filteredVideos, widthPx, heightPx)
    val existingState = folderStates[folderId]
    val state =
      folderStates.compute(folderId) { _, existing ->
        if (existing == null || existing.signature != signature) {
          FolderState(signature = signature, nextIndex = 0)
        } else {
          existing
        }
      }!!

    val existingJob = folderJobs[folderId]
    val shouldRestart =
      existingState == null ||
        existingState.signature != signature ||
        (existingJob?.isActive != true && state.nextIndex < filteredVideos.size)

    // Keep an active matching batch, but resume one that was cancelled before completing.
    if (shouldRestart) {
      folderJobs.remove(folderId)?.cancel()
      folderJobs[folderId] =
        repositoryScope.launch {
          var i = state.nextIndex
          while (i < filteredVideos.size) {
            // MediaStore/Auto use Android's thumbnail service. Keep background requests
            // serialized so visible cards retain decoder and Binder capacity while scrolling.
            val backgroundParallelism =
              when (browserPreferences.thumbnailGenerator.get()) {
                ThumbnailGenerator.Auto, ThumbnailGenerator.MediaStore -> 1
                ThumbnailGenerator.Native -> workLimits.parallelism
              }
            val batchEnd = (i + backgroundParallelism).coerceAtMost(filteredVideos.size)
            coroutineScope {
              (i until batchEnd)
                .map { index ->
                  async {
                    getThumbnail(filteredVideos[index], widthPx, heightPx)
                  }
                }.awaitAll()
            }
            i = batchEnd
            state.nextIndex = i
            yield()
          }
        }
    }
  }

  /** Pause bulk generation during a fling without discarding completed batches. */
  fun pauseFolderThumbnailGeneration(folderId: String) {
    folderJobs.remove(folderId)?.cancel()
  }

  /** Discard progress when the folder screen is disposed. */
  fun cancelFolderThumbnailGeneration(folderId: String) {
    pauseFolderThumbnailGeneration(folderId)
    folderStates.remove(folderId)
  }

  fun thumbnailKey(
    video: Video,
    width: Int,
    height: Int,
    generator: ThumbnailGenerator = browserPreferences.thumbnailGenerator.get(),
  ): String {
    val identity = peekIdentity(video, width, height, generator)
    return (
      "${videoBaseKey(video)}|$width|$height|${thumbnailModeKey()}|${thumbnailQualityKey()}" +
        thumbnailGeneratorCacheKey(video, generator)
    ).also { key -> resolvedThumbnailKeys.put(identity, key) }
  }

  /**
   * Non-blocking peek for composition. Building a key can hit the filesystem or MediaStore, so this
   * only answers once [thumbnailKey] has run on a worker thread and returns null otherwise.
   */
  fun peekThumbnailFromMemory(
    video: Video,
    widthPx: Int,
    heightPx: Int,
  ): Bitmap? {
    val key = resolvedThumbnailKeys.get(peekIdentity(video, widthPx, heightPx)) ?: return null
    return synchronized(memoryCache) {
      val hit = memoryCache.get(key)
      // Never seed a card with a near-black video frame: it renders as the letter placeholder
      // and blocks regeneration. Audio covers may legitimately be near-black.
      if (hit != null && !isAudioArtwork(video) && isNearBlackThumbnail(hit)) {
        memoryCache.remove(key)
        null
      } else {
        hit
      }
    }
  }

  private fun peekIdentity(
    video: Video,
    widthPx: Int,
    heightPx: Int,
    generator: ThumbnailGenerator = browserPreferences.thumbnailGenerator.get(),
  ): String =
    "${video.path}|${video.uri}|${video.size}|${video.dateModified}|${video.duration}" +
      "|$widthPx|$heightPx|${thumbnailModeKey()}|${thumbnailQualityKey()}" +
      thumbnailGeneratorCacheKey(video, generator)

  // Keep extraction-quality changes from reusing smaller legacy images that were
  // cached without their requested dimensions in the key.
  fun diskCacheKey(
    video: Video,
    generator: ThumbnailGenerator = browserPreferences.thumbnailGenerator.get(),
    artworkTier: Int = 0,
  ): String =
    // video-thumb-v3: v2 entries may hold a generic folder image (cover/poster/thumbnail.jpg)
    // that was wrongly used as the thumbnail of every video in that folder. The version bump
    // orphans those entries; the one-time purge in init deletes them from disk.
    "${if (artworkTier > 0) "audio-art-v5|$artworkTier" else "video-thumb-v3"}|${diskVideoBaseKey(video)}|" +
      "${thumbnailModeKey()}|${thumbnailQualityKey()}" +
      thumbnailGeneratorCacheKey(video, generator)

  private fun isAudioPath(path: String): Boolean =
    io.github.abhimanyuraj8252.ondalira.utils.storage.FileTypeUtils
      .isAudioFile(File(path.substringBefore('?').substringBefore('#')))

  private fun isAudioArtwork(video: Video): Boolean =
    video.isAudio ||
      video.mimeType.startsWith("audio/", ignoreCase = true) ||
      io.github.abhimanyuraj8252.ondalira.utils.storage.FileTypeUtils
        .isAudioFile(File(video.path.ifBlank { video.uri.path.orEmpty() }))

  /** Audio art is cached per display tier, so a list-row cover is never upscaled for a grid or player. */
  private fun audioArtworkTier(
    video: Video,
    widthPx: Int,
    heightPx: Int,
  ): Int {
    if (isNetworkUrl(video.path) || !isAudioArtwork(video)) return 0
    val requested = maxOf(widthPx, heightPx)
    return AUDIO_ARTWORK_TIERS_PX.firstOrNull { requested <= it } ?: requested
  }

  private fun thumbnailGeneratorCacheKey(
    video: Video,
    generator: ThumbnailGenerator,
  ): String =
    if (isNetworkUrl(video.path)) {
      ""
    } else {
      // Auto may cache native fallback artwork; keep it separate from strict MediaStore results.
      when (generator) {
        ThumbnailGenerator.Auto -> "|generator:Auto_v1"
        ThumbnailGenerator.Native -> ""
        ThumbnailGenerator.MediaStore -> "|generator:MediaStore_v2"
      }
    }

  private fun canonicalLocalPath(video: Video): String {
    if (io.github.abhimanyuraj8252.ondalira.BuildConfig.SCOPED_STORAGE_ONLY && video.uri.scheme == "content") {
      return video.uri.toString()
    }
    val raw = video.path.ifBlank { video.uri.toString() }
    if (isNetworkUrl(raw)) return raw
    if (ZipArchiveMedia.isPlaybackUri(raw)) return raw

    val decoded = runCatching { Uri.decode(raw) }.getOrNull() ?: raw

    if (decoded.startsWith("file://", ignoreCase = true)) {
      val parsed = runCatching { Uri.parse(decoded).path }.getOrNull()
      if (!parsed.isNullOrBlank()) return parsed
      return decoded.removePrefix("file://")
    }

    if (decoded.startsWith("content://", ignoreCase = true) || video.uri.scheme.equals("content", ignoreCase = true)) {
      val targetUri =
        if (decoded.startsWith("content://", ignoreCase = true)) {
          runCatching { Uri.parse(decoded) }.getOrNull() ?: video.uri
        } else {
          video.uri
        }
      // Only cache provider identities with a known file version. Unknown or changed files
      // must resolve afresh, and a missing path/permission is never cached as a success.
      val version =
        if (video.size > 0L && video.dateModified > 0L) {
          PathVersion(targetUri, raw, video.size, video.dateModified)
        } else {
          null
        }
      val resolved =
        if (version == null) {
          runCatching { targetUri.resolveLocalPath(context) }.getOrNull()
        } else {
          // Requests for the same card can start together. Recheck within a small striped lock
          // so one URI/version has at most one provider lookup in flight.
          synchronized(pathResolutionLocks[(version.hashCode() and Int.MAX_VALUE) % pathResolutionLocks.size]) {
            val cached = resolvedContentPaths.get(version)
            if (cached != null && SystemClock.elapsedRealtime() - cached.resolvedAt < RESOLVED_PATH_TTL_MS) {
              cached.path
            } else {
              runCatching { targetUri.resolveLocalPath(context) }.getOrNull()?.takeIf(String::isNotBlank)?.also {
                resolvedContentPaths.put(version, ResolvedPath(it, SystemClock.elapsedRealtime()))
              }
            }
          }
        }
      if (!resolved.isNullOrBlank()) return resolved
    }

    if (video.uri.scheme.equals("file", ignoreCase = true)) {
      val p = video.uri.path
      if (!p.isNullOrBlank()) return p
    }

    return decoded
  }

  private fun resolveLocalMetadata(
    video: Video,
    source: String,
  ): ResolvedMetadata {
    if (video.size > 0L && video.dateModified > 0L && video.duration > 0L) {
      return ResolvedMetadata(video.size, video.dateModified, video.duration)
    }

    val version = MetadataVersion(source, video.size, video.dateModified, video.duration)
    // A path alone is not a version: an edited/replaced item may reuse it.
    localMetadataCache.get(version)?.let { cached ->
      if (SystemClock.elapsedRealtime() - cached.resolvedAt < RESOLVED_PATH_TTL_MS) return cached.metadata
    }

    var size = video.size
    var dateModified = video.dateModified
    var duration = video.duration

    val file = if (!source.contains("://")) File(source) else null
    if (file != null && file.exists()) {
      if (size <= 0L) size = file.length()
      if (dateModified <= 0L) dateModified = file.lastModified() / 1000L
    }

    // Query MediaStore which is indexed by Android
    val _ =
      runCatching {
        val projection =
          arrayOf(
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
          )
        val cursor =
          when {
            video.uri.scheme == "content" &&
              video.uri.authority == MediaStore.AUTHORITY -> {
              context.contentResolver.query(video.uri, projection, null, null, null)
            }
            file != null -> {
              context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Video.Media.DATA} = ?",
                arrayOf(source),
                null,
              )
            }
            else -> null
          }
        cursor?.use { c ->
          if (c.moveToFirst()) {
            val durCol = c.getColumnIndex(MediaStore.Video.Media.DURATION)
            val sizeCol = c.getColumnIndex(MediaStore.Video.Media.SIZE)
            val dateCol = c.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
            if (durCol >= 0 && duration <= 0L) duration = c.getLong(durCol)
            if (sizeCol >= 0 && size <= 0L) size = c.getLong(sizeCol)
            if (dateCol >= 0 && dateModified <= 0L) dateModified = c.getLong(dateCol)
          }
        }
      }

    val resolved = ResolvedMetadata(size, dateModified, duration)
    localMetadataCache.put(version, CachedMetadata(resolved, SystemClock.elapsedRealtime()))
    return resolved
  }

  private fun extractDurationFallback(video: Video): Long =
    runCatching {
      val retriever = MediaMetadataRetriever()
      try {
        setLocalDataSource(retriever, video)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
      } finally {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) retriever.close() else retriever.release()
      }
    }.getOrDefault(0L)

  private fun videoBaseKey(video: Video): String {
    if (isNetworkUrl(video.path)) {
      val base = video.path.ifBlank { video.uri.toString() }
      return "$base|network"
    }

    val source = canonicalLocalPath(video)
    val meta = resolveLocalMetadata(video, source)
    return "$source|${meta.size}|${meta.dateModified}|${meta.duration}"
  }

  /** Sidecar artwork probing is disk I/O, so keep it out of keys evaluated during composition. */
  private fun diskVideoBaseKey(video: Video): String {
    val baseKey = videoBaseKey(video)
    if (isNetworkUrl(video.path)) return baseKey
    // Generic folder artwork counts as a sidecar for audio albums only, never for videos.
    val includeFolderArtwork = isAudioArtwork(video)
    val cacheKey = "$baseKey|folderArt:$includeFolderArtwork"
    diskVideoBaseKeyCache[cacheKey]?.let { return it }

    val canonicalPath = canonicalLocalPath(video)
    val artworkSignature =
      EmbeddedArtworkCandidates
        .forVideoPath(canonicalPath, includeFolderArtwork)
        .asSequence()
        .map(::File)
        .firstOrNull { it.isFile && it.canRead() }
        ?.let { artwork -> "|art:${artwork.name}:${artwork.length()}:${artwork.lastModified()}" }
        .orEmpty()
    val resolvedKey = "$baseKey$artworkSignature"
    return synchronized(diskVideoBaseKeyCache) {
      diskVideoBaseKeyCache[cacheKey] ?: resolvedKey.also { diskVideoBaseKeyCache.put(cacheKey, it) }
    }
  }

  private suspend fun generateLocalThumbnail(
    video: Video,
    widthPx: Int,
    heightPx: Int,
    generator: ThumbnailGenerator,
    artworkTier: Int = 0,
  ): Bitmap? {
    if (ZipArchiveMedia.isPlaybackUri(video.uri.toString())) {
      // MediaStore never indexes ZIP entries, so its strict mode has nothing to offer here.
      if (generator == ThumbnailGenerator.MediaStore) return null
      return generateArchiveThumbnail(video, widthPx, heightPx, artworkTier)
    }
    val mode = browserPreferences.thumbnailMode.get()
    // Entries saved without media metadata (e.g. songs added to a playlist) arrive flagged as video.
    val canonicalPath = canonicalLocalPath(video)
    val isAudio =
      artworkTier > 0 ||
        video.isAudio ||
        video.mimeType.startsWith("audio/", ignoreCase = true) ||
        io.github.abhimanyuraj8252.ondalira.utils.storage.FileTypeUtils
          .isAudioFile(File(canonicalPath))
    // Decode near the size cards actually show (list rows are ~128dp), bounded so one small
    // request still leaves a usable disk copy for grid/playlist and a large request cannot
    // allocate a full-size frame on a low-end device.
    val dimension =
      if (artworkTier > 0) artworkTier else maxOf(widthPx, heightPx).coerceIn(384, 640)

    fun fitRequest(bitmap: Bitmap): Bitmap =
      if (artworkTier > 0) bitmap.scaleToThumbnailMax(artworkTier) else scaleBitmap(bitmap, widthPx, heightPx)

    var embeddedArtwork: Bitmap? = null
    var embeddedTried = false
    fun tryEmbeddedArtwork(): Bitmap? {
      if (!embeddedTried) {
        embeddedTried = true
        embeddedArtwork = generateEmbeddedArtwork(video, dimension)
      }
      return embeddedArtwork
    }

    if (isAudio) {
      // MediaStore's generated audio thumbnail can be smaller than the artwork embedded in the
      // source file. Auto therefore prefers the original embedded image and uses MediaStore only
      // when native extraction is unavailable. Explicit MediaStore mode remains Android-only.
      // Audio covers are intentional artwork: a near-black cover is shown, never rejected.
      if (generator == ThumbnailGenerator.Auto) {
        tryEmbeddedArtwork()?.let { return fitRequest(it) }
      }
      if (generator != ThumbnailGenerator.Native) {
        MediaStoreThumbnailLoader.load(context, video, canonicalPath, dimension, isAudio = true)?.let {
          return fitRequest(it)
        }
        if (generator == ThumbnailGenerator.MediaStore) return null
        currentCoroutineContext().ensureActive()
      }
      return tryEmbeddedArtwork()?.let { fitRequest(it) }
    }

    // Video: every source is quality-gated. Android's thumbnail service picks an early frame,
    // which for many episodes is a black fade-in or studio logo; accepting it unchecked (the
    // old behaviour) cached a black rectangle that cards hide behind the letter placeholder
    // forever, and no other source was ever tried. A near-black candidate is discarded and the
    // chain continues; a merely solid frame (sky, title card) is kept only as a last resort
    // while later sources look for a real scene.
    var solidFallback: Bitmap? = null
    fun acceptCandidate(bitmap: Bitmap): Bitmap? =
      when {
        isNearBlackThumbnail(bitmap) -> {
          bitmap.recycle()
          null
        }
        isMostlySolidThumbnail(bitmap) -> {
          if (solidFallback == null) solidFallback = bitmap else bitmap.recycle()
          null
        }
        else -> bitmap
      }

    // Embedded artwork is the file's own poster: in Embedded mode it wins over any frame.
    if (mode == ThumbnailMode.EmbeddedThumbnail) {
      tryEmbeddedArtwork()?.let { artwork ->
        if (!isNearBlackThumbnail(artwork)) {
          return fitRequest(artwork)
        }
        artwork.recycle()
        embeddedArtwork = null
      }
    }

    if (generator != ThumbnailGenerator.Native) {
      MediaStoreThumbnailLoader.load(context, video, canonicalPath, dimension, isAudio = false)?.let { frame ->
        acceptCandidate(frame)?.let { accepted ->
          solidFallback?.takeUnless { it.isRecycled }?.recycle()
          return fitRequest(accepted)
        }
      }
      if (generator == ThumbnailGenerator.MediaStore) {
        return solidFallback?.let { fitRequest(it) }
      }
      currentCoroutineContext().ensureActive()
    }

    if (mode == ThumbnailMode.Smart || mode == ThumbnailMode.EmbeddedThumbnail) {
      tryEmbeddedArtwork()?.let { artwork ->
        if (!isNearBlackThumbnail(artwork)) {
          solidFallback?.takeUnless { it.isRecycled }?.recycle()
          return fitRequest(artwork)
        }
        artwork.recycle()
        embeddedArtwork = null
      }
    }

    // Play Console reports a process abort inside FFmpeg's format probe. Use
    // Android's thumbnail paths in the Play build while that native path is investigated.
    if (!BuildConfig.IS_PLAY_STORE_BUILD) {
      generateWithFastThumbnails(video, mode, dimension)?.let { frame ->
        solidFallback?.takeUnless { it.isRecycled }?.recycle()
        return scaleBitmap(frame, widthPx, heightPx)
      }
      currentCoroutineContext().ensureActive()
    }

    extractLocalVideoFrame(video, widthPx, heightPx)?.let { frame ->
      solidFallback?.takeUnless { it.isRecycled }?.recycle()
      return frame
    }

    // Nothing better exists: a solid scene frame still beats the letter placeholder.
    return solidFallback?.let { fitRequest(it) }
  }

  private fun generateEmbeddedArtwork(
    video: Video,
    maxSize: Int,
  ): Bitmap? {
    val canonicalPath = canonicalLocalPath(video)
    if (isAudioArtwork(video) && CueSheet.forAudioFile(canonicalPath) != null) {
      EmbeddedArtworkResolver.decodeAudioSidecar(canonicalPath, maxSize)?.let { return it.scaleToThumbnailMax(maxSize) }
    }
    // Some Android retrievers reject Matroska attachments or SAF providers. Their failure must
    // not prevent the independent container/sidecar artwork paths from being tried.
    val retrieverArtwork =
      runCatching {
        val retriever = MediaMetadataRetriever()
        try {
          setLocalDataSource(retriever, video)
          EmbeddedArtworkResolver.decodeRetrieverArtwork(retriever, maxSize = maxSize)
        } finally {
          val _ =
            runCatching {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) retriever.close() else retriever.release()
            }
        }
      }.getOrNull()
    return (
      retrieverArtwork
        ?: EmbeddedArtworkResolver.decodeMatroskaArtwork(
          videoPath = canonicalPath,
          context = context,
          videoUri = video.uri,
          displayName = video.displayName,
          maxSize = maxSize,
        )
        ?: if (isAudioArtwork(video)) {
          EmbeddedArtworkResolver.decodeAudioSidecar(canonicalPath, maxSize)
        } else {
          EmbeddedArtworkResolver.decodeSidecar(canonicalPath, maxSize)
        }
    )?.scaleToThumbnailMax(maxSize)
  }

  private suspend fun generateWithFastThumbnails(
    video: Video,
    mode: ThumbnailMode,
    dimension: Int,
  ): Bitmap? {
    val canonicalPath = canonicalLocalPath(video)
    if (video.isAudio || canonicalPath.isBlank()) return null
    val targetVideo = if (video.path != canonicalPath) video.copy(path = canonicalPath) else video

    val resolvedDuration =
      if (targetVideo.duration > 0L) {
        targetVideo.duration
      } else {
        val metaDur = resolveLocalMetadata(targetVideo, canonicalPath).duration
        if (metaDur > 0L) metaDur else extractDurationFallback(targetVideo)
      }
    val durationSeconds = resolvedDuration.coerceAtLeast(0L) / 1000.0
    // Every mode gets fallback positions: a single fixed timestamp is often a black fade-in,
    // a solid title card, or a seek the decoder cannot land on (sparse x265 keyframes). The
    // preferred position is tried first; later positions run only when it fails or is unusable,
    // so the common case still costs exactly one extraction.
    val positions =
      when {
        durationSeconds > 2.0 ->
          when (mode) {
            ThumbnailMode.Smart -> listOf(0.33, 0.5, 0.16, 0.68, 0.08)
            ThumbnailMode.FirstFrame, ThumbnailMode.EmbeddedThumbnail ->
              listOf(0.0, 1.0 / durationSeconds, 3.0 / durationSeconds, 0.1, 0.33)
            ThumbnailMode.FrameAtPosition -> {
              val requested = (browserPreferences.thumbnailFramePosition.get() / 100.0).coerceIn(0.0, 1.0)
              listOf(requested, requested + 0.15, requested - 0.15, 0.33, 0.5)
            }
          }.map { durationSeconds * it }
        durationSeconds > 0.0 -> listOf(durationSeconds * 0.5, 0.0)
        // Duration unknown (playlist entries): absolute positions past the intro. Seeking past
        // the end simply fails and the next position is tried.
        else -> listOf(10.0, 30.0, 3.0, 60.0, 1.0)
      }.map { position ->
        if (durationSeconds > 0.0) {
          position.coerceIn(0.0, (durationSeconds - 0.1).coerceAtLeast(0.0))
        } else {
          position.coerceAtLeast(0.0)
        }
      }.distinct()

    var solidFallback: Bitmap? = null
    for (position in positions) {
      currentCoroutineContext().ensureActive()
      val bitmap =
        try {
          FastThumbnails.generateAsync(
            targetVideo.path,
            position,
            dimension,
            useHwDec = false,
          )
        } catch (cancellation: CancellationException) {
          solidFallback?.takeUnless { it.isRecycled }?.recycle()
          throw cancellation
        } catch (_: Exception) {
          continue
        } ?: continue

      when {
        isNearBlackThumbnail(bitmap) -> bitmap.recycle()
        isMostlySolidThumbnail(bitmap) -> {
          if (solidFallback == null) solidFallback = bitmap else bitmap.recycle()
        }
        else -> {
          solidFallback?.takeUnless { it.isRecycled }?.recycle()
          return rotateNativeThumbnail(video, bitmap)
        }
      }
    }

    // A solid scene frame (sky, title card) still beats the letter placeholder; only an
    // all-black/all-failed run returns null so the retriever chain gets its turn.
    return solidFallback?.let { rotateNativeThumbnail(video, it) }
  }

  private suspend fun rotateNativeThumbnail(
    video: Video,
    bitmap: Bitmap,
  ): Bitmap {
    val rotation =
      try {
        io.github.abhimanyuraj8252.ondalira.utils.media.MediaInfoOps
          .getRotation(context, video.uri, video.displayName)
      } catch (cancellation: CancellationException) {
        bitmap.takeUnless { it.isRecycled }?.recycle()
        throw cancellation
      } catch (_: Exception) {
        0
      }
    if (rotation == 0) return bitmap

    val rotated =
      Bitmap.createBitmap(
        bitmap,
        0,
        0,
        bitmap.width,
        bitmap.height,
        Matrix().apply { postRotate(rotation.toFloat()) },
        true,
      )
    if (rotated !== bitmap && !bitmap.isRecycled) bitmap.recycle()
    return rotated
  }

  /**
   * Retriever decode target: at least 384px on the long side so the disk copy stays usable in
   * grid/playlist, at most 640px so a large card never allocates a full-size frame. Aspect of
   * the request is preserved.
   */
  private fun boundedFrameTarget(
    widthPx: Int,
    heightPx: Int,
  ): Pair<Int, Int> {
    val width = widthPx.takeIf { it > 0 } ?: 384
    val height = heightPx.takeIf { it > 0 } ?: 216
    val longSide = maxOf(width, height)
    val bounded = longSide.coerceIn(384, 640)
    if (bounded == longSide) return width to height
    val scale = bounded.toFloat() / longSide
    return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
  }

  private fun extractLocalVideoFrame(
    video: Video,
    widthPx: Int,
    heightPx: Int,
  ): Bitmap? =
    runCatching {
      val retriever = MediaMetadataRetriever()
      try {
        setLocalDataSource(retriever, video)
        val (targetWidth, targetHeight) = boundedFrameTarget(widthPx, heightPx)
        extractFrameWithStrategy(
          retriever = retriever,
          strategy =
            browserPreferences.thumbnailMode.get().toThumbnailStrategy(
              browserPreferences.thumbnailFramePosition.get(),
            ),
          targetWidth = targetWidth,
          targetHeight = targetHeight,
          videoPath = canonicalLocalPath(video),
        )
      } finally {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) retriever.close() else retriever.release()
      }
    }.getOrNull()

  /** Decodes a stored ZIP entry straight from the archive; compressed entries get no thumbnail. */
  private fun generateArchiveThumbnail(
    video: Video,
    widthPx: Int,
    heightPx: Int,
    artworkTier: Int,
  ): Bitmap? =
    runCatching {
      ZipArchiveMedia.openStoredEntry(context, video.uri.toString())?.use { entry ->
        val retriever = MediaMetadataRetriever()
        try {
          retriever.setDataSource(entry.fileDescriptor, entry.offset, entry.length)
          if (artworkTier > 0) {
            EmbeddedArtworkResolver
              .decodeRetrieverArtwork(
                retriever,
                maxSize = artworkTier,
              )?.scaleToThumbnailMax(artworkTier)
          } else {
            // The disk copy serves every card size, so decode at the bounded frame target.
            val (targetWidth, targetHeight) = boundedFrameTarget(widthPx, heightPx)
            extractFrameWithStrategy(
              retriever = retriever,
              strategy =
                browserPreferences.thumbnailMode.get().toThumbnailStrategy(
                  browserPreferences.thumbnailFramePosition.get(),
                ),
              targetWidth = targetWidth,
              targetHeight = targetHeight,
            )
          }
        } finally {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) retriever.close() else retriever.release()
        }
      }
    }.getOrNull()

  private fun setLocalDataSource(
    retriever: MediaMetadataRetriever,
    video: Video,
  ) {
    val canonicalPath = canonicalLocalPath(video)
    when {
      io.github.abhimanyuraj8252.ondalira.BuildConfig.SCOPED_STORAGE_ONLY && video.uri.scheme == "content" ->
        retriever.setDataSource(context, video.uri)
      canonicalPath.isNotBlank() && !canonicalPath.contains("://") && File(canonicalPath).exists() ->
        retriever.setDataSource(canonicalPath)
      video.path.isNotBlank() && !video.path.contains("://") -> retriever.setDataSource(video.path)
      else -> retriever.setDataSource(context, video.uri)
    }
  }

  private fun readBitmapFromDisk(
    key: String,
    network: Boolean,
    widthPx: Int = 0,
    heightPx: Int = 0,
    fullColor: Boolean = false,
    rejectNearBlack: Boolean = false,
  ): Bitmap? =
    diskCacheLock.read {
      val file = File(if (network) networkDiskDir else localDiskDir, keyToFileName(key))
      if (!file.isFile) return@read null

      val decoded =
        runCatching {
          val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          BitmapFactory.decodeFile(file.absolutePath, bounds)
          if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
          BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
              // Only the request bounds the decode; a stored thumbnail is already sized for its card.
              inSampleSize =
                calculateThumbnailSampleSize(bounds.outWidth, bounds.outHeight, Int.MAX_VALUE, widthPx, heightPx)
              // RGB_565 bands the gradients common in cover art; video frames tolerate it.
              inPreferredConfig = if (fullColor) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
            },
          )
        }.getOrNull()

      when {
        decoded == null -> {
          // Corrupt or half-written entry: delete it so the next generation writes a clean
          // copy instead of failing this decode on every visit.
          try { file.delete() } catch (_: Exception) { }
          null
        }
        rejectNearBlack && isNearBlackThumbnail(decoded) -> {
          // Poisoned entry from a build that cached black intro frames. Cards hide it behind
          // the placeholder, so serving it again would block regeneration forever. Deleting
          // it here is what heals already-affected folders after an update.
          decoded.recycle()
          try { file.delete() } catch (_: Exception) { }
          null
        }
        else -> decoded
      }
    }

  private fun writeBitmapToDisk(
    key: String,
    bitmap: Bitmap,
    network: Boolean,
    revision: Long,
  ) {
    val directory = if (network) networkDiskDir else localDiskDir
    val file = File(directory, keyToFileName(key))
    val encoded =
      runCatching {
        ByteArrayOutputStream().use { buffer ->
          if (bitmap.compress(Bitmap.CompressFormat.JPEG, THUMBNAIL_JPEG_QUALITY, buffer)) {
            buffer.toByteArray()
          } else {
            null
          }
        }
      }.getOrNull() ?: return

    diskCacheLock.write {
      if (revision != cacheRevision.value) return@write
      runCatching {
        // Write-then-rename: a process death mid-write must not leave a truncated JPEG that
        // every later visit tries (and fails) to decode.
        val temporary = File.createTempFile("thumb-", ".tmp", directory)
        try {
          FileOutputStream(temporary).use { output ->
            output.write(encoded)
          }
          if (!temporary.renameTo(file)) {
            temporary.delete()
            FileOutputStream(file).use { output ->
              output.write(encoded)
            }
          }
        } finally {
          if (temporary.exists()) temporary.delete()
        }
      }
    }
  }

  private fun keyToFileName(key: String): String =
    MessageDigest
      .getInstance("SHA-256")
      .digest(key.toByteArray())
      .toLowerHex() + ".jpg"

  private fun scaleBitmap(
    bitmap: Bitmap,
    widthPx: Int,
    heightPx: Int,
  ): Bitmap {
    if (widthPx <= 0 || heightPx <= 0 || bitmap.isRecycled) {
      return bitmap
    }

    val scale = max(widthPx / bitmap.width.toFloat(), heightPx / bitmap.height.toFloat())
    if (scale >= 1f && bitmap.width <= widthPx * 2 && bitmap.height <= heightPx * 2) {
      return bitmap
    }

    val scaledWidth = max(1, (bitmap.width * scale).roundToInt())
    val scaledHeight = max(1, (bitmap.height * scale).roundToInt())
    val scaled =
      try {
        Bitmap.createScaledBitmap(bitmap, scaledWidth, scaledHeight, true)
      } catch (_: IllegalArgumentException) {
        // Bitmap was recycled between the check and the scale call
        return bitmap
      }
    if (scaled != bitmap && !bitmap.isRecycled) {
      bitmap.recycle()
    }
    return scaled
  }

  private fun isNetworkUrl(path: String): Boolean =
    path.startsWith("http://", ignoreCase = true) ||
      path.startsWith("https://", ignoreCase = true) ||
      path.startsWith("rtmp://", ignoreCase = true) ||
      path.startsWith("rtsp://", ignoreCase = true) ||
      path.startsWith("ftp://", ignoreCase = true) ||
      path.startsWith("sftp://", ignoreCase = true) ||
      path.startsWith("smb://", ignoreCase = true)

  private fun isHttpUrl(path: String): Boolean =
    path.startsWith("http://", ignoreCase = true) ||
      path.startsWith("https://", ignoreCase = true)

  private suspend fun getOrCreateNetworkVideoThumbnail(
    video: Video,
    widthPx: Int,
    heightPx: Int,
  ): Bitmap? {
    val isAudio = isAudioArtwork(video)
    val jellyfinImageUrls = extractJellyfinImageUrls(video.path, maxOf(widthPx, heightPx, 400))
    for (url in jellyfinImageUrls) {
      val jellyfinBitmap = fetchHttpImage(url) ?: continue
      if (!isAudio && isNearBlackThumbnail(jellyfinBitmap)) {
        jellyfinBitmap.recycle()
        continue
      }
      return scaleBitmap(jellyfinBitmap, widthPx, heightPx)
    }

    if (!appearancePreferences.showNetworkThumbnails.get()) {
      return null
    }

    val strategy =
      browserPreferences.thumbnailMode.get().toThumbnailStrategy(
        browserPreferences.thumbnailFramePosition.get(),
      )

    val (targetWidth, targetHeight) = boundedFrameTarget(widthPx, heightPx)
    val rotated =
      extractNetworkVideoFrame(
        url = video.path,
        strategy = strategy,
        targetWidth = targetWidth,
        targetHeight = targetHeight,
        isAudio = isAudio,
      ) ?: generateFastNetworkThumbnail(video.path, widthPx, heightPx) ?: return null

    return scaleBitmap(rotated, widthPx, heightPx)
  }

  private fun isNetworkThumbnailAllowed(path: String): Boolean =
    extractJellyfinImageUrls(path).isNotEmpty() || appearancePreferences.showNetworkThumbnails.get()

  private fun extractJellyfinImageUrls(
    url: String,
    maxWidth: Int = 400,
  ): List<String> =
    runCatching {
      val uri = Uri.parse(url)
      val pathSegments = uri.pathSegments
      val videosIndex = pathSegments.indexOf("Videos")
      val itemsIndex = pathSegments.indexOf("Items")
      val audioIndex = pathSegments.indexOf("Audio")
      val targetIndex =
        when {
          videosIndex != -1 -> videosIndex
          itemsIndex != -1 -> itemsIndex
          audioIndex != -1 -> audioIndex
          else -> -1
        }
      if (targetIndex == -1 || targetIndex + 1 >= pathSegments.size) return emptyList()
      val itemId = pathSegments[targetIndex + 1]
      val apiKey = uri.getQueryParameter("api_key") ?: uri.getQueryParameter("ApiKey")
      val scheme = uri.scheme ?: "http"
      val authority = uri.encodedAuthority ?: return emptyList()
      val subPathSegments = pathSegments.subList(0, targetIndex)
      val base =
        if (subPathSegments.isEmpty()) {
          "$scheme://$authority"
        } else {
          "$scheme://$authority/" + subPathSegments.joinToString("/")
        }
      val tokenParam = if (!apiKey.isNullOrBlank()) "&api_key=$apiKey" else ""
      listOf(
        "$base/Items/$itemId/Images/Primary?maxWidth=$maxWidth&quality=80$tokenParam",
        "$base/Items/$itemId/Images/Primary?fallback=true&maxWidth=$maxWidth&quality=80$tokenParam",
        "$base/Items/$itemId/Images/Thumb?maxWidth=$maxWidth&quality=80$tokenParam",
        "$base/Items/$itemId/Images/Backdrop/0?maxWidth=$maxWidth&quality=80$tokenParam",
      )
    }.getOrDefault(emptyList())

  private suspend fun fetchHttpImage(url: String): Bitmap? =
    withContext(Dispatchers.IO) {
      runCatching {
        val connection =
          (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 4000
            readTimeout = 6000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Ondalira/1.0")
          }
        if (connection.responseCode in 200..299) {
          connection.inputStream.use { stream ->
            BitmapFactory.decodeStream(stream)
          }
        } else {
          null
        }
      }.getOrNull()
    }

  private fun extractNetworkVideoFrame(
    url: String,
    strategy: ThumbnailStrategy,
    targetWidth: Int?,
    targetHeight: Int?,
    isAudio: Boolean = false,
  ): Bitmap? =
    runCatching {
      val retriever = MediaMetadataRetriever()
      try {
        retriever.setDataSource(url, networkVideoHeaders())

        extractFrameWithStrategy(retriever, strategy, targetWidth, targetHeight, isAudio = isAudio)
      } finally {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) retriever.close() else retriever.release()
      }
    }.getOrNull()

  private fun extractFrameWithStrategy(
    retriever: MediaMetadataRetriever,
    strategy: ThumbnailStrategy,
    targetWidth: Int?,
    targetHeight: Int?,
    videoPath: String? = null,
    isAudio: Boolean = false,
  ): Bitmap? {
    if (strategy.prefersEmbeddedPicture()) {
      EmbeddedArtworkResolver.decodeEmbeddedArtwork(videoPath, retriever)?.let { artwork ->
        // Embedded art is the file's own poster and wins over any frame — unless it is a
        // near-black placeholder image, in which case a real scene frame is better. Audio
        // covers are intentional artwork and are never rejected for being dark.
        if (isAudio || !isNearBlackThumbnail(artwork)) return artwork
        artwork.recycle()
      }
    }
    if (isAudio) return null

    val durationMs =
      retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    // One fixed timestamp is not enough: it lands on black fade-ins, solid title cards, or a
    // seek the decoder cannot satisfy in sparse-keyframe x265 files. Try spread positions and
    // keep the first real scene; a solid frame is retained only as a last resort, and a
    // near-black frame is never returned (it would be cached behind the placeholder forever).
    val candidateTimesUs =
      when (strategy) {
        ThumbnailStrategy.FirstFrame, ThumbnailStrategy.EmbeddedOrFirstFrame ->
          listOf(0L, 1_000_000L, 3_000_000L) +
            listOf(0.1f, 0.33f).map { frameTimeMicros(durationMs, it) }
        is ThumbnailStrategy.FrameAtPercentage ->
          listOf(strategy.percentage, strategy.percentage + 0.15f, strategy.percentage - 0.15f, 0.33f, 0.5f)
            .map { frameTimeMicros(durationMs, it) }
        is ThumbnailStrategy.Hybrid ->
          listOf(0L) +
            listOf(strategy.percentage, 0.5f, 0.16f, 0.68f).map { frameTimeMicros(durationMs, it) }
        is ThumbnailStrategy.EmbeddedOrHybrid ->
          listOf(strategy.percentage, 0.5f, 0.16f, 0.68f, 0.08f)
            .map { frameTimeMicros(durationMs, it) }
      }.map { timeUs ->
        if (durationMs > 0L) {
          timeUs.coerceIn(0L, (durationMs * 1000L - 100_000L).coerceAtLeast(0L))
        } else {
          timeUs.coerceAtLeast(0L)
        }
      }.distinct()

    var solidFallback: Bitmap? = null
    for (timeUs in candidateTimesUs) {
      val frame = getFrameAt(retriever, timeUs, targetWidth, targetHeight) ?: continue
      when {
        isNearBlackThumbnail(frame) -> frame.recycle()
        isMostlySolidThumbnail(frame) -> {
          if (solidFallback == null) solidFallback = frame else frame.recycle()
        }
        else -> {
          solidFallback?.takeUnless { it.isRecycled }?.recycle()
          return rotateBitmapIfNeeded(retriever, frame)
        }
      }
    }
    return solidFallback?.let { rotateBitmapIfNeeded(retriever, it) }
  }

  private fun getFrameAt(
    retriever: MediaMetadataRetriever,
    timeUs: Long,
    targetWidth: Int?,
    targetHeight: Int?,
  ): Bitmap? {
    val width = targetWidth?.takeIf { it > 0 }
    val height = targetHeight?.takeIf { it > 0 }
    if (width != null && height != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
      runCatching {
        retriever.getScaledFrameAtTime(
          timeUs,
          MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
          width,
          height,
        )
      }.getOrNull()?.let { return it }
    }
    // The scaled sync-frame path fails outright on some HEVC-in-MKV files. Retry unscaled at
    // the sync frame, then OPTION_CLOSEST, which decodes forward from the previous keyframe —
    // slower, but it lands on a real frame where sync-only seeking returns nothing.
    val frame =
      runCatching {
        retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
      }.getOrNull()
        ?: runCatching {
          retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
        }.getOrNull()
        ?: return null
    // Unscaled frames arrive at source resolution; downsample before they reach cache or UI
    // so a 4K source cannot allocate a full-size bitmap on a low-end device.
    val maxDimension = maxOf(width ?: 0, height ?: 0).coerceIn(384, 640)
    return frame.scaleToThumbnailMax(maxDimension)
  }

  private fun frameTimeMicros(
    durationMs: Long,
    percentage: Float,
  ): Long = (durationMs.coerceAtLeast(0L) * percentage.coerceIn(0f, 1f) * 1000).toLong()

  private fun rotateBitmapIfNeeded(
    retriever: MediaMetadataRetriever,
    bitmap: Bitmap,
  ): Bitmap {
    val rotation =
      retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
        ?: return bitmap
    if (rotation == 0) {
      return bitmap
    }

    val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
    val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (rotated != bitmap) {
      bitmap.recycle()
    }
    return rotated
  }

  private fun networkVideoHeaders(): Map<String, String> =
    mapOf(
      // Some servers refuse requests without a UA. MediaMetadataRetriever handles the rest.
      "User-Agent" to "Mozilla/5.0 (Android) Ondalira",
      "Accept" to "*/*",
    )

  /**
   * Retrieve a thumbnail for a raw network file path (for use from [NetworkVideoCard]).
   * For HTTP/HTTPS URLs, uses [MediaMetadataRetriever]'s built-in HTTP streaming.
   * For other protocols (SMB, FTP, WebDAV), uses [NetworkStreamingProxy] to create
   * a local HTTP stream and then extracts the frame.
   * Respects the [showNetworkThumbnails] preference gate.
   */
  suspend fun getThumbnailForNetworkPath(
    path: String,
    widthPx: Int,
    heightPx: Int,
    connection: NetworkConnection? = null,
    fileSize: Long = -1L,
    mimeType: String? = null,
  ): Bitmap? =
    withContext(Dispatchers.IO) {
      val revision = diskCacheLock.read { cacheRevision.value }
      if (!appearancePreferences.showNetworkThumbnails.get()) return@withContext null

      val identity = networkThumbnailIdentity(path, connection)
      val memKey = networkThumbnailMemoryKey(identity, widthPx, heightPx)
      val rejectNearBlack = !isAudioPath(path)
      synchronized(memoryCache) {
        val hit = memoryCache.get(memKey)
        if (hit != null && rejectNearBlack && isNearBlackThumbnail(hit)) {
          memoryCache.remove(memKey)
          null
        } else {
          hit
        }
      }?.let { return@withContext it }

      awaitSharedOperation(memKey) {
        repositoryScope.async(start = CoroutineStart.LAZY) {
          if (!isHttpUrl(path)) {
            return@async getNonHttpNetworkThumbnail(
              path = path,
              connection = connection,
              widthPx = widthPx,
              heightPx = heightPx,
              identity = identity,
              fileSize = fileSize,
              mimeType = mimeType,
              revision = revision,
            )
          }

          if (hasRecentNetworkThumbnailFailure(identity)) {
            io.github.abhimanyuraj8252.ondalira.utils.logging.Log.d(
              "ThumbnailRepository",
              "Skipping network thumbnail (previously failed): $path",
            )
            return@async null
          }

          val diskKey = networkThumbnailDiskKey(identity)
          readBitmapFromDisk(diskKey, network = true, rejectNearBlack = rejectNearBlack)?.let { bitmap ->
            val scaled = scaleBitmap(bitmap, widthPx, heightPx)
            diskCacheLock.read {
              if (revision != cacheRevision.value) return@async null
              synchronized(memoryCache) { memoryCache.put(memKey, scaled) }
            }
            return@async scaled
          }

          val strategy =
            browserPreferences.thumbnailMode.get().toThumbnailStrategy(
              browserPreferences.thumbnailFramePosition.get(),
            )
          val bitmap =
            networkGenerationSemaphore.withPermit {
              (
                extractNetworkVideoFrame(
                  url = path,
                  strategy = strategy,
                  targetWidth = boundedFrameTarget(widthPx, heightPx).first,
                  targetHeight = boundedFrameTarget(widthPx, heightPx).second,
                  isAudio = !rejectNearBlack,
                ) ?: generateFastNetworkThumbnail(path, widthPx, heightPx)
              )?.let { scaleBitmap(it, widthPx, heightPx) }
            }

          if (bitmap == null || (rejectNearBlack && isNearBlackThumbnail(bitmap))) {
            bitmap?.recycle()
            io.github.abhimanyuraj8252.ondalira.utils.logging.Log.w(
              "ThumbnailRepository",
              "All strategies failed for network stream $path",
            )
            networkThumbnailFailedAt.put(identity, SystemClock.elapsedRealtime())
            return@async null
          }

          currentCoroutineContext().ensureActive()
          networkThumbnailFailedAt.remove(identity)
          writeBitmapToDisk(diskKey, bitmap, network = true, revision = revision)
          diskCacheLock.read {
            if (revision != cacheRevision.value) return@async null
            synchronized(memoryCache) { memoryCache.put(memKey, bitmap) }
          }
          _thumbnailReadyKeys.tryEmit(memKey)
          bitmap
        }
      }
    }

  suspend fun getNetworkAudioArtwork(
    connectionId: Long,
    path: String,
    maxSize: Int,
  ): Bitmap? =
    networkImageRepository.getFolderCover(connectionId, path, maxSize)
      ?: getThumbnailForNetworkSource(connectionId, path, minOf(maxSize, 512), minOf(maxSize, 512))

  suspend fun getThumbnailForNetworkSource(
    connectionId: Long,
    path: String,
    widthPx: Int,
    heightPx: Int,
  ): Bitmap? {
    // Tombstones included: the cache key needs only this connection's identity, and an entry whose
    // share was deleted must keep showing the frame that is already on disk.
    val connection = networkRepository.getConnectionIncludingDeleted(connectionId) ?: return null
    return getThumbnailForNetworkPath(
      path = path,
      widthPx = widthPx,
      heightPx = heightPx,
      connection = connection,
    )
  }

  private suspend fun getNonHttpNetworkThumbnail(
    path: String,
    connection: NetworkConnection?,
    widthPx: Int,
    heightPx: Int,
    identity: String,
    fileSize: Long,
    mimeType: String?,
    revision: Long,
  ): Bitmap? {
    if (hasRecentNetworkThumbnailFailure(identity)) {
      io.github.abhimanyuraj8252.ondalira.utils.logging.Log.d(
        "ThumbnailRepository",
        "Skipping network thumbnail (previously failed): $path",
      )
      return null
    }

    val memKey = networkThumbnailMemoryKey(identity, widthPx, heightPx)
    val diskKey = networkThumbnailDiskKey(identity)

    val rejectNearBlack = !isAudioPath(path)

    // Memory cache hit
    synchronized(memoryCache) {
      val hit = memoryCache.get(memKey)
      if (hit != null && rejectNearBlack && isNearBlackThumbnail(hit)) {
        memoryCache.remove(memKey)
        null
      } else {
        hit
      }
    }?.let { return it }

    // Disk cache hit
    readBitmapFromDisk(diskKey, network = true, rejectNearBlack = rejectNearBlack)?.let { bitmap ->
      val scaled = scaleBitmap(bitmap, widthPx, heightPx)
      diskCacheLock.read {
        if (revision != cacheRevision.value) return null
        synchronized(memoryCache) { memoryCache.put(memKey, scaled) }
      }
      return scaled
    }

    val strategy =
      browserPreferences.thumbnailMode.get().toThumbnailStrategy(
        browserPreferences.thumbnailFramePosition.get(),
      )

    val bitmap =
      networkGenerationSemaphore.withPermit {
        (
          if (connection != null) {
            connection
              .takeIf {
                io.github.abhimanyuraj8252.ondalira.utils.storage.FileTypeUtils
                  .isAudioFile(File(path))
              }?.let { networkImageRepository.getFolderCover(it.id, path, MAX_THUMBNAIL_SIZE) }
              ?: extractNetworkVideoFrameViaProxy(
                path = path,
                connection = connection,
                strategy = strategy,
                targetWidth = widthPx,
                targetHeight = heightPx,
                fileSize = fileSize,
                mimeType = mimeType,
              )
          } else {
            generateFastNetworkThumbnail(path, widthPx, heightPx)
          }
        )?.let { scaleBitmap(it, widthPx, heightPx) }
      }

    if (bitmap == null || (rejectNearBlack && isNearBlackThumbnail(bitmap))) {
      bitmap?.recycle()
      io.github.abhimanyuraj8252.ondalira.utils.logging.Log
        .w("ThumbnailRepository", "All strategies failed for network path $path")
      networkThumbnailFailedAt.put(identity, SystemClock.elapsedRealtime())
      return null
    }

    networkThumbnailFailedAt.remove(identity)

    currentCoroutineContext().ensureActive()
    writeBitmapToDisk(diskKey, bitmap, network = true, revision = revision)
    diskCacheLock.read {
      if (revision != cacheRevision.value) return null
      synchronized(memoryCache) { memoryCache.put(memKey, bitmap) }
    }
    _thumbnailReadyKeys.tryEmit(memKey)
    return bitmap
  }

  private suspend fun extractNetworkVideoFrameViaProxy(
    path: String,
    connection: NetworkConnection,
    strategy: ThumbnailStrategy,
    targetWidth: Int,
    targetHeight: Int,
    fileSize: Long,
    mimeType: String?,
  ): Bitmap? {
    val proxy = NetworkStreamingProxy.getInstance()
    val streamId = "thumb_${path.hashCode()}_${System.nanoTime()}"

    return try {
      val localUrl =
        proxy.registerStream(
          streamId = streamId,
          connection = connection,
          filePath = path,
          fileSize = fileSize.coerceAtLeast(-1L),
          mimeType = mimeType ?: NetworkMimeTypes.forFileName(path) ?: "application/octet-stream",
        )

      val (boundedWidth, boundedHeight) = boundedFrameTarget(targetWidth, targetHeight)
      extractNetworkVideoFrame(
        url = localUrl,
        strategy = strategy,
        targetWidth = boundedWidth,
        targetHeight = boundedHeight,
        isAudio = isAudioPath(path),
      ) ?: generateFastNetworkThumbnail(localUrl, targetWidth, targetHeight)
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      null
    } finally {
      proxy.unregisterStream(streamId)
    }
  }

  /** The memory-cache key used by [getThumbnailForNetworkPath]. */
  fun thumbnailKeyForNetworkPath(
    path: String,
    widthPx: Int,
    heightPx: Int,
    connection: NetworkConnection? = null,
  ): String =
    networkThumbnailMemoryKey(
      networkThumbnailIdentity(path, connection),
      widthPx,
      heightPx,
    )

  /**
   * Cache identity for a network thumbnail: the share endpoint plus the path, nothing else.
   *
   * Size and modification time are deliberately excluded. A playlist entry knows neither, so
   * folding them in gave one file two different cache entries — one per screen showing it — and
   * made the second screen download and extract the frame again. The trade-off is that replacing
   * a file in place keeps serving the previous thumbnail until the cache is cleared.
   */
  private fun networkThumbnailIdentity(
    path: String,
    connection: NetworkConnection?,
  ): String {
    val endpoint =
      connection?.let {
        "${it.id}|${it.protocol.name}|${it.host.lowercase()}|${it.port}|${it.path}|${it.useHttps}"
      } ?: "direct"
    return "$endpoint|$path"
  }

  private fun networkThumbnailMemoryKey(
    identity: String,
    widthPx: Int,
    heightPx: Int,
  ): String = "$identity|network|$widthPx|$heightPx|${thumbnailModeKey()}|${thumbnailQualityKey()}"

  private fun networkThumbnailDiskKey(identity: String): String =
    "video-thumb-v3|$identity|network|${thumbnailModeKey()}|${thumbnailQualityKey()}"

  private fun hasRecentNetworkThumbnailFailure(identity: String): Boolean {
    val failedAt = networkThumbnailFailedAt[identity] ?: return false
    if (SystemClock.elapsedRealtime() - failedAt < NETWORK_THUMBNAIL_FAILURE_RETRY_MS) return true
    synchronized(networkThumbnailFailedAt) {
      if (networkThumbnailFailedAt[identity] == failedAt) networkThumbnailFailedAt.remove(identity)
    }
    return false
  }

  private fun folderSignature(
    videos: List<Video>,
    widthPx: Int,
    heightPx: Int,
  ): String {
    val md = MessageDigest.getInstance("MD5")
    md.update(
      "$widthPx|$heightPx|${thumbnailModeKey()}|${thumbnailQualityKey()}|${browserPreferences.thumbnailGenerator.get().name}|"
        .toByteArray(),
    )
    for (video in videos) {
      md.update(video.path.toByteArray())
      md.update("|".toByteArray())
      md.update(video.size.toString().toByteArray())
      md.update("|".toByteArray())
      md.update(video.dateModified.toString().toByteArray())
      md.update(";".toByteArray())
    }
    return md.digest().toLowerHex()
  }

  private fun thumbnailModeKey(): String =
    browserPreferences.thumbnailMode.get().thumbnailModeCacheKey(browserPreferences.thumbnailFramePosition.get())

  private fun thumbnailQualityKey(): String = THUMBNAIL_QUALITY_KEY

  private suspend fun generateFastNetworkThumbnail(
    path: String,
    widthPx: Int,
    heightPx: Int,
  ): Bitmap? {
    if (BuildConfig.IS_PLAY_STORE_BUILD) return null
    val dimension = maxOf(widthPx, heightPx).coerceIn(384, 640)
    var solidFallback: Bitmap? = null
    // Bounded retries: network seeks are expensive and generation is serialized, so three
    // positions past the intro is the ceiling. Later positions run only on failure/black.
    for (position in listOf(10.0, 30.0, 3.0)) {
      currentCoroutineContext().ensureActive()
      val bitmap =
        try {
          FastThumbnails.generateAsync(
            path,
            position,
            dimension,
            useHwDec = false,
          )
        } catch (cancellation: CancellationException) {
          solidFallback?.takeUnless { it.isRecycled }?.recycle()
          throw cancellation
        } catch (_: Exception) {
          continue
        } ?: continue
      when {
        isNearBlackThumbnail(bitmap) -> bitmap.recycle()
        isMostlySolidThumbnail(bitmap) -> {
          if (solidFallback == null) solidFallback = bitmap else bitmap.recycle()
        }
        else -> {
          solidFallback?.takeUnless { it.isRecycled }?.recycle()
          return bitmap
        }
      }
    }
    return solidFallback
  }

  init {
    // Thumbnails cached under the retired quality setting were capped at its size. Replace them
    // once, as changing that setting did, instead of leaving them on disk.
    if (!browserPreferences.thumbnailCacheUncapped.get()) {
      repositoryScope.launch {
        runCatching { clearThumbnailCache() }
          .onSuccess { browserPreferences.thumbnailCacheUncapped.set(true) }
          .onFailure {
            io.github.abhimanyuraj8252.ondalira.utils.logging.Log.w(
              "ThumbnailRepository",
              "Could not clear capped thumbnails",
              it,
            )
          }
      }
    }
  }
}
