// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Increment 2: host capabilities, count-limit removal, streamed install inspection. */
class PluginHostCapabilitiesTest {

  private val hostPermissions = listOf(
    "player.control", "queue.write", "library.read", "ui.panel",
    "subtitles.read", "downloads.read", "settings.own",
  )

  private fun manifest(
    permissions: List<String> = listOf("player.read", "ui.action") + hostPermissions,
    actions: List<PluginActionSpec> = listOf(PluginActionSpec("act", "player.panel", "Act")),
    settings: List<PluginSettingSpec> = listOf(
      PluginSettingSpec("skipSeconds", "Skip seconds", "number", "45"),
      PluginSettingSpec("autoSkip", "Auto skip", "boolean", "false"),
    ),
  ) = PluginManifestV2(
    id = "dev.test.host",
    name = "Host Test",
    version = "1.0.0",
    runtime = "js-module",
    entry = "main.mjs",
    permissions = permissions,
    actions = actions,
    settings = settings,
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
  fun newPermissionsEnforcedAndSupported() {
    val full = bundle()
    hostPermissions.forEach { permission ->
      assertTrue(permission, PluginPermissionBroker.isAllowed(full, permission))
    }
    assertTrue(BundleActions.supported(full.manifest))

    // Not declared -> clear deny for every new permission.
    val bare = bundle(
      manifest(
        permissions = listOf("player.read", "ui.action"),
        actions = listOf(PluginActionSpec("act", "player.chapters", "Act")),
        settings = emptyList(),
      ),
    )
    hostPermissions.forEach { permission ->
      val decision = PluginPermissionBroker.check(bare, permission)
      assertTrue(permission, decision is PluginPermissionBroker.Decision.Denied)
      assertTrue((decision as PluginPermissionBroker.Decision.Denied).reason.contains(permission))
    }
    // Declared but grant Deny / disabled -> still denied.
    assertFalse(PluginPermissionBroker.isAllowed(bundle(grantScope = "Deny"), "player.control"))
    assertFalse(PluginPermissionBroker.isAllowed(bundle(enabled = false), "queue.write"))

    // Panel slot without ui.panel, and settings without settings.own, are not executable.
    assertFalse(
      BundleActions.supported(
        manifest(permissions = listOf("player.read", "ui.action"), settings = emptyList()),
      ),
    )
    assertFalse(
      BundleActions.supported(
        manifest(permissions = listOf("player.read", "ui.action", "ui.panel")),
      ),
    )
    // Increment 3: downloads.enqueue has a real host capability now.
    assertTrue(
      BundleActions.supported(
        manifest(
          permissions = listOf("player.read", "ui.action", "downloads.enqueue"),
          actions = listOf(PluginActionSpec("act", "player.chapters", "Act")),
          settings = emptyList(),
        ),
      ),
    )
    // network.request still has no bridge and keeps the bundle non-executable.
    assertFalse(
      BundleActions.supported(
        manifest(
          permissions = listOf("player.read", "ui.action", "network.request"),
          actions = listOf(PluginActionSpec("act", "player.chapters", "Act")),
          settings = emptyList(),
        ),
      ),
    )
  }

  @Test
  fun commandValidationIsBrokerGated() {
    val commands = listOf(
      PluginHostCommand("pause"),
      PluginHostCommand("seekBy", offsetMs = 45_000L),
      PluginHostCommand("setSpeed", speed = 1.5),
      PluginHostCommand("queueAdd", uri = "content://media/external/video/1", title = "Next", next = true),
      PluginHostCommand("queueRemove", index = 2),
      PluginHostCommand("queueMove", fromIndex = 3, toIndex = 1),
    )
    assertTrue(PluginHostCapabilities.validateCommands(bundle(), commands).isSuccess)

    // Without player.control / queue.write declared: clear deny, not a crash.
    val bare = bundle(
      manifest(
        permissions = listOf("player.read", "ui.action"),
        actions = listOf(PluginActionSpec("act", "player.chapters", "Act")),
        settings = emptyList(),
      ),
    )
    val denied = PluginHostCapabilities.validateCommands(bare, commands)
    assertTrue(denied.isFailure)
    assertTrue(denied.exceptionOrNull()!!.message!!.contains("player.control"))

    // Bad parameters and unknown ops are refused.
    assertTrue(
      PluginHostCapabilities.validateCommands(
        bundle(), listOf(PluginHostCommand("setSpeed", speed = 99.0)),
      ).isFailure,
    )
    assertTrue(
      PluginHostCapabilities.validateCommands(
        bundle(), listOf(PluginHostCommand("queueAdd", uri = "javascript:alert(1)")),
      ).isFailure,
    )
    assertTrue(
      PluginHostCapabilities.validateCommands(
        bundle(), listOf(PluginHostCommand("shell", uri = "rm -rf")),
      ).isFailure,
    )
    assertTrue(
      PluginHostCapabilities.validateCommands(
        bundle(), listOf(PluginHostCommand("seekTo", positionMs = -5L)),
      ).isFailure,
    )
  }

  @Test
  fun settingsStoreDeclaredKeysOnly() {
    val dir = Files.createTempDirectory("plugin-settings").toFile()
    try {
      val m = manifest()
      // Defaults from the manifest.
      assertEquals(
        mapOf("skipSeconds" to "45", "autoSkip" to "false"),
        PluginSettingsStore.read(dir, m),
      )
      val updated = PluginSettingsStore.applyMutations(
        dir, m, mapOf("skipSeconds" to "60", "autoSkip" to "true"),
      ).getOrThrow()
      assertEquals("60", updated["skipSeconds"])
      assertEquals(updated, PluginSettingsStore.read(dir, m))
      // Undeclared key and wrong type are clear errors.
      assertTrue(PluginSettingsStore.applyMutations(dir, m, mapOf("nope" to "1")).isFailure)
      assertTrue(PluginSettingsStore.applyMutations(dir, m, mapOf("autoSkip" to "yes")).isFailure)
      assertTrue(PluginSettingsStore.applyMutations(dir, m, mapOf("skipSeconds" to "abc")).isFailure)
    } finally {
      dir.deleteRecursively()
    }
  }

  @Test
  fun panelPublishIsBrokerGated() {
    PluginPanelState.clear()
    val bare = bundle(
      manifest(
        permissions = listOf("player.read", "ui.action"),
        actions = listOf(PluginActionSpec("act", "player.chapters", "Act")),
        settings = emptyList(),
      ),
    )
    assertTrue(PluginPanelState.publish(bare, "Title", listOf("line")).isFailure)
    assertEquals(null, PluginPanelState.content.value)
    assertTrue(PluginPanelState.publish(bundle(), "Title", listOf("one", "two")).isSuccess)
    assertEquals(listOf("one", "two"), PluginPanelState.content.value?.lines)
    PluginPanelState.clear()
    assertEquals(null, PluginPanelState.content.value)
  }

  @Test
  fun actionReturnParsesCommandsSettingsAndPanel() {
    val raw = """{"type":"panel","text":"Panel","panelLines":["a","b"],
      "commands":[{"op":"seekBy","offsetMs":45000},{"op":"pause"}],
      "settingsSet":{"skipSeconds":"60"}}"""
    val parsed = TimeScript.parseActionReturnFull(raw, "Act", canWriteBookmark = false)
    assertEquals(listOf("a", "b"), parsed.panelLines)
    assertEquals(2, parsed.commands.size)
    assertEquals("seekBy", parsed.commands[0].op)
    assertEquals(45_000L, parsed.commands[0].offsetMs)
    assertEquals(mapOf("skipSeconds" to "60"), parsed.settingsSet)
  }

  @Test
  fun noActionsPerBundleLimit() {
    val many = manifest(
      actions = (1..40).map { PluginActionSpec("a$it", "player.chapters", "Act $it") },
    )
    assertTrue(BundleActions.supported(many))
  }

  @Test
  fun signedCatalogHasNoTwelveActionLimit() {
    val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    val der = keyPair.public.encoded
    val pin = ActionPackage.hash(der)
    val packages = (1..20).map { i ->
      Base64.getEncoder().encodeToString(
        ActionPackage.pack(PlayerAction(1, "action-$i", "Action $i", "Label $i", "bookmark")),
      )
    }
    val payload = """{"api":1,"revision":1,"packages":[${packages.joinToString(",") { "\"$it\"" }}]}"""
    val signer = Signature.getInstance("SHA256withRSA").apply {
      initSign(keyPair.private)
      update(payload.encodeToByteArray())
    }
    val raw = listOf(
      Base64.getEncoder().encodeToString(der),
      Base64.getEncoder().encodeToString(signer.sign()),
      payload,
    ).joinToString("\n")
    val catalog = SignedCatalog.verify(raw, pin)
    assertEquals(20, catalog.actions.size)
  }

  private fun zipFile(entries: List<Pair<String, ByteArray>>): File {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
      entries.forEach { (name, data) ->
        zip.putNextEntry(ZipEntry(name))
        zip.write(data)
        zip.closeEntry()
      }
    }
    val file = Files.createTempFile("plugin-bundle", ".vqp").toFile()
    file.writeBytes(out.toByteArray())
    return file
  }

