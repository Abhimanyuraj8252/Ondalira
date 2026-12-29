package app.gyrolet.mpvrx

import app.gyrolet.mpvrx.domain.media.CompressionPreset
import app.gyrolet.mpvrx.domain.media.LocalMediaStudioEngine
import app.gyrolet.mpvrx.domain.media.SubtitleFormat
import app.gyrolet.mpvrx.ui.preferences.AppUserProfile
import app.gyrolet.mpvrx.ui.preferences.AutomationMacroParser
import app.gyrolet.mpvrx.ui.preferences.CommandCatalog
import app.gyrolet.mpvrx.ui.preferences.SceneNoteEntry
import app.gyrolet.mpvrx.ui.preferences.SceneNotebookStore
import app.gyrolet.mpvrx.ui.preferences.StudyModeStore
import app.gyrolet.mpvrx.ui.preferences.StudyVocabEntry
import app.gyrolet.mpvrx.ui.preferences.ToolsHubCatalog
import app.gyrolet.mpvrx.ui.preferences.UserProfileStore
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
    assertTrue(ToolsHubCatalog.filter("guest", "Power").any { it.id == "profiles" })

    assertTrue(CommandCatalog.filter("ffmpeg").any { it.title == "Local Media Studio" })
    assertTrue(CommandCatalog.filter("guest").any { it.title == "Profiles & Guest Mode" })
  }

  @Test
  fun advancedMacroParserSupportsJsonAndCodeSnippets() {
    val jsonMacro =
      """
      {
        "id": "custom.anime_auto",
        "name": "Anime Auto",
        "targetSlot": "Workflow Macro",
        "description": "Auto Anime4K + high contrast subs",
        "trigger": "On Folder Match",
        "condition": "Folder Contains",
        "conditionValue": "Anime",
        "restoreOnEnd": true,
        "steps": ["anime4k_on", "high_contrast_subs"]
      }
      """.trimIndent()
    val parsedJson = AutomationMacroParser.parseFromCode(jsonMacro).getOrThrow()
    assertEquals("Anime Auto", parsedJson.name)
    assertEquals("On Folder Match", parsedJson.trigger)
    assertEquals("Anime", parsedJson.conditionValue)
    assertTrue(parsedJson.restoreOnEnd)
    assertEquals(2, parsedJson.steps.size)

    val jsSnippet = "return Math.floor(positionMs / 1000) + 's';"
    val parsedCode = AutomationMacroParser.parseFromCode(jsSnippet).getOrThrow()
    assertTrue(parsedCode.customCode.contains("positionMs"))
    assertTrue(AutomationMacroParser.parseFromCode("   ").isFailure)
  }
}
