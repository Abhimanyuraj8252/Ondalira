// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.repository.lyrics

import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsProvider
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsSyncOffsetStoreTest {
  private class FakeBackend : LyricsSyncOffsetBackend {
    val values = mutableMapOf<String, Int>()
    val strings = mutableMapOf<String, String>()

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

    override fun getString(key: String): String? = strings[key]

    override fun putString(
      key: String,
      value: String,
    ) {
      strings[key] = value
    }

    override fun removeString(key: String) {
      strings.remove(key)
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

  @Test
  fun autoSyncProvenanceRoundTripsAndManualWriteClearsIt() {
    val backend = FakeBackend()
    val store = LyricsSyncOffsetStore(backend)
    val path = "/music/a.mp3"
    // Auto Sync applies -1200 (singing was 1.2s later than the stamps),
    // remembering the 0 that was there before for Undo.
    store.write(path, LyricsSourceType.EMBEDDED, null, -1_200, fromAutoSync = true)
    store.writeProvenance(
      path,
      LyricsSourceType.EMBEDDED,
      null,
      LyricsAutoOffsetProvenance(
        previousOffsetMs = 0,
        appliedOffsetMs = -1_200,
        singingDelayMs = 1_200,
      ),
    )
    assertEquals(
      LyricsAutoOffsetProvenance(0, -1_200, 1_200),
      store.readProvenance(path, LyricsSourceType.EMBEDDED, null),
    )
    // Provenance is per source, like the offset itself.
    assertEquals(null, store.readProvenance(path, LyricsSourceType.ONLINE, null))

    // A hand-dialled change ends Auto Sync ownership: no badge, no Undo,
    // and Auto Sync must treat the offset as manual from here.
    store.write(path, LyricsSourceType.EMBEDDED, null, -1_000)
    assertEquals(null, store.readProvenance(path, LyricsSourceType.EMBEDDED, null))
    assertEquals(-1_000, store.read(path, LyricsSourceType.EMBEDDED, null))
  }

  @Test
  fun undoWriteRestoresPreviousOffsetAndClearsProvenance() {
    val backend = FakeBackend()
    val store = LyricsSyncOffsetStore(backend)
    val path = "/music/b.mp3"
    store.write(path, LyricsSourceType.LOCAL, null, 800, fromAutoSync = true)
    store.writeProvenance(
      path,
      LyricsSourceType.LOCAL,
      null,
      LyricsAutoOffsetProvenance(
        previousOffsetMs = 300,
        appliedOffsetMs = 800,
        singingDelayMs = -800,
      ),
    )
    val provenance = store.readProvenance(path, LyricsSourceType.LOCAL, null)!!
    store.write(path, LyricsSourceType.LOCAL, null, provenance.previousOffsetMs)
    assertEquals(300, store.read(path, LyricsSourceType.LOCAL, null))
    assertEquals(null, store.readProvenance(path, LyricsSourceType.LOCAL, null))
  }

  @Test
  fun rememberedSourceAndOffsetPersistTogetherAcrossLaunches() {
    val backend = FakeBackend()
    val store = LyricsSyncOffsetStore(backend)
    val path = "/music/mann-mera.mp3"
    // Settled online source with its provider and its tuned offset.
    store.writeRememberedSource(
      path,
      LyricsRememberedSource(
        LyricsSourceType.ONLINE,
        LyricsProvider.LYRICS_PLUS,
        chosenByUser = false,
      ),
    )
    store.write(path, LyricsSourceType.ONLINE, LyricsProvider.LYRICS_PLUS, -1_200, fromAutoSync = true)
    store.writeVerifiedFingerprint(
      path,
      LyricsSourceType.ONLINE,
      LyricsProvider.LYRICS_PLUS,
      "fingerprint-abc",
    )

    // Fresh store over the same backend = next app launch / next play:
    // source, provider, offset and verified marker all come back, so
    // the song opens in sync with no click and no re-measurement.
    val restored = LyricsSyncOffsetStore(backend)
    assertEquals(
      LyricsRememberedSource(
        LyricsSourceType.ONLINE,
        LyricsProvider.LYRICS_PLUS,
        chosenByUser = false,
      ),
      restored.readRememberedSource(path),
    )
    assertEquals(
      -1_200,
      restored.read(path, LyricsSourceType.ONLINE, LyricsProvider.LYRICS_PLUS),
    )
    assertEquals(
      "fingerprint-abc",
      restored.readVerifiedFingerprint(
        path,
        LyricsSourceType.ONLINE,
        LyricsProvider.LYRICS_PLUS,
      ),
    )
    // Nothing leaks to another song or another provider slot.
    assertEquals(null, restored.readRememberedSource("/music/other.mp3"))
    assertEquals(
      null,
      restored.readVerifiedFingerprint(path, LyricsSourceType.ONLINE, LyricsProvider.LRCLIB),
    )
  }

  @Test
  fun automaticRememberDoesNotDowngradeHandChoice() {
    val backend = FakeBackend()
    val store = LyricsSyncOffsetStore(backend)
    val path = "/music/a.mp3"
    store.writeRememberedSource(
      path,
      LyricsRememberedSource(LyricsSourceType.EMBEDDED, null, chosenByUser = true),
    )
    // Automatic verification of the same slot keeps it the user's pick.
    store.writeRememberedSource(
      path,
      LyricsRememberedSource(LyricsSourceType.EMBEDDED, null, chosenByUser = false),
    )
    assertEquals(true, store.readRememberedSource(path)?.chosenByUser)
    // A genuinely different settled source replaces the choice.
    store.writeRememberedSource(
      path,
      LyricsRememberedSource(
        LyricsSourceType.ONLINE,
        LyricsProvider.LRCLIB,
        chosenByUser = false,
      ),
    )
    assertEquals(LyricsSourceType.ONLINE, store.readRememberedSource(path)?.source)
    assertEquals(false, store.readRememberedSource(path)?.chosenByUser)
  }
}
