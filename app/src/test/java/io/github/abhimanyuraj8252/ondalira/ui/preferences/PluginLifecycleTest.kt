// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 7 lifecycle: update consent diffing, install/update policy,
 * previous-version rollback records, crash watchdog, backup/restore
 * planning. Pure logic only — no Android, no execution.
 */
class PluginLifecycleTest {

  private fun manifest(
    id: String = "dev.test.plugin",
    version: String = "1.0.0",
    permissions: List<String> = listOf("player.read", "ui.action"),
    allowedDomains: List<String> = emptyList(),
    settings: List<PluginSettingSpec> = emptyList(),
  ) = PluginManifestV2(
    id = id,
    name = "Test $id",
    version = version,
    runtime = "js-module",
    entry = "main.mjs",
    permissions = permissions,
    allowedDomains = allowedDomains,
    actions = listOf(PluginActionSpec("act", "player.chapters", "Act")),
    settings = settings,
  )

  private fun bundle(
    manifest: PluginManifestV2 = manifest(),
    sha256: String = "a".repeat(64),
    enabled: Boolean = true,
    grantScope: String = "While enabled",
    failureCount: Int = 0,
    lastError: String? = null,
    previous: PreviousBundleV2? = null,
    pendingConsent: List<String> = emptyList(),
  ) = InstalledBundleV2(
    manifest = manifest,
    sha256 = sha256,
    sizeBytes = 10,
    files = listOf("manifest.json", "main.mjs"),
    entryPreview = "",
    enabled = enabled,
    grantScope = grantScope,
    failureCount = failureCount,
    lastError = lastError,
    installedAtMs = 1000L,
    previous = previous,
    pendingConsent = pendingConsent,
  )

  // ── Consent diff ──────────────────────────────────────────────────────────

  @Test
  fun `diff reports added and removed permissions and domains`() {
    val diff =
      PluginConsentDiff.between(
        manifest(permissions = listOf("player.read", "ui.action"), allowedDomains = listOf("api.example.com")),
        manifest(
          version = "1.1.0",
          permissions = listOf("player.read", "network.request"),
          allowedDomains = listOf("API.example.com", "*.example.org"),
        ),
      )
    assertEquals(listOf("network.request"), diff.addedPermissions)
    assertEquals(listOf("ui.action"), diff.removedPermissions)
    assertEquals(listOf("*.example.org"), diff.addedDomains)
    assertEquals(emptyList<String>(), diff.removedDomains)
    assertFalse(diff.isDowngrade)
    assertTrue(diff.requiresConsent)
    assertEquals(listOf("network.request", "domain:*.example.org"), diff.pendingConsentItems)
  }

  @Test
  fun `removals alone never require consent`() {
    val diff =
      PluginConsentDiff.between(
        manifest(permissions = listOf("player.read", "ui.action", "markers.write")),
        manifest(version = "2.0.0", permissions = listOf("player.read")),
      )
    assertFalse(diff.requiresConsent)
    assertEquals(emptyList<String>(), diff.pendingConsentItems)
  }

  @Test
  fun `downgrade requires consent`() {
    val diff =
      PluginConsentDiff.between(
        manifest(version = "2.0.0"),
        manifest(version = "1.9.9"),
      )
    assertTrue(diff.isDowngrade)
    assertTrue(diff.requiresConsent)
    assertEquals(listOf("version downgrade (v2.0.0 → v1.9.9)"), diff.pendingConsentItems)
  }

  // ── Install / update policy ───────────────────────────────────────────────

  @Test
  fun `fresh install is disabled and denied`() {
    val plan = PluginUpdatePolicy.plan(null, bundle(enabled = true, grantScope = "Always"))
    assertFalse(plan.isUpdate)
    assertFalse(plan.preservePrevious)
    assertFalse(plan.enabled)
    assertEquals("Deny", plan.grantScope)
    assertEquals(emptyList<String>(), plan.pendingConsent)
  }

