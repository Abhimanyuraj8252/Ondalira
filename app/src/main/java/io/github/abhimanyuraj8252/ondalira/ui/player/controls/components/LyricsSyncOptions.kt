/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.controls.components

import android.content.ClipData
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.annotation.StringRes
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsAutoSyncOutcome
import io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsCandidate
import io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsImportFailure
import io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsImportFormat
import io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsImportOutcome
import io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsImporter
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.PlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** One point of the Lyrics Sync Setup list: a clear name plus what it does, in plain words. */
data class LyricsSyncSetupOption(
  @StringRes val titleRes: Int,
  @StringRes val descriptionRes: Int,
  val icon: AppIcon,
)

/**
 * The nine sync-setup options, in the order the setup dialog shows them.
 * Shared by the per-song dialog and the Settings guide so both always
 * explain the same nine tools the same way.
 */
val LyricsSyncSetupOptions: List<LyricsSyncSetupOption> =
  listOf(
    LyricsSyncSetupOption(
      R.string.lyrics_sync_opt1_title,
      R.string.lyrics_sync_opt1_desc,
      Icons.RoundedFilled.AutoAwesome,
    ),
    LyricsSyncSetupOption(
      R.string.lyrics_sync_opt2_title,
      R.string.lyrics_sync_opt2_desc,
      Icons.RoundedFilled.Tune,
    ),
    LyricsSyncSetupOption(
      R.string.lyrics_sync_opt3_title,
      R.string.lyrics_sync_opt3_desc,
      Icons.RoundedFilled.Timer,
    ),
    LyricsSyncSetupOption(
      R.string.lyrics_sync_opt4_title,
      R.string.lyrics_sync_opt4_desc,
      Icons.RoundedFilled.Edit,
    ),
    LyricsSyncSetupOption(
      R.string.lyrics_sync_opt5_title,
      R.string.lyrics_sync_opt5_desc,
      Icons.RoundedFilled.FileUpload,
    ),
    LyricsSyncSetupOption(
      R.string.lyrics_sync_opt6_title,
      R.string.lyrics_sync_opt6_desc,
      Icons.RoundedFilled.Sync,
    ),
    LyricsSyncSetupOption(
      R.string.lyrics_sync_opt7_title,
      R.string.lyrics_sync_opt7_desc,
      Icons.RoundedFilled.AutoAwesome,
    ),
    LyricsSyncSetupOption(
      R.string.lyrics_sync_opt8_title,
      R.string.lyrics_sync_opt8_desc,
      Icons.RoundedFilled.Download,
    ),
    LyricsSyncSetupOption(
      R.string.lyrics_sync_opt9_title,
      R.string.lyrics_sync_opt9_desc,
      Icons.RoundedFilled.FileUpload,
    ),
  )

/**
 * Full-screen shell for every lyrics sync surface. A bottom sheet opened
 * from inside the lyrics area stayed trapped in that area — half height,
 * text cut under its own title, no visible way back or out. This dialog
 * always covers the whole screen: a fixed header with the title, a back
 * button when [onBack] is given (inner pages such as import), and a clear
 * close button; the body below is the only thing that scrolls.
 */
@Composable
fun LyricsSyncDialogShell(
  title: String,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  onBack: (() -> Unit)? = null,
  content: @Composable () -> Unit,
) {
  Dialog(
    onDismissRequest = onBack ?: onClose,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    Surface(
      modifier = modifier.fillMaxSize(),
      color = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            // Keep the paste field and its button above the keyboard.
            .imePadding(),
      ) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
              Icon(
                imageVector = Icons.RoundedFilled.ArrowBack,
                contentDescription = stringResource(R.string.back),
                modifier = Modifier.size(24.dp),
              )
            }
          } else {
            Spacer(Modifier.width(12.dp))
          }
          Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
              Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
            Icon(
              imageVector = Icons.RoundedFilled.Close,
              contentDescription = stringResource(R.string.ui_close),
              modifier = Modifier.size(24.dp),
            )
          }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) { content() }
      }
    }
  }
}

