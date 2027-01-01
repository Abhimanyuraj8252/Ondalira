/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import io.github.abhimanyuraj8252.ondalira.ui.components.AppSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.data.lyrics.LrclibClient
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsProvider
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsSourceType
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsTiming
import io.github.abhimanyuraj8252.ondalira.presentation.components.TrackShape
import io.github.abhimanyuraj8252.ondalira.repository.lyrics.DurationVerdict
import io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsCandidate
import io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsSyncBadge
import io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsSyncExport
import io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsSyncManager
import io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsSyncMath
import io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsSyncSource
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.PlayerViewModel
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.LyricsImportContent
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.LyricsSyncAutomaticallySection
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.LyricsSyncDialogShell
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.LyricsSyncSetupOption
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.LyricsSyncSetupOptions
import io.github.abhimanyuraj8252.ondalira.utils.media.LyricsExporter
import io.github.abhimanyuraj8252.ondalira.utils.media.LyricsUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import java.io.File
import java.util.Locale

/** Inner pages of the setup dialog. Back always returns to the option list. */
private enum class LyricsSyncPage { Options, Import }

/**
 * Lyrics Sync Setup: the one permanent entry behind the lyrics screen's
 * Sync setup button — every way to sync, point-wise:
 * 1. Sync automatically (online, saved offline), 2. real-time offset,
 * 3. one-tap sync-from-here, 4. tap-to-sync (always available),
 * 5. import timestamped lyrics, 6. source comparison with badges,
 * 7. one-tap Auto Sync measured on device (no model, no download),
 * 8. export + backup, and 9. contributing the synced lyrics to LRCLIB.
 * The Contribute tap is the user's decision — no extra permission gate;
 * only technical validation runs, then the result is shown.
 *
 * This is a full-screen dialog, not a sheet inside the lyrics area: the
 * old sheet opened at half height over the lyrics, cut its own text
 * under the title, scrolled badly and had no visible back or close.
 * Here the header (title, back on inner pages, close) stays fixed and
 * one LazyColumn scrolls the nine option cards.
 */
