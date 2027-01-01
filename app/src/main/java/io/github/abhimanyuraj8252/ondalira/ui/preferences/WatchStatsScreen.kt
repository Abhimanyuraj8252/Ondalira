/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.media.model.Video
import io.github.abhimanyuraj8252.ondalira.domain.thumbnail.ThumbnailRepository
import io.github.abhimanyuraj8252.ondalira.presentation.components.RemoteImage
import io.github.abhimanyuraj8252.ondalira.repository.WatchMediaStats
import io.github.abhimanyuraj8252.ondalira.repository.WatchStatsRepository
import io.github.abhimanyuraj8252.ondalira.repository.WatchStatsSnapshot
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppConnectedControlShapeTokens
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppConnectedShapeTokens
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import io.github.abhimanyuraj8252.ondalira.ui.theme.ConnectedLayout
import io.github.abhimanyuraj8252.ondalira.ui.theme.expressiveDisplayFontForText
import io.github.abhimanyuraj8252.ondalira.ui.theme.rememberConnectedShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog as AlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton as TextButton
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileWatchStatistics() {
  val configuration = androidx.compose.ui.platform.LocalConfiguration.current
  val isTablet = configuration.smallestScreenWidthDp >= 600
  val repository = koinInject<WatchStatsRepository>()
  val scope = rememberCoroutineScope()
  val revision by repository.revision.collectAsStateWithLifecycle()
  val stats by produceState(WatchStatsSnapshot(), repository, revision) { value = repository.snapshot() }
  var confirmReset by rememberSaveable { mutableStateOf(false) }
  var bySessions by rememberSaveable { mutableStateOf(false) }
  var mediaFilter by rememberSaveable { mutableStateOf(0) }

  val horizontalPadding = if (isTablet) 24.dp else 16.dp

  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
      ) {
        Text(
          text = stringResource(R.string.watch_stats_title),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      TextButton(
        enabled = stats.totalSeconds > 0 || stats.sessions > 0 || stats.media.isNotEmpty(),
        onClick = { confirmReset = true },
        contentPadding =
          androidx.compose.foundation.layout
            .PaddingValues(horizontal = 10.dp, vertical = 4.dp),
      ) {
        Text(
          text = stringResource(R.string.watch_stats_reset),
          style = MaterialTheme.typography.labelMedium,
        )
      }
    }

    WatchTimeBentoCard(stats)
    WatchSplitBentoCard(stats)
    WeeklyActivityBentoCard(stats.days)

    val topMedia =
      remember(stats.media, mediaFilter, bySessions) {
        stats.media.entries
          .filter { !it.value.sourceUri.isNullOrBlank() && it.value.seconds > 0 && (mediaFilter == 0 || it.value.isAudio == (mediaFilter == 2)) }
          .sortedByDescending { if (bySessions) it.value.sessions else it.value.seconds }
          .take(8)
          .map { it.value }
      }

    TopMediaLeaderboardBentoCard(
      topMedia = topMedia,
      mediaFilter = mediaFilter,
      onFilterChange = { mediaFilter = it },
      bySessions = bySessions, onOrderChange = { bySessions = it },
    )
  }

  if (confirmReset) {
    AlertDialog(
      onDismissRequest = { confirmReset = false },
      title = { Text(stringResource(R.string.watch_stats_reset)) },
      text = { Text(stringResource(R.string.watch_stats_reset_confirm)) },
      confirmButton = {
        TextButton(
          onClick = {
            confirmReset = false
            scope.launch { repository.clear() }
          },
        ) {
          Text(
            stringResource(R.string.watch_stats_reset),
            color = MaterialTheme.colorScheme.error,
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmReset = false }) {
          Text(stringResource(R.string.generic_cancel))
        }
      },
    )
  }
}

