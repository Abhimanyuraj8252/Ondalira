// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Plugin UI power surface: screen replacement approval/priority/fallback,
 * navigation-tab contribution validation/caps, full theme-token parsing and
 * font/icon asset validation. Pure-logic tests; host wiring consumes these
 * verdicts and is not exercised here.
 */
class PluginUiPowerTest {

  private fun page(id: String) =
    PluginContribution(point = "home.top", type = "page", title = "Page $id", id = id)

  private fun bundle(
    id: String = "dev.test.power",
    permissions: List<String> =
      listOf(
        PluginUiPowerPermissions.SCREEN_REPLACE,
        PluginUiPowerPermissions.NAV_TAB,
        PluginUiPowerPermissions.UI_ACTION,
        PluginUiPowerPermissions.THEME,
      ),
    contributions: List<PluginContribution> = listOf(page("my-home"), page("my-tab")),
    files: List<String> = listOf("manifest.json", "main.mjs", "icons/tab.png", "fonts/ui.ttf"),
    enabled: Boolean = true,
    grantScope: String = "While enabled",
    failureCount: Int = 0,
    deniedPermissions: List<String> = emptyList(),
    pendingConsent: List<String> = emptyList(),
  ) =
    InstalledBundleV2(
      manifest =
        PluginManifestV2(
          id = id,
          name = "Power $id",
          entry = "main.mjs",
          permissions = permissions,
          contributions = contributions,
        ),
      sha256 = "0".repeat(64),
      sizeBytes = 1,
      files = files,
      entryPreview = "",
      enabled = enabled,
      grantScope = grantScope,
      failureCount = failureCount,
      deniedPermissions = deniedPermissions,
      pendingConsent = pendingConsent,
    )

  private fun replacement(
    pluginId: String = "dev.test.power",
    screen: PluginReplaceableScreen = PluginReplaceableScreen.HOME,
    pageId: String = "my-home",
    priority: Int = 0,
  ) = ScreenReplacement(pluginId, screen, pageId, priority)

  // ── Screen replacement: approval, priority, conflict, fallback ──────────

  @Test
  fun screenReplacementNeedsUserApproval() {
    val catalog = listOf(bundle())
    val candidate = replacement()
    val unapproved =
      PluginScreenReplacements.resolve(
        PluginReplaceableScreen.HOME, listOf(candidate), emptySet(), catalog, false,
      )
    assertTrue(unapproved.isStock)
    assertTrue(unapproved.fallbackReason!!.contains("not approved"))

    val approvals = PluginScreenReplacements.approve(emptySet(), candidate)
    val approved =
      PluginScreenReplacements.resolve(
        PluginReplaceableScreen.HOME, listOf(candidate), approvals, catalog, false,
      )
    assertEquals(candidate, approved.winner)
    assertFalse(approved.hasConflict)
    assertNull(approved.fallbackReason)
  }

  @Test
  fun approvalIsBoundToTheExactPage() {
    val catalog = listOf(bundle(contributions = listOf(page("my-home"), page("other-home"))))
    val approvals = PluginScreenReplacements.approve(emptySet(), replacement())
    // An update swapping the page must not inherit the old approval.
    val swapped = replacement(pageId = "other-home")
    val resolved =
      PluginScreenReplacements.resolve(
        PluginReplaceableScreen.HOME, listOf(swapped), approvals, catalog, false,
      )
    assertTrue(resolved.isStock)
  }

  @Test
  fun priorityDecidesConflictsAndUserPriorityOverrides() {
    val low = bundle(id = "dev.test.low")
    val high = bundle(id = "dev.test.high")
    val catalog = listOf(low, high)
    val candidates =
      listOf(replacement("dev.test.low", priority = 10), replacement("dev.test.high", priority = 50))
    var approvals = emptySet<ScreenReplacementApproval>()
    candidates.forEach { approvals = PluginScreenReplacements.approve(approvals, it) }
    val resolved =
      PluginScreenReplacements.resolve(
        PluginReplaceableScreen.HOME, candidates, approvals, catalog, false,
      )
    assertEquals("dev.test.high", resolved.winner!!.pluginId)
    assertTrue(resolved.hasConflict)
    assertEquals(2, resolved.contenders.size)

    // The user's priority beats both plugin-declared priorities.
    approvals =
      PluginScreenReplacements.approve(approvals, candidates[0], userPriority = 100)
    val userDecided =
      PluginScreenReplacements.resolve(
        PluginReplaceableScreen.HOME, candidates, approvals, catalog, false,
      )
    assertEquals("dev.test.low", userDecided.winner!!.pluginId)
  }

