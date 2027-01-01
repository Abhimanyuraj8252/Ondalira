// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.preferences.AudioPreferences
import io.github.abhimanyuraj8252.ondalira.ui.player.Debanding
import io.github.abhimanyuraj8252.ondalira.preferences.DecoderPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.PlayerPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.SubtitlesPreferences
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

@Serializable
data class PlaybackProfileSnapshot(
  val id: String,
  val label: String,
  val summary: String,
  val mpvProfile: String,
  val hwDecoding: Boolean,
  val gpuNext: Boolean,
  val debanding: String,
  val anime4kEnabled: Boolean,
  val anime4kMode: String,
  val hdrScreenOutput: Boolean,
  val pitchCorrection: Boolean,
  val volumeNormalization: Boolean,
  val drcEnabled: Boolean,
  val skipSilence: Boolean,
  val volumeBoostCap: Int,
  val defaultSpeed: Float,
  val preciseSeeking: Boolean,
  val subScale: Float,
  val subBold: Boolean,
  val subBorderSize: Int,
)

internal object PlaybackProfilePresets {
  const val PREFS_NAME = "ondalira_playback_profiles"
  const val KEY_ACTIVE = "active_profile_id"
  const val KEY_CUSTOM = "custom_profile_json"

  val builtin: List<PlaybackProfileSnapshot> =
    listOf(
      PlaybackProfileSnapshot(
        id = "balanced",
        label = "Balanced",
        summary = "Smooth hardware decoding with clean audio & default subtitles.",
        mpvProfile = "fast",
        hwDecoding = true,
        gpuNext = false,
        debanding = Debanding.None.name,
        anime4kEnabled = false,
        anime4kMode = "OFF",
        hdrScreenOutput = false,
        pitchCorrection = true,
        volumeNormalization = false,
        drcEnabled = false,
        skipSilence = false,
        volumeBoostCap = 30,
        defaultSpeed = 1f,
        preciseSeeking = false,
        subScale = 1f,
        subBold = false,
        subBorderSize = 3,
      ),
      PlaybackProfileSnapshot(
        id = "cinema",
        label = "Cinema",
        summary = "High-quality rendering, debanding, HDR output & normalized audio.",
        mpvProfile = "high-quality",
        hwDecoding = true,
        gpuNext = true,
        debanding = Debanding.CPU.name,
        anime4kEnabled = false,
        anime4kMode = "OFF",
        hdrScreenOutput = true,
        pitchCorrection = true,
        volumeNormalization = true,
        drcEnabled = true,
        skipSilence = false,
        volumeBoostCap = 30,
        defaultSpeed = 1f,
        preciseSeeking = true,
        subScale = 0.95f,
        subBold = false,
        subBorderSize = 2,
      ),
      PlaybackProfileSnapshot(
        id = "anime",
        label = "Anime",
        summary = "Anime4K Mode A upscaling, debanding & crisp bold subtitles.",
        mpvProfile = "high-quality",
        hwDecoding = true,
        gpuNext = true,
        debanding = Debanding.CPU.name,
        anime4kEnabled = true,
        anime4kMode = "A",
        hdrScreenOutput = false,
        pitchCorrection = true,
        volumeNormalization = false,
        drcEnabled = false,
        skipSilence = false,
        volumeBoostCap = 30,
        defaultSpeed = 1f,
        preciseSeeking = false,
        subScale = 1.05f,
        subBold = true,
        subBorderSize = 3,
      ),
      PlaybackProfileSnapshot(
        id = "speech",
        label = "Speech / Lectures",
        summary = "Skip silence, louder normalized voice, 1.25× speed & larger subs.",
        mpvProfile = "fast",
        hwDecoding = true,
        gpuNext = false,
        debanding = Debanding.None.name,
        anime4kEnabled = false,
        anime4kMode = "OFF",
        hdrScreenOutput = false,
        pitchCorrection = true,
        volumeNormalization = true,
        drcEnabled = true,
        skipSilence = true,
        volumeBoostCap = 60,
        defaultSpeed = 1.25f,
        preciseSeeking = true,
        subScale = 1.15f,
        subBold = true,
        subBorderSize = 4,
      ),
      PlaybackProfileSnapshot(
        id = "battery",
        label = "Battery Saver",
        summary = "Fastest decode path, no shaders, no debanding, low GPU load.",
        mpvProfile = "fast",
        hwDecoding = true,
        gpuNext = false,
        debanding = Debanding.None.name,
        anime4kEnabled = false,
        anime4kMode = "OFF",
        hdrScreenOutput = false,
        pitchCorrection = true,
        volumeNormalization = false,
        drcEnabled = false,
        skipSilence = false,
        volumeBoostCap = 20,
        defaultSpeed = 1f,
        preciseSeeking = false,
        subScale = 1f,
        subBold = false,
        subBorderSize = 2,
      ),
    )

