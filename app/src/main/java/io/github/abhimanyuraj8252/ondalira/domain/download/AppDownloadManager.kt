/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.domain.download

import android.content.Context
import android.os.Handler
import android.os.Looper
import io.github.abhimanyuraj8252.ondalira.BuildConfig
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.database.dao.DownloadItemDao
import io.github.abhimanyuraj8252.ondalira.database.entities.DownloadItemEntity
import io.github.abhimanyuraj8252.ondalira.domain.torrent.TorrentStreamingEngine
import io.github.abhimanyuraj8252.ondalira.domain.torrent.magnetWithoutFileSelection
import io.github.abhimanyuraj8252.ondalira.domain.torrent.parseMagnet
import io.github.abhimanyuraj8252.ondalira.network.SharedHttpClient
import io.github.abhimanyuraj8252.ondalira.network.awaitResponse
import io.github.abhimanyuraj8252.ondalira.utils.logging.Log
import io.github.abhimanyuraj8252.ondalira.utils.media.PlaybackSubtitleTrack
import io.github.abhimanyuraj8252.ondalira.utils.storage.FileTypeUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.util.Collections
import java.util.concurrent.TimeUnit
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast as Toast

/**
 * In-app direct-file download engine: streams with OkHttp straight into the selected
 * download folder (an ID-owned partial file, published without replacement), resumes interrupted
 * transfers with Range requests, and reports live progress/speed. Runs inside
 * [DirectDownloadService] so transfers survive backgrounding, with the same
 * notification treatment as the yt-dlp engine.
 *
 * Subtitle sidecars are fetched eagerly and non-fatally next to the video with the same
 * basename, so the player's sibling-subtitle autoload picks them up for local playback.
 */