/**
 * Whether the sync-options banner belongs on screen: the song's own
 * (embedded/local) lyrics carry no real timestamps — plain text, or
 * on-device estimated timing — so the highlight cannot follow the
 * singing offline. A saved synced copy (edited/imported/auto-synced)
 * grades LINE or better in the embedded slot and hides the banner.
 * Online synced lyrics showing right now do not hide it: they are not
 * saved for this song yet, which is exactly the offline gap.
 */
fun PlayerViewModel.LyricsUiState.needsLyricsSyncOptions(): Boolean =
  io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsSyncOptionsPolicy.needsSyncOptions(
    embedded = embeddedLyrics,
    active = lyrics,
    isLoading = isLoading,
  )

/**
 * Premium, structured sync-options card for in-flow hosts (the
 * lyrics sheet's scroll column), shown when the embedded lyrics are
 * untimed. Point-wise, in order:
 * 1. Sync automatically (online, duration-matched, saved offline),
 * 2. Import synced lyrics (download → AI timestamps → import),
 * 3. Tap-to-Sync / Sync tools for manual control.
 * Dismissible per track; every outcome is reported in place and a
 * failure never changes the lyrics already showing.
 * Never overlay this on the lyric lines: on the main lyrics screen
 * the permanent [LyricsSyncSetupButton] is the entry point instead.
 */
@Composable
fun LyricsUnsyncedBanner(
  viewModel: PlayerViewModel,
  onOpenTapToSync: () -> Unit,
  onOpenSyncTools: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.lyricsUiState.collectAsState()
  val trackKey = remember(state.lyrics, state.embeddedLyrics) {
    viewModel.currentLyricsTrackRef()?.mediaUri ?: "current"
  }
  var dismissedFor by rememberSaveable { mutableStateOf<String?>(null) }
  var showImport by rememberSaveable { mutableStateOf(false) }
  // Mirrored from LyricsSyncAutomaticallySection: a successful sync
  // makes the lyrics timed, which would hide this card instantly —
  // keep it (and the import sheet) alive while a result message or
  // the sheet is showing, until dismissed.
  var autoSyncBusy by remember(trackKey) { mutableStateOf(false) }
  var autoSyncHasStatus by remember(trackKey) { mutableStateOf(false) }
  val visible = (state.needsLyricsSyncOptions() || autoSyncHasStatus || autoSyncBusy) &&
    dismissedFor != trackKey
  if (!visible && !showImport) return
  val estimated = state.embeddedLyrics?.estimatedTiming == true ||
    state.lyrics?.estimatedTiming == true

  if (visible) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
      shadowElevation = 8.dp,
      modifier = modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.RoundedFilled.Timer,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = stringResource(
              if (estimated) R.string.lyrics_unsynced_estimated_title else R.string.lyrics_unsynced_title,
            ),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = { dismissedFor = trackKey },
            modifier = Modifier.size(32.dp),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Close,
              contentDescription = stringResource(R.string.lyrics_sync_dismiss),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
        }
        Text(
          text = stringResource(
            if (estimated) R.string.lyrics_unsynced_estimated_body else R.string.lyrics_unsynced_body,
          ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        LyricsSyncAutomaticallySection(
          viewModel = viewModel,
          trackKey = trackKey,
          onActivityChanged = { busy, hasStatus ->
            autoSyncBusy = busy
            autoSyncHasStatus = hasStatus
          },
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilledTonalButton(
            onClick = { showImport = true },
            enabled = !autoSyncBusy,
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.FileUpload,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.lyrics_import_action))
          }
          OutlinedButton(
            onClick = onOpenTapToSync,
            enabled = !autoSyncBusy,
            modifier = Modifier.weight(1f),
          ) {
            Text(stringResource(R.string.lyrics_tap_to_sync_action))
          }
        }
        Text(
          text = stringResource(R.string.lyrics_import_body),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        TextButton(
          onClick = onOpenSyncTools,
          modifier = Modifier.align(Alignment.End),
        ) {
          Text(stringResource(R.string.lyrics_sync_tools_action))
        }
      }
    }
  }

  if (showImport) {
    LyricsImportSheet(viewModel = viewModel, onDismiss = { showImport = false })
  }
}

