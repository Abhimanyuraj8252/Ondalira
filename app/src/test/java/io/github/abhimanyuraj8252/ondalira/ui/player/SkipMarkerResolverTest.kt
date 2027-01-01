// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipMarkerResolverTest {
  @Test fun classifiesIntroOutroAndProtectsPostCredits() {
    val intro = listOf("intro", "opening", "op")
    val outro = listOf("outro", "ending", "ed")
    val recap = listOf("recap")
    val credits = listOf("credits")
    val preview = listOf("preview")

    assertEquals(SkipSegmentType.INTRO, SkipMarkerResolver.classifyTitle("Opening", intro, outro, recap, credits, preview))
    assertEquals(SkipSegmentType.INTRO, SkipMarkerResolver.classifyTitle("OP", intro, outro, recap, credits, preview))
    assertEquals(SkipSegmentType.OUTRO, SkipMarkerResolver.classifyTitle("Ending Theme", intro, outro, recap, credits, preview))
    assertEquals(SkipSegmentType.CREDITS, SkipMarkerResolver.classifyTitle("End Credits", intro, outro, recap, credits, preview))
    assertNull(SkipMarkerResolver.classifyTitle("Post-Credits Scene", intro, outro, recap, credits, preview))
    assertNull(SkipMarkerResolver.classifyTitle("Bonus Scene", intro, outro, recap, credits, preview))
    assertEquals(SkipSegmentType.INTRO, SkipMarkerResolver.classifyTitle("Opening Credits", intro, outro, recap, credits, preview))
    assertNull(SkipMarkerResolver.classifyTitle("Opening Credits", listOf("intro", "op"), outro, recap, credits, preview))
  }

  @Test fun mergesAdjacentOpeningsAndGuardsEofSeek() {
    val recap = SkipSegment(SkipSegmentType.RECAP, 0.0, 30.0, "chapter")
    val intro = SkipSegment(SkipSegmentType.INTRO, 30.0, 120.0, "chapter")
    val outro = SkipSegment(SkipSegmentType.OUTRO, 1380.0, 1440.0, "chapter")
    val merged = SkipMarkerResolver.merge(listOf(intro, recap, outro))
    assertEquals(2, merged.size)
    assertEquals(SkipSegmentType.INTRO, merged[0].type)
    assertEquals(0.0, merged[0].startSeconds, 0.001)
    assertEquals(120.0, merged[0].endSeconds, 0.001)

    val safeTarget = SkipMarkerResolver.seekTarget(outro, 1440.0)
    assertTrue(safeTarget < 1440.0 && safeTarget > 1380.0)
    assertEquals(120.0, SkipMarkerResolver.seekTarget(intro, 1440.0), 0.001)
  }

  @Test fun resolvesProviderOutroEndingAndRejectsNullType() {
    val ending = SkipMarkerResolver.resolveProviderSegment("ending", 1320.0, 1410.0, 1440.0, "aniskip")
    assertEquals(SkipSegmentType.OUTRO, ending?.type)
    val mixedEd = SkipMarkerResolver.resolveProviderSegment("mixed-ed", 1350.0, 1442.0, 1440.0, "aniskip")
    assertEquals(SkipSegmentType.OUTRO, mixedEd?.type)
    assertEquals(1440.0, mixedEd?.endSeconds ?: 0.0, 0.001)
    val opening = SkipMarkerResolver.resolveProviderSegment("opening", 90.0, 180.0, 1440.0, "aniskip")
    assertEquals(SkipSegmentType.INTRO, opening?.type)
    assertNull(SkipMarkerResolver.resolveProviderSegment(null, 1320.0, 1410.0, 1440.0, "unknown"))
  }
}
