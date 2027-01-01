/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.update

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.update.Release
import io.github.abhimanyuraj8252.ondalira.presentation.components.ResponsiveBottomSheet
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.tv.tvScrollWhenFocusCannotMove
import com.mikepenz.markdown.m3.Markdown
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * One sheet owns the complete update flow: GitHub release discovery, ABI-matched package details,
 * formatted changelog, download progress, retry/error states, and direct installation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSheet(
  state: UpdateUiState,
  currentVersion: String,
  onDismiss: () -> Unit,
  onDownload: () -> Unit,
  onCancelDownload: () -> Unit,
  onInstall: () -> Unit,
  onIgnore: () -> Unit,
  onRetryCheck: () -> Unit,
) {
  val release = state.release
  val asset = state.asset
  val busy = state.isDownloading || state.isInstalling
  val latestVersion = release?.let { releaseVersion(it) }
  val colors = MaterialTheme.colorScheme

  ResponsiveBottomSheet(
    onDismissRequest = onDismiss,
    dismissEnabled = !busy,
    title =
      stringResource(
        when {
          state.readyToInstall -> R.string.update_ready_to_install
          latestVersion.isNullOrBlank() -> R.string.pref_section_updates
          release.isCiBuild -> R.string.update_beta_available
          else -> R.string.update_available
        },
      ),
    subtitle = latestVersion?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.update_version_format, it) },
    leadingIcon = if (state.readyToInstall) Icons.RoundedFilled.SystemUpdate else Icons.RoundedFilled.NewReleases,
  ) {
    val notesScroll = rememberScrollState()
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          // TV: Up/Down scroll the release notes once focus has nowhere else to go.
          .tvScrollWhenFocusCannotMove(notesScroll),
    ) {
      Column(
        modifier = Modifier.weight(1f, fill = false).verticalScroll(notesScroll),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (state.checking) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = OndaliraSurface.insetColor(),
            border = OndaliraSurface.cardBorder(),
          ) {
            Row(
              modifier = Modifier.padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp, color = colors.primary)
              Text(
                stringResource(R.string.ui_check_for_updates_now),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
              )
            }
          }
        }
        if (state.checkError) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = colors.errorContainer.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.45f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                stringResource(R.string.update_check_failed),
                color = colors.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
              )
              TextButton(onClick = onRetryCheck, enabled = !state.isDownloading) {
                Text(stringResource(R.string.ui_retry))
              }
            }
          }
        }
        if (state.noUpdate) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = colors.primaryContainer.copy(alpha = 0.35f),
            border = BorderStroke(0.75.dp, colors.primary.copy(alpha = 0.4f)),
          ) {
            Row(
              modifier = Modifier.padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(Icons.RoundedFilled.CheckCircle, contentDescription = null, tint = colors.primary)
              Text(
                stringResource(R.string.ui_already_using_latest_version),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
              )
            }
          }
        }

        if (release != null && asset != null) {
          // Dragon-accented update hero card with version transition and device-matched ABI info.
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = OndaliraSurface.insetColor(),
            border =
              BorderStroke(
                1.dp,
                Brush.horizontalGradient(
                  listOf(colors.primary.copy(alpha = 0.65f), colors.secondary.copy(alpha = 0.5f), colors.tertiary.copy(alpha = 0.3f)),
                ),
              ),
          ) {
            Column(
              modifier =
                Modifier
                  .background(
                    Brush.horizontalGradient(
                      listOf(colors.primary.copy(alpha = 0.14f), colors.secondary.copy(alpha = 0.08f), Color.Transparent),
                    ),
                  )
                  .padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                text = "ONDALIRA UPDATE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
                letterSpacing = 1.4.sp,
              )
              VersionTransitionRow(currentVersion, releaseVersion(release))
              if (release.isCiRollback) {
                Text(
                  stringResource(R.string.update_ci_rollback_warning),
                  color = colors.onSurfaceVariant,
                  style = MaterialTheme.typography.bodySmall,
                )
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                MetaPill(
                  label = stringResource(R.string.update_package),
                  value = asset.variantLabel,
                  modifier = Modifier.weight(1f),
                )
                MetaPill(
                  label = stringResource(R.string.update_size),
                  value = formatFileSize(asset.size, stringResource(R.string.update_unknown_size)),
                  modifier = Modifier.weight(0.75f),
                )
              }
              Text(
                text = "${stringResource(R.string.update_release_date)}: ${formatDate(release.publishedAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
              )
            }
          }

          // Styled changelog card.
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = OndaliraSurface.insetColor(),
            border = OndaliraSurface.cardBorder(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.RoundedFilled.AutoAwesome, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                Text(
                  stringResource(R.string.update_whats_new),
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              Markdown(
                content = release.body.ifBlank { stringResource(R.string.update_no_release_notes) },
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
          Spacer(Modifier.height(4.dp))
        }
      }

      if (state.downloadError) {
        Text(stringResource(R.string.update_download_failed), color = colors.error, style = MaterialTheme.typography.bodySmall)
      }
      if (state.installError) {
        Text(stringResource(R.string.update_install_failed), color = colors.error, style = MaterialTheme.typography.bodySmall)
      }
      if (state.installPermissionRequired) {
        Text(stringResource(R.string.update_install_permission), style = MaterialTheme.typography.bodySmall)
      }
      if (state.awaitingApproval) {
        Text(stringResource(R.string.update_approval_required), style = MaterialTheme.typography.bodySmall)
      }
      if (state.isInstalling) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(CircleShape))
        Text(stringResource(R.string.update_installing), style = MaterialTheme.typography.bodySmall)
      }
      if (state.queued) {
        Text(stringResource(R.string.update_download_waiting), style = MaterialTheme.typography.bodySmall)
      }
      if (state.isDownloading) DownloadProgressSection(if (state.queued) -1f else state.progress)
      if (state.selecting) {
        Text(stringResource(R.string.update_checking_download), style = MaterialTheme.typography.bodySmall)
      }
      Spacer(Modifier.height(4.dp))
      FlowRow(
        modifier = Modifier.align(Alignment.End).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (state.isDownloading) {
          TextButton(onClick = onCancelDownload) { Text(stringResource(R.string.generic_cancel)) }
        }
        if (!busy && !state.readyToInstall && release != null) {
          TextButton(onClick = onIgnore, enabled = !state.selecting) { Text(stringResource(R.string.ui_ignore)) }
        }
        if (!busy) {
          TextButton(onClick = onDismiss) { Text(stringResource(R.string.generic_cancel)) }
          if (release != null && asset != null) {
            Button(
              onClick = if (state.readyToInstall) onInstall else onDownload,
              enabled = !state.selecting && !state.checking,
              shape = RoundedCornerShape(12.dp),
            ) {
              Text(
                stringResource(
                  when {
                    state.awaitingApproval -> R.string.update_confirm_install
                    state.readyToInstall -> R.string.ui_install
                    state.downloadError -> R.string.ui_retry
                    else -> R.string.update_download_and_install
                  },
                ),
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }
    }
  }
}

private fun releaseVersion(release: Release): String =
  if (release.isCiBuild) {
    release.name.removePrefix("Ondalira ").removePrefix("Ondalira ")
  } else {
    release.tagName.removePrefix("v")
  }

@Composable
private fun VersionTransitionRow(
  currentVersion: String,
  latestVersion: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    VersionChip(label = "v$currentVersion", emphasized = false)
    Text(
      text = "\u2192",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.primary,
      fontWeight = FontWeight.Bold,
    )
    VersionChip(label = "v$latestVersion", emphasized = true)
  }
}