/**
 * The permanent "Sync setup" entry point on the lyrics screen, down
 * in the bottom control row next to the fullscreen and timer buttons. Always visible — timed or untimed,
 * banner dismissed or not — so the full sync setup sheet is one tap
 * away at all times. While the song's own lyrics have no timestamps
 * it turns primary-filled with a dot, carrying the warning the old
 * overlay card used to shout over the lyric lines.
 */
@Composable
fun LyricsSyncSetupButton(
  viewModel: PlayerViewModel,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  // Icon-only on narrow footer widths; the semantics description below
  // still names the button for accessibility.
  showLabel: Boolean = true,
) {
  val state by viewModel.lyricsUiState.collectAsState()
  val needsSetup = state.needsLyricsSyncOptions()
  val description = stringResource(
    if (needsSetup) R.string.lyrics_sync_setup_untimed_desc else R.string.lyrics_sync_setup_action,
  )
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(50),
    color = if (needsSetup) {
      MaterialTheme.colorScheme.primary.copy(alpha = 0.94f)
    } else {
      MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
    },
    // In-flow footer control: flat and lightly translucent inside the
    // transparent control row under the lyrics, so it can never float
    // over a lyric line. The hairline rim keeps it readable on light,
    // dark and glass backdrops; the primary fill stays while setup is
    // still needed so the warning is not missed.
    border = if (needsSetup) {
      null
    } else {
      BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
    },
    shadowElevation = 0.dp,
    modifier = modifier
      .height(40.dp)
      .semantics { contentDescription = description },
  ) {
    Row(
      modifier = Modifier.padding(horizontal = if (showLabel) 12.dp else 11.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.RoundedFilled.Sync,
        contentDescription = null,
        tint = if (needsSetup) {
          MaterialTheme.colorScheme.onPrimary
        } else {
          MaterialTheme.colorScheme.primary
        },
        modifier = Modifier.size(18.dp),
      )
      if (showLabel) {
        Spacer(Modifier.width(7.dp))
        Text(
          text = stringResource(R.string.lyrics_sync_setup_action),
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color =
            if (needsSetup) {
              MaterialTheme.colorScheme.onPrimary
            } else {
              MaterialTheme.colorScheme.onSurface
            },
          maxLines = 1,
        )
      }
      if (needsSetup) {
        Spacer(Modifier.width(7.dp))
        Box(
          modifier = Modifier
            .size(7.dp)
            .background(MaterialTheme.colorScheme.onPrimary, CircleShape),
        )
      }
    }
  }
}

/**
 * "Sync automatically" as one reusable section: the button, its
 * explanation, the in-place outcome, and Apply-anyway for a duration
 * mismatch. Shared by the untimed-lyrics card and the sync setup
 * sheet so both drive the exact same view-model calls. Pure UI —
 * the sync engine and offset logic are untouched.
 * [onActivityChanged] mirrors (busy, hasStatus) for hosts that must
 * stay alive while a result is showing.
 */
