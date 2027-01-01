// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.domain.download.LinkDownloadCoordinator
import io.github.abhimanyuraj8252.ondalira.domain.download.MediaProbeParser
import io.github.abhimanyuraj8252.ondalira.utils.media.PlaybackStateOps
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditRemediationTest {
  @Test fun t01_kidsAllowListFailsClosedAndBlocksHiddenPaths() {
    assertFalse(UserProfileStore.isPathAllowedForProfile(AppUserProfile.KIDS, "/storage/emulated/0/Movies/Any.mp4", emptySet()))
    assertFalse(ProfileIntentGuard.isExternalPathAllowed(AppUserProfile.KIDS, "/storage/emulated/0/Movies/Any.mp4", emptySet()))
    assertFalse(ProfileIntentGuard.isExternalPathAllowed(AppUserProfile.KIDS, "file:///storage/emulated/0/Cartoons/a.mp4", emptySet()))
    val allowed = setOf("Cartoons", "/storage/emulated/0/Kids")
    assertTrue(UserProfileStore.isPathAllowedForProfile(AppUserProfile.KIDS, "/storage/emulated/0/Cartoons/ep1.mp4", allowed))
    assertFalse(UserProfileStore.isPathAllowedForProfile(AppUserProfile.KIDS, "/storage/emulated/0/Cartoons/.secret/ep1.mp4", allowed))
    assertFalse(UserProfileStore.isPathAllowedForProfile(AppUserProfile.KIDS, "/storage/emulated/0/Kids/.hidden.mp4", allowed))
    assertFalse(UserProfileStore.isPathAllowedForProfile(AppUserProfile.KIDS, "/data/user/0/app/secure_vault/Kids/x.mp4", allowed))
  }

  @Test fun t04_t17_multiActionBundleAndOnActionParsing() {
    val manifest = PluginManifestV2(
      id = "dev.ondalira.multi",
      name = "Multi Action",
      runtime = "js-module",
      entry = "index.mjs",
      permissions = listOf("player.read", "ui.action", "markers.write"),
      actions = listOf(
        PluginActionSpec("a1", "player.chapters", "Mark Intro"),
        PluginActionSpec("a2", "player.more", "Mark Recap"),
      ),
    )
    assertTrue(BundleActions.supported(manifest))
    // No actions-per-bundle count limit (old 1..4 cap removed).
    val many = manifest.copy(
      actions = (1..25).map { PluginActionSpec("a$it", "player.chapters", "Act $it") },
    )
    assertTrue(BundleActions.supported(many))

    val jsCode = """export function onAction(ctx, action) { return JSON.stringify({type:"bookmark",text:action.title + " @" + Math.floor(ctx.positionMs/1000) + "s"}); }"""
    val manifestJson = """{"schemaVersion":1,"id":"dev.ondalira.multi","name":"Multi Action","version":"1.0.0","runtime":"js-module","entry":"index.mjs","permissions":["player.read","ui.action","markers.write"],"actions":[{"id":"a1","slot":"player.chapters","title":"Mark Intro"},{"id":"a2","slot":"player.more","title":"Mark Recap"}]}""".toByteArray()
    val jsBytes = jsCode.toByteArray()
    val baos = ByteArrayOutputStream()
    ZipOutputStream(baos).use { zip ->
      zip.putNextEntry(ZipEntry("manifest.json")); zip.write(manifestJson); zip.closeEntry()
      zip.putNextEntry(ZipEntry("index.mjs")); zip.write(jsBytes); zip.closeEntry()
    }
    val zipBytes = baos.toByteArray()
    val sha = PluginPlatformV2.sha256Hex(zipBytes)
    val installed = InstalledBundleV2(manifest, sha, zipBytes.size.toLong(), listOf("manifest.json", "index.mjs"), jsCode)
    val decoded = BundleActions.decodeAction(installed, zipBytes, "a2")
    assertEquals("a2", decoded.spec.id)
    assertEquals(BundleActions.JsEntryKind.ON_ACTION, decoded.jsEntryKind)
    assertTrue(decoded.allowsBookmarkWrite)

    assertEquals(true to "Intro 42s", TimeScript.parseActionReturn("""{"type":"bookmark","text":"Intro 42s"}""", "Mark", true))
    assertTrue(runCatching { TimeScript.parseActionReturn("""{"type":"bookmark","text":"Intro 42s"}""", "Mark", false) }.isFailure)
    assertEquals(false to "Hello", TimeScript.parseActionReturn("""{"type":"toast","text":"Hello"}""", "Mark", false))
  }

  @Test fun t06_rollbackSnapshotRoundTripAndLegacyCompat() {
    val snap = BackupRollbackSnapshot(
      schemaVersion = 2,
      profileId = "anime",
      preferences = mapOf("ondalira_watch_inbox::k" to "S:v"),
      affectedPrefFiles = listOf("ondalira_watch_inbox"),
      bookmarks = listOf(BackupBookmarkRecord("media:1", 5000L, "Climax", 100L)),
      playlists = listOf(BackupFullPlaylistSnapshot("Favs", false, 1L, 2L, listOf(BackupPlaylistItemRecord("/a.mp4", "a.mp4", 0, 1L)))),
      watchStates = listOf(BackupWatchStateRecord("ep1", 120, 600, false, null)),
      restoreBookmarks = true,
      restorePlaylists = true,
      restoreWatchStates = true,
    )
    val decoded = EncryptedBackupV2Codec.decodeRollbackAny(EncryptedBackupV2Codec.encodeRollback(snap))
    assertEquals(snap, decoded)

    val legacy = """{"ondalira_watch_inbox::k":"S:old"}""".toByteArray()
    val decodedLegacy = EncryptedBackupV2Codec.decodeRollbackAny(legacy)
    assertEquals(1, decodedLegacy.schemaVersion)
    assertEquals("S:old", decodedLegacy.preferences["ondalira_watch_inbox::k"])
    assertFalse(decodedLegacy.restoreBookmarks)
  }

  @Test fun t08_subscriptionPollerFetchesDiffsAndEnqueuesAgainstStubServer() = runBlocking {
    var feedXml = """
      <rss version="2.0"><channel><title>Test</title>
        <item><guid>ep1</guid><title>Ep 1</title><enclosure url="https://cdn.example.org/ep1.mp4"/></item>
      </channel></rss>
    """.trimIndent()
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/feed.xml") { ex ->
      val bytes = feedXml.toByteArray()
      ex.sendResponseHeaders(200, bytes.size.toLong())
      ex.responseBody.use { it.write(bytes) }
    }
    server.start()
    try {
      val url = "http://127.0.0.1:${server.address.port}/feed.xml"
      val enqueued = mutableListOf<Triple<String, String, LinkDownloadCoordinator.Format>>()
      val fetcher: suspend (String) -> String = { target ->
        java.net.URL(target).readText()
      }
      val sub0 = DownloadSubscription("s1", url, "Test Feed", formatPresetId = "audio_only")
      // First poll seeds baseline (enqueueOnFirstPoll = false)
      val first = SubscriptionPoller.pollSubscription(
        sub = sub0,
        nowMs = 1000L,
        fetchFeed = fetcher,
        enqueueItem = { u, t, f -> enqueued += Triple(u, t, f); true },
        validator = { it },
      )
      assertEquals(0, first.newlyEnqueued.size)
      assertEquals(setOf("ep1"), first.updated.seenEntryIds)

      // Feed gains ep2 -> should enqueue ep2 with AUDIO format preset
      feedXml = """
        <rss version="2.0"><channel><title>Test</title>
          <item><guid>ep1</guid><title>Ep 1</title><enclosure url="https://cdn.example.org/ep1.mp4"/></item>
          <item><guid>ep2</guid><title>Ep 2</title><enclosure url="https://cdn.example.org/ep2.mp4"/></item>
        </channel></rss>
      """.trimIndent()
      val second = SubscriptionPoller.pollSubscription(
        sub = first.updated,
        nowMs = 2000L,
        fetchFeed = fetcher,
        enqueueItem = { u, t, f -> enqueued += Triple(u, t, f); true },
        validator = { it },
      )
      assertEquals(1, second.newlyEnqueued.size)
      assertEquals("https://cdn.example.org/ep2.mp4", enqueued.single().first)
      assertEquals(LinkDownloadCoordinator.Format.AUDIO, enqueued.single().third)
    } finally {
      server.stop(0)
    }
  }

  @Test fun t09_mediaProbeParserParsesTracksAndPlaylists() {
    val videoJson = """
      {"title":"Sample Video","formats":[
        {"format_id":"18","ext":"mp4","vcodec":"avc1.42001E","acodec":"mp4a.40.2","height":360,"width":640,"fps":30,"tbr":500,"filesize":123456},
        {"format_id":"313","ext":"webm","vcodec":"vp9","acodec":"none","height":2160,"width":3840,"fps":60,"dynamic_range":"HDR10","tbr":12000,"language":"en","filesize_approx":99999999}
      ]}
    """.trimIndent()
    val info = MediaProbeParser.parseYtdlpJson(videoJson, "https://example.org/v")
    assertFalse(info.isPlaylist)
    assertEquals(2, info.formats.size)
    assertEquals("313+bestaudio/best", info.formats.first().selector)
    assertTrue(info.formats.first().summaryLine().contains("2160p60"))
    assertTrue(info.formats.first().summaryLine().contains("HDR10"))

    val plJson = """{"title":"Course","entries":[{"id":"abc12345678","title":"Lesson 1","url":"abc12345678","duration":120}]}"""
    val pl = MediaProbeParser.parseYtdlpJson(plJson, "https://example.org/pl")
    assertTrue(pl.isPlaylist)
    assertEquals("https://www.youtube.com/watch?v=abc12345678", pl.entries.single().url)
  }

  @Test fun t10_newStateGateRequiresRenderedFrameForVideo() {
    assertFalse(PlaybackStateOps.shouldClearNewOnStart(isVideo = true, hasRenderedFrame = false, isAudio = true, paused = false, durationSeconds = 120))
    assertTrue(PlaybackStateOps.shouldClearNewOnStart(isVideo = true, hasRenderedFrame = true, isAudio = true, paused = false, durationSeconds = 120))
    assertTrue(PlaybackStateOps.shouldClearNewOnStart(isVideo = false, hasRenderedFrame = false, isAudio = true, paused = false, durationSeconds = 120))
    assertFalse(PlaybackStateOps.shouldClearNewOnStart(isVideo = false, hasRenderedFrame = false, isAudio = true, paused = true, durationSeconds = 120))
    assertFalse(PlaybackStateOps.shouldClearNewOnStart(isVideo = true, hasRenderedFrame = true, isAudio = true, paused = false, durationSeconds = 0))
  }

  @Test fun t11_watchInboxDistinctPendingDeduplicatesOverlap() {
    val count = WatchInboxStateCodec.distinctPendingCount(
      inProgressKeys = listOf("k1", "k2"),
      recentKeys = listOf("k2", "k3"),
      newItemKeys = listOf("k3", "k4"),
      downloadKeys = listOf("dl_1"),
    )
    assertEquals(5, count)
  }

  @Test fun t12_commandSearchIndexFolderRemovalAndKidsBoundary() = runBlocking {
    CommandSearchIndex.clear()
    val tmp = kotlin.io.path.createTempDirectory("ond_idx_test").toFile()
    try {
      val kidsDir = File(tmp, "Kids").apply { mkdirs() }
      val adultDir = File(tmp, "Movies").apply { mkdirs() }
      val kFile = File(kidsDir, "cartoon.mp4").apply { writeText("x") }
      val aFile = File(adultDir, "thriller.mp4").apply { writeText("x") }
      CommandSearchIndex.indexFolder(kidsDir.path, listOf(kFile), AppUserProfile.DEFAULT, emptySet())
      CommandSearchIndex.indexFolder(adultDir.path, listOf(aFile), AppUserProfile.DEFAULT, emptySet())
      assertEquals(1, CommandSearchIndex.query("mp4", AppUserProfile.KIDS, setOf("Kids")).size)
      assertEquals(0, CommandSearchIndex.query("mp4", AppUserProfile.KIDS, emptySet()).size)
      CommandSearchIndex.removeFolder(kidsDir.path)
      assertEquals(1, CommandSearchIndex.indexedFolderCount())
    } finally {
      CommandSearchIndex.clear()
      tmp.deleteRecursively()
    }
  }

  @Test fun t14_shortVideoFeed200SwipePreloadWindowStability() {
    val totalClips = 25
    for (swipe in 0 until 200) {
      val page = swipe % totalClips
      val range = ShortVideoFeedWindow.preloadIndices(page, totalClips, radius = 1)
      assertTrue(page in range)
      assertTrue(range.first >= 0 && range.last < totalClips)
      assertTrue((range.last - range.first + 1) <= 3)
    }
  }

  @Test fun t16_scopedPlaybackPrecedenceFileOverFolderOverDevice() {
    val base = PlaybackProfilePresets.builtin.first()
    val fileSnap = base.copy(id = "f", label = "FilePreset", hwDecoding = false, defaultSpeed = 1.5f, volumeNormalization = true)
    val folderSnap = base.copy(id = "fo", label = "FolderPreset")
    val deviceSnap = base.copy(id = "d", label = "DevicePreset")
    val json = kotlinx.serialization.json.Json
    val keys = ScopedPlayback.keysForPaths("file:///a/b/ep.mp4", "file:///a/b/ep.mp4", deviceModel = "Pixel 9")
    assertEquals(listOf("File", "Folder", "Device"), keys.map { it.first })
    val fKey = keys[0].second
    val foKey = keys[1].second
    val dKey = keys[2].second

    val fullMap = mapOf(
      fKey to json.encodeToString(PlaybackProfileSnapshot.serializer(), fileSnap),
      foKey to json.encodeToString(PlaybackProfileSnapshot.serializer(), folderSnap),
      dKey to json.encodeToString(PlaybackProfileSnapshot.serializer(), deviceSnap),
    )
    assertEquals("File", ScopedPlayback.resolveFromLookup(keys) { fullMap[it] }?.first)
    assertEquals("Folder", ScopedPlayback.resolveFromLookup(keys) { (fullMap - fKey)[it] }?.first)
    assertEquals("Device", ScopedPlayback.resolveFromLookup(keys) { (fullMap - fKey - foKey)[it] }?.first)
    val opts = ScopedPlayback.buildOptionMap(fileSnap)
    assertEquals("no", opts["hwdec"])
    assertEquals("dynaudnorm", opts["af"])
    assertEquals("130", opts["volume-max"])
  }

  @Test fun t11_watchInboxClearRemovesKeysAndIsolatesProfiles() {
    assertEquals("inbox_state_v2", WatchInboxStore.keyForProfile("default"))
    assertEquals("inbox_state_v2_anime", WatchInboxStore.keyForProfile("anime"))
    assertEquals("inbox_state_v2_guest", WatchInboxStore.keyForProfile("guest"))

    val state = WatchInboxState(
      pinnedKeys = setOf("ep1", "ep2"),
      snoozedUntil = mapOf("ep3" to Long.MAX_VALUE, "ep1" to 99_999L),
      mutedSources = setOf("anime"),
    )
    val removed = state.removeKeys(setOf("ep1", "ep3"))
    assertEquals(setOf("ep2"), removed.pinnedKeys)
    assertTrue(removed.snoozedUntil.isEmpty())
    assertEquals(setOf("anime"), removed.mutedSources)
  }

  @Test fun t17_pluginStorageBridgeQuotaIsolationAndOnEvent() {
    val tmp = kotlin.io.path.createTempDirectory("ond_pstore_test").toFile()
    try {
      // Mediated write + read + remove isolated per profile.
      val written = PluginStorageBridge.applyMutationsInDir(
        baseDir = tmp,
        profileId = "default",
        pluginId = "dev.ondalira.notes",
        setEntries = mapOf("last_tag" to "intro", "count" to "3"),
        removeKeys = emptyList(),
      ).getOrThrow()
      assertEquals("intro", written["last_tag"])
      assertTrue(PluginStorageBridge.readMap(tmp, "anime", "dev.ondalira.notes").isEmpty())

      val updated = PluginStorageBridge.applyMutationsInDir(
        baseDir = tmp,
        profileId = "default",
        pluginId = "dev.ondalira.notes",
        setEntries = mapOf("count" to "4"),
        removeKeys = listOf("last_tag"),
      ).getOrThrow()
      assertEquals(mapOf("count" to "4"), updated)

      // Bad key and quota rejection must fail cleanly.
      assertTrue(
        PluginStorageBridge.applyMutationsInDir(tmp, "default", "dev.ondalira.notes", mapOf("bad/key" to "v"), emptyList()).isFailure,
      )
      assertTrue(
        PluginStorageBridge.applyMutationsInDir(
          tmp, "default", "dev.ondalira.notes", mapOf("big" to "x".repeat(200)), emptyList(), quotaCheck = { false },
        ).isFailure,
      )

      // ActionScriptResult with storage mutations parses cleanly.
      val parsed = TimeScript.parseActionReturnFull(
        """{"type":"toast","text":"Saved","storageSet":{"k":"v"},"storageRemove":["old"]}""",
        "Fallback",
        canWriteBookmark = false,
      )
      assertFalse(parsed.writesBookmark)
      assertEquals("Saved", parsed.text)
      assertEquals(mapOf("k" to "v"), parsed.storageSet)
      assertEquals(listOf("old"), parsed.storageRemove)

      // Lifecycle onEvent bundle decoding works.
      val manifest = PluginManifestV2(
        id = "dev.ondalira.ev",
        name = "Lifecycle",
        runtime = "js-module",
        entry = "index.mjs",
        permissions = listOf("player.read", "ui.action"),
        actions = listOf(PluginActionSpec("onSessionEnd", "player.more", "Session End")),
      )
      val js = """export function onEvent(ctx, event) { return JSON.stringify({type:"toast",text:"ev:" + event}); }"""
      val mJson = """{"schemaVersion":1,"id":"dev.ondalira.ev","name":"Lifecycle","version":"1.0.0","runtime":"js-module","entry":"index.mjs","permissions":["player.read","ui.action"],"actions":[{"id":"onSessionEnd","slot":"player.more","title":"Session End"}]}""".toByteArray()
      val baos = ByteArrayOutputStream()
      ZipOutputStream(baos).use { zip ->
        zip.putNextEntry(ZipEntry("manifest.json")); zip.write(mJson); zip.closeEntry()
        zip.putNextEntry(ZipEntry("index.mjs")); zip.write(js.toByteArray()); zip.closeEntry()
      }
      val bytes = baos.toByteArray()
      val installed = InstalledBundleV2(manifest, PluginPlatformV2.sha256Hex(bytes), bytes.size.toLong(), listOf("manifest.json", "index.mjs"), js)
      val decoded = BundleActions.decodeAction(installed, bytes, "onSessionEnd")
      assertEquals(BundleActions.JsEntryKind.ON_EVENT, decoded.jsEntryKind)
      assertFalse(decoded.allowsBookmarkWrite)
    } finally {
      tmp.deleteRecursively()
    }
  }

  @Test fun t12_commandCatalogCoversCoreSettings() {
    assertTrue(CommandCatalog.filter("audio").any { it.title == "Audio Settings" })
    assertTrue(CommandCatalog.filter("decoder").any { it.title == "Decoder & Rendering" })
    assertTrue(CommandCatalog.filter("subtitle").any { it.title == "Subtitles Settings" })
  }
}