@Composable
private fun VersionChip(
  label: String,
  emphasized: Boolean,
) {
  val colors = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = if (emphasized) colors.primary else colors.surfaceContainerHighest,
    border = if (emphasized) null else BorderStroke(0.75.dp, colors.outlineVariant.copy(alpha = 0.45f)),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.Bold,
      color = if (emphasized) colors.onPrimary else colors.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
    )
  }
}

@Composable
private fun MetaPill(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = colors.surfaceContainerHigh.copy(alpha = 0.72f),
    border = OndaliraSurface.cardBorder(),
  ) {
    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = colors.onSurface,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun DownloadProgressSection(progress: Float) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = stringResource(R.string.ui_downloading),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (progress >= 0f) {
        Text(
          text = stringResource(R.string.update_progress_percent, progress.toInt().coerceIn(0, 100)),
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
    Spacer(modifier = Modifier.height(8.dp))
    if (progress < 0f) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(CircleShape))
    } else {
      LinearProgressIndicator(
        progress = { (progress / 100f).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
      )
    }
    Spacer(modifier = Modifier.height(8.dp))
  }
}

private fun formatFileSize(
  size: Long,
  unknownLabel: String,
): String =
  if (size <= 0) {
    unknownLabel
  } else {
    io.github.abhimanyuraj8252.ondalira.utils.storage.VideoScanUtils
      .formatFileSize(size)
  }

private fun formatDate(dateString: String): String =
  try {
    val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
    inputFormat.timeZone = TimeZone.getTimeZone("UTC")
    val date = inputFormat.parse(dateString) ?: return dateString
    SimpleDateFormat("MMM dd, yyyy", Locale.US).format(date)
  } catch (_: Exception) {
    dateString
  }