  @Test
  fun streamedFileInspectionHandlesLargeAssets() {
    val manifestJson =
      """{"schemaVersion":1,"id":"dev.test.streamed","name":"Streamed","version":"1.0.0","hostApi":{"min":1,"max":1},"runtime":"js-module","entry":"main.mjs","permissions":["player.read","ui.action","player.control"],"actions":[{"id":"act","slot":"player.chapters","title":"Act"}]}"""
    // ~2 MiB asset: streamed past during inspection, never retained.
    val asset = ByteArray(2 * 1024 * 1024) { (it * 31 % 251).toByte() }
    val entry = "export function onAction(ctx, action) { return 'ok'; }"
    val file = zipFile(
      listOf(
        "assets/big.bin" to asset,
        "manifest.json" to manifestJson.encodeToByteArray(),
        "main.mjs" to entry.encodeToByteArray(),
      ),
    )
    try {
      val inspected = PluginPlatformV2.inspectBundleArchiveFile(file).getOrThrow()
      assertEquals("dev.test.streamed", inspected.manifest.id)
      assertEquals(file.length(), inspected.sizeBytes)
      assertEquals(PluginPlatformV2.sha256Hex(file), inspected.sha256)
      assertTrue("assets/big.bin" in inspected.files)
      assertEquals(
        listOf("assets/big.bin", "manifest.json", "main.mjs"),
        PluginPlatformV2.archiveEntryNames(file),
      )
      assertEquals(
        entry,
        PluginPlatformV2.readEntryBytes(file, "main.mjs")!!.decodeToString(),
      )
      // File-based decode (execute path) works without loading the asset.
      val decoded = BundleActions.decodeActionFromFile(inspected, file, "act")
      assertEquals(BundleActions.JsEntryKind.ON_ACTION, decoded.jsEntryKind)
    } finally {
      file.delete()
    }
  }

