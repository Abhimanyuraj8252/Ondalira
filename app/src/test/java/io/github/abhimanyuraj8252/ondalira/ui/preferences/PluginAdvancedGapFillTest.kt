// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Advanced gap-fill: theme-json live tokens, dependency/health surfacing and
 * catalog search/filter. Pure-logic tests; Android store wiring is exercised
 * through the same eligibility/parse functions the store calls.
 */
class PluginAdvancedGapFillTest {

  private fun manifest(
    id: String = "dev.test.plugin",
    runtime: String = "js-module",
    version: String = "1.0.0",
    permissions: List<String> = listOf("player.read", "ui.action"),
    actions: List<PluginActionSpec> = listOf(PluginActionSpec("act", "player.chapters", "Act")),
    dependencies: List<PluginDependency> = emptyList(),
  ) =
    PluginManifestV2(
      id = id,
      name = "Test $id",
      version = version,
      runtime = runtime,
      entry = if (runtime == "theme-json") "theme.json" else "main.mjs",
      permissions = permissions,
      actions = actions,
      dependencies = dependencies,
    )

  private fun themeManifest(id: String = "dev.test.theme") =
    manifest(
      id = id,
      runtime = "theme-json",
      permissions = listOf("ui.theme"),
      actions = emptyList(),
    )

  private fun bundle(
    manifest: PluginManifestV2,
    enabled: Boolean = true,
    grantScope: String = "While enabled",
    failureCount: Int = 0,
    lastError: String? = null,
    pendingConsent: List<String> = emptyList(),
  ) =
    InstalledBundleV2(
      manifest = manifest,
      sha256 = "0".repeat(64),
      sizeBytes = 1,
      files = listOf("manifest.json", manifest.entry),
      entryPreview = "",
      enabled = enabled,
      grantScope = grantScope,
      failureCount = failureCount,
      lastError = lastError,
      pendingConsent = pendingConsent,
    )