@Composable
fun LyricsSyncAutomaticallySection(
  viewModel: PlayerViewModel,
  trackKey: String,
  onActivityChanged: (busy: Boolean, hasStatus: Boolean) -> Unit = { _, _ -> },
  modifier: Modifier = Modifier,
  showBody: Boolean = true,
) {
  val context = LocalContext.current
  val resources = androidx.compose.ui.platform.LocalResources.current
  var busy by remember(trackKey) { mutableStateOf(false) }
  var status by remember(trackKey) { mutableStateOf<String?>(null) }
  var statusIsError by remember(trackKey) { mutableStateOf(false) }
  var mismatch by remember(trackKey) { mutableStateOf<LyricsCandidate?>(null) }

  LaunchedEffect(busy, status) { onActivityChanged(busy, status != null) }

  fun reportAutoSync(outcome: LyricsAutoSyncOutcome) {
    busy = false
    // Synchronous, before the timed lyrics can hide a host card:
    // a result message is about to show.
    onActivityChanged(false, true)
    when (outcome) {
      is LyricsAutoSyncOutcome.Applied -> {
        mismatch = null
        statusIsError = false
        status = resources.getString(
          when {
            outcome.manualOffsetKept -> R.string.lyrics_auto_sync_applied_manual
            outcome.alreadyInSync -> R.string.lyrics_auto_sync_applied_already
            outcome.measuredDelayMs != null -> R.string.lyrics_auto_sync_applied_measured
            else -> R.string.lyrics_auto_sync_applied
          },
          outcome.timedLineCount,
          outcome.sourceLabel,
        )
      }
      is LyricsAutoSyncOutcome.AppliedSessionOnly -> {
        mismatch = null
        statusIsError = true
        status = resources.getString(
          R.string.lyrics_auto_sync_session_only,
          outcome.timedLineCount,
          outcome.sourceLabel,
        )
      }
      is LyricsAutoSyncOutcome.DurationMismatch -> {
        mismatch = outcome.candidate
        statusIsError = true
        status = resources.getString(
          R.string.lyrics_auto_sync_mismatch,
          formatTrackDuration(outcome.candidate.candidateDurationSeconds ?: 0.0),
          formatTrackDuration(outcome.trackDurationSeconds.toDouble()),
        )
      }
      LyricsAutoSyncOutcome.PlainOnly -> {
        statusIsError = true
        status = resources.getString(R.string.lyrics_auto_sync_plain_only)
      }
      LyricsAutoSyncOutcome.NotFound -> {
        statusIsError = true
        status = resources.getString(R.string.lyrics_auto_sync_not_found)
      }
      LyricsAutoSyncOutcome.Unavailable -> {
        statusIsError = true
        status = resources.getString(R.string.lyrics_auto_sync_unavailable)
      }
      LyricsAutoSyncOutcome.NoTrack -> {
        statusIsError = true
        status = resources.getString(R.string.lyrics_auto_sync_no_track)
      }
      LyricsAutoSyncOutcome.SaveFailed -> {
        statusIsError = true
        status = resources.getString(R.string.lyrics_auto_sync_save_failed)
      }
    }
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Button(
      onClick = {
        busy = true
        status = null
        mismatch = null
        onActivityChanged(true, false)
        viewModel.syncLyricsAutomatically(::reportAutoSync)
      },
      enabled = !busy,
      modifier = Modifier.fillMaxWidth(),
    ) {
      if (busy) {
        CircularProgressIndicator(
          modifier = Modifier.size(18.dp),
          strokeWidth = 2.dp,
          color = MaterialTheme.colorScheme.onPrimary,
        )
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.lyrics_auto_sync_searching))
      } else {
        Icon(
          imageVector = Icons.RoundedFilled.AutoAwesome,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.lyrics_sync_automatically), fontWeight = FontWeight.Bold)
      }
    }
    if (showBody) {
      Text(
        text = stringResource(R.string.lyrics_sync_automatically_body),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    status?.let { message ->
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = if (statusIsError) {
          MaterialTheme.colorScheme.error
        } else {
          MaterialTheme.colorScheme.primary
        },
      )
    }
    mismatch?.let { candidate ->
      OutlinedButton(
        onClick = {
          busy = true
          onActivityChanged(true, status != null)
          viewModel.applyAutoSyncCandidate(candidate, ::reportAutoSync)
        },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(stringResource(R.string.lyrics_auto_sync_apply_anyway))
      }
    }
  }
}

/**
 * The import flow as one full-screen page, point-wise:
 * 1. Download/copy the current lyrics (plain .txt or .lrc),
 * 2. add timestamps with any AI tool,
 * 3. import the result by file picker or paste.
 * Validation messages are shown in place; a rejected import leaves
 * the current lyrics untouched, a valid one is saved for this song
 * and syncs immediately (see PlayerViewModel.importLyrics).
 */