  @Test
  fun `reinstalling the identical package keeps state untouched`() {
    val existing =
      bundle(
        enabled = true,
        grantScope = "Always",
        failureCount = 2,
        lastError = "boom",
        pendingConsent = listOf("network.request"),
      )
    val plan = PluginUpdatePolicy.plan(existing, bundle(manifest(version = "1.0.0")))
    assertTrue(plan.samePackage)
    assertFalse(plan.preservePrevious)
    assertTrue(plan.enabled)
    assertEquals("Always", plan.grantScope)
    assertEquals(listOf("network.request"), plan.pendingConsent)
    assertFalse(plan.resetFailures)
  }

  @Test
  fun `update asking for nothing new keeps enabled state and grant`() {
    val existing = bundle(enabled = true, grantScope = "While enabled")
    val incoming = bundle(manifest(version = "1.1.0"), sha256 = "b".repeat(64))
    val plan = PluginUpdatePolicy.plan(existing, incoming)
    assertTrue(plan.isUpdate)
    assertTrue(plan.preservePrevious)
    assertTrue(plan.enabled)
    assertEquals("While enabled", plan.grantScope)
    assertEquals(emptyList<String>(), plan.pendingConsent)
    assertTrue(plan.resetFailures)
  }

  @Test
  fun `allow once never carries across a code change`() {
    val existing = bundle(enabled = true, grantScope = "Allow once")
    val incoming = bundle(manifest(version = "1.0.1"), sha256 = "b".repeat(64))
    val plan = PluginUpdatePolicy.plan(existing, incoming)
    assertFalse(plan.enabled)
    assertEquals("Deny", plan.grantScope)
    assertEquals(emptyList<String>(), plan.pendingConsent)
  }

  @Test
  fun `update with a new permission is never silently granted`() {
    val existing = bundle(enabled = true, grantScope = "Always")
    val incoming =
      bundle(
        manifest(version = "1.1.0", permissions = listOf("player.read", "ui.action", "library.edit")),
        sha256 = "b".repeat(64),
      )
    val plan = PluginUpdatePolicy.plan(existing, incoming)
    assertFalse(plan.enabled)
    assertEquals("Deny", plan.grantScope)
    assertEquals(listOf("library.edit"), plan.pendingConsent)
    assertTrue(plan.preservePrevious)
  }

  @Test
  fun `update widening network domains requires consent`() {
    val existing =
      bundle(
        manifest(permissions = listOf("network.request"), allowedDomains = listOf("api.example.com")),
        enabled = true,
        grantScope = "Always",
      )
    val incoming =
      bundle(
        manifest(
          version = "1.1.0",
          permissions = listOf("network.request"),
          allowedDomains = listOf("api.example.com", "*.example.com"),
        ),
        sha256 = "b".repeat(64),
      )
    val plan = PluginUpdatePolicy.plan(existing, incoming)
    assertFalse(plan.enabled)
    assertEquals("Deny", plan.grantScope)
    assertEquals(listOf("domain:*.example.com"), plan.pendingConsent)
  }

  @Test
  fun `downgrade update lands disabled and denied`() {
    val existing = bundle(manifest(version = "2.0.0"), enabled = true, grantScope = "Always")
    val incoming = bundle(manifest(version = "1.0.0"), sha256 = "b".repeat(64))
    val plan = PluginUpdatePolicy.plan(existing, incoming)
    assertFalse(plan.enabled)
    assertEquals("Deny", plan.grantScope)
    assertTrue(plan.pendingConsent.isNotEmpty())
  }

  // ── Previous version / rollback records ───────────────────────────────────

  @Test
  fun `snapshot and rollback record are disabled denied and reversible`() {
    val current = bundle(manifest(version = "2.0.0"), sha256 = "b".repeat(64))
    val previous = bundle(manifest(version = "1.0.0"), sha256 = "a".repeat(64)).snapshot()
    val restored = previous.toBundle(previous = current.snapshot())
    assertEquals("1.0.0", restored.manifest.version)
    assertEquals("a".repeat(64), restored.sha256)
    assertFalse(restored.enabled)
    assertEquals("Deny", restored.grantScope)
    assertEquals(0, restored.failureCount)
    assertNull(restored.lastError)
    assertEquals(emptyList<String>(), restored.pendingConsent)
    // The version rolled back from is kept, so rollback can be undone.
    assertEquals("2.0.0", restored.previous?.manifest?.version)
    assertEquals("b".repeat(64), restored.previous?.sha256)
  }

