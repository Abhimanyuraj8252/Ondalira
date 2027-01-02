/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.preferences

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Increment 3 (final permissions): the last 7 declarative permissions. */
class PluginFinalPermissionsTest {

  private val finalPermissions = listOf(
    "library.edit", "files.pick", "files.export", "ui.theme",
    "subtitles.write", "downloads.enqueue", "tools.run",
  )

  private fun manifest(
    permissions: List<String> = listOf("player.read", "ui.action") + finalPermissions,
  ) = PluginManifestV2(
    id = "dev.test.final",
    name = "Final Test",
    version = "1.0.0",
    runtime = "js-module",
    entry = "main.mjs",
    permissions = permissions,
    actions = listOf(PluginActionSpec("act", "player.chapters", "Act")),
  )

  private fun bundle(
    manifest: PluginManifestV2 = manifest(),
    enabled: Boolean = true,
    grantScope: String = "While enabled",
  ) = InstalledBundleV2(
    manifest = manifest,
    sha256 = "0".repeat(64),
    sizeBytes = 1L,
    files = listOf("manifest.json", "main.mjs"),
    entryPreview = "",
    enabled = enabled,
    grantScope = grantScope,
  )

  @Test
  fun allTwentyTwoPermissionsEnforcedNoneDeclarative() {
    assertEquals(22, PluginPermissionBroker.enforcedPermissions.size)
    assertTrue(PluginPermissionBroker.declarativePermissions.isEmpty())
    assertEquals(
      PluginPlatformV2.knownPermissions,
      PluginPermissionBroker.enforcedPermissions,
    )
    val full = bundle()
    finalPermissions.forEach { permission ->
      assertTrue(permission, PluginPermissionBroker.isAllowed(full, permission))
    }
    assertTrue(BundleActions.supported(full.manifest))
    // Not declared / grant Deny / disabled: clear deny for each of the 7.
    val bare = bundle(manifest(listOf("player.read", "ui.action")))
    finalPermissions.forEach { permission ->
      val decision = PluginPermissionBroker.check(bare, permission)
      assertTrue(permission, decision is PluginPermissionBroker.Decision.Denied)
      assertTrue((decision as PluginPermissionBroker.Decision.Denied).reason.contains(permission))
      assertFalse(PluginPermissionBroker.isAllowed(bundle(grantScope = "Deny"), permission))
      assertFalse(PluginPermissionBroker.isAllowed(bundle(enabled = false), permission))
    }
    // network.request remains enforced-by-absence.
    val net = bundle(manifest(listOf("player.read", "ui.action", "network.request")))
    assertFalse(PluginPermissionBroker.isAllowed(net, "network.request"))
    assertFalse(BundleActions.supported(net.manifest))
  }

  @Test
  fun newOpsMapToPermissions() {
    assertEquals("downloads.enqueue", PluginHostCapabilities.permissionForOp("downloadEnqueue"))
    assertEquals("subtitles.write", PluginHostCapabilities.permissionForOp("subtitleAdd"))
    assertEquals("subtitles.write", PluginHostCapabilities.permissionForOp("subtitleSelect"))
    assertEquals("files.pick", PluginHostCapabilities.permissionForOp("filePick"))
    assertEquals("files.export", PluginHostCapabilities.permissionForOp("fileExport"))
    assertEquals("library.edit", PluginHostCapabilities.permissionForOp("libraryRename"))
    assertEquals("library.edit", PluginHostCapabilities.permissionForOp("libraryDelete"))
    assertEquals("library.edit", PluginHostCapabilities.permissionForOp("libraryMove"))
    assertEquals("ui.theme", PluginHostCapabilities.permissionForOp("themeSet"))
    assertEquals("ui.theme", PluginHostCapabilities.permissionForOp("themeClear"))
    assertEquals("tools.run", PluginHostCapabilities.permissionForOp("toolRun"))
    assertNull(PluginHostCapabilities.permissionForOp("shell"))
  }