  @Test
  fun streamedInspectionRejectsTraversalAndUndeclaredSettings() {
    val traversal = zipFile(
      listOf(
        "manifest.json" to """{"schemaVersion":1,"id":"dev.test.bad","name":"Bad","version":"1.0.0","runtime":"js-module","entry":"main.mjs","permissions":[],"actions":[]}""".encodeToByteArray(),
        "../evil.mjs" to "x".encodeToByteArray(),
        "main.mjs" to "export function onAction(ctx, action) { return 'x'; }".encodeToByteArray(),
      ),
    )
    val settingsNoPermission = zipFile(
      listOf(
        "manifest.json" to """{"schemaVersion":1,"id":"dev.test.settings","name":"S","version":"1.0.0","runtime":"js-module","entry":"main.mjs","permissions":["player.read","ui.action"],"actions":[{"id":"a","slot":"player.chapters","title":"A"}],"settings":[{"key":"k","title":"K","type":"boolean","defaultValue":"false"}]}""".encodeToByteArray(),
        "main.mjs" to "export function onAction(ctx, action) { return 'x'; }".encodeToByteArray(),
      ),
    )
    try {
      assertTrue(PluginPlatformV2.inspectBundleArchiveFile(traversal).isFailure)
      val rejected = PluginPlatformV2.inspectBundleArchiveFile(settingsNoPermission)
      assertTrue(rejected.isFailure)
      assertTrue(rejected.exceptionOrNull()!!.message!!.contains("settings.own"))
    } finally {
      traversal.delete()
      settingsNoPermission.delete()
    }
  }
}
