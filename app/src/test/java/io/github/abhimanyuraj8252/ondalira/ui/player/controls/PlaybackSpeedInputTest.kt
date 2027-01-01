// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.player.controls

import io.github.abhimanyuraj8252.ondalira.preferences.PlayerButton
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.sheets.CustomSpeedResult
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.sheets.formatSpeedValue
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.sheets.parseCustomSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSpeedInputTest {
  private fun valid(raw: String): CustomSpeedResult.Valid {
    val result = parseCustomSpeed(raw)
    assertTrue("$raw should parse, was $result", result is CustomSpeedResult.Valid)
    return result as CustomSpeedResult.Valid
  }

  @Test
  fun preciseDecimalIsPreserved() {
    assertEquals(2.0523f, valid("2.0523").speed, 0.000001f)
    assertEquals(2.0523f, valid("2,0523").speed, 0.000001f)
    assertEquals(1.5f, valid(" 1.5x ").speed, 0.000001f)
    assertEquals(0.333333f, valid("0.333333").speed, 0.000001f)
  }

  @Test
  fun invalidInputNeverParses() {
    listOf("", " ", "abc", "0", "0.0", "-1.5", "NaN", "Infinity", "1e400", "1.2.3", "x")
      .forEach { assertEquals(it, CustomSpeedResult.Invalid, parseCustomSpeed(it)) }
  }

  @Test
  fun beyondMpvRangeClampsWithFlag() {
    assertEquals(100f, valid("9999").speed, 0f)
    assertTrue(valid("9999").clamped)
    assertEquals(0.01f, valid("0.0001").speed, 0f)
    assertTrue(valid("0.0001").clamped)
    assertTrue(!valid("4").clamped)
  }

  @Test
  fun formattingTrimsNoiseOnly() {
    assertEquals("2.0523", formatSpeedValue(2.0523f))
    assertEquals("1.5", formatSpeedValue(1.5f))
    assertEquals("1", formatSpeedValue(1f))
    assertEquals("0.25", formatSpeedValue(0.25f))
  }

  @Test
  fun legacyPortraitLayoutLiftsUpperButtonsWithoutLosingAny() {
    val parse = { csv: String, used: MutableSet<PlayerButton> ->
      csv.split(',').mapNotNull { name ->
        runCatching { PlayerButton.valueOf(name.trim()) }.getOrNull()
      }.filter { used.add(it) }
    }
    val stored = "SCREEN_ROTATION,SWITCH_PLAYER_LAYOUT,AUDIO_TRACK,SUBTITLES," +
      "PLAYBACK_SPEED,BACKGROUND_PLAYBACK,LOCK_CONTROLS,MEDIA_INFO,MORE_OPTIONS"
    val (top, bottom) = PortraitControlLayout.resolve(null, stored, parse)
    assertEquals(PortraitControlLayout.defaultTop, top)
    assertEquals(PortraitControlLayout.defaultBottom, bottom)

    // Explicit upper row is honoured exactly; duplicates never render twice.
    val (explicitTop, explicitBottom) =
      PortraitControlLayout.resolve("LOCK_CONTROLS", "LOCK_CONTROLS,MORE_OPTIONS", parse)
    assertEquals(listOf(PlayerButton.LOCK_CONTROLS), explicitTop)
    assertEquals(listOf(PlayerButton.MORE_OPTIONS), explicitBottom)
  }
}