@Composable
fun LyricsSyncSheet(
  viewModel: PlayerViewModel,
  onDismiss: () -> Unit,
  onOpenTapToSync: () -> Unit,
) {
  val state by viewModel.lyricsUiState.collectAsState()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val lrclib = koinInject<LrclibClient>()
  val manager = koinInject<LyricsSyncManager>()
  val track = remember(state.lyrics, state.selectedSource) { viewModel.currentLyricsTrackRef() }

  var status by remember { mutableStateOf<String?>(null) }
  var page by remember { mutableStateOf(LyricsSyncPage.Options) }
  var busy by remember { mutableStateOf(false) }
  var lrclibCandidate by remember { mutableStateOf<LyricsCandidate?>(null) }
  val jobs = remember { mutableListOf<Job>() }

  // Track switch / dialog close cancels every in-flight job: a slow fetch
  // or publish for the previous song must never land on the next one.
  LaunchedEffect(track?.mediaUri) {
    jobs.forEach { it.cancel() }
    jobs.clear()
    lrclibCandidate = null
    status = null
    busy = false
  }
  DisposableEffect(Unit) {
    onDispose { jobs.forEach { it.cancel() } }
  }

  fun launchJob(block: suspend () -> Unit) {
    jobs +=
      scope.launch {
        busy = true
        try {
          block()
        } finally {
          busy = false
        }
      }
  }

  val candidates =
    buildList {
      state.embeddedLyrics?.takeIf { it.isValid() }?.let { embedded ->
        add(
          LyricsCandidate(
            source =
              when {
                state.hasImportedLyrics -> LyricsSyncSource.IMPORTED
                state.hasSavedEdits -> LyricsSyncSource.EDITED
                state.hasAutoSyncedLyrics -> LyricsSyncSource.AUTO_SYNCED
                embedded.timing() >= LyricsTiming.LINE -> LyricsSyncSource.EMBEDDED_SYNCED
                else -> LyricsSyncSource.UNSYNCED_EMBEDDED
              },
            lyrics = embedded,
            label =
              when {
                state.hasImportedLyrics -> "Imported"
                state.hasSavedEdits -> "Your edits"
                state.hasAutoSyncedLyrics -> "Saved synced copy"
                embedded.sourceType == LyricsSourceType.LOCAL -> "Sidecar file"
                embedded.timing() >= LyricsTiming.LINE -> "Embedded in file"
                else -> "Embedded text (untimed)"
              },
          ),
        )
      }
      state.onlineLyrics?.takeIf { it.isValid() }?.let { online ->
        add(
          LyricsCandidate(
            source =
              if (state.onlineProvider == LyricsProvider.LRCLIB) {
                LyricsSyncSource.LRCLIB
              } else {
                LyricsSyncSource.ONLINE
              },
            lyrics = online,
            label = state.onlineProvider?.label ?: "Online",
          ),
        )
      }
      lrclibCandidate?.let { add(it) }
    }

  val options = LyricsSyncSetupOptions
  LyricsSyncDialogShell(
    title =
      if (page == LyricsSyncPage.Import) {
        stringResource(R.string.lyrics_import_title)
      } else {
        stringResource(R.string.lyrics_sync_setup_title)
      },
    subtitle =
      track?.let { current ->
        listOf(current.title, current.artist).filter { it.isNotBlank() }.joinToString(" — ")
          .takeIf { it.isNotBlank() }
      },
    onBack = if (page == LyricsSyncPage.Import) ({ page = LyricsSyncPage.Options }) else null,
    onClose = onDismiss,
  ) {
    if (page == LyricsSyncPage.Import) {
      // Inner page: its own single scroll, back arrow in the header
      // returns to the nine options, close still leaves the dialog.
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
      ) {
        LyricsImportContent(viewModel = viewModel)
      }
      return@LyricsSyncDialogShell
    }

    Column(modifier = Modifier.fillMaxSize()) {
      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item(key = "intro") {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (track != null) {
              Text(
                text = stringResource(R.string.lyrics_sync_setup_now_playing).uppercase(Locale.US),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              if (track.artist.isNotBlank()) {
                Text(
                  text = track.artist,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            } else {
              Text(
                text = stringResource(R.string.lyrics_sync_setup_no_song),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              text = stringResource(R.string.lyrics_sync_setup_intro),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // 1. Sync automatically (online, saved for this song) -------------
        item(key = "opt1") {
          OptionCard(number = 1, option = options[0]) {
            LyricsSyncAutomaticallySection(
              viewModel = viewModel,
              trackKey = track?.mediaUri ?: "current",
              showBody = false,
            )
          }
        }

        // 2. Real-time offset ---------------------------------------------
        item(key = "opt2") {
          OptionCard(number = 2, option = options[1]) {
            Text(
              text =
                stringResource(
                  R.string.lyrics_sync_offset_value,
                  formatOffset(state.syncOffsetMs),
                ),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            // Five equal-weight buttons on their own row: one shared row
            // with the label squeezed/cut the buttons on a 360dp phone.
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              val buttonPadding = PaddingValues(horizontal = 4.dp)
              TextButton(
                onClick = { viewModel.adjustLyricsSyncOffset(-500) },
                contentPadding = buttonPadding,
                modifier = Modifier.weight(1f),
              ) { Text("-0.5s", maxLines = 1) }
              TextButton(
                onClick = { viewModel.adjustLyricsSyncOffset(-100) },
                contentPadding = buttonPadding,
                modifier = Modifier.weight(1f),
              ) { Text("-0.1s", maxLines = 1) }
              TextButton(
                onClick = { viewModel.resetLyricsSyncOffset() },
                contentPadding = buttonPadding,
                modifier = Modifier.weight(1f),
              ) { Text(stringResource(R.string.lyrics_sync_offset_reset), maxLines = 1) }
              TextButton(
                onClick = { viewModel.adjustLyricsSyncOffset(100) },
                contentPadding = buttonPadding,
                modifier = Modifier.weight(1f),
              ) { Text("+0.1s", maxLines = 1) }
              TextButton(
                onClick = { viewModel.adjustLyricsSyncOffset(500) },
                contentPadding = buttonPadding,
                modifier = Modifier.weight(1f),
              ) { Text("+0.5s", maxLines = 1) }
            }
            AppSlider(
              value = LyricsSyncMath.sliderValueForOffsetMs(state.syncOffsetMs),
              onValueChange = {
                viewModel.setLyricsSyncOffset(LyricsSyncMath.offsetMsForSliderValue(it))
              },
              valueRange =
                -LyricsSyncMath.SLIDER_RANGE_MS.toFloat()..LyricsSyncMath.SLIDER_RANGE_MS.toFloat(),
              steps = (LyricsSyncMath.SLIDER_RANGE_MS * 2 / LyricsSyncMath.SLIDER_STEP_MS) - 1,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(
                stringResource(R.string.lyrics_sync_offset_later),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                stringResource(R.string.lyrics_sync_offset_fine),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                stringResource(R.string.lyrics_sync_offset_earlier),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        // 3. One-tap sync from here ----------------------------------------
        item(key = "opt3") {
          OptionCard(number = 3, option = options[2]) {
            Button(
              onClick = {
                val applied = viewModel.syncLyricsFromHere()
                status =
                  if (applied != null) {
                    "Synced from the current line. Offset is now ${formatOffset(applied)}."
                  } else {
                    "No synced line is active yet — play the song and try again."
                  }
              },
              enabled = state.lyrics?.synced?.isNotEmpty() == true && state.activeLineIndex >= 0,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                stringResource(R.string.lyrics_sync_from_here_action),
                textAlign = TextAlign.Center,
              )
            }
          }
        }

        // 4. Tap-to-Sync (always available) ---------------------------------
        item(key = "opt4") {
          OptionCard(number = 4, option = options[3]) {
            FilledTonalButton(onClick = onOpenTapToSync, modifier = Modifier.fillMaxWidth()) {
              Text(
                stringResource(R.string.lyrics_sync_open_tap_to_sync),
                textAlign = TextAlign.Center,
              )
            }
          }
        }

        // 5. Import timestamped lyrics --------------------------------------
        item(key = "opt5") {
          OptionCard(number = 5, option = options[4]) {
            FilledTonalButton(
              onClick = { page = LyricsSyncPage.Import },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.FileUpload,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.size(8.dp))
              Text(
                stringResource(R.string.lyrics_sync_import_open),
                textAlign = TextAlign.Center,
              )
            }
          }
        }

        // 6. Source comparison ----------------------------------------------
        item(key = "opt6") {
          OptionCard(number = 6, option = options[5]) {
            if (candidates.isEmpty()) {
              Text(
                stringResource(R.string.lyrics_sync_compare_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            candidates.forEach { candidate ->
              CandidateRow(
                candidate = candidate,
                trackDurationSeconds = track?.durationSeconds ?: 0,
                userOffsetMs = state.syncOffsetMs,
                isCurrent =
                  if (candidate.source == LyricsSyncSource.LRCLIB ||
                    candidate.source == LyricsSyncSource.ONLINE
                  ) {
                    state.selectedSource == LyricsSourceType.ONLINE &&
                      candidate.label == (state.onlineProvider?.label ?: candidate.label)
                  } else {
                    // Embedded-slot candidates (embedded, edits, imported,
                    // saved synced copy) are current whenever online is not.
                    state.selectedSource != LyricsSourceType.ONLINE
                  },
                onApply = {
                  when (candidate.source) {
                    LyricsSyncSource.LRCLIB -> viewModel.switchLyricsProvider(LyricsProvider.LRCLIB)
                    LyricsSyncSource.ONLINE -> viewModel.switchLyricsSource(LyricsSourceType.ONLINE)
                    else -> viewModel.switchLyricsSource(LyricsSourceType.EMBEDDED)
                  }
                  if (track != null) {
                    launchJob { manager.rememberChoice(track, candidate, state.syncOffsetMs) }
                  }
                  status =
                    if (candidate.verdict(track?.durationSeconds ?: 0) ==
                      DurationVerdict.DURATION_MISMATCH
                    ) {
                      "Applied ${candidate.label} even though its duration differs — use the offset above if it drifts."
                    } else {
                      "Applied ${candidate.label}. Source and offset are remembered for this song."
                    }
                },
              )
            }
            OutlinedButton(
              onClick = {
                if (track == null) return@OutlinedButton
                launchJob {
                  when (
                    val result =
                      lrclib.fetch(track.title, track.artist, track.album, track.durationSeconds)
                  ) {
                    is LrclibClient.FetchResult.Found -> {
                      val parsed =
                        LyricsUtils.parseLyrics(
                          result.record.syncedLyrics ?: result.record.plainLyrics.orEmpty(),
                          sourceType = LyricsSourceType.ONLINE,
                        )
                      if (parsed.isValid()) {
                        lrclibCandidate =
                          LyricsCandidate(
                            source = LyricsSyncSource.LRCLIB,
                            lyrics = parsed,
                            candidateDurationSeconds = result.record.duration.takeIf { it > 0 },
                            label = "LRCLIB",
                          )
                        status =
                          if (result.autoAcceptable) {
                            "LRCLIB match found and its duration fits this track."
                          } else {
                            "LRCLIB found a different edit (duration mismatch). It is not applied — " +
                              "tap Apply only if it is the right one."
                          }
                      } else {
                        status = "LRCLIB answered without usable lyrics. Keeping what you have."
                      }
                    }
                    is LrclibClient.FetchResult.UseCache ->
                      status =
                        "LRCLIB is unavailable right now. Keeping the lyrics already on this device."
                  }
                }
              },
              enabled = !busy && track != null,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                stringResource(R.string.lyrics_sync_compare_check_lrclib),
                textAlign = TextAlign.Center,
              )
            }
          }
        }

        // 7. Auto Sync (measured on device, no model) ----------------------
        item(key = "opt7") {
          OptionCard(number = 7, option = options[6]) {
            val provenance = state.autoSyncProvenance
            val autoSyncText =
              state.autoSyncMessage
                ?: provenance?.let { viewModel.autoSyncedBadgeText(it.singingDelayMs) }
            autoSyncText?.let { message ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  message,
                  style = MaterialTheme.typography.bodySmall,
                  fontWeight = FontWeight.Bold,
                  color =
                    if (state.autoSyncMessageIsError) {
                      MaterialTheme.colorScheme.error
                    } else {
                      MaterialTheme.colorScheme.primary
                    },
                  modifier = Modifier.weight(1f),
                )
                if (provenance != null) {
                  TextButton(onClick = { viewModel.undoAutoSyncLyrics() }) {
                    Text(stringResource(R.string.lyrics_auto_sync_undo), fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
            Button(
              onClick = { viewModel.autoSyncLyrics() },
              enabled = !busy && !state.autoSyncRunning && state.lyrics?.isValid() == true,
              modifier = Modifier.fillMaxWidth(),
            ) {
              if (state.autoSyncRunning) {
                CircularProgressIndicator(
                  modifier = Modifier.padding(end = 8.dp).size(18.dp),
                  strokeWidth = 2.dp,
                )
                Text(
                  stringResource(R.string.lyrics_auto_sync_running),
                  textAlign = TextAlign.Center,
                )
              } else {
                Text(
                  stringResource(R.string.lyrics_auto_sync_action),
                  fontWeight = FontWeight.Bold,
                  textAlign = TextAlign.Center,
                )
              }
            }
            Text(
              stringResource(R.string.lyrics_sync_smart_align_desc),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(
              onClick = {
                val plain = state.lyrics
                if (track == null || plain == null || !plain.isValid()) {
                  status = "Smart Align needs lyric text first."
                  return@FilledTonalButton
                }
                launchJob {
                  val aligned = manager.smartAlign(track, plain)
                  status =
                    if (aligned != null && viewModel.applySmartAlignedLyrics(aligned)) {
                      "Estimated timing from the audio is on for this session. " +
                        "Review it in Tap-to-Sync if you want to save exact stamps."
                    } else {
                      "Smart Align could not align this song. Nothing was changed."
                    }
                }
              },
              enabled = !busy && manager.smartAlignAvailable && state.lyrics?.isValid() == true,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                stringResource(R.string.lyrics_sync_smart_align_action),
                textAlign = TextAlign.Center,
              )
            }
          }
        }

        // 8. Export and backup -----------------------------------------------
        item(key = "opt8") {
          OptionCard(number = 8, option = options[7]) {
            // Stacked full-width: two half-width buttons cut their labels
            // on narrow phones.
            OutlinedButton(
              onClick = {
                val lyrics = state.lyrics
                if (track == null || lyrics == null || !lyrics.isValid()) {
                  status = "No lyrics to export yet."
                  return@OutlinedButton
                }
                launchJob {
                  LyricsSyncExport.exportSidecarLrc(track.mediaUri, lyrics)
                    .onSuccess { file -> status = "Saved ${file.name} beside the song." }
                    .onFailure {
                      status = "Could not save the .lrc beside this song (folder not writable)."
                    }
                }
              },
              enabled = !busy,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                stringResource(R.string.lyrics_sync_export_sidecar),
                textAlign = TextAlign.Center,
              )
            }
            OutlinedButton(
              onClick = {
                val candidate = candidates.firstOrNull()
                if (track == null || candidate == null) {
                  status = "No lyrics to back up yet."
                  return@OutlinedButton
                }
                launchJob {
                  val directory =
                    File(context.getExternalFilesDir(null) ?: context.filesDir, "lyrics-backup")
                  val entry = LyricsSyncExport.backupEntry(track, candidate, state.syncOffsetMs)
                  val jsonResult = LyricsSyncExport.writeBackup(directory, listOf(entry), zip = false)
                  val zipResult = LyricsSyncExport.writeBackup(directory, listOf(entry), zip = true)
                  status =
                    if (jsonResult.isSuccess && zipResult.isSuccess) {
                      "Backup saved: ${jsonResult.getOrNull()?.name} and " +
                        "${zipResult.getOrNull()?.name} in ${directory.name}."
                    } else {
                      "Backup could not be written."
                    }
                }
              },
              enabled = !busy,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                stringResource(R.string.lyrics_sync_export_backup),
                textAlign = TextAlign.Center,
              )
            }
          }
        }

        // 9. Contribute to LRCLIB ---------------------------------------------
        item(key = "opt9") {
          OptionCard(number = 9, option = options[8]) {
            Button(
              onClick = {
                val lyrics = state.lyrics
                if (track == null || lyrics == null || !lyrics.isValid()) {
                  status = "No lyrics to contribute yet."
                  return@Button
                }
                launchJob {
                  val payload =
                    LrclibClient.PublishPayload(
                      trackName = track.title,
                      artistName = track.artist,
                      albumName = track.album.orEmpty(),
                      duration = track.durationSeconds,
                      plainLyrics =
                        lyrics.plain?.joinToString("\n")?.takeIf { it.isNotBlank() }
                          ?: lyrics.synced?.joinToString("\n") { it.line }?.takeIf { it.isNotBlank() },
                      syncedLyrics =
                        lyrics.synced?.takeIf { it.isNotEmpty() }?.let {
                          LyricsExporter.toLrc(lyrics)
                        },
                    )
                  status =
                    when (val result = lrclib.publish(payload)) {
                      LrclibClient.PublishResult.Published ->
                        "Contributed. Thank you — these lyrics are now on LRCLIB for everyone."
                      is LrclibClient.PublishResult.Invalid ->
                        "Not sent: ${result.problems.joinToString(" ")}"
                      is LrclibClient.PublishResult.Failed -> result.message
                    }
                }
              },
              enabled = !busy && state.lyrics?.isValid() == true,
              modifier = Modifier.fillMaxWidth(),
            ) {
              if (busy) {
                CircularProgressIndicator(
                  modifier = Modifier.padding(end = 8.dp).size(18.dp),
                  strokeWidth = 2.dp,
                )
              }
              Text(
                stringResource(R.string.lyrics_sync_contribute_action),
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      }

      // Result of the last action, pinned under the list so it is seen
      // wherever the user has scrolled to. Dismissible, never blocking.
      status?.let { message ->
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = message,
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { status = null }, modifier = Modifier.size(40.dp)) {
              Icon(
                imageVector = Icons.RoundedFilled.Close,
                contentDescription = stringResource(R.string.lyrics_sync_dismiss),
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }
  }
}

/**
 * One numbered option: badge + icon + clear name, a short plain-words
 * explanation of what it does, then its controls. Text always wraps —
 * nothing is cut off at any width or font size.
 */
@Composable
private fun OptionCard(
  number: Int,
  option: LyricsSyncSetupOption,
  content: @Composable () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier
              .size(28.dp)
              .background(MaterialTheme.colorScheme.primary, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = number.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onPrimary,
          )
        }
        Icon(
          imageVector = option.icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = stringResource(option.titleRes),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.ExtraBold,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
      }
      Text(
        text = stringResource(option.descriptionRes),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      content()
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CandidateRow(
  candidate: LyricsCandidate,
  trackDurationSeconds: Int,
  userOffsetMs: Int,
  isCurrent: Boolean,
  onApply: () -> Unit,
) {
  val badges = candidate.badges(trackDurationSeconds, if (isCurrent) userOffsetMs else 0)
  Surface(
    shape = TrackShape,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(Modifier.weight(1f)) {
          Text(
            candidate.label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            buildString {
              val lines = candidate.lyrics.synced?.size ?: candidate.lyrics.plain?.size ?: 0
              append("$lines lines")
              candidate.candidateDurationSeconds?.takeIf { it > 0 }?.let {
                append(" • source duration ${formatDuration(it)}")
              }
              if (trackDurationSeconds > 0) {
                append(" • track ${formatDuration(trackDurationSeconds.toDouble())}")
              }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (isCurrent) {
          Text(
            stringResource(R.string.lyrics_sync_compare_current),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary,
          )
        } else {
          TextButton(onClick = onApply) {
            Text(stringResource(R.string.lyrics_sync_compare_apply))
          }
        }
      }
      // Badges wrap to the next line instead of running off the card.
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        badges.forEach { badge -> BadgeChip(badge) }
      }
      if (badges.contains(LyricsSyncBadge.DURATION_MISMATCH)) {
        Text(
          "This looks like a different edit of the song, so it is never applied automatically.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}

@Composable
private fun BadgeChip(badge: LyricsSyncBadge) {
  val mismatch = badge == LyricsSyncBadge.DURATION_MISMATCH
  Surface(
    shape = TrackShape,
    color =
      if (mismatch) {
        MaterialTheme.colorScheme.errorContainer
      } else {
        MaterialTheme.colorScheme.secondaryContainer
      },
  ) {
    Text(
      badge.label,
      style = MaterialTheme.typography.labelSmall,
      color =
        if (mismatch) {
          MaterialTheme.colorScheme.onErrorContainer
        } else {
          MaterialTheme.colorScheme.onSecondaryContainer
        },
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
    )
  }
}

private fun formatOffset(offsetMs: Int): String =
  String.format(Locale.US, "%+.2fs", offsetMs / 1000f)

private fun formatDuration(seconds: Double): String {
  val total = seconds.toInt().coerceAtLeast(0)
  return String.format(Locale.US, "%d:%02d", total / 60, total % 60)
}
