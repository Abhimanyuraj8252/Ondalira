// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.player.controls

import java.io.StringWriter
import kotlinx.serialization.json.Json
import org.junit.Test

class NotebookExportTest {
  private val notes = listOf(SceneNote(3600425, "Now\n[link](file)"), SceneNote(1000, "A quote \""))

  @Test fun jsonRoundTripInTimelineOrder() {
    val buffer = StringWriter()
    writeNotebook(notes, true, buffer)
    check(Json.decodeFromString<List<SceneNote>>(buffer.toString()) == notes.reversed())
  }

  @Test fun markdownKeepsNotesOnOneLine() {
    val buffer = StringWriter()
    writeNotebook(notes, false, buffer)
    val lines = buffer.toString().lineSequence().filter { it.startsWith("- ") }.toList()
    check(lines.size == 2)
    check(lines.last().contains("01:00:00.425"))
    check(lines.last().contains("Now \\[link\\]"))
  }
}
