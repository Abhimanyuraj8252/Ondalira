// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Increment 1: cap removal, permission enforcement, registry hardening, error isolation. */
class PluginKernelTest {

  private fun zipOf(entries: List<Pair<String, ByteArray>>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
      entries.forEach { (name, data) ->
        zip.putNextEntry(ZipEntry(name))
        zip.write(data)
        zip.closeEntry()
      }
    }
    return out.toByteArray()
  }

  private fun manifest(
    id: String = "dev.test.plugin",
    version: String = "1.0.0",
    permissions: List<String> = listOf("player.read", "ui.action"),
    dependencies: List<PluginDependency> = emptyList(),
    hostApi: PluginHostApiRange = PluginHostApiRange(1, 1),
  ) = PluginManifestV2(
    id = id,
    name = "Test $id",
    version = version,
    hostApi = hostApi,
    runtime = "js-module",
    entry = "main.mjs",
    permissions = permissions,
    actions = listOf(PluginActionSpec("act", "player.chapters", "Act")),
    dependencies = dependencies,
  )

  private fun bundle(
    manifest: PluginManifestV2 = manifest(),
    enabled: Boolean = true,
    grantScope: String = "While enabled",
  ) = InstalledBundleV2(
    manifest = manifest,
    sha256 = "0".repeat(64),
    sizeBytes = 1,
    files = listOf("manifest.json", "main.mjs"),
    entryPreview = "",
    enabled = enabled,
    grantScope = grantScope,
  )

  // ── 1. Cap removal ────────────────────────────────────────────────────────

  @Test
  fun bundleLargerThanOld512KiBCapIsAccepted() {
    val manifestJson =
      """{"schemaVersion":1,"id":"dev.test.big","name":"Big","version":"1.0.0","hostApi":{"min":1,"max":1},"runtime":"js-module","entry":"main.mjs","permissions":["player.read","ui.action"],"actions":[{"id":"act","slot":"player.chapters","title":"Act"}]}"""
    // ~900 KiB of incompressible-ish asset data: past the old 512 KiB bundle cap.
    val asset = ByteArray(900 * 1024).also { kotlin.random.Random(42).nextBytes(it) }
    val entry = "export function onPosition(positionMs) { return 'ok'; }"
    val zip = zipOf(
      listOf(
        "manifest.json" to manifestJson.encodeToByteArray(),
        "main.mjs" to entry.encodeToByteArray(),
        "assets/data.bin" to asset,
      ),
    )
    assertTrue("fixture must exceed old cap", zip.size > 512 * 1024)
    val inspected = PluginPlatformV2.inspectBundleArchive(zip).getOrThrow()
    assertEquals("dev.test.big", inspected.manifest.id)
    assertTrue("assets/data.bin" in inspected.files)
  }

  @Test
  fun scriptLargerThanOld128KiBCapPassesSandboxScan() {
    val bigScript = "// padding\n".repeat(20_000) + "export function onPosition(p) { return 'x'; }"
    assertTrue(bigScript.encodeToByteArray().size > 128 * 1024)
    assertTrue(PluginRuntimeSandbox.scanSource("js-module", bigScript).allowed)
  }

  @Test
  fun api1ActionLargerThanOld4And8KiBCapsRoundTrips() {
    val bigSource = "/*" + "x".repeat(60_000) + "*/ return 'ok'"
    val action = PlayerAction(1, "big-action", "Big", "Big", "javascript", bigSource)
    val packed = ActionPackage.pack(action)
    assertTrue("fixture must exceed old 8 KiB cap", packed.size > 8192)
    assertEquals(action, ActionPackage.read(packed))
    val json = kotlinx.serialization.json.Json.encodeToString(PlayerAction.serializer(), action)
    assertTrue(json.encodeToByteArray().size > 4096)
    assertEquals(action, ActionPackage.read(json.encodeToByteArray()))
  }

  @Test
  fun decompressionAbuseGuardIsAdaptiveNotFixedCap() {
    // Legit large asset: 200 MiB unpacked from ~200 MiB compressed passes.
    assertFalse(PluginPlatformV2.isDecompressionAbuse(200L * 1024 * 1024, 200L * 1024 * 1024))
    // Highly compressible but modest text (3 MiB from 3 KiB) passes under the floor.
    assertFalse(PluginPlatformV2.isDecompressionAbuse(3L * 1024, 3L * 1024 * 1024))
    // Zip bomb: 500 MiB unpacked from 100 KiB compressed is rejected.
    assertTrue(PluginPlatformV2.isDecompressionAbuse(100L * 1024, 500L * 1024 * 1024))
  }

  // ── 2. Permission enforcement ─────────────────────────────────────────────

  @Test
  fun permissionDenyIsClearResultNotCrash() {
    val noMarkers = bundle(manifest(permissions = listOf("player.read", "ui.action")))
    val denied = PluginPermissionBroker.check(noMarkers, "markers.write")
    assertTrue(denied is PluginPermissionBroker.Decision.Denied)
    assertTrue((denied as PluginPermissionBroker.Decision.Denied).reason.contains("markers.write"))

    val withMarkers = bundle(manifest(permissions = listOf("player.read", "ui.action", "markers.write")))
    assertTrue(PluginPermissionBroker.isAllowed(withMarkers, "markers.write"))

    // Declared but user grant is Deny / bundle disabled: still denied.
    assertFalse(PluginPermissionBroker.isAllowed(bundle(manifest(), grantScope = "Deny"), "player.read"))
    assertFalse(PluginPermissionBroker.isAllowed(bundle(manifest(), enabled = false), "player.read"))

    // storage.private and events.subscribe are enforced the same way.
    assertFalse(PluginPermissionBroker.isAllowed(noMarkers, "storage.private"))
    assertFalse(PluginPermissionBroker.isAllowed(noMarkers, "events.subscribe"))
    val full = bundle(
      manifest(permissions = listOf("player.read", "ui.action", "storage.private", "events.subscribe")),
    )
    assertTrue(PluginPermissionBroker.isAllowed(full, "storage.private"))
    assertTrue(PluginPermissionBroker.isAllowed(full, "events.subscribe"))
    assertTrue(BundleActions.supported(full.manifest))

    // network.request: no bridge, always denied; declarative-only likewise.
    val net = bundle(manifest(permissions = listOf("player.read", "ui.action", "network.request")))
    val netDecision = PluginPermissionBroker.check(net, "network.request")
    assertTrue(netDecision is PluginPermissionBroker.Decision.Denied)
    assertFalse(BundleActions.supported(net.manifest))
    // Increment 3 (final): every permission is enforced, none declarative.
    val libraryEdit = bundle(manifest(permissions = listOf("player.read", "ui.action", "library.edit")))
    assertTrue(PluginPermissionBroker.isAllowed(libraryEdit, "library.edit"))
    assertTrue("library.read" in PluginPermissionBroker.enforcedPermissions)
    assertEquals(22, PluginPermissionBroker.enforcedPermissions.size)
    assertEquals(0, PluginPermissionBroker.declarativePermissions.size)
    assertEquals(
      PluginPlatformV2.knownPermissions,
      PluginPermissionBroker.enforcedPermissions,
    )
    assertTrue("markers.write" in PluginPermissionBroker.enforcedPermissions)
  }

  // ── 3. Registry / ID catalog validation ───────────────────────────────────

  @Test
  fun registryRejectsDuplicateIdsAndBadCatalogEntries() {
    val a = bundle(manifest(id = "dev.test.a"))
    val dup = bundle(manifest(id = "dev.test.a", version = "2.0.0"))
    assertTrue(PluginRegistry.validateCatalog(listOf(a, dup)).any { it.contains("Duplicate plugin ID") })

    val future = bundle(manifest(id = "dev.test.future", hostApi = PluginHostApiRange(9, 10)))
    assertTrue(PluginRegistry.validateCatalog(listOf(future)).any { it.contains("incompatible hostApi") })

    val badVersion = bundle(manifest(id = "dev.test.badver", version = "1.0"))
    assertTrue(PluginRegistry.validateCatalog(listOf(badVersion)).any { it.contains("not semantic") })

    assertTrue(PluginRegistry.validateCatalog(listOf(a)).isEmpty())
    assertEquals(0, PluginRegistry.compareVersions("1.2.3", "1.2.3"))
    assertTrue(PluginRegistry.compareVersions("1.10.0", "1.9.9")!! > 0)
  }

  @Test
  fun registryDependencyChecks() {
    val lib = bundle(manifest(id = "dev.test.lib", version = "1.5.0"))
    val needsLib = bundle(
      manifest(id = "dev.test.app", dependencies = listOf(PluginDependency("dev.test.lib", "1.0.0"))),
    )
    assertTrue(PluginRegistry.validateCatalog(listOf(lib, needsLib)).isEmpty())
    assertTrue(PluginRegistry.dependenciesSatisfied(needsLib, listOf(lib, needsLib)))

    // Missing dependency.
    assertTrue(
      PluginRegistry.validateCatalog(listOf(needsLib)).any { it.contains("missing dependency") },
    )
    assertFalse(PluginRegistry.dependenciesSatisfied(needsLib, listOf(needsLib)))

    // Dependency below minimum version.
    val oldLib = bundle(manifest(id = "dev.test.lib", version = "0.9.0"))
    assertTrue(
      PluginRegistry.validateCatalog(listOf(oldLib, needsLib)).any { it.contains("needs >=") },
    )
    assertFalse(PluginRegistry.dependenciesSatisfied(needsLib, listOf(oldLib, needsLib)))

    // Dependency installed but disabled: not satisfied.
    val disabledLib = bundle(manifest(id = "dev.test.lib", version = "1.5.0"), enabled = false)
    assertFalse(PluginRegistry.dependenciesSatisfied(needsLib, listOf(disabledLib, needsLib)))

    // Cycle.
    val x = bundle(manifest(id = "dev.test.x", dependencies = listOf(PluginDependency("dev.test.y"))))
    val y = bundle(manifest(id = "dev.test.y", dependencies = listOf(PluginDependency("dev.test.x"))))
    assertTrue(PluginRegistry.validateCatalog(listOf(x, y)).any { it.contains("Dependency cycle") })
  }

  @Test
  fun registryEnableDisableTransitions() {
    val lib = bundle(manifest(id = "dev.test.lib"), enabled = false)
    val app = bundle(
      manifest(id = "dev.test.app", dependencies = listOf(PluginDependency("dev.test.lib"))),
      enabled = false,
    )
    // Enabling app while its dependency is disabled is refused with a reason.
    val refused = PluginRegistry.withEnabled(listOf(lib, app), "dev.test.app", enabled = true)
    assertTrue(refused.isFailure)
    // Enable lib first, then app succeeds and state is in the returned list
    // (which the store persists).
    val step1 = PluginRegistry.withEnabled(listOf(lib, app), "dev.test.lib", enabled = true).getOrThrow()
    val step2 = PluginRegistry.withEnabled(step1, "dev.test.app", enabled = true).getOrThrow()
    assertTrue(step2.all { it.enabled })
    // Disabling always succeeds; unknown ID fails cleanly.
    val step3 = PluginRegistry.withEnabled(step2, "dev.test.app", enabled = false).getOrThrow()
    assertFalse(step3.first { it.manifest.id == "dev.test.app" }.enabled)
    assertTrue(PluginRegistry.withEnabled(step3, "dev.test.nope", enabled = true).isFailure)
  }

  @Test
  fun manifestDependenciesParseFromArchive() {
    val manifestJson =
      """{"schemaVersion":1,"id":"dev.test.dep","name":"Dep","version":"1.0.0","hostApi":{"min":1,"max":1},"runtime":"js-module","entry":"main.mjs","permissions":["player.read","ui.action"],"actions":[{"id":"act","slot":"player.chapters","title":"Act"}],"dependencies":[{"id":"dev.test.lib","minVersion":"1.2.0"}]}"""
    val zip = zipOf(
      listOf(
        "manifest.json" to manifestJson.encodeToByteArray(),
        "main.mjs" to "export function onPosition(p) { return 'x'; }".encodeToByteArray(),
      ),
    )
    val inspected = PluginPlatformV2.inspectBundleArchive(zip).getOrThrow()
    assertEquals(listOf(PluginDependency("dev.test.lib", "1.2.0")), inspected.manifest.dependencies)
    // Self-dependency is rejected at inspect time.
    val selfJson = manifestJson.replace("dev.test.lib", "dev.test.dep")
    val selfZip = zipOf(
      listOf(
        "manifest.json" to selfJson.encodeToByteArray(),
        "main.mjs" to "export function onPosition(p) { return 'x'; }".encodeToByteArray(),
      ),
    )
    assertTrue(PluginPlatformV2.inspectBundleArchive(selfZip).isFailure)
  }

  // ── 4. Error isolation ────────────────────────────────────────────────────

  @Test
  fun pluginExceptionIsIsolatedAsFailureResult() {
    val ok = PluginErrorIsolation.run { 42 }
    assertEquals(42, ok.getOrThrow())
    val boom = PluginErrorIsolation.run<Int> { throw IllegalStateException("plugin exploded") }
    assertTrue(boom.isFailure)
    assertEquals("plugin exploded", boom.exceptionOrNull()?.message)
    // Host keeps working after a plugin failure.
    assertEquals("alive", PluginErrorIsolation.run { "alive" }.getOrThrow())
  }

  @Test
  fun errorIsolationNeverSwallowsCancellation() {
    try {
      PluginErrorIsolation.run<Int> { throw CancellationException("cancelled") }
      fail("CancellationException must propagate")
    } catch (expected: CancellationException) {
      // expected
    }
    runBlocking {
      val failed = PluginErrorIsolation.runSuspend<Int> { throw RuntimeException("async boom") }
      assertTrue(failed.isFailure)
      try {
        PluginErrorIsolation.runSuspend<Int> { throw CancellationException("cancelled") }
        fail("CancellationException must propagate")
      } catch (expected: CancellationException) {
        // expected
      }
    }
  }
}