  // ── Crash watchdog ────────────────────────────────────────────────────────

  @Test
  fun `watchdog quarantines at the threshold and only then`() {
    assertEquals(
      PluginWatchdog.QUARANTINE_THRESHOLD,
      PluginInvocationBroker.QUARANTINE_FAILURE_THRESHOLD,
    )
    var current = bundle(enabled = true, grantScope = "Always")
    repeat(PluginWatchdog.QUARANTINE_THRESHOLD - 1) { attempt ->
      current = PluginWatchdog.onFailure(current, "fail $attempt")
      assertTrue(current.enabled)
      assertEquals("Always", current.grantScope)
      assertFalse(PluginWatchdog.isQuarantined(current))
    }
    current = PluginWatchdog.onFailure(current, "final fail")
    assertTrue(PluginWatchdog.isQuarantined(current))
    assertFalse(current.enabled)
    assertEquals("Deny", current.grantScope)
    assertEquals("final fail", current.lastError)
  }

  @Test
  fun `watchdog success clears the streak and reset stays disabled`() {
    val failing = bundle(failureCount = 2, lastError = "boom")
    val recovered = PluginWatchdog.onSuccess(failing)
    assertEquals(0, recovered.failureCount)
    assertNull(recovered.lastError)
    assertEquals(failing.enabled, recovered.enabled)

    val quarantined = bundle(enabled = false, grantScope = "Deny", failureCount = 5, lastError = "boom")
    val reset = PluginWatchdog.reset(quarantined)
    assertEquals(0, reset.failureCount)
    assertNull(reset.lastError)
    assertFalse(reset.enabled)
    assertEquals("Deny", reset.grantScope)
    assertFalse(PluginWatchdog.isQuarantined(reset))
  }

  // ── Backup codec ──────────────────────────────────────────────────────────

  private fun backupBundle(
    id: String = "dev.test.plugin",
    sha256: String = "a".repeat(64),
    settings: Map<String, String> = emptyMap(),
    manifestSettings: List<PluginSettingSpec> = emptyList(),
    enabled: Boolean = true,
    grantScope: String = "Always",
  ) = PluginBackupBundle(
    manifest = manifest(id = id, settings = manifestSettings),
    sha256 = sha256,
    sizeBytes = 10,
    sourceLabel = "Local unsigned package",
    enabled = enabled,
    grantScope = grantScope,
    settings = settings,
  )

  @Test
  fun `backup codec round-trips`() {
    val backup =
      PluginBackup(
        exportedAtMs = 42L,
        bundles = listOf(backupBundle(settings = mapOf("speed" to "1.5"))),
        api1Actions =
          listOf(
            InstalledAction(
              PlayerAction(1, "mark-scene", "Mark", "Scene", "bookmark"),
              enabled = true,
            ),
          ),
      )
    val decoded = PluginBackupCodec.decode(PluginBackupCodec.encode(backup)).getOrThrow()
    assertEquals(backup, decoded)
  }

  @Test
  fun `backup codec rejects foreign or malformed files whole`() {
    assertTrue(PluginBackupCodec.decode("not json").isFailure)
    assertTrue(
      PluginBackupCodec.decode(
        PluginBackupCodec.encode(PluginBackup(schemaVersion = 99, exportedAtMs = 1L)),
      ).isFailure,
    )
    assertTrue(
      PluginBackupCodec.decode(
        PluginBackupCodec.encode(
          PluginBackup(exportedAtMs = 1L, bundles = listOf(backupBundle(sha256 = "xyz"))),
        ),
      ).isFailure,
    )
    assertTrue(
      PluginBackupCodec.decode(
        PluginBackupCodec.encode(
          PluginBackup(exportedAtMs = 1L, bundles = listOf(backupBundle(grantScope = "Root"))),
        ),
      ).isFailure,
    )
    val unknownPermission =
      backupBundle().copy(
        manifest = manifest(permissions = listOf("shell.root")),
      )
    assertTrue(
      PluginBackupCodec.decode(
        PluginBackupCodec.encode(PluginBackup(exportedAtMs = 1L, bundles = listOf(unknownPermission))),
      ).isFailure,
    )
  }

