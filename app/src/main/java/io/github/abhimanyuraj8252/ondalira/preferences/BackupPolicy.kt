// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.preferences

internal object BackupPolicy {
  const val APPEARANCE = 1
  const val PLAYBACK = 2
  const val LIBRARY = 4
  const val OTHER = 8
  const val SERVERS = 16
  const val DEFAULT = APPEARANCE or PLAYBACK or LIBRARY or OTHER
  private val sensitive = Regex(
    "secure_folder|password|passwd|auth_token|token|secret|cookie|api_?key|credential|authorization|private_key|session_id|script|mpv_conf|input_conf",
    RegexOption.IGNORE_CASE,
  )

  fun allows(key: String, selection: Int = DEFAULT): Boolean {
    if (sensitive.containsMatchIn(key)) return false
    val group = when {
      listOf("theme", "color", "appearance", "wallpaper", "font", "amoled", "dark_mode").any { it in key } -> APPEARANCE
      listOf("player", "playback", "audio", "subtitle", "sub_", "gesture", "seek", "decoder", "speed", "volume").any { it in key } -> PLAYBACK
      listOf("folder", "sort", "library", "hidden", "pinned", "browser", "watched", "new_label", "clear_new").any { it in key } -> LIBRARY
      else -> OTHER
    }
    return group and selection != 0
  }

  fun schema(raw: String?, latest: Int): Int {
    val version = if (raw == null) 1 else requireNotNull(raw.trim().toIntOrNull())
    require(version in 1..latest) { "Unsupported backup version" }
    return version
  }
}