  @Test
  fun equalPriorityBreaksTiesDeterministically() {
    val catalog = listOf(bundle(id = "dev.test.bbb"), bundle(id = "dev.test.aaa"))
    val candidates = listOf(replacement("dev.test.bbb"), replacement("dev.test.aaa"))
    var approvals = emptySet<ScreenReplacementApproval>()
    candidates.forEach { approvals = PluginScreenReplacements.approve(approvals, it) }
    val resolved =
      PluginScreenReplacements.resolve(
        PluginReplaceableScreen.HOME, candidates, approvals, catalog, false,
      )
    assertEquals("dev.test.aaa", resolved.winner!!.pluginId)
  }

  @Test
  fun fallbackRestorePathsReturnToStock() {
    val catalog = listOf(bundle())
    val candidate = replacement()
    val approvals = PluginScreenReplacements.approve(emptySet(), candidate)
    fun resolveWith(set: Set<ScreenReplacementApproval>, safeMode: Boolean = false) =
      PluginScreenReplacements.resolve(
        PluginReplaceableScreen.HOME, listOf(candidate), set, catalog, safeMode,
      )
    assertTrue(resolveWith(PluginScreenReplacements.revoke(approvals, candidate.pluginId, candidate.screen)).isStock)
    assertTrue(
      resolveWith(PluginScreenReplacements.restoreScreen(approvals, PluginReplaceableScreen.HOME))
        .isStock,
    )
    assertTrue(resolveWith(PluginScreenReplacements.restorePlugin(approvals, candidate.pluginId)).isStock)
    assertTrue(resolveWith(PluginScreenReplacements.restoreAll()).isStock)
    // Safe Mode restores stock even with a live approval.
    val safe = resolveWith(approvals, safeMode = true)
    assertTrue(safe.isStock)
    assertTrue(safe.fallbackReason!!.contains("Safe Mode"))
  }

  @Test
  fun ineligiblePluginsFallBackToStock() {
    val candidate = replacement()
    val approvals = PluginScreenReplacements.approve(emptySet(), candidate)
    val ineligible =
      listOf(
        bundle(enabled = false),
        bundle(grantScope = "Deny"),
        bundle(permissions = listOf(PluginUiPowerPermissions.UI_ACTION)),
        bundle(deniedPermissions = listOf(PluginUiPowerPermissions.SCREEN_REPLACE)),
        bundle(failureCount = PluginWatchdog.QUARANTINE_THRESHOLD),
        bundle(pendingConsent = listOf("ui.screen")),
        bundle(contributions = listOf(page("someone-else"))),
      )
    ineligible.forEach { bad ->
      val resolved =
        PluginScreenReplacements.resolve(
          PluginReplaceableScreen.HOME, listOf(candidate), approvals, listOf(bad), false,
        )
      assertTrue("must fall back for $bad", resolved.isStock)
    }
    // Uninstalled entirely.
    assertTrue(
      PluginScreenReplacements.resolve(
        PluginReplaceableScreen.HOME, listOf(candidate), approvals, emptyList(), false,
      ).isStock,
    )
  }

  @Test
  fun screenReplacementValidation() {
    assertTrue(PluginScreenReplacements.validate(replacement()).isEmpty())
    assertTrue(PluginScreenReplacements.validate(replacement(pageId = "Bad Page!")).isNotEmpty())
    assertTrue(PluginScreenReplacements.validate(replacement(priority = 101)).isNotEmpty())
    // Duplicate per plugin+screen, missing permission, missing page.
    val dup = listOf(replacement(), replacement(priority = 5))
    assertTrue(
      PluginScreenReplacements.validateAll(dup, listOf(bundle()))
        .any { it.contains("more than one") },
    )
    assertTrue(
      PluginScreenReplacements.validateAll(
        listOf(replacement()),
        listOf(bundle(permissions = listOf(PluginUiPowerPermissions.UI_ACTION))),
      ).any { it.contains(PluginUiPowerPermissions.SCREEN_REPLACE) },
    )
    assertTrue(
      PluginScreenReplacements.validateAll(listOf(replacement(pageId = "nope")), listOf(bundle()))
        .any { it.contains("no top-level page") },
    )
  }

