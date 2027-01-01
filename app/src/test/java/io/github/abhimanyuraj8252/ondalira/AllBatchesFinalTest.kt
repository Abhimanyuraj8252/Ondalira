/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira

import io.github.abhimanyuraj8252.ondalira.domain.media.CompressionPreset
import io.github.abhimanyuraj8252.ondalira.domain.media.LocalMediaStudioEngine
import io.github.abhimanyuraj8252.ondalira.domain.media.SubtitleFormat
import io.github.abhimanyuraj8252.ondalira.ui.preferences.AppUserProfile
import io.github.abhimanyuraj8252.ondalira.ui.preferences.CommandCatalog
import io.github.abhimanyuraj8252.ondalira.ui.preferences.SceneNoteEntry
import io.github.abhimanyuraj8252.ondalira.ui.preferences.SceneNotebookStore
import io.github.abhimanyuraj8252.ondalira.ui.preferences.StudyModeStore
import io.github.abhimanyuraj8252.ondalira.ui.preferences.StudyVocabEntry
import io.github.abhimanyuraj8252.ondalira.ui.preferences.ToolsHubCatalog
import io.github.abhimanyuraj8252.ondalira.ui.preferences.ToolsSortMode
import io.github.abhimanyuraj8252.ondalira.ui.preferences.UserProfileStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AllBatchesFinalTest {

  @Test
  fun subtitleConversionRoundTripBetweenSrtVttLrcAndAss() {
    val srt =
      """
      1
      00:00:01,500 --> 00:00:04,250
      Hello Ondalira

      2
      00:01:05,000 --> 00:01:08,000
      Second line
      """.trimIndent()

    val vtt = LocalMediaStudioEngine.convertSubtitles(srt, SubtitleFormat.SRT, SubtitleFormat.VTT)
    assertTrue(vtt.startsWith("WEBVTT"))
    assertTrue(vtt.contains("00:00:01.500 --> 00:00:04.250"))

    val lrc = LocalMediaStudioEngine.convertSubtitles(vtt, SubtitleFormat.VTT, SubtitleFormat.LRC)
    assertTrue(lrc.contains("[00:01.50]Hello Ondalira"))
    assertTrue(lrc.contains("[01:05.00]Second line"))

    val ass = LocalMediaStudioEngine.convertSubtitles(srt, SubtitleFormat.SRT, SubtitleFormat.ASS)
    assertTrue(ass.contains("[Events]"))
    assertTrue(ass.contains("Dialogue: 0,0:00:01.50,0:00:04.25"))

    val backToSrt = LocalMediaStudioEngine.convertSubtitles(ass, SubtitleFormat.ASS, SubtitleFormat.SRT)
    assertTrue(backToSrt.contains("Hello Ondalira"))
    assertTrue(backToSrt.contains("Second line"))
  }

  @Test
  fun compressionEstimatorScalesWithDurationAndPreset() {
    val oneMinuteBalanced = LocalMediaStudioEngine.estimateOutputBytes(60_000L, CompressionPreset.BALANCED)
    val oneMinuteAudio = LocalMediaStudioEngine.estimateOutputBytes(60_000L, CompressionPreset.AUDIO_ONLY)
    assertTrue(oneMinuteBalanced > oneMinuteAudio)
    assertEquals(0L, LocalMediaStudioEngine.estimateOutputBytes(0L, CompressionPreset.HIGH))
  }

  @Test
  fun studyVocabAndSceneNotebookExportCleanly() {
    val vocabMd =
      StudyModeStore.exportVocabMarkdown(
        listOf(StudyVocabEntry(id = "1", phrase = "大丈夫", translation = "It's okay", sourceMedia = "Ep01")),
      )
    assertTrue(vocabMd.contains("大丈夫"))
    assertTrue(vocabMd.contains("It's okay"))

    val notes =
      listOf(
        SceneNoteEntry(
          id = "n1",
          mediaTitle = "Episode 03",
          timestampMs = 95_000L,
          caption = "Opening reveal",
          note = "Check lighting color",
          tag = "Scene",
        ),
      )
    val md = SceneNotebookStore.exportMarkdown(notes)
    val json = SceneNotebookStore.exportJson(notes)
    assertTrue(md.contains("00:01:35"))
    assertTrue(md.contains("Check lighting color"))
    assertTrue(json.contains("Episode 03"))
  }

  @Test
  fun guestProfileDisablesHistoryRecording() {
    assertFalse(UserProfileStore.shouldRecordHistory(AppUserProfile.GUEST))
    assertTrue(UserProfileStore.shouldRecordHistory(AppUserProfile.DEFAULT))
    assertTrue(UserProfileStore.shouldRecordHistory(AppUserProfile.ANIME))
  }

  @Test
  fun toolsHubAndCommandCatalogExposeAllNewWorkflows() {
    assertTrue(ToolsHubCatalog.filter("studio", "Media").any { it.id == "media_studio" })
    assertTrue(ToolsHubCatalog.filter("diagnostics", "Power").any { it.id == "diagnostics" })
    assertTrue(ToolsHubCatalog.filter("study", "Media").any { it.id == "study_mode" })
    assertTrue(ToolsHubCatalog.filter("notebook", "Media").any { it.id == "scene_notebook" })
    assertTrue(ToolsHubCatalog.filter("inbox", "Media").any { it.id == "watch_inbox" })
    assertTrue(ToolsHubCatalog.filter("guest", "Power").any { it.id == "user_profiles" })

    assertTrue(CommandCatalog.filter("ffmpeg").any { it.title == "Local Media Studio" })
    assertTrue(CommandCatalog.filter("guest").any { it.title == "Profiles & Guest Mode" })
  }

  @Test
  fun toolsHubSortModesOrderResultsPredictably() {
    val asc = ToolsHubCatalog.filter("", "All", ToolsSortMode.NAME_ASC)
    val desc = ToolsHubCatalog.filter("", "All", ToolsSortMode.NAME_DESC)
    val byCategory = ToolsHubCatalog.filter("", "All", ToolsSortMode.CATEGORY)
    val popular = ToolsHubCatalog.filter("", "All", ToolsSortMode.POPULAR)

    assertEquals(asc.map { it.title.lowercase() }.sorted(), asc.map { it.title.lowercase() })
    assertEquals(asc.map { it.title }.reversed(), desc.map { it.title })
    assertEquals(
      byCategory.sortedWith(compareBy({ it.category.lowercase() }, { it.title.lowercase() })).map { it.id },
      byCategory.map { it.id },
    )
    assertEquals("plugins", popular.first().id)
  }
}