@Composable
private fun BentoCard(
  modifier: Modifier = Modifier,
  shape: RoundedCornerShape = RoundedCornerShape(22.dp),
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
  border: BorderStroke? = BorderStroke(0.85.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
  content: @Composable () -> Unit,
) {
  Surface(
    modifier = modifier,
    shape = shape,
    color = containerColor,
    border = border,
    content = content,
  )
}

@Composable
private fun WatchTimeBentoCard(stats: WatchStatsSnapshot) {
  val cs = MaterialTheme.colorScheme
  val avgSessionSeconds = if (stats.sessions > 0L) stats.totalSeconds / stats.sessions else 0L
  val activeDaysCount =
    remember(stats.days) {
      val today = LocalDate.now()
      (0..6).count { (stats.days[today.minusDays(it.toLong()).toString()] ?: 0L) > 0L }
    }
  BentoCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
    Column(
      modifier =
        Modifier
          .background(
            Brush.linearGradient(
              listOf(
                cs.primary.copy(alpha = 0.14f),
                cs.surfaceContainer,
              ),
            ),
          )
          .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(13.dp),
            color = cs.primaryContainer,
            contentColor = cs.onPrimaryContainer,
            modifier = Modifier.size(38.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.RoundedFilled.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(19.dp),
              )
            }
          }
          Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            val activeLocale = androidx.compose.ui.platform.LocalLocale.current.platformLocale
            Text(
              text = stringResource(R.string.watch_stats_total_time).uppercase(activeLocale),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = cs.primary,
              letterSpacing = 1.2.sp,
            )
            Text(
              text = stringResource(R.string.watch_stats_overall_playback),
              style = MaterialTheme.typography.bodySmall,
              color = cs.onSurfaceVariant,
            )
          }
        }

        Surface(
          shape = CircleShape,
          color = OndaliraSurface.cardColor(elevated = true),
          contentColor = cs.onSurface,
          border = OndaliraSurface.cardBorder(),
        ) {
          Text(
            text = stringResource(R.string.watch_stats_sessions, stats.sessions),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }

      Text(
        text = formatHumanDuration(stats.totalSeconds),
        style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.ExtraBold,
        color = cs.onSurface,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        StatSummaryChip(
          label = "Avg / session",
          value = formatHumanDuration(avgSessionSeconds),
          modifier = Modifier.weight(1f),
        )
        StatSummaryChip(
          label = "Active days (7d)",
          value = "$activeDaysCount / 7",
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun StatSummaryChip(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  val cs = MaterialTheme.colorScheme
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = cs.surfaceContainerHigh.copy(alpha = 0.72f),
    border = OndaliraSurface.cardBorder(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = cs.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.Bold,
        color = cs.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun WatchSplitBentoCard(stats: WatchStatsSnapshot) {
  val cs = MaterialTheme.colorScheme
  val total = stats.videoSeconds + stats.audioSeconds
  val videoFraction = if (total > 0) stats.videoSeconds.toFloat() / total.toFloat() else 0f
  val audioFraction = if (total > 0) stats.audioSeconds.toFloat() / total.toFloat() else 0f
  val videoPercent = if (total > 0) (videoFraction * 100f).toInt() else 0
  val audioPercent = if (total > 0) 100 - videoPercent else 0
  val animVideo by animateFloatAsState(
    targetValue = videoFraction.coerceIn(0f, 1f),
    animationSpec = if (AppMotion.shouldReduceMotion()) snap() else AppMotion.Effect.Alpha,
    label = "videoShareBar",
  )
  val animAudio by animateFloatAsState(
    targetValue = audioFraction.coerceIn(0f, 1f),
    animationSpec = if (AppMotion.shouldReduceMotion()) snap() else AppMotion.Effect.Alpha,
    label = "audioShareBar",
  )

  BentoCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = cs.secondaryContainer,
            contentColor = cs.onSecondaryContainer,
            modifier = Modifier.size(36.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(Icons.RoundedFilled.SmartDisplay, null, modifier = Modifier.size(18.dp))
            }
          }
          Text(
            text = stringResource(R.string.watch_stats_media_breakdown),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = cs.onSurface,
          )
        }
        Surface(
          shape = CircleShape,
          color = OndaliraSurface.cardColor(elevated = true),
        ) {
          Text(
            text = formatHumanDuration(total),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      // Full-width proportional segmented ratio bar
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(CircleShape)
            .background(OndaliraSurface.wellColor()),
        horizontalArrangement = Arrangement.spacedBy(if (animVideo > 0.01f && animAudio > 0.01f) 3.dp else 0.dp),
      ) {
        if (animVideo > 0.005f) {
          Box(
            modifier =
              Modifier
                .fillMaxHeight()
                .weight(animVideo.coerceAtLeast(0.02f))
                .clip(CircleShape)
                .background(
                  Brush.horizontalGradient(
                    listOf(cs.primary, cs.primary.copy(alpha = 0.78f)),
                  ),
                ),
          )
        }
        if (animAudio > 0.005f) {
          Box(
            modifier =
              Modifier
                .fillMaxHeight()
                .weight(animAudio.coerceAtLeast(0.02f))
                .clip(CircleShape)
                .background(
                  Brush.horizontalGradient(
                    listOf(cs.tertiary, cs.tertiary.copy(alpha = 0.78f)),
                  ),
                ),
          )
        }
      }

      // Spacious, zero-crowding horizontal rows (flawless even at 320 dp)
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MediaShareRow(
          icon = Icons.RoundedFilled.SmartDisplay,
          title = stringResource(R.string.watch_stats_video),
          duration = stats.videoSeconds,
          percentage = videoPercent,
          fraction = animVideo,
          accent = cs.primary,
        )
        MediaShareRow(
          icon = Icons.RoundedFilled.Audiotrack,
          title = stringResource(R.string.watch_stats_audio),
          duration = stats.audioSeconds,
          percentage = audioPercent,
          fraction = animAudio,
          accent = cs.tertiary,
        )
      }
    }
  }
}

@Composable
private fun MediaShareRow(
  icon: io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon,
  title: String,
  duration: Long,
  percentage: Int,
  fraction: Float,
  accent: Color,
) {
  val cs = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = cs.surfaceContainerHigh.copy(alpha = 0.65f),
    border = OndaliraSurface.cardBorder(),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.16f),
        contentColor = accent,
        modifier = Modifier.size(40.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        }
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = formatHumanDuration(duration),
              style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
              fontWeight = FontWeight.Bold,
              color = cs.onSurface,
              maxLines = 1,
            )
            Surface(
              shape = CircleShape,
              color = accent.copy(alpha = 0.16f),
            ) {
              Text(
                text = "$percentage%",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                maxLines = 1,
              )
            }
          }
        }
        LinearProgressIndicator(
          progress = { fraction.coerceIn(0f, 1f) },
          modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
          color = accent,
          trackColor = cs.surfaceContainerHighest,
        )
      }
    }
  }
}