@Composable
fun LyricsImportSheet(
  viewModel: PlayerViewModel,
  onDismiss: () -> Unit,
) {
  LyricsSyncDialogShell(
    title = stringResource(R.string.lyrics_import_title),
    onClose = onDismiss,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
      LyricsImportContent(viewModel = viewModel)
    }
  }
}

/**
 * The import steps themselves, without any sheet/dialog chrome, so the
 * sync setup dialog can show them as an inner page with its own back
 * button. The host provides the single scrolling column.
 */
@Composable
fun LyricsImportContent(
  viewModel: PlayerViewModel,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.lyricsUiState.collectAsState()
  val context = LocalContext.current
  val resources = androidx.compose.ui.platform.LocalResources.current
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()

  // Plain remember, not rememberSaveable: up to 512 KiB of pasted
  // lyrics in saved state can overflow the Binder transaction limit
  // and crash on backgrounding. Losing an un-imported paste on
  // process death is the safer trade.
  var pasteText by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  var status by remember { mutableStateOf<String?>(null) }
  var statusIsError by remember { mutableStateOf(false) }
  var pendingDownload by remember { mutableStateOf<Pair<String, String>?>(null) }

  val currentLyrics = state.embeddedLyrics?.takeIf { it.isValid() }
    ?: state.lyrics?.takeIf { it.isValid() }
  val trackTitle = remember(state.lyrics) {
    viewModel.currentLyricsTrackRef()?.title?.takeIf { it.isNotBlank() } ?: "lyrics"
  }
  val safeTitle = remember(trackTitle) {
    trackTitle.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifBlank { "lyrics" }
  }

  fun reportImport(outcome: LyricsImportOutcome) {
    busy = false
    when (outcome) {
      is LyricsImportOutcome.Success -> {
        statusIsError = false
        val formatLabel = resources.getString(
          when (outcome.format) {
            LyricsImportFormat.LRC -> R.string.lyrics_import_format_lrc
            LyricsImportFormat.ELRC -> R.string.lyrics_import_format_elrc
            LyricsImportFormat.PLAIN_TIMESTAMPED -> R.string.lyrics_import_format_plain
            LyricsImportFormat.TTML -> R.string.lyrics_import_format_ttml
          },
        )
        status = buildString {
          append(
            if (outcome.untimedLineCount > 0) {
              resources.getString(
                R.string.lyrics_import_success_untimed,
                outcome.timedLineCount,
                formatLabel,
                outcome.untimedLineCount,
              )
            } else {
              resources.getString(
                R.string.lyrics_import_success,
                outcome.timedLineCount,
                formatLabel,
              )
            },
          )
          if (outcome.beyondDurationWarning) {
            append("\n")
            append(resources.getString(R.string.lyrics_import_beyond_duration))
          }
        }
        pasteText = ""
      }
      is LyricsImportOutcome.Failure -> {
        statusIsError = true
        status = resources.getString(
          when (outcome.reason) {
            LyricsImportFailure.EMPTY -> R.string.lyrics_import_error_empty
            LyricsImportFailure.TOO_LARGE -> R.string.lyrics_import_error_too_large
            LyricsImportFailure.UNREADABLE -> R.string.lyrics_import_error_unreadable
            LyricsImportFailure.NO_TIMESTAMPS -> R.string.lyrics_import_error_no_timestamps
            LyricsImportFailure.TOO_FEW_TIMED_LINES -> R.string.lyrics_import_error_too_few
            LyricsImportFailure.TIMESTAMPS_NOT_MOVING -> R.string.lyrics_import_error_not_moving
            LyricsImportFailure.NO_TRACK -> R.string.lyrics_import_error_no_track
            LyricsImportFailure.SAVE_FAILED -> R.string.lyrics_import_error_save_failed
          },
        )
      }
    }
  }

  fun startImport(text: String) {
    busy = true
    status = null
    viewModel.importLyrics(text, ::reportImport)
  }

  val downloadLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("text/plain"),
  ) { uri ->
    val pending = pendingDownload
    pendingDownload = null
    if (uri == null || pending == null) return@rememberLauncherForActivityResult
    scope.launch {
      val saved = withContext(Dispatchers.IO) {
        runCatching {
          context.contentResolver.openOutputStream(uri)?.use { output ->
            output.write(pending.first.toByteArray(Charsets.UTF_8))
          } ?: error("No output stream")
        }.isSuccess
      }
      statusIsError = !saved
      status = if (saved) {
        resources.getString(R.string.lyrics_import_downloaded, pending.second)
      } else {
        resources.getString(R.string.lyrics_import_download_failed)
      }
    }
  }

  val fileLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    busy = true
    status = null
    scope.launch {
      // Read at most the size guard + 1 byte: an oversized pick is
      // rejected by the importer without loading the whole file.
      val text = withContext(Dispatchers.IO) {
        runCatching {
          context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(LyricsImporter.MAX_IMPORT_BYTES + 1)
            var total = 0
            while (total < buffer.size) {
              val read = input.read(buffer, total, buffer.size - total)
              if (read < 0) break
              total += read
            }
            String(buffer, 0, total, Charsets.UTF_8)
          }
        }.getOrNull()
      }
      if (text == null) {
        busy = false
        statusIsError = true
        status = resources.getString(R.string.lyrics_import_error_unreadable)
      } else {
        startImport(text)
      }
    }
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    ImportStepTitle(stringResource(R.string.lyrics_import_step1_title))
    Text(
      text = stringResource(R.string.lyrics_import_step1_body),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(
        onClick = {
          val lyrics = currentLyrics ?: return@OutlinedButton
          val name = "$safeTitle.txt"
          pendingDownload = LyricsImporter.exportPlainText(lyrics) to name
          downloadLauncher.launch(name)
        },
        enabled = currentLyrics != null && !busy,
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Download,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.lyrics_import_download_text))
      }
      OutlinedButton(
        onClick = {
          val lyrics = currentLyrics ?: return@OutlinedButton
          val name = "$safeTitle.lrc"
          pendingDownload = LyricsImporter.exportLrcText(lyrics) to name
          downloadLauncher.launch(name)
        },
        enabled = currentLyrics != null && !busy,
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Download,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.lyrics_import_download_lrc))
      }
    }
    TextButton(
      onClick = {
        val lyrics = currentLyrics ?: return@TextButton
        scope.launch {
          try {
            clipboard.setClipEntry(
              ClipEntry(ClipData.newPlainText("lyrics", LyricsImporter.exportPlainText(lyrics))),
            )
          } catch (_: Exception) {
            // Clipboard can reject on some OEM builds; the download
            // options above remain available.
          }
          statusIsError = false
          status = resources.getString(R.string.lyrics_import_copied)
        }
      },
      enabled = currentLyrics != null && !busy,
    ) {
      Icon(
        imageVector = Icons.RoundedFilled.ContentCopy,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(6.dp))
      Text(stringResource(R.string.lyrics_import_copy))
    }

    ImportStepTitle(stringResource(R.string.lyrics_import_step2_title))
    Text(
      text = stringResource(R.string.lyrics_import_step2_body),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    ImportStepTitle(stringResource(R.string.lyrics_import_step3_title))
    Text(
      text = stringResource(R.string.lyrics_import_step3_body),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Button(
      onClick = {
        // .lrc/.elrc have no registered MIME type on many devices,
        // so accept any file and let validation judge the content.
        fileLauncher.launch(arrayOf("*/*"))
      },
      enabled = !busy,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Icon(
        imageVector = Icons.RoundedFilled.FileUpload,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(8.dp))
      Text(stringResource(R.string.lyrics_import_choose_file), fontWeight = FontWeight.Bold)
    }
    AppTextField(
      value = pasteText,
      onValueChange = { newText ->
        // Same 512 KiB guard as the file path, applied before the
        // text reaches state/layout: an unbounded paste could OOM
        // the text field long before validation ran. The change is
        // rejected whole (never silently truncated, which could
        // import partial lyrics as if complete) and the current
        // lyrics stay untouched.
        if (LyricsImporter.exceedsSizeCap(newText)) {
          statusIsError = true
          status = resources.getString(R.string.lyrics_import_error_paste_too_large)
        } else {
          pasteText = newText
        }
      },
      modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 240.dp),
      label = { Text(stringResource(R.string.lyrics_import_paste_hint)) },
      enabled = !busy,
    )
    FilledTonalButton(
      onClick = { startImport(pasteText) },
      enabled = !busy && pasteText.isNotBlank(),
      modifier = Modifier.fillMaxWidth(),
    ) {
      if (busy) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.lyrics_import_working))
      } else {
        Text(stringResource(R.string.lyrics_import_paste_action))
      }
    }

    status?.let { message ->
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = if (statusIsError) {
          MaterialTheme.colorScheme.error
        } else {
          MaterialTheme.colorScheme.primary
        },
      )
    }
  Spacer(Modifier.height(8.dp))
}
}

