// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.repository.lyrics

import app.gyrolet.mpvrx.domain.lyrics.LyricsProvider
import app.gyrolet.mpvrx.domain.lyrics.LyricsSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsSyncOffsetStoreTest {
  private class FakeBackend : LyricsSyncOffsetBackend {
    val values = mutableMapOf<String, Int>()

    override fun get(key: String): Int = values[key] ?: 0

    override fun put(
      key: String,
      offsetMs: Int,
    ) {
      values[key] = offsetMs
    }

    override fun remove(key: String) {
      values.remove(key)
    }
  }

  @Test
  fun keyIsStableAndDoesNotLeakTheRawPath() {
    val path = "/music/Some Song.mp3"
    val key = LyricsSyncOffset.key(path, LyricsSyncOffset.sourceKey(LyricsSourceType.ONLINE, LyricsProvider.LRCLIB))
    assertEquals(
      key,
      LyricsSyncOffset.key(path, LyricsSyncOffset.sourceKey(LyricsSourceType.ONLINE, LyricsProvider.LRCLIB)),
    )
    assertFalse(key.contains("Some Song"))
    assertTrue(key.startsWith("lyrics_sync_offset_"))
  }

  @Test
  fun keyDiffersByTrackSourceAndProvider() {
    val base =
      LyricsSyncOffset.key("/music/a.mp3", LyricsSyncOffset.sourceKey(LyricsSourceType.ONLINE, LyricsProvider.LRCLIB))
    assertNotEquals(
      base,
      LyricsSyncOffset.key("/music/b.mp3", LyricsSyncOffset.sourceKey(LyricsSourceType.ONLINE, LyricsProvider.LRCLIB)),
    )
    assertNotEquals(
      base,
      LyricsSyncOffset.key("/music/a.mp3", LyricsSyncOffset.sourceKey(LyricsSourceType.ONLINE, LyricsProvider.KUGOU)),
    )
    assertNotEquals(
      base,
      LyricsSyncOffset.key("/music/a.mp3", LyricsSyncOffset.sourceKey(LyricsSourceType.EMBEDDED, null)),
    )
    assertNotEquals(
      LyricsSyncOffset.key("/music/a.mp3", LyricsSyncOffset.sourceKey(LyricsSourceType.EMBEDDED, null)),
      LyricsSyncOffset.key("/music/a.mp3", LyricsSyncOffset.sourceKey(LyricsSourceType.LOCAL, null)),
    )
    // Unknown online provider still gets its own bucket instead of the embedded one.
    assertNotEquals(
      LyricsSyncOffset.key("/music/a.mp3", LyricsSyncOffset.sourceKey(LyricsSourceType.ONLINE, null)),
      LyricsSyncOffset.key("/music/a.mp3", LyricsSyncOffset.sourceKey(LyricsSourceType.EMBEDDED, null)),
    )
  }

  @Test
  fun clampBoundsBothDirections() {
    assertEquals(10_000, LyricsSyncOffset.clamp(25_000))
    assertEquals(-10_000, LyricsSyncOffset.clamp(-25_000))
    assertEquals(500, LyricsSyncOffset.clamp(500))
    assertEquals(0, LyricsSyncOffset.clamp(0))
  }

  @Test
  fun savedOffsetIsRestoredForTheSameTrackAndSourceOnly() {
    val backend = FakeBackend()
    val store = LyricsSyncOffsetStore(backend)
    store.write("/music/a.mp3", LyricsSourceType.ONLINE, LyricsProvider.LRCLIB, 700)

    // A fresh store over the same backend stands in for the next app launch / load.
    val restored = LyricsSyncOffsetStore(backend)
    assertEquals(700, restored.read("/music/a.mp3", LyricsSourceType.ONLINE, LyricsProvider.LRCLIB))
    assertEquals(0, restored.read("/music/a.mp3", LyricsSourceType.ONLINE, LyricsProvider.KUGOU))
    assertEquals(0, restored.read("/music/a.mp3", LyricsSourceType.EMBEDDED, null))
    assertEquals(0, restored.read("/music/b.mp3", LyricsSourceType.ONLINE, LyricsProvider.LRCLIB))
  }

  @Test
  fun writeClampsAndZeroRemovesTheEntry() {
    val backend = FakeBackend()
    val store = LyricsSyncOffsetStore(backend)
    assertEquals(10_000, store.write("/music/a.mp3", LyricsSourceType.EMBEDDED, null, 99_000))
    assertEquals(10_000, store.read("/music/a.mp3", LyricsSourceType.EMBEDDED, null))
    assertEquals(-10_000, store.write("/music/a.mp3", LyricsSourceType.EMBEDDED, null, -99_000))

    assertEquals(0, store.write("/music/a.mp3", LyricsSourceType.EMBEDDED, null, 0))
    assertTrue(backend.values.isEmpty())
    assertEquals(0, store.read("/music/a.mp3", LyricsSourceType.EMBEDDED, null))
  }

  @Test
  fun readClampsAValueStoredOutOfRange() {
    val backend = FakeBackend()
    val key = LyricsSyncOffset.key("/music/a.mp3", LyricsSyncOffset.sourceKey(LyricsSourceType.LOCAL, null))
    backend.values[key] = 123_456
    assertEquals(10_000, LyricsSyncOffsetStore(backend).read("/music/a.mp3", LyricsSourceType.LOCAL, null))
  }

  @Test
  fun blankPathNeverStores() {
    val backend = FakeBackend()
    val store = LyricsSyncOffsetStore(backend)
    assertEquals(500, store.write("", LyricsSourceType.ONLINE, LyricsProvider.LRCLIB, 500))
    assertTrue(backend.values.isEmpty())
    assertEquals(0, store.read("", LyricsSourceType.ONLINE, LyricsProvider.LRCLIB))
  }
}