  fun snapshotFrom(
    decoder: DecoderPreferences,
    audio: AudioPreferences,
    player: PlayerPreferences,
    subtitles: SubtitlesPreferences,
  ): PlaybackProfileSnapshot =
    PlaybackProfileSnapshot(
      id = "custom",
      label = "Custom",
      summary = "Saved snapshot of your current playback preferences.",
      mpvProfile = decoder.profile.get(),
      hwDecoding = decoder.tryHWDecoding.get(),
      gpuNext = decoder.gpuNext.get(),
      debanding = decoder.debanding.get().name,
      anime4kEnabled = decoder.enableAnime4K.get(),
      anime4kMode = decoder.anime4kMode.get(),
      hdrScreenOutput = decoder.hdrScreenOutput.get(),
      pitchCorrection = audio.audioPitchCorrection.get(),
      volumeNormalization = audio.volumeNormalization.get(),
      drcEnabled = audio.drcEnabled.get(),
      skipSilence = audio.skipSilence.get(),
      volumeBoostCap = audio.volumeBoostCap.get(),
      defaultSpeed = player.defaultSpeed.get(),
      preciseSeeking = player.usePreciseSeeking.get(),
      subScale = subtitles.subScale.get(),
      subBold = subtitles.bold.get(),
      subBorderSize = subtitles.borderSize.get(),
    )

  fun apply(
    profile: PlaybackProfileSnapshot,
    decoder: DecoderPreferences,
    audio: AudioPreferences,
    player: PlayerPreferences,
    subtitles: SubtitlesPreferences,
  ) {
    decoder.profile.set(profile.mpvProfile)
    decoder.tryHWDecoding.set(profile.hwDecoding)
    decoder.gpuNext.set(profile.gpuNext)
    runCatching { Debanding.valueOf(profile.debanding) }.getOrNull()?.let { decoder.debanding.set(it) }
    decoder.enableAnime4K.set(profile.anime4kEnabled)
    decoder.anime4kMode.set(profile.anime4kMode)
    decoder.hdrScreenOutput.set(profile.hdrScreenOutput)
    audio.audioPitchCorrection.set(profile.pitchCorrection)
    audio.volumeNormalization.set(profile.volumeNormalization)
    audio.drcEnabled.set(profile.drcEnabled)
    audio.skipSilence.set(profile.skipSilence)
    audio.volumeBoostCap.set(profile.volumeBoostCap)
    player.defaultSpeed.set(profile.defaultSpeed)
    player.usePreciseSeeking.set(profile.preciseSeeking)
    subtitles.subScale.set(profile.subScale)
    subtitles.bold.set(profile.subBold)
    subtitles.borderSize.set(profile.subBorderSize)
  }
}