@Composable
private fun ImportStepTitle(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.titleSmall,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.primary,
  )
}

private fun formatTrackDuration(seconds: Double): String {
  val total = seconds.toInt().coerceAtLeast(0)
  return String.format(Locale.US, "%d:%02d", total / 60, total % 60)
}

/**
 * One-tap Auto Sync on the lyrics surface itself — not hidden inside a
 * sheet. Measures the timed lyrics against the local audio and corrects
 * a constant error, or says plainly why it changed nothing (already in
 * sync, drift, low confidence, manual offset kept, streaming). After a
 * correction the badge states what was wrong and offers one-tap Undo.
 * While the embedded lyrics are untimed the permanent Sync setup
 * button carries the warning instead, so this overlay steps aside.
 */
@Composable
fun LyricsAutoSyncOverlay(
  viewModel: PlayerViewModel,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.lyricsUiState.collectAsState()
  if (state.lyrics?.isValid() != true || state.needsLyricsSyncOptions()) return

  val provenance = state.autoSyncProvenance
  val cardText =
    state.autoSyncMessage
      ?: provenance?.let { viewModel.autoSyncedBadgeText(it.singingDelayMs) }
  val cardKey =
    "${state.autoSyncMessage}|${provenance?.appliedOffsetMs}|${provenance?.singingDelayMs}"
  var dismissedCardKey by rememberSaveable { mutableStateOf<String?>(null) }

  Column(
    modifier = modifier.fillMaxWidth(),
    // Centred above the transparent control row, never over the lines.
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (cardText != null && dismissedCardKey != cardKey) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.AutoAwesome,
            contentDescription = null,
            tint =
              if (state.autoSyncMessageIsError) {
                MaterialTheme.colorScheme.error
              } else {
                MaterialTheme.colorScheme.primary
              },
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = cardText,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
          )
          if (provenance != null) {
            TextButton(onClick = { viewModel.undoAutoSyncLyrics() }) {
              Text(stringResource(R.string.lyrics_auto_sync_undo), fontWeight = FontWeight.Bold)
            }
          }
          IconButton(
            onClick = {
              dismissedCardKey = cardKey
              viewModel.dismissAutoSyncMessage()
            },
            modifier = Modifier.size(32.dp),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Close,
              contentDescription = stringResource(R.string.lyrics_sync_dismiss),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
    }

    Surface(
      onClick = { viewModel.autoSyncLyrics() },
      enabled = !state.autoSyncRunning && !state.isLoading,
      shape = RoundedCornerShape(50),
      color =
        if (provenance != null) {
          MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
        } else {
          MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
        },
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
      shadowElevation = 2.dp,
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (state.autoSyncRunning) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.primary,
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.lyrics_auto_sync_running),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
        } else {
          Icon(
            imageVector = Icons.RoundedFilled.AutoAwesome,
            contentDescription = null,
            tint =
              if (provenance != null) {
                MaterialTheme.colorScheme.onPrimaryContainer
              } else {
                MaterialTheme.colorScheme.primary
              },
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.lyrics_auto_sync_action),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color =
              if (provenance != null) {
                MaterialTheme.colorScheme.onPrimaryContainer
              } else {
                MaterialTheme.colorScheme.onSurface
              },
          )
        }
      }
    }
  }
}