@Composable
private fun WeeklyActivityBentoCard(days: Map<String, Long>) {
  val today = LocalDate.now()
  val dates = remember(today) { (6 downTo 0).map { today.minusDays(it.toLong()) } }
  val values = dates.map { days[it.toString()] ?: 0L }
  val max = values.maxOrNull() ?: 0L
  val todayWatchTime = values.lastOrNull() ?: 0L
  val chartMax = max.coerceAtLeast(1L)

  val primaryColor = MaterialTheme.colorScheme.primary
  val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

  BentoCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.size(36.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.RoundedFilled.AccessTime,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            }
          }
          Text(
            text = stringResource(R.string.watch_stats_last_seven_days),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }

        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
          val todayText = formatHumanDuration(todayWatchTime)
          Text(
            text = stringResource(R.string.watch_stats_today, todayText),
            style = MaterialTheme.typography.labelLargeEmphasized,
            fontFamily = expressiveDisplayFontForText(todayText),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
          )
        }
      }

      // Bar Chart
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(130.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
      ) {
        dates.forEachIndexed { index, date ->
          val value = values[index]
          val isToday = index == 6
          val fraction = if (max > 0L) (value.toFloat() / chartMax.toFloat()).coerceIn(0f, 1f) else 0f
          val animatedFraction by animateFloatAsState(
            targetValue = fraction,
            animationSpec = if (AppMotion.shouldReduceMotion()) snap() else AppMotion.Spatial.Expressive,
            label = "weeklyWatchBar$index",
          )

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            // Track & Fill bar
            Box(
              modifier =
                Modifier
                  .width(18.dp)
                  .height(96.dp)
                  .clip(CircleShape)
                  .background(trackColor),
              contentAlignment = Alignment.BottomCenter,
            ) {
              if (value > 0L) {
                Box(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .fillMaxHeight(animatedFraction.coerceAtLeast(0.12f))
                      .clip(CircleShape)
                      .background(
                        if (isToday) {
                          Brush.verticalGradient(
                            listOf(
                              MaterialTheme.colorScheme.tertiary,
                              MaterialTheme.colorScheme.primary,
                            ),
                          )
                        } else {
                          Brush.verticalGradient(
                            listOf(
                              primaryColor.copy(alpha = 0.85f),
                              primaryColor,
                            ),
                          )
                        },
                      ),
                )
              }
            }

            // Day label
            if (isToday) {
              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(20.dp),
              ) {
                val activeLocale = androidx.compose.ui.platform.LocalLocale.current.platformLocale
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    text = date.dayOfWeek.getDisplayName(TextStyle.NARROW, activeLocale),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
            } else {
              val activeLocale = androidx.compose.ui.platform.LocalLocale.current.platformLocale
              Box(
                modifier = Modifier.size(20.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = date.dayOfWeek.getDisplayName(TextStyle.NARROW, activeLocale),
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Medium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TopMediaLeaderboardBentoCard(
  topMedia: List<WatchMediaStats>,
  mediaFilter: Int,
  onFilterChange: (Int) -> Unit,
  bySessions: Boolean,
  onOrderChange: (Boolean) -> Unit,
) {
  BentoCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(36.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.RoundedFilled.Star,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            }
          }
          Text(
            text = stringResource(R.string.watch_stats_top_media),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      Text("Hidden files and folders are excluded from rankings.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      // A single connected horizontal selection control. Material handles selection color
      // transitions, while shared shape tokens handle logical RTL corners.
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppConnectedControlShapeTokens.spacing),
      ) {
        listOf(
          R.string.pref_all_sources,
          R.string.watch_stats_video,
          R.string.watch_stats_audio,
        ).forEachIndexed { index, labelRes ->
          FilterChip(
            colors = OndaliraControls.filterColors(),
            modifier = Modifier.weight(1f),
            selected = mediaFilter == index,
            onClick = { onFilterChange(index) },
            label = {
              Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                  text = stringResource(labelRes),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            },
            shape =
              rememberConnectedShape(
                index,
                3,
                ConnectedLayout.Horizontal,
                tokens = AppConnectedControlShapeTokens,
              ),
          )
        }
      }

      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppConnectedControlShapeTokens.spacing),
      ) {
        listOf("Play time", "Sessions").forEachIndexed { index, label ->
          FilterChip(
            colors = OndaliraControls.filterColors(),
            modifier = Modifier.weight(1f),
            selected = bySessions == (index == 1),
            onClick = { onOrderChange(index == 1) },
            label = {
              Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            },
            shape =
              rememberConnectedShape(
                index,
                2,
                ConnectedLayout.Horizontal,
                tokens = AppConnectedControlShapeTokens,
              ),
          )
        }
      }
      if (topMedia.isEmpty()) {
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(vertical = 12.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = stringResource(R.string.watch_stats_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        val maximum = topMedia.first().let { if (bySessions) it.sessions else it.seconds }.coerceAtLeast(1L)
        Column(verticalArrangement = Arrangement.spacedBy(AppConnectedShapeTokens.spacing)) {
          topMedia.forEachIndexed { index, media ->
            LeaderboardMediaRow(
              rank = index + 1,
              media = media,
              maximum = maximum, bySessions = bySessions,
              index = index,
              itemCount = topMedia.size,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun LeaderboardMediaRow(
  rank: Int,
  media: WatchMediaStats,
  maximum: Long,
  bySessions: Boolean,
  index: Int,
  itemCount: Int,
) {
  val colors = MaterialTheme.colorScheme
  val rankColor = if (rank == 1) colors.onPrimary else colors.onSecondaryContainer
  val rankContainerColor = if (rank == 1) colors.primary else colors.secondaryContainer

  Surface(
    shape = rememberConnectedShape(index, itemCount, ConnectedLayout.Vertical),
    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(8.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Rank Pill
      Surface(
        shape = MaterialTheme.shapes.small,
        color = rankContainerColor,
        contentColor = rankColor,
        modifier = Modifier.size(28.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = "$rank",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.ExtraBold,
          )
        }
      }

      // Recreate thumbnail state whenever the ranking order changes.
      androidx.compose.runtime.key(media.sourceUri, media.title) { WatchMediaArtwork(media) }

      // Title and Progress
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = media.title,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
        )

        Text(formatHumanDuration(media.seconds) + " · " + media.sessions + if (media.sessions == 1L) " session" else " sessions", style = MaterialTheme.typography.labelMedium,
          color = colors.onSurfaceVariant)
        // Mini relative progress bar
        val progress = ((if (bySessions) media.sessions else media.seconds).toFloat() / maximum.toFloat()).coerceIn(0f, 1f)
        LinearProgressIndicator(
          progress = { progress },
          modifier =
            Modifier
              .fillMaxWidth()
              .height(4.dp)
              .clip(CircleShape),
          color = if (rank == 1) colors.primary else colors.secondary,
          trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
      }


    }
  }
}

@Composable
private fun WatchMediaArtwork(media: WatchMediaStats) {
  val thumbnailRepository = koinInject<ThumbnailRepository>()
  val density = LocalDensity.current
  val isAudio = media.isAudio
  val widthPx = with(density) { (if (isAudio) 48.dp else 68.dp).roundToPx() }
  val heightPx = with(density) { 48.dp.roundToPx() }

  val generatedThumbnail by
    produceState<Bitmap?>(
      initialValue = null,
      media.sourceUri,
      media.title,
      media.isAudio,
      media.artworkUri,
      widthPx,
      heightPx,
    ) {
      value = null
      if (!media.artworkUri.isNullOrBlank()) return@produceState
      val video =
        withContext(Dispatchers.IO) {
          resolveWatchStatsVideo(media)
        } ?: return@produceState
      value = thumbnailRepository.getThumbnail(video, widthPx, heightPx)
    }

  Box(
    modifier =
      Modifier
        .size(width = if (isAudio) 48.dp else 68.dp, height = 48.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(OndaliraSurface.wellColor()),
    contentAlignment = Alignment.Center,
  ) {
    when {
      !media.artworkUri.isNullOrBlank() -> {
        RemoteImage(
          url = media.artworkUri,
          contentDescription = null,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
        )
      }

      generatedThumbnail != null -> {
        Image(
          bitmap = generatedThumbnail!!.asImageBitmap(),
          contentDescription = null,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
        )
      }

      else -> {
        Icon(
          imageVector =
            if (media.isAudio) {
              Icons.RoundedFilled.Audiotrack
            } else {
              Icons.RoundedFilled.PlayArrow
            },
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(24.dp),
        )
      }
    }
  }
}

private fun resolveWatchStatsVideo(
  media: WatchMediaStats,
): Video? {
  val source =
    media.sourceUri
      ?.takeIf(String::isNotBlank)
      ?: return null

  val parsed = runCatching { Uri.parse(source) }.getOrNull()
  val uri =
    if (parsed == null || parsed.scheme.isNullOrBlank()) {
      Uri.fromFile(File(source))
    } else {
      parsed
    }

  return Video(
    id = source.hashCode().toLong(),
    title = media.title,
    displayName = media.title,
    path = source,
    uri = uri,
    duration = 0L,
    durationFormatted = "",
    size = 0L,
    sizeFormatted = "",
    dateModified = 0L,
    dateAdded = 0L,
    mimeType = if (media.isAudio) "audio/*" else "video/*",
    bucketId = "",
    bucketDisplayName = "",
    width = 0,
    height = 0,
    fps = 0f,
    resolution = "",
    isAudio = media.isAudio,
  )
}

private fun formatHumanDuration(seconds: Long): String {
  if (seconds <= 0L) return "0m"
  val hours = seconds / 3600
  val minutes = (seconds % 3600) / 60
  val remainingSeconds = seconds % 60

  return when {
    hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
    hours > 0 -> "${hours}h"
    minutes > 0 -> "${minutes}m"
    else -> "${remainingSeconds}s"
  }
}