  @Test
  fun everyScreenResolvesAndSensitiveScreensNeedEscapeHatch() {
    val all =
      PluginScreenReplacements.resolveAll(emptyList(), emptySet(), emptyList(), false)
    assertEquals(PluginReplaceableScreen.entries.size, all.size)
    assertTrue(all.all { it.isStock })
    assertTrue(PluginReplaceableScreen.SETTINGS.escapeHatchRequired)
    assertTrue(PluginReplaceableScreen.VIDEO_CONTROLS.escapeHatchRequired)
    assertFalse(PluginReplaceableScreen.HOME.escapeHatchRequired)
    assertEquals(
      PluginReplaceableScreen.VIDEO_CONTROLS,
      PluginReplaceableScreen.byId("videoControls"),
    )
    assertNull(PluginReplaceableScreen.byId("nope"))
  }

  // ── Navigation tab contributions ─────────────────────────────────────────

  private fun tab(
    pluginId: String = "dev.test.power",
    id: String = "extras",
    label: String = "Extras",
    iconAsset: String = "icons/tab.png",
    order: Int = 0,
    pageId: String = "my-tab",
  ) = PluginNavTab(pluginId, id, label, iconAsset, order, pageId)

  @Test
  fun navTabValidation() {
    assertTrue(PluginNavTabs.validate(tab()).isEmpty())
    assertTrue(PluginNavTabs.validate(tab(id = "home")).any { it.contains("stock tab") })
    assertTrue(PluginNavTabs.validate(tab(id = "Bad Id")).isNotEmpty())
    assertTrue(PluginNavTabs.validate(tab(label = "")).isNotEmpty())
    assertTrue(PluginNavTabs.validate(tab(label = "x".repeat(25))).isNotEmpty())
    assertTrue(PluginNavTabs.validate(tab(label = "two\nlines")).isNotEmpty())
    assertTrue(PluginNavTabs.validate(tab(iconAsset = "../escape.png")).isNotEmpty())
    assertTrue(PluginNavTabs.validate(tab(iconAsset = "icons/tab.gif")).isNotEmpty())
    assertTrue(PluginNavTabs.validate(tab(order = 1001)).isNotEmpty())
    assertEquals("dev.test.power/extras", tab().qualifiedId)
  }

  @Test
  fun navTabSetValidation() {
    val catalog = listOf(bundle())
    assertTrue(PluginNavTabs.validateAll(listOf(tab()), catalog).isEmpty())
    assertTrue(
      PluginNavTabs.validateAll(listOf(tab(), tab()), catalog).any { it.contains("Duplicate") },
    )
    val tooMany = (1..4).map { tab(id = "tab-$it") }
    assertTrue(
      PluginNavTabs.validateAll(tooMany, catalog).any { it.contains("at most") },
    )
    assertTrue(
      PluginNavTabs.validateAll(listOf(tab(iconAsset = "icons/missing.png")), catalog)
        .any { it.contains("not in") },
    )
    assertTrue(
      PluginNavTabs.validateAll(
        listOf(tab()),
        listOf(bundle(permissions = listOf(PluginUiPowerPermissions.UI_ACTION))),
      ).any { it.contains(PluginUiPowerPermissions.NAV_TAB) },
    )
  }