@Serializable
object PlaybackProfilesScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val decoder = koinInject<DecoderPreferences>()
    val audio = koinInject<AudioPreferences>()
    val player = koinInject<PlayerPreferences>()
    val subtitles = koinInject<SubtitlesPreferences>()
    val json = koinInject<Json>()
    val prefs = remember { context.getSharedPreferences(PlaybackProfilePresets.PREFS_NAME, Context.MODE_PRIVATE) }

    var revision by remember { mutableIntStateOf(0) }
    var activeId by remember { mutableStateOf(prefs.getString(PlaybackProfilePresets.KEY_ACTIVE, "balanced") ?: "balanced") }
    val customProfile =
      remember(revision) {
        prefs.getString(PlaybackProfilePresets.KEY_CUSTOM, null)?.let { raw ->
          runCatching { json.decodeFromString(PlaybackProfileSnapshot.serializer(), raw) }.getOrNull()
        }
      }
    val allProfiles =
      remember(customProfile) {
        buildList {
          addAll(PlaybackProfilePresets.builtin)
          if (customProfile != null) add(customProfile)
        }
      }
    val liveSnapshot =
      remember(revision) {
        PlaybackProfilePresets.snapshotFrom(decoder, audio, player, subtitles)
      }
    val session by io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackSession.state.collectAsState()
    val scopePrefs = remember { context.getSharedPreferences("ondalira_scoped_playback", android.content.Context.MODE_PRIVATE) }
    val activeLabel = allProfiles.firstOrNull { it.id == activeId }?.label ?: "Balanced"

    fun applyProfile(profile: PlaybackProfileSnapshot) {
      PlaybackProfilePresets.apply(profile, decoder, audio, player, subtitles)
      prefs.edit().putString(PlaybackProfilePresets.KEY_ACTIVE, profile.id).apply()
      activeId = profile.id
      revision++
      AppToast.makeText(context, "Applied ${profile.label} profile", AppToast.LENGTH_SHORT).show()
    }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_title_playback_profiles),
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
              icon = Icons.RoundedFilled.Tune,
              title = "Playback Profiles",
              summary = "One tap swaps decoder, audio and subtitle setup — Cinema, Anime, Speech or your own.",
              category = "Media · Playback",
              accentKey = "playback video",
              modifier = Modifier.padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
              stats = listOf("Active: $activeLabel", "${allProfiles.size} profiles"),
            )
          }
          item {
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = OndaliraSurface.cardColor(),
              border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
            ) {
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                  text = "ACTIVE PROFILE",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.ExtraBold,
                  color = cs.primary,
                )
                Text(
                  text = activeLabel,
                  style = MaterialTheme.typography.headlineSmall,
                  fontWeight = FontWeight.Bold,
                  color = cs.onSurface,
                )
                Text(
                  text = "Applies decoder, shader, audio, subtitle and speed presets in one tap without touching your media files.",
                  style = MaterialTheme.typography.bodySmall,
                  color = cs.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                  Button(
                    onClick = {
                      val saved = PlaybackProfilePresets.snapshotFrom(decoder, audio, player, subtitles)
                      prefs
                        .edit()
                        .putString(PlaybackProfilePresets.KEY_CUSTOM, json.encodeToString(PlaybackProfileSnapshot.serializer(), saved))
                        .putString(PlaybackProfilePresets.KEY_ACTIVE, "custom")
                        .apply()
                      activeId = "custom"
                      revision++
                      AppToast.makeText(context, "Saved current settings as Custom profile", AppToast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f),
                  ) {
                    Text("Save Custom", maxLines = 2, overflow = TextOverflow.Ellipsis)
                  }
                  OutlinedButton(
                    onClick = { applyProfile(PlaybackProfilePresets.builtin.first()) },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f),
                  ) {
                    Text("Reset", maxLines = 2, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }
          }

          session.currentItem?.takeUnless { UserProfileStore.getActive(context).historyFree }?.let { media ->
            val keys = ScopedPlayback.keys(media)
            if (keys.isNotEmpty()) item {
              val inspection = remember(media, revision) { ScopedPlayback.inspectEffective(context, media) }
              Column(
                Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  "Effective source · " + (inspection?.let { "${it.scope} (${it.profile.label})" } ?: "Global ($activeLabel)"),
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  "Precedence: File > Folder > Device > Global. Overrides decoder, renderer, audio filters, seeking, speed, and subtitles. Options owned by mpv.conf stay untouched.",
                  style = MaterialTheme.typography.bodySmall,
                )
                if (inspection != null && inspection.skippedMpvConfOptions.isNotEmpty()) {
                  Text(
                    "Controlled by mpv.conf: ${inspection.skippedMpvConfOptions.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                  )
                }
                keys.forEach { (scope, key) ->
                  var expanded by remember(media, key) { mutableStateOf(false) }
                  androidx.compose.foundation.layout.Box {
                    OutlinedButton(shape = RoundedCornerShape(50), onClick = { expanded = true }) { Text("Choose $scope preset") }
                    androidx.compose.material3.DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                      allProfiles.forEach { preset ->
                        androidx.compose.material3.DropdownMenuItem(text = { Text(preset.label) }, onClick = {
                          scopePrefs.edit().putString(key, json.encodeToString(PlaybackProfileSnapshot.serializer(), preset)).apply()
                          revision++
                          expanded = false
                        })
                      }
                      androidx.compose.material3.DropdownMenuItem(text = { Text("Reset $scope") }, onClick = {
                        scopePrefs.edit().remove(key).apply()
                        revision++
                        expanded = false
                      })
                    }
                  }
                }
              }
            }
          }

          item { PreferenceSectionHeader(title = "Presets", position = PreferenceSectionPosition.First) }

          item {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              allProfiles.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                  row.forEach { profile ->
                    val selected = profile.id == activeId
                    ProfilePresetCard(
                      profile = profile,
                      icon = presetIconFor(profile.id),
                      selected = selected,
                      onClick = { applyProfile(profile) },
                      modifier = Modifier.weight(1f),
                    )
                  }
                  if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
              }
            }
          }

          item { PreferenceSectionHeader(title = "Effective Live Values", position = PreferenceSectionPosition.Last) }

          item {
            PreferenceCard {
              EffectiveValueRow("mpv Profile", liveSnapshot.mpvProfile)
              EffectiveValueRow("Hardware Decoding", if (liveSnapshot.hwDecoding) "Enabled" else "Software")
              EffectiveValueRow("gpu-next / HDR", "${if (liveSnapshot.gpuNext) "On" else "Off"} · HDR ${if (liveSnapshot.hdrScreenOutput) "On" else "Off"}")
              EffectiveValueRow("Debanding / Anime4K", "${liveSnapshot.debanding} · ${if (liveSnapshot.anime4kEnabled) liveSnapshot.anime4kMode else "Off"}")
              EffectiveValueRow("Audio Voice", "Normalize ${if (liveSnapshot.volumeNormalization) "On" else "Off"} · Skip silence ${if (liveSnapshot.skipSilence) "On" else "Off"}")
              EffectiveValueRow("Default Speed", "${liveSnapshot.defaultSpeed}× · Boost cap ${liveSnapshot.volumeBoostCap}%")
              EffectiveValueRow("Subtitles", "Scale ${liveSnapshot.subScale}× · ${if (liveSnapshot.subBold) "Bold" else "Regular"} · Border ${liveSnapshot.subBorderSize}")
            }
          }
        }
      }
    }
  }
}