  // ── Restore planning ──────────────────────────────────────────────────────

  @Test
  fun `restore applies only declared valid settings for a matching package`() {
    val specs =
      listOf(
        PluginSettingSpec("speed", "Speed", "number", "1.0"),
        PluginSettingSpec("label", "Label", "string", ""),
      )
    val installed = bundle(manifest(settings = specs))
    val backup =
      PluginBackup(
        exportedAtMs = 1L,
        bundles =
          listOf(
            backupBundle(
              manifestSettings = specs,
              settings = mapOf("speed" to "1.5", "label" to "Hi", "undeclared" to "x"),
            ),
          ),
      )
    val plan = PluginRestorePlanner.plan(backup, listOf(installed), emptySet())
    val entry = plan.entries.single()
    assertEquals(PluginRestoreOutcome.SETTINGS_APPLIED, entry.outcome)
    assertEquals(mapOf("speed" to "1.5", "label" to "Hi"), entry.settingsToApply)
    assertEquals(listOf("undeclared"), entry.skippedSettingKeys)
    // Recorded state is reported, never applied by the plan.
    assertTrue(entry.backupEnabled)
    assertEquals("Always", entry.backupGrantScope)
  }

  @Test
  fun `restore stashes settings for missing packages and flags hash mismatch`() {
    val specs = listOf(PluginSettingSpec("speed", "Speed", "number", "1.0"))
    val installedDifferent = bundle(sha256 = "c".repeat(64), manifest = manifest(settings = specs))
    val backup =
      PluginBackup(
        exportedAtMs = 1L,
        bundles =
          listOf(
            backupBundle(
              id = "dev.test.missing",
              manifestSettings = specs,
              settings = mapOf("speed" to "2.0"),
            ),
            backupBundle(
              manifestSettings = specs,
              settings = mapOf("speed" to "not-a-number"),
            ),
          ),
      )
    val plan = PluginRestorePlanner.plan(backup, listOf(installedDifferent), emptySet())
    val missing = plan.entries.first { it.pluginId == "dev.test.missing" }
    assertEquals(PluginRestoreOutcome.NEEDS_REIMPORT, missing.outcome)
    assertEquals(mapOf("speed" to "2.0"), missing.settingsToApply)
    val mismatch = plan.entries.first { it.pluginId == "dev.test.plugin" }
    assertEquals(PluginRestoreOutcome.HASH_MISMATCH, mismatch.outcome)
    assertEquals(emptyMap<String, String>(), mismatch.settingsToApply)
    assertEquals(listOf("speed"), mismatch.skippedSettingKeys)
  }

  @Test
  fun `restore dedupes bundles and installs api1 actions disabled`() {
    val action = PlayerAction(1, "mark-scene", "Mark", "Scene", "bookmark")
    val backup =
      PluginBackup(
        exportedAtMs = 1L,
        bundles = listOf(backupBundle(), backupBundle()),
        api1Actions =
          listOf(
            InstalledAction(action, enabled = true, failure = "old failure"),
            InstalledAction(
              PlayerAction(1, "already-there", "There", "There", "timestamp"),
              enabled = true,
            ),
          ),
      )
    val plan =
      PluginRestorePlanner.plan(backup, emptyList(), setOf("already-there"))
    assertEquals(1, plan.entries.size)
    assertEquals(listOf("dev.test.plugin"), plan.duplicateBundleIds)
    val toInstall = plan.api1ToInstall.single()
    assertEquals("mark-scene", toInstall.action.id)
    assertFalse(toInstall.enabled)
    assertNull(toInstall.failure)
    assertEquals(listOf("already-there"), plan.api1AlreadyPresent)
  }

  @Test
  fun `restore report names reimports and states nothing was granted`() {
    val report =
      PluginRestoreReport(
        settingsApplied = 1,
        needsReimport = listOf("dev.test.missing"),
        hashMismatch = emptyList(),
        api1Installed = 0,
        api1Skipped = 0,
      )
    val text = report.describe()
    assertTrue(text.contains("dev.test.missing"))
    assertTrue(text.contains("Nothing was enabled or granted"))
  }
}
