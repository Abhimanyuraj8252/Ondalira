// SPDX-License-Identifier: AGPL-3.0-or-later

package io.github.abhimanyuraj8252.ondalira.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccentGradientTest {
  private val lightSurfaces = listOf(Color(0xFFF6EFE3), Color(0xFFFFFFFF), Color(0xFFF1EAE2))
  private val darkSurfaces = listOf(Color(0xFF07141D), Color(0xFF162530), Color(0xFF243745))

  @Test
  fun presetsAndWorstCaseStopsStayReadable() {
    val cases =
      AccentGradientPresets.map { it.second } +
        listOf(
          listOf(Color(0xFFE993C1), Color(0xFFFFFF00)),
          listOf(Color(0xFF00FF00), Color(0xFFFFFFFF)),
          listOf(Color(0xFF000000), Color(0xFFFFFFFF)),
          listOf(Color(0xFF808080), Color(0xFF7F7F7F), Color(0xFF909090)),
          listOf(Color(0xFFFF0000), Color(0xFF0000FF)),
        )
    for (stops in cases) {
      for (surfaces in listOf(lightSurfaces, darkSurfaces)) {
        val gradient = accentGradientOrNull(stops, surfaces)!!
        for (stop in gradient.stops) {
          assertTrue(
            "onColor vs stop ${gradient.onColor.contrastRatio(stop)}",
            gradient.onColor.contrastRatio(stop) >= 4.5f,
          )
        }
        assertTrue(gradient.solid.contrastRatio(surfaces[1]) >= 3f)
      }
    }
  }

  @Test
  fun fewerThanTwoStopsIsNull() {
    assertNull(accentGradientOrNull(listOf(Color.Red), lightSurfaces))
    assertNull(accentGradientOrNull(emptyList(), lightSurfaces))
  }

  @Test
  fun parseAndSerializeRoundTrip() {
    val colors = parseAccentGradientColors("FF54E1E9,FFF08A72,garbage,FF1565C0,FF000000")
    assertEquals(4, colors.size)
    assertEquals(colors, parseAccentGradientColors(serializeAccentGradientColors(colors)))
  }
}