class AppDownloadManager(
  private val context: Context,
  private val dao: DownloadItemDao,
  val locations: DownloadLocations,
  private val outputReservations: DownloadOutputReservations,
) {
  /** Live notification/UI info for the transfer currently on the wire. */
  data class ActiveSnapshot(
    val id: Long,
    val title: String,
    val progress: Int,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
  )

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val mainHandler = Handler(Looper.getMainLooper())
  private val sidecarOwnership by lazy {
    context.getSharedPreferences("download_sidecar_ownership", Context.MODE_PRIVATE)
  }

  private val partialValidators by lazy {
    context.getSharedPreferences("ondalira_download_validators", Context.MODE_PRIVATE)
  }

  private val outputCheckpoints by lazy {
    context.getSharedPreferences("ondalira_download_outputs", Context.MODE_PRIVATE)
  }

  private val httpClient =
    SharedHttpClient.derive {
      connectTimeout(30, TimeUnit.SECONDS)
      readTimeout(60, TimeUnit.SECONDS)
    }

  private val cancelledIds: MutableSet<Long> = Collections.synchronizedSet(mutableSetOf<Long>())
  private val pauseLock = Mutex()
  private val pauseRequests = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()
  private val calls = java.util.concurrent.ConcurrentHashMap<Long, okhttp3.Call>()
  private val torrentEnqueueMutex = Mutex()

  private val _activeSnapshot = MutableStateFlow<ActiveSnapshot?>(null)

  /** Snapshot of the currently transferring item (speed for the Downloads screen). */
  val activeSnapshot: StateFlow<ActiveSnapshot?> = _activeSnapshot.asStateFlow()

  /** All registry rows for the active profile, newest first. */
  @OptIn(ExperimentalCoroutinesApi::class)
  val downloads: StateFlow<List<AppDownload>> =
    io.github.abhimanyuraj8252.ondalira.ui.preferences.UserProfileStore.activeProfileFlow
      .flatMapLatest { profile ->
        dao.observeAll(profile.id).map { entities -> entities.map(::AppDownload) }
      }
      .stateIn(scope, SharingStarted.Eagerly, emptyList())

  private val queueRecovery = scope.async { dao.requeueInterrupted() }

  init {
    scope.launch {
      queueRecovery.await()
      if (dao.nextQueued() != null) DirectDownloadService.start(context)
    }
  }

  fun enqueueVideo(
    url: String,
    directory: File,
    fileName: String,
    meta: DownloadMetadata,
    headers: Map<String, String> = emptyMap(),
    subtitles: List<PlaybackSubtitleTrack> = emptyList(),
  ) {
    scope.launch {
      runCatching {
        val reservation = outputReservations.reserve(directory, fileName)
        try {
          val queuedAt = System.currentTimeMillis()
          val id =
            dao.insert(
              DownloadItemEntity(
                url = url,
                dirPath = directory.absolutePath,
                fileName = reservation.fileName,
                // Auth headers ride along for the worker, encoded as simple lines.
                stagingPath = encodeHeaders(headers),
                status = AppDownloadStatus.QUEUED.name,
                source = meta.source,
                title = meta.title,
                posterUrl = meta.posterUrl,
                sourceUrl = meta.sourceUrl,
                jellyfinServerId = meta.jellyfinServerId,
                jellyfinItemId = meta.jellyfinItemId,
                jellyfinSeriesName = meta.jellyfinSeriesName,
                seasonNumber = meta.seasonNumber,
                episodeNumber = meta.episodeNumber,
                isAudio = meta.isAudio,
                timeQueued = queuedAt,
                profileId = io.github.abhimanyuraj8252.ondalira.ui.preferences.UserProfileStore.getActiveId(context),
              ),
            )
          enqueueSubtitleSidecars(directory, reservation.fileName, subtitles, id, queuedAt)
        } finally {
          withContext(NonCancellable) { outputReservations.release(reservation) }
        }
        DirectDownloadService.start(context)
      }.onFailure { error ->
        if (error is CancellationException) throw error
        Log.e(TAG, "Failed to enqueue download: " + error.javaClass.simpleName)
        mainHandler.post {
          Toast
            .makeText(
              context,
              context.getString(R.string.downloads_failed) + ": " + (error.message ?: error.javaClass.simpleName),
              Toast.LENGTH_LONG,
            ).show()
        }
      }
    }
  }

  fun enqueueTorrent(
    source: String,
    fileIndex: Int,
    fileName: String,
    size: Long,
    title: String,
    posterUrl: String?,
  ) {
    scope.launch {
      try {
        val magnet = parseMagnet(source)
        check(BuildConfig.ENABLE_TORRENT && magnet != null && fileIndex >= 0 && size > 0L) {
          context.getString(R.string.torrent_picker_download_unavailable)
        }
        val key = torrentDownloadKey(magnet.infoHash, fileIndex)
        val queued =
          torrentEnqueueMutex.withLock {
            val existing =
              dao.getAll().map(::AppDownload).firstOrNull {
                it.entity.source == DownloadSources.TORRENT &&
                  it.entity.sourceUrl == key &&
                  (it.isActive || it.isPlayable)
              }
            if (existing != null) return@withLock false
            val directory = locations.torrentsDir(title)
            val reservation = outputReservations.reserve(directory, fileName)
            try {
              dao.insert(
                DownloadItemEntity(
                  url = "${magnetWithoutFileSelection(magnet.cleanMagnetUri)}&so=$fileIndex",
                  dirPath = directory.absolutePath,
                  fileName = reservation.fileName,
                  totalBytes = size,
                  source = DownloadSources.TORRENT,
                  sourceUrl = key,
                  title = fileName,
                  posterUrl = posterUrl,
                  isAudio = fileName.substringAfterLast('.', "").lowercase() in FileTypeUtils.AUDIO_EXTENSIONS,
                  profileId = io.github.abhimanyuraj8252.ondalira.ui.preferences.UserProfileStore.getActiveId(context),
                ),
              )
            } finally {
              withContext(NonCancellable) { outputReservations.release(reservation) }
            }
            true
          }
        if (queued) DirectDownloadService.start(context)
        val message = if (queued) R.string.downloads_started else R.string.downloads_already_downloaded
        mainHandler.post { Toast.makeText(context, context.getString(message), Toast.LENGTH_SHORT).show() }
      } catch (error: CancellationException) {
        throw error
      } catch (error: Exception) {
        Log.e(TAG, "Could not queue torrent file", error)
        mainHandler.post {
          Toast.makeText(context, context.getString(R.string.downloads_failed), Toast.LENGTH_LONG).show()
        }
      }
    }
  }

  /** Runs queued rows sequentially until the queue drains. Called from the service. */
  suspend fun drainQueue(onUpdate: (ActiveSnapshot) -> Unit) {
    try {
      queueRecovery.await()
      while (true) {
        currentCoroutineContext().ensureActive()
        val next = dao.nextQueued() ?: break
        if (dao.claimQueued(next.id) == 1) runDownload(next, onUpdate)
      }
    } finally {
      _activeSnapshot.value = null
    }
  }

  fun queuedCount(): Int = downloads.value.count { it.status == AppDownloadStatus.QUEUED }

  /** Cancels whatever transfer the service is currently running. */
  fun cancelActive() {
    _activeSnapshot.value?.let { cancel(it.id) }
  }

  private suspend fun runDownload(
    entity: DownloadItemEntity,
    onUpdate: (ActiveSnapshot) -> Unit,
  ) {
    val id = entity.id

    val directory = File(entity.dirPath)
    val finalFile = File(directory, entity.fileName)
    val partFile = partialFile(entity)

    val result =
      runCatching {
        if (!directory.exists()) directory.mkdirs()
        val owner = partialValidatorKey(entity)
        val checkpoint = CompletedDownload.decode(outputCheckpoints.getString(owner, null))
        val coroutine = currentCoroutineContext()
        val checkActive = {
          coroutine.ensureActive()
          if (id in cancelledIds) throw CancelledDownloadException()
        }
        if (finalFile.exists()) {
          check(!partFile.exists() && checkpoint?.matches(finalFile, checkActive) == true) {
            "The download destination is already occupied. The existing file was kept."
          }
          return@runCatching finalFile.length()
        }
        if (checkpoint != null && checkpoint.matches(partFile, checkActive)) {
          if (dao.findById(id) == null) throw CancelledDownloadException()
          DownloadOutputReservations.publish(partFile, finalFile)
          return@runCatching checkpoint.size
        }
        if (checkpoint != null) check(outputCheckpoints.edit().remove(owner).commit())
        if (entity.source == DownloadSources.TORRENT) {
          transferTorrent(entity, partFile, onUpdate)
          return@runCatching publishVerifiedOutput(entity, partFile, finalFile)
        }
        val legacyPart = File(directory, entity.fileName + PART_SUFFIX)
        if (!partFile.exists() && legacyPart.isFile) {
          val owners =
            dao.getAll().count {
              File(it.dirPath).canonicalPath == directory.canonicalPath &&
                it.fileName.equals(entity.fileName, ignoreCase = true)
            }
          if (owners == 1 && !finalFile.exists()) {
            java.nio.file.Files
              .move(legacyPart.toPath(), partFile.toPath())
          } else {
            Log.w(TAG, "Leaving ambiguous legacy partial download untouched for item $id")
          }
        }
        val validatorKey = partialValidatorKey(entity)
        val prior = partialValidators.getString(validatorKey, null)
        var resumeFrom = if (partFile.isFile && prior != null) partFile.length() else 0L
        val requestBuilder = Request.Builder().url(entity.url).get()
        decodeHeaders(entity.stagingPath).forEach { (key, value) -> requestBuilder.header(key, value) }
        requestBuilder.removeHeader("Range").removeHeader("If-Range").header("Accept-Encoding", "identity")
        if (resumeFrom > 0) {
          requestBuilder.header("Range", "bytes=$resumeFrom-")
          requestBuilder.header("If-Range", requireNotNull(prior).substringAfter(':'))
        }

        val call = httpClient.newCall(requestBuilder.build())
        calls[id] = call
        if (id in cancelledIds) throw CancelledDownloadException()
        if (id in pauseRequests) throw IOException("Paused")
        call.awaitResponse().use { response ->
          val contentEncoding = response.header("Content-Encoding")
          check(contentEncoding == null || contentEncoding.equals("identity", ignoreCase = true)) {
            "Unsupported download encoding"
          }
          val body = response.body
          val validator = HttpTransferRange.validator(response.request.url.toString(), response.header("ETag"))
          val totalBytes = if (response.code == 206) {
            val resumedSize = HttpTransferRange.completeSize(
              response.header("Content-Range"), resumeFrom, body.contentLength(),
            )
            if (resumeFrom <= 0 || validator != prior || resumedSize == null) {
              partialValidators.edit().remove(validatorKey).commit()
              throw IOException("Remote media changed. Retry will restart the download.")
            }
            resumedSize
          } else {
            if (response.code == 416) partialValidators.edit().remove(validatorKey).commit()
            check(response.code == 200) { "HTTP ${response.code}" }
            if (response.header("Content-Range") != null) throw IOException("Unexpected HTTP content range")
            resumeFrom = 0
            // Invalidate the previous association before replacing bytes.
            check(partialValidators.edit().remove(validatorKey).commit())
            body.contentLength().takeIf { it > 0 } ?: 0L
          }

          if (totalBytes > 0) {
            val usableSpace = runCatching { android.os.StatFs(directory.absolutePath).availableBytes }.getOrNull()
            check(usableSpace == null || totalBytes - resumeFrom <= usableSpace) {
              "The download needs more free space in the selected folder"
            }
          }

          var downloaded = resumeFrom
          var windowBytes = 0L
          var windowStart = System.currentTimeMillis()
          var lastDbWrite = 0L

          body.byteStream().use { input ->
            FileOutputStream(partFile, resumeFrom > 0).use { output ->
              // A crash before this write leaves the new partial without a validator.
              if (resumeFrom == 0L && validator != null) {
                check(partialValidators.edit().putString(validatorKey, validator).commit())
              }
              val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
              while (true) {
                currentCoroutineContext().ensureActive()
                if (id in cancelledIds) throw CancelledDownloadException()
                if (id in pauseRequests) throw IOException("Paused")
                val read = input.read(buffer)
                if (read < 0) break
                check(totalBytes == 0L || read <= totalBytes - downloaded) { "Download exceeds advertised size" }
                output.write(buffer, 0, read)
                downloaded += read
                windowBytes += read

                val now = System.currentTimeMillis()
                if (now - windowStart >= PROGRESS_INTERVAL_MS) {
                  val speed = windowBytes * 1000 / (now - windowStart).coerceAtLeast(1)
                  windowBytes = 0
                  windowStart = now
                  val progress =
                    if (totalBytes > 0) ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100) else 0
                  val snapshot =
                    ActiveSnapshot(
                      id = id,
                      title = entity.title.ifBlank { entity.fileName },
                      progress = progress,
                      downloadedBytes = downloaded,
                      totalBytes = totalBytes,
                      speedBytesPerSec = speed,
                    )
                  _activeSnapshot.value = snapshot
                  onUpdate(snapshot)
                  if (now - lastDbWrite >= DB_WRITE_INTERVAL_MS) {
                    lastDbWrite = now
                    dao.updateRunningProgress(id, progress, totalBytes)
                  }
                }
              }
            }
          }

          if (id in cancelledIds || dao.findById(id) == null) throw CancelledDownloadException()
          check(downloaded > 0 && (totalBytes == 0L || downloaded == totalBytes)) {
            "Incomplete download"
          }
          publishVerifiedOutput(entity, partFile, finalFile)
        }
      }

    calls.remove(id)
    pauseLock.withLock {
      result
        .onSuccess { total ->
          dao.findById(id)?.let {
            dao.update(
              it.copy(
                status = AppDownloadStatus.SUCCESS.name,
                progress = 100,
                totalBytes = total,
                failureReason = null,
                stagingPath = null,
              ),
            )
          }
          // Keep the fingerprint for deletion checks after the download completes.
          partialValidators.edit().remove(partialValidatorKey(entity)).apply()
          notifyCompletedMedia(context, finalFile)
        }.onFailure { error ->
          if (error is CancellationException) throw error
          when {
            error is CancelledDownloadException || id in cancelledIds -> {
              outputCheckpoints.edit().remove(partialValidatorKey(entity)).apply()
              partialValidators.edit().remove(partialValidatorKey(entity)).apply()
              val _ = runCatching { partFile.delete() }
              dao.findById(id)?.let { dao.update(it.copy(status = AppDownloadStatus.CANCELLED.name)) }
            }
            id in pauseRequests || dao.findById(id)?.status == AppDownloadStatus.PAUSING.name -> {
              // The stream is closed. Preserve both the staged bytes and the validator.
              val row = dao.findById(id)
              if (row != null) {
                val bytes = partFile.length()
                val percent = if (row.totalBytes > 0) (bytes.toDouble() * 100 / row.totalBytes).toInt().coerceIn(0, 99) else row.progress
                dao.update(row.copy(status = AppDownloadStatus.PAUSED.name, progress = percent, failureReason = null))
              }
            }
            else -> {
              Log.e(TAG, "Download failed for item $id (${entity.source})", error)
              // Keep the .part file so retry resumes from where it stopped.
              dao.findById(id)?.let {
                dao.update(
                  it.copy(
                    status = AppDownloadStatus.FAILED.name,
                    failureReason = error.message ?: error.javaClass.simpleName,
                  ),
                )
              }
            }
          }
        }
      pauseRequests.remove(id)
      cancelledIds.remove(id)
    }
  }

  private suspend fun transferTorrent(
    entity: DownloadItemEntity,
    partFile: File,
    onUpdate: (ActiveSnapshot) -> Unit,
  ): Long =
    coroutineScope {
      val request = requireNotNull(parseMagnet(entity.url))
      val index = requireNotNull(request.fileIdx)
      val title = entity.title.ifBlank { entity.fileName }
      val initial = ActiveSnapshot(entity.id, title, 0, 0, entity.totalBytes, 0)
      _activeSnapshot.value = initial
      onUpdate(initial)
      var lastProgress = -1
      val transfer =
        async {
          TorrentStreamingEngine(context).downloadFile(request.cleanMagnetUri, index, partFile) { bytes, total, speed ->
            val progress = (bytes.toDouble() / total * 100).toInt().coerceIn(0, 99)
            val snapshot = ActiveSnapshot(entity.id, title, progress, bytes, total, speed)
            _activeSnapshot.value = snapshot
            onUpdate(snapshot)
            if (progress != lastProgress) {
              lastProgress = progress
              dao.findById(entity.id)?.let { dao.update(it.copy(progress = progress, totalBytes = total)) }
            }
          }
        }
      while (!transfer.isCompleted) {
        if (entity.id in cancelledIds) throw CancelledDownloadException()
        delay(400L)
      }
      transfer.await()
    }

  /**
   * Fetches external subtitle tracks as sidecar files named `<videoBaseName>.<label>.<ext>`.
   * Failures are logged and skipped: subtitles must never block a video download.
   */
  private fun enqueueSubtitleSidecars(
    directory: File,
    videoFileName: String,
    tracks: List<PlaybackSubtitleTrack>,
    downloadId: Long,
    queuedAt: Long,
  ) {
    if (tracks.isEmpty()) return
    val baseName = videoFileName.substringBeforeLast('.')
    scope.launch {
      tracks.forEachIndexed { index, track ->
        runCatching {
          val extension = subtitleExtension(track.url)
          val label =
            DownloadLocations
              .sanitizeName(track.languageCode ?: track.label.ifBlank { "sub${index + 1}" })
              .replace(' ', '_')
              .take(24)
          val target = File(directory, "$baseName.$label.$extension")
          if (target.isFile && target.length() > 0) return@forEachIndexed
          val request =
            Request
              .Builder()
              .url(track.url)
              .get()
              .build()
          httpClient.newCall(request).awaitResponse().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            val body = response.body.bytes()
            check(body.isNotEmpty()) { "Empty subtitle body" }
            if (dao.findById(downloadId) == null) return@forEachIndexed
            if (!directory.exists()) directory.mkdirs()
            Files.write(target.toPath(), body, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
            val owner = "$downloadId:$queuedAt"
            synchronized(sidecarOwnership) {
              val names = sidecarOwnership.getStringSet(owner, emptySet()).orEmpty() + target.name
              check(
                sidecarOwnership.edit().putStringSet(owner, names).commit(),
              ) { "Could not record subtitle ownership" }
            }
            if (dao.findById(downloadId) == null) {
              if (!target.delete()) Log.w(TAG, "Could not remove subtitle from deleted download $downloadId")
              sidecarOwnership.edit().remove(owner).apply()
              return@forEachIndexed
            }
          }
          Log.d(TAG, "Saved subtitle sidecar: ${target.name}")
        }.onFailure { error ->
          if (error is CancellationException) throw error
          Log.w(TAG, "Subtitle sidecar failed for ${track.url}: ${error.message}")
        }
      }
    }
  }

  /** Sidecar subtitle files saved next to a completed download. */
  fun sidecarSubtitles(download: AppDownload): List<File> {
    val owned = ownedSidecars(download).filter(File::isFile)
    val baseName = download.entity.fileName.substringBeforeLast('.')
    val siblings =
      download.file.parentFile
        ?.listFiles()
        .orEmpty()
    val mediaTypes = FileTypeUtils.VIDEO_EXTENSIONS + FileTypeUtils.AUDIO_EXTENSIONS
    val mediaFiles =
      siblings.filter {
        it.extension.lowercase() in mediaTypes && it.isFile
      }
    if (mediaFiles.any {
        it.name != download.entity.fileName &&
          it.nameWithoutExtension.equals(baseName, ignoreCase = true)
      }
    ) {
      Log.w(TAG, "Subtitle ownership is ambiguous for download ${download.entity.id}")
      return owned
    }
    val longerBases =
      mediaFiles.map { it.nameWithoutExtension }.filter {
        it.startsWith(
          "$baseName.",
          ignoreCase = true,
        )
      }
    val inferred =
      siblings.filter { file ->
        file.extension.lowercase() in SUBTITLE_EXTENSIONS &&
          file.name != download.entity.fileName &&
          !file.name.endsWith(PART_SUFFIX) &&
          (
            file.nameWithoutExtension.equals(baseName, ignoreCase = true) ||
              file.nameWithoutExtension.startsWith("$baseName.", ignoreCase = true)
          ) &&
          longerBases.none {
            file.nameWithoutExtension.equals(it, ignoreCase = true) ||
              file.nameWithoutExtension.startsWith("$it.", ignoreCase = true)
          } &&
          file.isFile
      }
    return (owned + inferred).distinctBy(File::getAbsolutePath)
  }

  private fun ownedSidecars(download: AppDownload): List<File> {
    val directory = download.file.parentFile ?: return emptyList()
    val owner = "${download.id}:${download.entity.timeQueued}"
    return sidecarOwnership.getStringSet(owner, emptySet()).orEmpty().mapNotNull { name ->
      if (File(name).name != name) {
        Log.w(TAG, "Ignoring invalid subtitle ownership record for download ${download.id}")
        null
      } else {
        File(directory, name)
      }
    }
  }

  fun pause(id: Long) {
    scope.launch {
      queueRecovery.await()
      pauseLock.withLock {
        if (dao.requestPause(id) == 1 && dao.findById(id)?.status == AppDownloadStatus.PAUSING.name) {
          pauseRequests.add(id)
          calls[id]?.cancel()
        }
      }
    }
  }

  fun resume(id: Long) {
    scope.launch {
      queueRecovery.await()
      val changed = pauseLock.withLock {
        if (dao.resumePaused(id) == 0) return@withLock false
        pauseRequests.remove(id)
        true
      }
      if (changed) DirectDownloadService.start(context)
    }
  }

  fun cancel(id: Long) {
    cancelledIds.add(id)
    calls[id]?.cancel()
    scope.launch {
      // A claimed row stays RUNNING until its worker acknowledges the cancellation.
      if (dao.cancelQueued(id) > 0) cancelledIds.remove(id)
    }
  }

  fun retry(id: Long) {
    scope.launch {
      if (dao.retry(id) > 0) DirectDownloadService.start(context)
    }
  }

  fun retryVisibleFailures(ids: List<Long>) {
    scope.launch {
      queueRecovery.await()
      val changed = ids.chunked(500).sumOf { dao.retryVisibleFailures(it) }
      if (changed > 0) DirectDownloadService.start(context)
    }
  }

  fun retryFailed() {
    scope.launch {
      if (dao.retryFailed() > 0) DirectDownloadService.start(context)
    }
  }

  /** Removes the registry entry; optionally deletes the file and its subtitle sidecars. */
  fun remove(
    download: AppDownload,
    deleteFile: Boolean,
  ) {
    scope.launch {
      val entity = download.entity
      val registered = dao.findById(entity.id) ?: return@launch
      // The destination belongs to this job only after successful publication.
      // A failed job may point at a file that already occupied the name.
      val deletePublishedMedia = deleteFile && download.isCompleted &&
        registered.status == AppDownloadStatus.SUCCESS.name &&
        registered.timeQueued == entity.timeQueued &&
        registered.dirPath == entity.dirPath && registered.fileName == entity.fileName
      val storedFingerprint = outputCheckpoints.getString(partialValidatorKey(entity), null)
      val coroutine = currentCoroutineContext()
      val destinationStillOwned = deletePublishedMedia && (
        storedFingerprint == null || try {
          CompletedDownload.decode(storedFingerprint)?.matches(download.file) {
            coroutine.ensureActive()
          } == true
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (_: Exception) {
          false
        }
      )
      if (AppDownload(registered).isActive) {
        cancelledIds.add(entity.id)
        calls[entity.id]?.cancel()
      }
      dao.delete(entity.id)
      outputCheckpoints.edit().remove(partialValidatorKey(entity)).apply()
      partialValidators.edit().remove(partialValidatorKey(entity)).apply()
      val _ = runCatching { partialFile(entity).delete() }
      if (destinationStillOwned) {
        ownedSidecars(download).forEach {
          runCatching {
            if (it.exists() && !it.delete()) Log.w(TAG, "Could not delete owned subtitle ${it.name}")
          }.onFailure { error -> Log.w(TAG, "Could not delete owned subtitle ${it.name}", error) }
        }
        val _ = runCatching { download.file.delete() }
      }
      sidecarOwnership.edit().remove("${download.id}:${entity.timeQueued}").apply()
    }
  }

  private suspend fun publishVerifiedOutput(
    entity: DownloadItemEntity,
    staged: File,
    destination: File,
  ): Long {
    val coroutine = currentCoroutineContext()
    val verified = CompletedDownload.capture(staged) {
      coroutine.ensureActive()
      if (entity.id in cancelledIds) throw CancelledDownloadException()
      if (entity.id in pauseRequests) throw IOException("Paused")
    }
    check(outputCheckpoints.edit().putString(partialValidatorKey(entity), verified.encode()).commit()) {
      "Could not save the download completion checkpoint"
    }
    coroutine.ensureActive()
    if (entity.id in cancelledIds || dao.findById(entity.id) == null) throw CancelledDownloadException()
    if (entity.id in pauseRequests) throw IOException("Paused")
    DownloadOutputReservations.publish(staged, destination)
    return verified.size
  }

  private fun partialValidatorKey(entity: DownloadItemEntity): String = "${entity.id}:${entity.timeQueued}"

  private fun partialFile(entity: DownloadItemEntity): File =
    File(entity.dirPath, ".mpvrx-download-${entity.id}-${entity.timeQueued}$PART_SUFFIX")

  /** Completed, still-on-disk download for a Jellyfin item, if any. */
  fun playableForJellyfinItem(itemId: String): AppDownload? =
    downloads.value.firstOrNull { it.entity.jellyfinItemId == itemId && it.isPlayable }

  /** Any live or completed entry for a Jellyfin item, used to avoid duplicates. */
  fun entryForJellyfinItem(itemId: String): AppDownload? =
    downloads.value.firstOrNull {
      it.entity.jellyfinItemId == itemId && (it.isActive || it.isPlayable)
    }

  private class CancelledDownloadException : IOException("Cancelled")

  companion object {
    private const val TAG = "AppDownloadManager"

    internal fun torrentDownloadKey(
      infoHash: String,
      fileIndex: Int,
    ): String = "magnet:?xt=urn:btih:${infoHash.lowercase()}&so=$fileIndex"

    internal fun notifyCompletedMedia(
      context: Context,
      file: File,
    ) {
      fun notifyLibraryChanged() {
        io.github.abhimanyuraj8252.ondalira.repository.MediaFileRepository
          .clearCache()
        io.github.abhimanyuraj8252.ondalira.utils.media.MediaLibraryEvents
          .notifyChanged()
      }

      runCatching {
        android.media.MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null) { _, _ ->
          notifyLibraryChanged()
        }
      }.onFailure { error ->
        Log.w(TAG, "Could not index downloaded media", error)
        notifyLibraryChanged()
      }
    }

    private const val PART_SUFFIX = ".part"
    private const val PROGRESS_INTERVAL_MS = 750L
    private const val DB_WRITE_INTERVAL_MS = 1_500L

    val SUBTITLE_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt", "sub", "sup", "idx", "txt")

    fun subtitleExtension(url: String): String {
      val path = url.substringBefore('?').substringBefore('#')
      val ext = path.substringAfterLast('.', "").lowercase()
      return if (ext in SUBTITLE_EXTENSIONS) ext else "srt"
    }

    /** Headers are stored one per line as `name: value` in the registry row. */
    fun encodeHeaders(headers: Map<String, String>): String? =
      headers.takeIf { it.isNotEmpty() }?.entries?.joinToString("\n") { "${it.key}: ${it.value}" }

    fun decodeHeaders(encoded: String?): Map<String, String> =
      encoded
        ?.lineSequence()
        ?.mapNotNull { line ->
          val separator = line.indexOf(": ")
          if (separator <= 0) null else line.substring(0, separator) to line.substring(separator + 2)
        }?.toMap()
        .orEmpty()
  }
}
