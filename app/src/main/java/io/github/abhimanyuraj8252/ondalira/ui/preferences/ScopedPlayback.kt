// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import android.os.Build
import io.github.abhimanyuraj8252.ondalira.preferences.MpvConfigOverridePolicy
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackIdentity
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackItem
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackSession
import io.github.abhimanyuraj8252.ondalira.utils.history.HiddenPath
import java.io.File
import kotlinx.serialization.json.Json

internal data class ScopedResolution(
  val scope: String,
  val profile: PlaybackProfileSnapshot,
  val appliedOptions: List<String> = emptyList(),
  val skippedMpvConfOptions: List<String> = emptyList(),
)

/**
 * Device-local keys contain only a digest. MPV drops file-local options when it closes the item.
 * Precedence order (highest wins): File > Folder > Device > Global.
 */
internal object ScopedPlayback {
  fun deviceKey(model: String = Build.MODEL.orEmpty()): String {
    val safe = model.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "default" }
    return "device.$safe"
  }

  fun keysForPaths(
    stableId: String,
    originalUri: String,
    isAudiobook: Boolean = false,
    deviceModel: String = Build.MODEL.orEmpty(),
  ): List<Pair<String, String>> = buildList {
    if (!isAudiobook && stableId.isNotBlank()) {
      add("File" to "file." + PlaybackIdentity.forUri(stableId))
      val path = if (originalUri.startsWith("file:")) HiddenPath.fileUriToPath(originalUri) else originalUri
      if (path.startsWith('/')) {
        File(path).parent?.takeUnless { it == "/" }?.let {
          add("Folder" to "folder." + PlaybackIdentity.forLocalPath(it))
        }
      }
    }
    add("Device" to deviceKey(deviceModel))
  }

  fun keys(item: PlaybackItem): List<Pair<String, String>> =
    keysForPaths(item.stableId, item.originalUri, item.audiobook != null)

  /** Pure precedence resolver for File > Folder > Device > Global testing. */
  fun resolveFromLookup(
    orderedKeys: List<Pair<String, String>>,
    lookup: (String) -> String?,
  ): Pair<String, PlaybackProfileSnapshot>? =
    orderedKeys.firstNotNullOfOrNull { (scope, key) ->
      lookup(key)?.let {
        runCatching { scope to Json.decodeFromString(PlaybackProfileSnapshot.serializer(), it) }.getOrNull()
      }
    }

  fun resolve(context: Context, item: PlaybackItem): Pair<String, PlaybackProfileSnapshot>? {
    val prefs = context.getSharedPreferences("ondalira_scoped_playback", Context.MODE_PRIVATE)
    return resolveFromLookup(keys(item)) { key -> prefs.getString(key, null) }
  }

  fun inspectEffective(context: Context, item: PlaybackItem): ScopedResolution? {
    val (scope, profile) = resolve(context, item) ?: return null
    val candidates = buildOptionMap(profile)
    val applied = mutableListOf<String>()
    val skipped = mutableListOf<String>()
    candidates.keys.forEach { name ->
      if (MpvConfigOverridePolicy.isOwnedByMpvConf(name)) skipped += name else applied += name
    }
    return ScopedResolution(scope, profile, applied, skipped)
  }

  internal fun buildOptionMap(profile: PlaybackProfileSnapshot): Map<String, String> =
    linkedMapOf<String, String>().apply {
      if (profile.defaultSpeed in .25f..4f) put("speed", profile.defaultSpeed.toString())
      if (profile.subScale in .25f..5f) put("sub-scale", profile.subScale.toString())
      put("sub-bold", if (profile.subBold) "yes" else "no")
      put("sub-border-size", profile.subBorderSize.coerceIn(0, 20).toString())
      put("audio-pitch-correction", if (profile.pitchCorrection) "yes" else "no")
      // Expanded renderer, decoder, seeking, and audio overrides (T-16)
      put("hwdec", if (profile.hwDecoding) "auto-safe" else "no")
      put("vo", if (profile.gpuNext) "gpu-next" else "gpu")
      put("deband", if (profile.debanding != "None") "yes" else "no")
      put("profile", profile.mpvProfile)
      put("target-colorspace-hint", if (profile.hdrScreenOutput) "yes" else "no")
      put("hr-seek", if (profile.preciseSeeking) "yes" else "no")
      put("volume-max", (100 + profile.volumeBoostCap.coerceIn(0, 200)).toString())
      val filters = buildList {
        if (profile.volumeNormalization) add("dynaudnorm")
        if (profile.drcEnabled) add("acompressor")
        if (profile.skipSilence) add("silenceremove=stop_periods=-1:stop_duration=0.45:stop_threshold=-40dB")
      }
      if (filters.isNotEmpty()) put("af", filters.joinToString(","))
    }

  fun apply(context: Context, item: PlaybackItem, generation: Long) {
    if (UserProfileStore.getActive(context).historyFree) return
    val profile = resolve(context, item)?.second ?: return
    buildOptionMap(profile).forEach { (name, value) ->
      if (!MpvConfigOverridePolicy.isOwnedByMpvConf(name)) {
        PlaybackSession.commandForGeneration(generation, "set", "file-local-options/$name", value)
      }
    }
  }
}