private fun presetIconFor(id: String): AppIcon =
  when (id) {
    "cinema" -> Icons.RoundedFilled.Slideshow
    "anime" -> Icons.RoundedFilled.AutoAwesome
    "speech" -> Icons.RoundedFilled.Audiotrack
    "battery" -> Icons.RoundedFilled.Memory
    "custom" -> Icons.RoundedFilled.Star
    else -> Icons.RoundedFilled.Tune
  }

@Composable
private fun ProfilePresetCard(
  profile: PlaybackProfileSnapshot,
  icon: AppIcon,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val cs = MaterialTheme.colorScheme
  val shape = RoundedCornerShape(18.dp)
  Surface(
    modifier = modifier.clip(shape).clickable(onClick = onClick),
    shape = shape,
    color = if (selected) cs.primaryContainer.copy(alpha = 0.6f) else cs.surfaceContainer,
    border = BorderStroke(1.dp, if (selected) cs.primary.copy(alpha = 0.55f) else cs.outlineVariant.copy(alpha = 0.45f)),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = RoundedCornerShape(12.dp), color = if (selected) cs.primaryContainer else cs.secondaryContainer) {
          Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = if (selected) cs.onPrimaryContainer else cs.onSecondaryContainer)
          }
        }
        if (selected) {
          Surface(shape = CircleShape, color = cs.onPrimaryContainer) {
            Box(modifier = Modifier.size(22.dp), contentAlignment = Alignment.Center) {
              Icon(Icons.RoundedFilled.Check, null, Modifier.size(14.dp), tint = cs.primaryContainer)
            }
          }
        }
      }
      Text(profile.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(
        profile.summary,
        style = MaterialTheme.typography.bodySmall,
        color = if (selected) cs.onPrimaryContainer.copy(alpha = 0.85f) else cs.onSurfaceVariant,
        maxLines = 2,
        minLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun EffectiveValueRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    Spacer(Modifier.width(12.dp))
    Text(
      value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      textAlign = androidx.compose.ui.text.style.TextAlign.End,
      modifier = Modifier.weight(1f),
    )
  }
}
