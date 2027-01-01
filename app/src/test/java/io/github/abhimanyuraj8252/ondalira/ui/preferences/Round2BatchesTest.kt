// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Round2BatchesTest {
  @Test
  fun sandboxRejectsHostEscapesAndExposesCompatMatrix() {
    assertFalse(PluginRuntimeSandbox.scanSource("js-module", "eval('1+1')").allowed)
    assertFalse(PluginRuntimeSandbox.scanSource("js-module", "const fs = require('fs')").allowed)
    assertTrue(PluginRuntimeSandbox.scanSource("js-module", "export function onAction(){ return {status:'saved'}; }").allowed)

    assertFalse(PluginRuntimeSandbox.scanSource("lua-restricted", "os.execute('rm -rf /')").allowed)
    assertFalse(PluginRuntimeSandbox.scanSource("lua-restricted", "local ffi = require('ffi')").allowed)
    assertTrue(PluginRuntimeSandbox.scanSource("lua-restricted", "function on_tick(p) return p end").allowed)

    assertTrue(PluginRuntimeSandbox.compatFor("recipe-json")?.isolatedInApp == true)
    assertTrue(PluginRuntimeSandbox.compatFor("aidl-companion")?.executionStatus == "Contract Only")
  }

  @Test
  fun commandSearchMatchesLanguageSuffixSidecarsAndSceneNotes() {
    val dir = Files.createTempDirectory("ond_subs").toFile()
    try {
      val video = File(dir, "Episode01.mkv").apply { writeText("") }
      File(dir, "Episode01.srt").writeText("")
      File(dir, "Episode01.en.srt").writeText("")
      File(dir, "Episode01.hi.vtt").writeText("")
      File(dir, "Episode02.en.srt").writeText("")
      val sidecars = LocalCommandSearch.matchingSidecars(video).map { it.name }
      assertEquals(listOf("Episode01.en.srt", "Episode01.hi.vtt", "Episode01.srt"), sidecars)

      val notes =
        listOf(
          SceneNoteEntry("1", "Ep01", 10_000L, "Hello Hindi", "Study note", "Study"),
          SceneNoteEntry("2", "Ep02", 20_000L, "Bye", "Action shot", "Scene"),
        )
      assertEquals(listOf("1"), LocalCommandSearch.searchSceneNotes(notes, "hindi").map { it.id })
    } finally {
      dir.deleteRecursively()
    }
  }

  @Test
  fun episodeOrganizerSortsNaturallyFlagsGapsAndRelinksNotesSafely() {
    val files = listOf("Show S01E10.mkv", "Show S01E02.mkv", "Show OVA Special.mkv", "Show S01E01.mkv", "Show S01E04.mkv")
    val sorted = EpisodeOrganizer.sortNaturally(files)
    assertEquals(listOf("Show S01E01.mkv", "Show S01E02.mkv", "Show S01E04.mkv", "Show S01E10.mkv", "Show OVA Special.mkv"), sorted)
    assertEquals(listOf(3, 5, 6, 7, 8, 9), EpisodeOrganizer.findMissingEpisodes(files))

    val notes = listOf(SceneNoteEntry("n1", "[OldGroup] Show S01E02 (720p).mkv", 5_000L, "Quote", "Great lighting"))
    val (relinked, count) = SceneNotebookRelinker.relink(notes, listOf("/storage/emulated/0/Show/Show S01E02 [1080p].mkv"))
    assertEquals(1, count)
    assertEquals("Show S01E02 [1080p].mkv", relinked.first().mediaTitle)
  }
}