  @Test
  fun validNewCommandsPassValidation() {
    val commands = listOf(
      PluginHostCommand("downloadEnqueue", url = "https://example.com/movie.mp4", title = "Movie"),
      PluginHostCommand("subtitleAdd", uri = "file:///storage/emulated/0/Movies/movie.srt"),
      PluginHostCommand(
        "subtitleAdd",
        fileName = "subs.vtt",
        content = "WEBVTT\n\n00:00.000 --> 00:01.000\nHi",
      ),
      PluginHostCommand("subtitleSelect", trackId = 0),
      PluginHostCommand("subtitleSelect", trackId = 3),
      PluginHostCommand("filePick", mimeType = "video/*"),
      PluginHostCommand("fileExport", fileName = "notes.txt", content = "hello", mimeType = "text/plain"),
      PluginHostCommand(
        "fileExport",
        uri = "content://media/external/video/1",
        fileName = "movie.mp4",
      ),
      PluginHostCommand(
        "libraryRename",
        uri = "content://media/external/video/1",
        newName = "Renamed.mp4",
      ),
      PluginHostCommand("libraryDelete", uri = "content://media/external/video/1"),
      PluginHostCommand(
        "libraryMove",
        uri = "content://media/external/video/1",
        destinationPath = "/storage/emulated/0/Movies",
      ),
      PluginHostCommand("themeSet", accent = "#FF6B35", surface = "#101820"),
      PluginHostCommand("themeClear"),
      PluginHostCommand("toolRun", toolId = "media_studio"),
    )
    val result = PluginHostCapabilities.validateCommands(bundle(), commands)
    assertTrue(result.exceptionOrNull()?.message ?: "", result.isSuccess)
  }

  @Test
  fun invalidNewCommandsAreRefused() {
    val invalid = listOf(
      // downloads.enqueue URL validation
      PluginHostCommand("downloadEnqueue", url = "ftp://example.com/movie.mp4"),
      PluginHostCommand("downloadEnqueue", url = "https://user:pass@example.com/movie.mp4"),
      PluginHostCommand("downloadEnqueue", url = "https:///movie.mp4"),
      PluginHostCommand("downloadEnqueue", url = "not a url"),
      PluginHostCommand("downloadEnqueue"),
      // subtitles.write: no network fetch, subtitle files only
      PluginHostCommand("subtitleAdd", uri = "https://example.com/subs.srt"),
      PluginHostCommand("subtitleAdd", uri = "file:///storage/emulated/0/movie.mp4"),
      PluginHostCommand("subtitleAdd", fileName = "evil.sh", content = "rm -rf"),
      PluginHostCommand("subtitleAdd", fileName = "../subs.srt", content = "x"),
      PluginHostCommand(
        "subtitleAdd",
        uri = "file:///a.srt",
        fileName = "a.srt",
        content = "x",
      ),
      PluginHostCommand("subtitleSelect", trackId = -1),
      // files.pick/export shape
      PluginHostCommand("filePick", mimeType = "not a mime"),
      PluginHostCommand("fileExport", fileName = "x.txt"),
      PluginHostCommand(
        "fileExport",
        uri = "content://media/external/video/1",
        fileName = "../x.mp4",
        content = "both",
      ),
      PluginHostCommand("fileExport", fileName = "a/b.txt", content = "x"),
      // library.edit shape
      PluginHostCommand("libraryRename", uri = "content://x/1", newName = "a/b.mp4"),
      PluginHostCommand("libraryDelete"),
      PluginHostCommand(
        "libraryMove",
        uri = "content://x/1",
        destinationPath = "relative/folder",
      ),
      // ui.theme tokens
      PluginHostCommand("themeSet", accent = "orange"),
      PluginHostCommand("themeSet", accent = "#FF6B35", surface = "#12345"),
      // tools.run whitelist
      PluginHostCommand("toolRun", toolId = "rm_rf"),
      PluginHostCommand("toolRun"),
    )
    invalid.forEach { command ->
      val result = PluginHostCapabilities.validateCommands(bundle(), listOf(command))
      assertTrue("${command.op} should be refused", result.isFailure)
    }
    // Broker gate: same valid command without the permission declared.
    val bare = bundle(manifest(listOf("player.read", "ui.action")))
    val denied = PluginHostCapabilities.validateCommands(
      bare,
      listOf(PluginHostCommand("downloadEnqueue", url = "https://example.com/a.mp4")),
    )
    assertTrue(denied.isFailure)
    assertTrue(denied.exceptionOrNull()!!.message!!.contains("downloads.enqueue"))
  }

  @Test
  fun downloadUrlValidation() {
    assertTrue(
      PluginHostCapabilities.validateDownloadUrl("https://cdn.example.com/a/b.mp4?x=1").isSuccess,
    )
    assertTrue(PluginHostCapabilities.validateDownloadUrl("http://example.com/a.mp4").isSuccess)
    assertTrue(PluginHostCapabilities.validateDownloadUrl("javascript:alert(1)").isFailure)
    assertTrue(PluginHostCapabilities.validateDownloadUrl("file:///etc/passwd").isFailure)
    assertTrue(PluginHostCapabilities.validateDownloadUrl("https://example.com/a b.mp4").isFailure)
    assertTrue(PluginHostCapabilities.validateDownloadUrl(null).isFailure)
  }

