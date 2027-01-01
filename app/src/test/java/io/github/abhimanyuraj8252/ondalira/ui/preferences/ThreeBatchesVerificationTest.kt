// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreeBatchesVerificationTest {
  @Test
  fun kidsAllowListEnforcesSegmentAndAbsolutePrefixBoundaries() {
    val rules = setOf("Cartoons", "/storage/emulated/0/Kids")
    assertTrue(UserProfileStore.isPathAllowedForProfile(AppUserProfile.KIDS, "/storage/emulated/0/Movies/Cartoons/ep1.mp4", rules))
    assertTrue(UserProfileStore.isPathAllowedForProfile(AppUserProfile.KIDS, "/storage/emulated/0/Kids/show.mp4", rules))
    assertFalse(UserProfileStore.isPathAllowedForProfile(AppUserProfile.KIDS, "/storage/emulated/0/KidsExtra/show.mp4", rules))
    assertFalse(UserProfileStore.isPathAllowedForProfile(AppUserProfile.KIDS, "/storage/emulated/0/Movies/Thriller.mp4", rules))
    assertTrue(UserProfileStore.isPathAllowedForProfile(AppUserProfile.DEFAULT, "/storage/emulated/0/Movies/Thriller.mp4", rules))
    assertFalse(UserProfileStore.isPathAllowedForProfile(AppUserProfile.KIDS, "/storage/emulated/0/Movies/Any.mp4", emptySet()))
  }

  @Test
  fun backupV2FiltersSecretsLocksAndGrantsAndPreviewsConflicts() {
    val raw =
      linkedMapOf(
        "ondalira_dashboard::home_order" to "S:a,b",
        "ondalira_user_profiles::pin_lock_switch" to "B:true",
        "ondalira_user_profiles::active_profile" to "S:default",
        "ondalira_podcasts::api_token" to "S:secret123",
        "ondalira_plugins::plugin_grant_1" to "B:true",
      )
    val (filtered, redacted) =
      EncryptedBackupV2Codec.filterSafePreferences(
        raw = raw,
        selectedCategories = setOf(BackupCategory.DASHBOARD, BackupCategory.USER_PROFILES, BackupCategory.PODCASTS),
        excludeSecrets = true,
      )
    assertEquals(setOf("ondalira_dashboard::home_order", "ondalira_user_profiles::active_profile"), filtered.keys)
    assertEquals(2, redacted) // pin_lock_switch and api_token redacted; plugin file excluded by category

    val payload =
      BackupPayloadV2(
        preferences = filtered,
        bookmarks = listOf(BackupBookmarkRecord("m1", 42_000L, "Opening", 1_000L)),
        redactedCount = redacted,
      )
    val encoded = EncryptedBackupV2Codec.encodeV2(payload)
    val decoded = EncryptedBackupV2Codec.decodeAny(encoded)
    assertEquals(2, decoded.schemaVersion)
    assertEquals(1, decoded.bookmarks.size)

    val preview =
      EncryptedBackupV2Codec.buildPreview(
        decoded,
        currentPreferences = mapOf("ondalira_dashboard::home_order" to "S:b,a"),
        encodedSizeBytes = encoded.size,
      )
    assertEquals(1, preview.conflictCount)
    assertEquals(2, preview.totalEntries)
    assertEquals(1, preview.bookmarkCount)
  }

  @Test
  fun backupV2DecodesLegacyV1AndRejectsFutureSchema() {
    val legacyBytes = """{"ondalira_dashboard::compact":"B:true"}""".encodeToByteArray()
    val decoded = EncryptedBackupV2Codec.decodeAny(legacyBytes)
    assertEquals(1, decoded.schemaVersion)
    assertEquals("B:true", decoded.preferences["ondalira_dashboard::compact"])

    val future = """{"schemaVersion":99,"preferences":{}}""".encodeToByteArray()
    assertTrue(runCatching { EncryptedBackupV2Codec.decodeAny(future) }.isFailure)
  }

  @Test
  fun podcastRetentionPlannerRespectsPerFeedCountPlayedFlagsAndStorageBudget() {
    val feedA =
      PodcastFeed(
        url = "https://example.org/a.xml",
        title = "Feed A",
        retainNextN = 2,
        episodes =
          listOf(
            PodcastEpisode("1", "Ep 1", "https://example.org/1.mp3", played = true),
            PodcastEpisode("2", "Ep 2", "https://example.org/2.mp3", played = false),
            PodcastEpisode("3", "Ep 3", "https://example.org/3.mp3", played = false),
            PodcastEpisode("4", "Ep 4", "https://example.org/4.mp3", played = false),
          ),
      )
    val feedB =
      PodcastFeed(
        url = "https://example.org/b.xml",
        title = "Feed B",
        retainNextN = 2,
        episodes =
          listOf(
            PodcastEpisode("b1", "B1", "https://example.org/b1.mp3"),
            PodcastEpisode("b2", "B2", "https://example.org/b2.mp3"),
          ),
      )
    // Budget for exactly 3 episodes of 10 MB each
    val plan = PodcastRetentionPlanner.planRetainedEpisodes(listOf(feedA, feedB), 30L, estimatePerEpisodeBytes = 10L)
    assertEquals(listOf("2", "3"), plan[0].episodesToQueue.map { it.id })
    assertEquals(0, plan[0].skippedDueToBudget)
    assertEquals(listOf("b1"), plan[1].episodesToQueue.map { it.id })
    assertEquals(1, plan[1].skippedDueToBudget)
  }
}
