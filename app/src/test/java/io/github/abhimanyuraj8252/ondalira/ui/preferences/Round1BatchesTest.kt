// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Round1BatchesTest {
  @Test
  fun backupV2IncludesPlaylistsAndWatchStatesWithoutCredentials() {
    val payload =
      BackupPayloadV2(
        preferences = emptyMap(),
        playlists =
          listOf(
            BackupPlaylistRecord(
              name = "Favorites",
              isAudio = false,
              createdAt = 10L,
              updatedAt = 20L,
              items = listOf(BackupPlaylistItemRecord("/movies/a.mp4", "a.mp4", 0, 10L, isFavorite = true)),
            ),
          ),
        watchStates =
          listOf(
            BackupWatchStateRecord("media:v2:abc", lastPosition = 120, timeRemaining = 300, hasBeenWatched = false, newLabelOverride = false),
          ),
      )
    val bytes = EncryptedBackupV2Codec.encodeV2(payload)
    val decoded = EncryptedBackupV2Codec.decodeAny(bytes)
    assertEquals(1, decoded.playlists.size)
    assertEquals("Favorites", decoded.playlists.first().name)
    assertEquals(1, decoded.watchStates.size)
    assertEquals(120, decoded.watchStates.first().lastPosition)

    val preview = EncryptedBackupV2Codec.buildPreview(decoded, emptyMap(), bytes.size)
    assertEquals(1, preview.playlistCount)
    assertEquals(1, preview.watchStateCount)
    assertEquals(1, preview.categoryCounts[BackupCategory.PLAYLISTS])
    assertEquals(1, preview.categoryCounts[BackupCategory.WATCH_STATE])
  }

  @Test
  fun downloadSubscriptionRejectsCredentialsAndNonHttpsAndExportsCleanJson() {
    assertNull(DownloadSubscriptionStore.validateUrl("http://example.org/feed.xml"))
    assertNull(DownloadSubscriptionStore.validateUrl("https://user:pass@example.org/feed.xml"))
    assertNull(DownloadSubscriptionStore.validateUrl("file:///sdcard/a.mp4"))
    assertNotNull(DownloadSubscriptionStore.validateUrl("https://example.org/channel/rss"))

    val exported =
      DownloadSubscriptionStore.exportCredentialFreeJson(
        listOf(
          DownloadSubscription("1", "https://example.org/rss", "Clean", "audio_only", lastCheckedMs = 999L, lastStatus = "HTTP 200"),
          DownloadSubscription("2", "https://user:pass@bad.org/rss", "Bad", "best_video"),
        ),
      )
    assertTrue(exported.contains("https://example.org/rss"))
    assertFalse(exported.contains("user:pass"))
    assertFalse(exported.contains("999"))
  }

  @Test
  fun profileIntentGuardBlocksDisallowedAndHiddenLocalFilesInKidsMode() {
    val allowed = setOf("Cartoons")
    assertTrue(ProfileIntentGuard.isExternalPathAllowed(AppUserProfile.KIDS, "/storage/emulated/0/Cartoons/ep1.mp4", allowed))
    assertFalse(ProfileIntentGuard.isExternalPathAllowed(AppUserProfile.KIDS, "/storage/emulated/0/Movies/Horror.mp4", allowed))
    assertFalse(ProfileIntentGuard.isExternalPathAllowed(AppUserProfile.KIDS, "/storage/emulated/0/Cartoons/.hidden.mp4", allowed))
    assertTrue(ProfileIntentGuard.isExternalPathAllowed(AppUserProfile.DEFAULT, "/storage/emulated/0/Movies/Horror.mp4", allowed))
    assertTrue(ProfileIntentGuard.isExternalPathAllowed(AppUserProfile.KIDS, "https://example.org/stream.m3u8", allowed))
  }
}