  @Test
  fun pendingRequestsAreBrokerGatedAndBounded() {
    PluginPendingRequests.clear()
    try {
      val request = PluginPendingRequest(
        kind = PluginPendingKind.LIBRARY_DELETE,
        pluginId = "dev.test.final",
        pluginName = "Final Test",
        uri = "content://media/external/video/1",
        title = "movie.mp4",
      )
      assertEquals("Delete \"movie.mp4\" from your library", request.describe())
      // Without library.edit declared: denied, nothing queued.
      val bare = bundle(manifest(listOf("player.read", "ui.action")))
      assertTrue(PluginPendingRequests.enqueue(bare, request).isFailure)
      assertTrue(PluginPendingRequests.pending.value.isEmpty())
      // Plugin mismatch is refused even with the permission.
      assertTrue(
        PluginPendingRequests.enqueue(
          bundle(),
          request.copy(pluginId = "dev.test.other"),
        ).isFailure,
      )
      assertTrue(PluginPendingRequests.enqueue(bundle(), request).isSuccess)
      assertEquals(1, PluginPendingRequests.pending.value.size)
      PluginPendingRequests.consume(request)
      assertTrue(PluginPendingRequests.pending.value.isEmpty())
      // Queue bound: a plugin cannot stack unbounded dialogs.
      repeat(PluginPendingRequests.MAX_PENDING) {
        assertTrue(PluginPendingRequests.enqueue(bundle(), request).isSuccess)
      }
      assertTrue(PluginPendingRequests.enqueue(bundle(), request).isFailure)
    } finally {
      PluginPendingRequests.clear()
    }
  }

  @Test
  fun themeHexParsing() {
    assertTrue(PluginThemeStore.isValidHexColor("#FF6B35"))
    assertTrue(PluginThemeStore.isValidHexColor("#80FF6B35"))
    assertFalse(PluginThemeStore.isValidHexColor("FF6B35"))
    assertFalse(PluginThemeStore.isValidHexColor("#FF6B3"))
    assertFalse(PluginThemeStore.isValidHexColor("#GGGGGG"))
    assertEquals(0xFFFF6B35L, PluginThemeStore.parseHexColor("#FF6B35"))
    assertEquals(0x80FF6B35L, PluginThemeStore.parseHexColor("#80FF6B35"))
    assertNull(PluginThemeStore.parseHexColor("orange"))
  }

  @Test
  fun pickResultStoreRoundTrips() {
    val dir = Files.createTempDirectory("plugin-picks").toFile()
    try {
      assertNull(PluginPickResultStore.read(dir, "dev.test.final"))
      val picked = PluginPickedFile(
        uri = "content://com.android.providers.media.documents/document/video%3A1",
        name = "movie.mp4",
        mimeType = "video/mp4",
        sizeBytes = 1234L,
        pickedAtMs = 42L,
      )
      PluginPickResultStore.write(dir, "dev.test.final", picked)
      assertEquals(picked, PluginPickResultStore.read(dir, "dev.test.final"))
      assertNull(PluginPickResultStore.read(dir, "dev.test.other"))
    } finally {
      dir.deleteRecursively()
    }
  }

  @Test
  fun toolWhitelistHasUniqueRealIds() {
    val ids = ToolsHubCatalog.all.map { it.id }
    assertEquals("tool IDs must be unique", ids.size, ids.distinct().size)
    assertEquals(ids.toSet(), PluginHostCapabilities.whitelistedToolIds())
    assertTrue("media_studio" in PluginHostCapabilities.whitelistedToolIds())
    assertTrue("user_profiles" in PluginHostCapabilities.whitelistedToolIds())
    assertEquals("Local Media Studio", PluginHostCapabilities.toolTitle("media_studio"))
    assertNull(PluginHostCapabilities.toolTitle("nope"))
  }

  @Test
  fun actionReturnParsesNewCommandFields() {
    val raw = """{"type":"toast","text":"Queued","commands":[
      {"op":"downloadEnqueue","url":"https://example.com/a.mp4","title":"A"},
      {"op":"themeSet","accent":"#FF6B35"},
      {"op":"toolRun","toolId":"diagnostics"}]}"""
    val parsed = TimeScript.parseActionReturnFull(raw, "Act", canWriteBookmark = false)
    assertEquals(3, parsed.commands.size)
    assertEquals("https://example.com/a.mp4", parsed.commands[0].url)
    assertEquals("#FF6B35", parsed.commands[1].accent)
    assertEquals("diagnostics", parsed.commands[2].toolId)
  }
}