  @Test
  fun navTabsResolveOnlyWhenApprovedAndEligible() {
    val catalog = listOf(bundle())
    val candidate = tab()
    assertTrue(
      PluginNavTabs.resolve(listOf(candidate), emptySet(), catalog, false).visible.isEmpty(),
    )
    val approvals = PluginNavTabs.approve(emptySet(), candidate)
    val resolved = PluginNavTabs.resolve(listOf(candidate), approvals, catalog, false)
    assertEquals(listOf(candidate), resolved.visible)
    assertNull(resolved.note)
    // Safe Mode, revoke and restore all return to the stock bar.
    assertTrue(PluginNavTabs.resolve(listOf(candidate), approvals, catalog, true).visible.isEmpty())
    assertTrue(
      PluginNavTabs.resolve(
        listOf(candidate),
        PluginNavTabs.revoke(approvals, candidate.pluginId, candidate.id),
        catalog,
        false,
      ).visible.isEmpty(),
    )
    assertTrue(
      PluginNavTabs.resolve(listOf(candidate), PluginNavTabs.restoreAll(), catalog, false)
        .visible.isEmpty(),
    )
    // Page swap after approval needs fresh approval.
    assertTrue(
      PluginNavTabs.resolve(listOf(tab(pageId = "my-home")), approvals, catalog, false)
        .visible.isEmpty(),
    )
  }

  @Test
  fun navTabsOrderAndTotalCap() {
    val plugins = (1..3).map { bundle(id = "dev.test.p$it") }
    val tabs =
      listOf(
        tab(pluginId = "dev.test.p1", id = "a-one", order = 30),
        tab(pluginId = "dev.test.p1", id = "a-two", order = 10),
        tab(pluginId = "dev.test.p2", id = "b-one", order = 20),
        tab(pluginId = "dev.test.p2", id = "b-two", order = 40),
        tab(pluginId = "dev.test.p3", id = "c-one", order = 50),
      )
    var approvals = emptySet<PluginNavTabApproval>()
    tabs.forEach { approvals = PluginNavTabs.approve(approvals, it) }
    val resolved = PluginNavTabs.resolve(tabs, approvals, plugins, false)
    assertEquals(
      listOf("a-two", "b-one", "a-one", "b-two"),
      resolved.visible.map { it.id },
    )
    assertEquals(listOf("c-one"), resolved.droppedByCap.map { it.id })
    assertTrue(resolved.note!!.contains("hidden"))
  }

  // ── Full theme tokens ────────────────────────────────────────────────────

  @Test
  fun fullThemeParsesEveryToken() {
    val tokens =
      PluginFullTheme.parse(
        "dev.test.theme",
        """
        {
          "accent": "#FF6B35", "surface": "#101820", "background": "#0B0F14",
          "onSurface": "#E8EEF4", "primary": "#7C4DFF", "secondary": "#00BFA5",
          "error": "#FF5252", "cornerRadiusDp": 20,
          "fontAsset": "fonts/ui.ttf",
          "iconPack": {"home": "icons/home.svg", "play": "icons/play.png"}
        }
        """,
        packageFiles = setOf("fonts/ui.ttf", "icons/home.svg", "icons/play.png"),
      ).getOrThrow()
    assertEquals("#FF6B35", tokens.accentHex)
    assertEquals("#0B0F14", tokens.backgroundHex)
    assertEquals("#E8EEF4", tokens.onSurfaceHex)
    assertEquals("#7C4DFF", tokens.primaryHex)
    assertEquals("#00BFA5", tokens.secondaryHex)
    assertEquals("#FF5252", tokens.errorHex)
    assertEquals(20, tokens.cornerRadiusDp)
    assertEquals("fonts/ui.ttf", tokens.fontAsset)
    assertEquals("icons/home.svg", tokens.iconPack["home"])
    assertFalse(tokens.isEmpty)
    // Bridges to the live two-token store.
    assertEquals("#FF6B35", tokens.toLegacyTokens()!!.accentHex)
    assertEquals("#101820", tokens.toLegacyTokens()!!.surfaceHex)
  }

  @Test
  fun fullThemeRejectsMalformedDocuments() {
    val bad =
      listOf(
        """{}""", // no tokens at all
        """{"accent":"orange"}""",
        """{"accent":"#FF6B35","accentHex":"#000000"}""", // duplicate spelling
        """{"accent":123}""", // non-string color (must not coerce)
        """{"wallpaper":"x.png"}""", // unknown key
        """{"cornerRadiusDp":99}""", // out of range
        """{"cornerRadiusDp":12.5}""", // non-integer
        """{"cornerRadiusDp":"12"}""", // string, not number
        """{"fontAsset":"../escape.ttf"}""", // path escape
        """{"fontAsset":"fonts/ui.woff2"}""", // unsupported font type
        """{"iconPack":{"rocket":"icons/rocket.png"}}""", // unknown icon name
        """{"iconPack":{"home":"icons/home.gif"}}""", // unsupported icon type
        """{"iconPack":["home"]}""", // not an object
        """not json""",
      )
    bad.forEach { entry ->
      assertTrue(
        "must reject: $entry",
        PluginFullTheme.parse("dev.test.theme", entry).isFailure,
      )
    }
    // Asset named but absent from the package.
    assertTrue(
      PluginFullTheme.parse(
        "dev.test.theme",
        """{"fontAsset":"fonts/missing.ttf"}""",
        packageFiles = setOf("fonts/ui.ttf"),
      ).isFailure,
    )
  }