  private fun zipOf(entries: List<Pair<String, String>>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
      entries.forEach { (name, data) ->
        zip.putNextEntry(ZipEntry(name))
        zip.write(data.encodeToByteArray())
        zip.closeEntry()
      }
    }
    return out.toByteArray()
  }

  // ── theme-json parsing ────────────────────────────────────────────────────

  @Test
  fun themeTokensParseAccentAndSurface() {
    val tokens =
      PluginThemeBundle.parseTokens("dev.test.theme", """{"accent":"#FF6B35","surface":"#101820"}""")
        .getOrThrow()
    assertEquals("dev.test.theme", tokens.pluginId)
    assertEquals("#FF6B35", tokens.accentHex)
    assertEquals("#101820", tokens.surfaceHex)
  }

  @Test
  fun themeTokensParseAliasesAndOptionalSurface() {
    val tokens =
      PluginThemeBundle.parseTokens("dev.test.theme", """{"accentHex":"#80112233"}""")
        .getOrThrow()
    assertEquals("#80112233", tokens.accentHex)
    assertNull(tokens.surfaceHex)
  }

  @Test
  fun themeTokensRejectMalformedDocuments() {
    val bad =
      listOf(
        """{"surface":"#101820"}""", // no accent
        """{"accent":"orange"}""", // not hex
        """{"accent":"#12345"}""", // short hex
        """{"accent":"#FF6B35","font":"Comic"}""", // unknown key: no fake fields
        """{"accent":"#FF6B35","accentHex":"#000000"}""", // duplicate spelling
        """{"accent":123}""", // non-string
        """["#FF6B35"]""", // not an object
        """not json""",
      )
    bad.forEach { entry ->
      assertTrue(
        "must reject: $entry",
        PluginThemeBundle.parseTokens("dev.test.theme", entry).isFailure,
      )
    }
  }

  @Test
  fun themeEligibilityIsDeclarativeOnly() {
    assertTrue(PluginThemeBundle.isEligible(themeManifest()))
    // Extra permission, actions, or wrong runtime: not activatable as theme.
    assertFalse(
      PluginThemeBundle.isEligible(
        themeManifest().copy(permissions = listOf("ui.theme", "player.read")),
      ),
    )
    assertFalse(
      PluginThemeBundle.isEligible(
        themeManifest().copy(
          actions = listOf(PluginActionSpec("act", "player.more", "Act")),
        ),
      ),
    )
    assertFalse(PluginThemeBundle.isEligible(manifest()))
    assertTrue(
      PluginThemeBundle.eligibilityIssues(
        themeManifest().copy(permissions = emptyList()),
      ).any { it.contains("ui.theme") },
    )
  }

  @Test
  fun themeBundleIsActivatableButNeverExecutable() {
    assertTrue(BundleActions.activatable(themeManifest()))
    assertFalse("theme must never enter execution paths", BundleActions.supported(themeManifest()))
    assertTrue(BundleActions.activatable(manifest()))
    assertTrue(
      "wasm executes in the bounded in-app interpreter",
      BundleActions.activatable(
        manifest(runtime = "wasm", permissions = listOf("player.read", "ui.action")),
      ),
    )
  }

  @Test
  fun themeBundleInspectValidatesEntryForReal() {
    val manifestJson =
      """{"schemaVersion":1,"id":"dev.test.theme","name":"Sunset","version":"1.0.0",""" +
        """"hostApi":{"min":1,"max":1},"runtime":"theme-json","entry":"theme.json",""" +
        """"permissions":["ui.theme"],"actions":[]}"""
    val good =
      zipOf(
        listOf(
          "manifest.json" to manifestJson,
          "theme.json" to """{"accent":"#FF6B35","surface":"#101820"}""",
        ),
      )
    val inspected = PluginPlatformV2.inspectBundleArchive(good).getOrThrow()
    assertEquals("dev.test.theme", inspected.manifest.id)
    assertTrue(PluginThemeBundle.isEligible(inspected.manifest))

    val bad =
      zipOf(
        listOf(
          "manifest.json" to manifestJson,
          "theme.json" to """{"accent":"sunset-orange"}""",
        ),
      )
    assertTrue(PluginPlatformV2.inspectBundleArchive(bad).isFailure)
  }

  // ── dependency / health surfacing ─────────────────────────────────────────

  @Test
  fun dependencyIssuesNameTheExactProblem() {
    val dep = bundle(manifest(id = "dev.test.dep", version = "1.2.0"), enabled = false)
    val needsNewer =
      bundle(
        manifest(
          id = "dev.test.main",
          dependencies = listOf(PluginDependency("dev.test.dep", "2.0.0")),
        ),
      )
    val missing =
      bundle(
        manifest(
          id = "dev.test.lonely",
          dependencies = listOf(PluginDependency("dev.test.absent")),
        ),
      )
    val catalog = listOf(dep, needsNewer, missing)

    val versionIssue = PluginHealth.dependencyIssues(needsNewer, catalog).single()
    assertTrue(versionIssue.message.contains("v2.0.0"))
    assertTrue(versionIssue.message.contains("v1.2.0"))
    assertTrue(
      PluginHealth.dependencyIssues(missing, catalog).single().message.contains("not installed"),
    )

    val disabledDep =
      bundle(
        manifest(
          id = "dev.test.main2",
          dependencies = listOf(PluginDependency("dev.test.dep", "1.0.0")),
        ),
      )
    assertTrue(
      PluginHealth.dependencyIssues(disabledDep, catalog + disabledDep)
        .single().message.contains("disabled"),
    )
    assertEquals(
      listOf("dev.test.main", "dev.test.main2"),
      PluginHealth.dependentsOf("dev.test.dep", catalog + disabledDep),
    )
  }

  @Test
  fun enableOrderIsTopologicalAndCyclesAreNamed() {
    val a = bundle(manifest(id = "dev.test.a"))
    val b = bundle(manifest(id = "dev.test.b", dependencies = listOf(PluginDependency("dev.test.a"))))
    val c = bundle(manifest(id = "dev.test.c", dependencies = listOf(PluginDependency("dev.test.b"))))
    val order = PluginHealth.enableOrder(listOf(c, b, a))
    assertEquals(listOf("dev.test.a", "dev.test.b", "dev.test.c"), order.ordered)
    assertTrue(order.cyclic.isEmpty())

    val x = bundle(manifest(id = "dev.test.x", dependencies = listOf(PluginDependency("dev.test.y"))))
    val y = bundle(manifest(id = "dev.test.y", dependencies = listOf(PluginDependency("dev.test.x"))))
    val cyclic = PluginHealth.enableOrder(listOf(x, y, a))
    assertEquals(listOf("dev.test.a"), cyclic.ordered)
    assertEquals(listOf("dev.test.x", "dev.test.y"), cyclic.cyclic)
  }

  @Test
  fun healthSummaryCountsAndThemeConflict() {
    val active = bundle(manifest(id = "dev.test.active"))
    val failing = bundle(manifest(id = "dev.test.failing"), failureCount = 2, lastError = "boom")
    val quarantined =
      bundle(manifest(id = "dev.test.dead"), enabled = false, grantScope = "Deny", failureCount = 3)
    val importOnly =
      bundle(
        manifest(id = "dev.test.wasm", runtime = "wasm"),
        enabled = false,
        grantScope = "Deny",
      )
    val themeA = bundle(themeManifest("dev.test.theme-a"))
    val themeB = bundle(themeManifest("dev.test.theme-b"))
    val catalog = listOf(active, failing, quarantined, importOnly, themeA, themeB)

    val summary =
      PluginHealth.summarize(catalog, themeOwnerId = "dev.test.theme-b", safeModeActive = false)
    assertEquals(6, summary.total)
    assertEquals(1, summary.quarantined)
    assertEquals(0, summary.importOnly) // wasm executes now
    assertTrue(summary.themeConflict)
    assertEquals(listOf("dev.test.theme-a", "dev.test.theme-b"), summary.enabledThemes)
    // active + failing (still enabled/granting, not yet quarantined) + 2 themes
    assertEquals(4, summary.active)

    val failingEntry = summary.entries.first { it.pluginId == "dev.test.failing" }
    assertTrue(failingEntry.badge!!.contains("2 failure"))
    val themeEntry = summary.entries.first { it.pluginId == "dev.test.theme-a" }
    assertTrue(themeEntry.isTheme && themeEntry.activatable)
    assertEquals("Theme applies live", themeEntry.badge)

    val paused =
      PluginHealth.summarize(catalog, themeOwnerId = "dev.test.theme-b", safeModeActive = true)
    assertEquals("Safe Mode pauses everything", 0, paused.active)
  }

  // ── catalog search/filter ─────────────────────────────────────────────────

  @Test
  fun catalogFilterSearchesPermissionsUsageAndKind() {
    val points = ExtensionPointRegistry.points
    assertTrue(points.isNotEmpty())

    val byPermission = PluginCatalogFilter.filter(points, "ui.theme", null, null)
    assertTrue(byPermission.isNotEmpty())
    assertTrue(byPermission.all { point ->
      "ui.theme" in point.requiredPermissions ||
        "ui.theme" in point.capability.lowercase() ||
        "ui.theme" in point.usage.lowercase()
    })

    val onlyThemePermission = PluginCatalogFilter.filter(points, "", null, "ui.theme")
    assertTrue(onlyThemePermission.isNotEmpty())
    assertTrue(onlyThemePermission.all { "ui.theme" in it.requiredPermissions })

    val noPermission = PluginCatalogFilter.filter(points, "", null, "")
    assertTrue(noPermission.all { it.requiredPermissions.isEmpty() })

    val events = PluginCatalogFilter.filter(points, "", ExtensionPointKind.EVENT, null)
    assertTrue(events.isNotEmpty() && events.all { it.kind == ExtensionPointKind.EVENT })

    // Multi-term: every term must match somewhere.
    val multi = PluginCatalogFilter.filter(points, "player panel", null, null)
    assertTrue(multi.isNotEmpty())
    assertTrue(PluginCatalogFilter.filter(points, "player zzz-no-match", null, null).isEmpty())

    val permissions = PluginCatalogFilter.permissions(points)
    assertEquals(permissions.sorted(), permissions)
    assertTrue("ui.theme" in permissions)
  }
}
