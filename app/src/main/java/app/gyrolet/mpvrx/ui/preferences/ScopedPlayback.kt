// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import app.gyrolet.mpvrx.preferences.MpvConfigOverridePolicy
import app.gyrolet.mpvrx.ui.player.PlaybackIdentity
import app.gyrolet.mpvrx.ui.player.PlaybackItem
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.utils.history.HiddenPath
import java.io.File
import kotlinx.serialization.json.Json

/** Device-local keys contain only a digest. MPV drops file-local options when it closes the item. */
internal object ScopedPlayback {
  fun keys(item: PlaybackItem): List<Pair<String, String>> = buildList {
    if (item.stableId.isBlank() || item.audiobook != null) return@buildList
    add("File" to "file." + PlaybackIdentity.forUri(item.stableId))
    val path = if (item.originalUri.startsWith("file:")) HiddenPath.fileUriToPath(item.originalUri) else item.originalUri
    if (path.startsWith('/')) File(path).parent?.takeUnless { it == "/" }?.let {
      add("Folder" to "folder." + PlaybackIdentity.forLocalPath(it))
    }
  }

  fun resolve(context: Context, item: PlaybackItem): Pair<String, PlaybackProfileSnapshot>? {
    val prefs = context.getSharedPreferences("ondalira_scoped_playback", Context.MODE_PRIVATE)
    return keys(item).firstNotNullOfOrNull { (scope, key) ->
      prefs.getString(key, null)?.let {
        runCatching { scope to Json.decodeFromString(PlaybackProfileSnapshot.serializer(), it) }.getOrNull()
      }
    }
  }

  fun apply(context: Context, item: PlaybackItem, generation: Long) {
    if (UserProfileStore.getActive(context).historyFree) return
    val profile = resolve(context, item)?.second ?: return
    fun option(name: String, value: String) {
      if (!MpvConfigOverridePolicy.isOwnedByMpvConf(name)) {
        PlaybackSession.commandForGeneration(generation, "set", "file-local-options/$name", value)
      }
    }
    if (profile.defaultSpeed in .25f..4f) option("speed", profile.defaultSpeed.toString())
    if (profile.subScale in .25f..5f) option("sub-scale", profile.subScale.toString())
    option("sub-bold", if (profile.subBold) "yes" else "no")
    option("sub-border-size", profile.subBorderSize.coerceIn(0, 20).toString())
    option("audio-pitch-correction", if (profile.pitchCorrection) "yes" else "no")
  }
}