  @Test
  fun fullThemeContrastWarnings() {
    val unreadable =
      PluginFullThemeTokens(
        pluginId = "dev.test.theme",
        surfaceHex = "#101820",
        onSurfaceHex = "#141C26",
      )
    assertEquals(1, PluginFullTheme.contrastWarnings(unreadable).size)
    val readable =
      PluginFullThemeTokens(
        pluginId = "dev.test.theme",
        surfaceHex = "#101820",
        backgroundHex = "#000000",
        onSurfaceHex = "#FFFFFF",
      )
    assertTrue(PluginFullTheme.contrastWarnings(readable).isEmpty())
    // No onSurface token: nothing to warn about.
    assertTrue(
      PluginFullTheme.contrastWarnings(
        PluginFullThemeTokens(pluginId = "dev.test.theme", accentHex = "#FF6B35"),
      ).isEmpty(),
    )
  }

  // ── Font / icon asset validation ─────────────────────────────────────────

  private fun sfnt(magic: ByteArray, numTables: Int = 1, totalBytes: Int = 64): ByteArray {
    val bytes = ByteArray(totalBytes)
    magic.copyInto(bytes)
    bytes[4] = (numTables shr 8).toByte()
    bytes[5] = numTables.toByte()
    return bytes
  }

  @Test
  fun fontMagicValidation() {
    val ttf = sfnt(byteArrayOf(0, 1, 0, 0))
    val verdict = PluginAssetValidator.validateFont(ttf, "fonts/ui.ttf")
    assertTrue(verdict.issues.toString(), verdict.isValid)
    assertEquals(PluginAssetKind.FONT_TTF, verdict.kind)

    val otf = sfnt("OTTO".encodeToByteArray())
    assertEquals(
      PluginAssetKind.FONT_OTF,
      PluginAssetValidator.validateFont(otf, "fonts/ui.otf").kind,
    )
    // Extension must agree with the magic.
    assertFalse(PluginAssetValidator.validateFont(ttf, "fonts/ui.otf").isValid)
    // Collections, junk, truncated directories and oversize are rejected.
    assertFalse(
      PluginAssetValidator.validateFont(sfnt("ttcf".encodeToByteArray()), "fonts/ui.ttf")
        .isValid,
    )
    assertFalse(PluginAssetValidator.validateFont(ByteArray(64), "fonts/ui.ttf").isValid)
    assertFalse(
      PluginAssetValidator.validateFont(
        sfnt(byteArrayOf(0, 1, 0, 0), numTables = 40, totalBytes = 64),
        "fonts/ui.ttf",
      ).isValid,
    )
    val oversize = sfnt(byteArrayOf(0, 1, 0, 0), totalBytes = PluginAssetValidator.MAX_FONT_BYTES + 1)
    assertFalse(PluginAssetValidator.validateFont(oversize, "fonts/ui.ttf").isValid)
    assertFalse(PluginAssetValidator.validateFont(ttf, "fonts/ui.woff").isValid)
  }

