// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.preferences.AudioPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.PlayerPreferences
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.panels.SubtitlesBorderStyle
import io.github.abhimanyuraj8252.ondalira.preferences.SubtitlesPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.SwitchPreference
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

@Serializable
object OfflineAccessibilityScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val audio = koinInject<AudioPreferences>()
    val player = koinInject<PlayerPreferences>()
    val subtitles = koinInject<SubtitlesPreferences>()
    val prefs = remember { context.getSharedPreferences("ondalira_accessibility", Context.MODE_PRIVATE) }

    val volumeNormalization by audio.volumeNormalization.collectAsState()
    val drcEnabled by audio.drcEnabled.collectAsState()
    val skipSilence by audio.skipSilence.collectAsState()
    val swapSides by player.swapVolumeAndBrightness.collectAsState()
    val preciseSeeking by player.usePreciseSeeking.collectAsState()
    val swipeSensitivity by player.horizontalSwipeSensitivity.collectAsState()
    var preferAudioDesc by remember { mutableStateOf(prefs.getBoolean("prefer_audio_description", false)) }
    var highContrastActive by remember { mutableStateOf(prefs.getBoolean("high_contrast_captions", false)) }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = "Offline Accessibility",
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        val cs = MaterialTheme.colorScheme
        LazyColumn(
          contentPadding = settingsContentPadding(),
          modifier = Modifier.fillMaxSize().settingsScaffoldPadding(padding),
        ) {
          item {
            ToolHero(
              icon = Icons.RoundedFilled.Visibility,
              title = "Accessibility Tools",
              summary = "High-contrast captions, clearer dialogue and handedness controls, all offline.",
              category = "Media · Access",
              accentKey = "accessibility captions",
              modifier = Modifier.padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
              stats = listOf(if (highContrastActive) "High-contrast on" else "Standard captions"),
            )
          }
          item {
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = OndaliraSurface.cardColor(),
              border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.42f)),
              modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
            ) {
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ASSISTIVE PRESET", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = cs.primary)
                Text("High-Contrast Captions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                  "One tap sets bold white subtitles with a solid dark background box and heavy border for outdoor & low-vision clarity.",
                  style = MaterialTheme.typography.bodySmall,
                  color = cs.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  Button(
                    onClick = {
                      subtitles.bold.set(true)
                      subtitles.textColor.set(Color.White.toArgb())
                      subtitles.backgroundColor.set(Color(0xE6000000).toArgb())
                      subtitles.borderSize.set(4)
                      subtitles.borderStyle.set(SubtitlesBorderStyle.OpaqueBox)
                      subtitles.subScale.set(1.2f)
                      highContrastActive = true
                      prefs.edit().putBoolean("high_contrast_captions", true).apply()
                      AppToast.makeText(context, "High-contrast captions enabled", AppToast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f),
                  ) { Text(if (highContrastActive) "Re-apply" else "Enable") }
                  OutlinedButton(
                    onClick = {
                      subtitles.bold.set(false)
                      subtitles.backgroundColor.set(Color.Transparent.toArgb())
                      subtitles.borderSize.set(3)
                      subtitles.borderStyle.set(SubtitlesBorderStyle.OutlineAndShadow)
                      subtitles.subScale.set(1f)
                      highContrastActive = false
                      prefs.edit().putBoolean("high_contrast_captions", false).apply()
                      AppToast.makeText(context, "Captions reset to standard", AppToast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f),
                  ) { Text("Standard") }
                }
              }
            }
          }

          item { PreferenceSectionHeader(title = "Audio & Dialogue", position = PreferenceSectionPosition.First) }

          item {
            PreferenceCard {
              SwitchPreference(
                value = volumeNormalization,
                onValueChange = { audio.volumeNormalization.set(it) },
                title = { Text("Dialogue Normalization") },
                summary = { Text("Levels quiet dialogue and loud explosions automatically") },
              )
              SwitchPreference(
                value = drcEnabled,
                onValueChange = { audio.drcEnabled.set(it) },
                title = { Text("Dynamic Range Compression") },
                summary = { Text("Boosts soft speech on phone speakers & headphones") },
              )
              SwitchPreference(
                value = skipSilence,
                onValueChange = { audio.skipSilence.set(it) },
                title = { Text("Skip Silence") },
                summary = { Text("Automatically trims long pauses in lectures and audiobooks") },
              )
              SwitchPreference(
                value = preferAudioDesc,
                onValueChange = {
                  preferAudioDesc = it
                  prefs.edit().putBoolean("prefer_audio_description", it).apply()
                },
                title = { Text("Prefer Audio Description") },
                summary = { Text("Marks accessibility preference for narration tracks") },
              )
            }
          }

          item { PreferenceSectionHeader(title = "Gestures & Handedness", position = PreferenceSectionPosition.Middle) }

          item {
            PreferenceCard {
              SwitchPreference(
                value = swapSides,
                onValueChange = { player.swapVolumeAndBrightness.set(it) },
                title = { Text("Swap Volume & Brightness Sides") },
                summary = { Text("Moves volume control for left- or right-handed use") },
              )
              SwitchPreference(
                value = preciseSeeking,
                onValueChange = { player.usePreciseSeeking.set(it) },
                title = { Text("Precise Seeking") },
                summary = { Text("Accurate frame-level jumps instead of coarse keyframes") },
              )
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  "Horizontal Seek Sensitivity: ${"%.2f".format(swipeSensitivity)}",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                )
                Text("Lower values give slower, steadier seeking for precise control.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                @Suppress("DEPRECATION")
                Slider(
                  value = swipeSensitivity.coerceIn(0.01f, 0.2f),
                  onValueChange = { player.horizontalSwipeSensitivity.set(it) },
                  valueRange = 0.01f..0.2f,
                )
              }
            }
          }

          item { PreferenceSectionHeader(title = "Screen-Reader & Keyboard Guide", position = PreferenceSectionPosition.Last) }

          item {
            PreferenceCard {
              GuideRow("Library A–Z", "Tap A–Z to sort, switch List/Grid, and toggle hidden or .nomedia filters.")
              GuideRow("Player Lock", "Use the bottom controls drawer handle (luminous edge pill) when controls hide.")
              GuideRow("Intro / Outro Skip", "Skip button always remains visible while an OP/ED is active, even in Auto mode.")
              GuideRow("Keyboard / D-Pad", "Arrow keys navigate focus; Space/Enter plays or pauses; Back exits overlays first.")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun GuideRow(title: String, detail: String) {
  Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}
