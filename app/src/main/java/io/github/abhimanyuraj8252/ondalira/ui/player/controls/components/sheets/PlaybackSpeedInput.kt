// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.sheets

import java.util.Locale

/** mpv's `speed` property accepts 0.01–100; nothing narrower is imposed by the UI. */
internal const val MPV_MIN_SPEED = 0.01f
internal const val MPV_MAX_SPEED = 100f

internal sealed interface CustomSpeedResult {
  /** [clamped] is true when the typed value was outside mpv's range and [speed] is the nearest safe value. */
  data class Valid(val speed: Float, val clamped: Boolean) : CustomSpeedResult

  data object Invalid : CustomSpeedResult
}

/**
 * Parses a user-typed playback speed with full decimal precision (e.g. `2.0523`,
 * `2,0523`, `1.5x`). Empty, non-numeric, zero, negative, NaN and infinite input is
 * [CustomSpeedResult.Invalid]; finite values beyond mpv's range clamp to it instead
 * of being rejected, so the caller can tell the user what was actually applied.
 */
internal fun parseCustomSpeed(raw: String): CustomSpeedResult {
  var text = raw.trim()
  if (text.endsWith('x') || text.endsWith('X')) text = text.dropLast(1).trim()
  if (text.isEmpty()) return CustomSpeedResult.Invalid
  // Locale decimal comma: when both separators appear, the last one is the decimal
  // separator and the other is a grouping separator ("1.234,5" / "1,234.5").
  val lastDot = text.lastIndexOf('.')
  val lastComma = text.lastIndexOf(',')
  text =
    when {
      lastDot >= 0 && lastComma >= 0 ->
        if (lastComma > lastDot) {
          text.replace(".", "").replace(',', '.')
        } else {
          text.replace(",", "")
        }
      lastComma >= 0 -> text.replace(',', '.')
      else -> text
    }
  val value = text.toDoubleOrNull() ?: return CustomSpeedResult.Invalid
  if (!value.isFinite() || value <= 0.0) return CustomSpeedResult.Invalid
  val clamped = value < MPV_MIN_SPEED || value > MPV_MAX_SPEED
  return CustomSpeedResult.Valid(
    speed = value.toFloat().coerceIn(MPV_MIN_SPEED, MPV_MAX_SPEED),
    clamped = clamped,
  )
}

/** `2.0523`, `1.5`, `1` — precise value without trailing-zero noise. */
internal fun formatSpeedValue(speed: Float): String {
  if (!speed.isFinite()) return "1"
  val formatted = String.format(Locale.US, "%.6f", speed)
  return formatted.trimEnd('0').trimEnd('.').ifEmpty { "0" }
}
