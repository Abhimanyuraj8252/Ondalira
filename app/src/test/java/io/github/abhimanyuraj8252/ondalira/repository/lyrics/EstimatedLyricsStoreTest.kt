// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.repository.lyrics

import io.github.abhimanyuraj8252.ondalira.domain.lyrics.SyncedLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class EstimatedLyricsStoreTest {
  @get:Rule
  val folder = TemporaryFolder()

  private val plain = listOf("first line", "second line", "third line")
  private val estimated =
    listOf(
      SyncedLine(time = 5_000, line = "first line"),
      SyncedLine(time = 15_000, line = "second line"),
      SyncedLine(time = 25_000, line = "third line"),
    )

  private fun store() = EstimatedLyricsStore(File(folder.root, "estimated"))

  @Test
  fun savedEstimateSurvivesForOfflineReplay() {
    val store = store()
    val fingerprint = EstimatedLyricsStore.fingerprint(plain)
    assertTrue(store.write("/music/song.mp3", fingerprint, 180_000, 1, true, estimated))
    // A fresh store instance (app restart) reads the same stamps back.
    assertEquals(estimated, store().read("/music/song.mp3", fingerprint, 180_000, 1))
    // Duration not yet known this load: fingerprint alone still serves.
    assertEquals(estimated, store().read("/music/song.mp3", fingerprint, 0, 1))
    // Player rounding of a second is the same recording.
    assertEquals(estimated, store().read("/music/song.mp3", fingerprint, 181_000, 1))
  }

  @Test
  fun changedTextDurationOrVersionMisses() {
    val store = store()
    val fingerprint = EstimatedLyricsStore.fingerprint(plain)
    assertTrue(store.write("/music/song.mp3", fingerprint, 180_000, 1, true, estimated))
    val otherText = EstimatedLyricsStore.fingerprint(listOf("different", "words", "here"))
    assertNull(store.read("/music/song.mp3", otherText, 180_000, 1))
    assertNull(store.read("/music/song.mp3", fingerprint, 240_000, 1))
    assertNull(store.read("/music/song.mp3", fingerprint, 180_000, 2))
    assertNull(store.read("/music/other.mp3", fingerprint, 180_000, 1))
  }

  @Test
  fun fingerprintIgnoresWhitespaceOnlyDifferences() {
    assertEquals(
      EstimatedLyricsStore.fingerprint(plain),
      EstimatedLyricsStore.fingerprint(listOf(" first line ", "second line", "third line  ")),
    )
  }

  @Test
  fun corruptEntryIsDroppedNotCrashing() {
    val dir = File(folder.root, "estimated").apply { mkdirs() }
    val store = EstimatedLyricsStore(dir)
    val fingerprint = EstimatedLyricsStore.fingerprint(plain)
    assertTrue(store.write("/music/song.mp3", fingerprint, 180_000, 1, true, estimated))
    dir.listFiles().orEmpty().forEach { it.writeText("{not json") }
    assertNull(store.read("/music/song.mp3", fingerprint, 180_000, 1))
    // And a fresh estimate can be saved again afterwards.
    assertTrue(store.write("/music/song.mp3", fingerprint, 180_000, 1, false, estimated))
    assertEquals(estimated, store.read("/music/song.mp3", fingerprint, 180_000, 1))
  }

  @Test
  fun insaneLinesAreNeverSaved() {
    val store = store()
    val fingerprint = EstimatedLyricsStore.fingerprint(plain)
    val backwards =
      listOf(SyncedLine(time = 20_000, line = "a"), SyncedLine(time = 10_000, line = "b"))
    assertFalse(store.write("/music/song.mp3", fingerprint, 180_000, 1, true, backwards))
    val beyondEnd =
      listOf(SyncedLine(time = 5_000, line = "a"), SyncedLine(time = 999_000, line = "b"))
    assertFalse(store.write("/music/song.mp3", fingerprint, 180_000, 1, true, beyondEnd))
    assertFalse(store.write("/music/song.mp3", fingerprint, 180_000, 1, true, estimated.take(1)))
    assertNull(store.read("/music/song.mp3", fingerprint, 180_000, 1))
  }

  @Test
  fun removeClearsTheSavedEstimate() {
    val store = store()
    val fingerprint = EstimatedLyricsStore.fingerprint(plain)
    assertTrue(store.write("/music/song.mp3", fingerprint, 180_000, 1, true, estimated))
    store.remove("/music/song.mp3")
    assertNull(store.read("/music/song.mp3", fingerprint, 180_000, 1))
  }
}