  private fun png(width: Int, height: Int): ByteArray {
    val bytes = ByteArray(33)
    byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A).copyInto(bytes)
    "IHDR".encodeToByteArray().copyInto(bytes, 12)
    for (i in 0..3) {
      bytes[16 + i] = (width shr (24 - 8 * i)).toByte()
      bytes[20 + i] = (height shr (24 - 8 * i)).toByte()
    }
    return bytes
  }

  @Test
  fun rasterIconMagicValidation() {
    val goodPng = PluginAssetValidator.validateIcon(png(96, 96), "icons/tab.png")
    assertTrue(goodPng.issues.toString(), goodPng.isValid)
    assertEquals(PluginAssetKind.ICON_PNG, goodPng.kind)
    assertFalse(PluginAssetValidator.validateIcon(png(4096, 96), "icons/tab.png").isValid)
    assertFalse(PluginAssetValidator.validateIcon(png(0, 96), "icons/tab.png").isValid)
    // PNG bytes wearing a .webp name are rejected.
    assertFalse(PluginAssetValidator.validateIcon(png(96, 96), "icons/tab.webp").isValid)

    val webp = ByteArray(32)
    "RIFF".encodeToByteArray().copyInto(webp)
    "WEBP".encodeToByteArray().copyInto(webp, 8)
    "VP8L".encodeToByteArray().copyInto(webp, 12)
    val goodWebp = PluginAssetValidator.validateIcon(webp, "icons/tab.webp")
    assertTrue(goodWebp.issues.toString(), goodWebp.isValid)
    assertEquals(PluginAssetKind.ICON_WEBP, goodWebp.kind)

    assertFalse(PluginAssetValidator.validateIcon(ByteArray(32), "icons/tab.png").isValid)
    assertFalse(PluginAssetValidator.validateIcon(png(96, 96), "icons/tab.gif").isValid)
  }

  @Test
  fun svgSanitizeRejectsActiveAndExternalContent() {
    val clean =
      """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24">""" +
        """<defs><path id="p" d="M0 0h24v24H0z"/></defs><use href="#p" fill="url(#p)"/></svg>"""
    // The standard xmlns namespace name is not a fetch and stays allowed.
    assertTrue(PluginAssetValidator.validateSvg(clean.encodeToByteArray()).isEmpty())
    val cleanNoNs =
      """<svg viewBox="0 0 24 24"><defs><path id="p" d="M0 0h24v24H0z"/></defs>""" +
        """<use href="#p"/></svg>"""
    val verdict = PluginAssetValidator.validateIcon(cleanNoNs.encodeToByteArray(), "icons/tab.svg")
    assertTrue(verdict.issues.toString(), verdict.isValid)
    assertEquals(PluginAssetKind.ICON_SVG, verdict.kind)

    val bad =
      listOf(
        """<svg><script>alert(1)</script></svg>""",
        """<svg onload="alert(1)"><path d="M0 0"/></svg>""",
        """<svg><a href="#x"><path d="M0 0"/></a></svg>""",
        """<svg><image href="evil.png"/></svg>""",
        """<svg><use href="https://evil.example/x.svg#p"/></svg>""",
        """<svg><use xlink:href="other.svg#p"/></svg>""",
        """<svg><path fill="url(https://evil.example/x)"/></svg>""",
        """<!DOCTYPE svg [<!ENTITY x "y">]><svg><path d="M0 0"/></svg>""",
        """<svg><foreignObject><div>hi</div></foreignObject></svg>""",
        """<svg><style>@import 'evil.css';</style><path d="M0 0"/></svg>""",
        """<svg><path d="M0 0" fill="&#x6a;avascript:alert(1)"/></svg>""",
        """<svg><animate attributeName="href" values="javascript:alert(1)"/></svg>""",
        """<html><body>not svg</body></html>""",
      )
    bad.forEach { svg ->
      assertTrue(
        "must reject: $svg",
        PluginAssetValidator.validateSvg(svg.encodeToByteArray()).isNotEmpty(),
      )
      assertFalse(
        PluginAssetValidator.validateIcon(svg.encodeToByteArray(), "icons/tab.svg").isValid,
      )
    }
  }

  @Test
  fun assetPathValidation() {
    val allowed = setOf("png", "webp", "svg")
    assertTrue(PluginAssetValidator.validateAssetPath("icons/tab.png", allowed).isEmpty())
    val bad =
      listOf(
        "", "/icons/tab.png", "icons\\tab.png", "../tab.png", "icons/../tab.png",
        "icons//tab.png", "./tab.png", "C:/tab.png", "icons/tab", "icons/tab.gif",
        " icons/tab.png",
      )
    bad.forEach { path ->
      assertTrue(
        "must reject path: '$path'",
        PluginAssetValidator.validateAssetPath(path, allowed).isNotEmpty(),
      )
    }
  }
}
