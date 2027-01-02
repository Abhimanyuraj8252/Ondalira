// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Host wiring for PluginUiPower: manifest fields install-validate for real,
 * candidates are pluginId-normalized, and full theme-json documents parse
 * through inspect. Android rendering/approval persistence is exercised via
 * the same pure resolve functions the composables call.
 */
class PluginUiPowerHostTest {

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

  private fun powerManifestJson(
    permissions: String = """"player.read","ui.action","ui.screen","ui.navTab"""",
    extra: String = "",
  ): String =
    """{"schemaVersion":1,"id":"dev.test.power","name":"Power","version":"1.0.0",""" +
      """"hostApi":{"min":1,"max":1},"runtime":"js-module","entry":"main.mjs",""" +
      """"permissions":[$permissions],"actions":[],""" +
      """"contributions":[{"point":"home.top","type":"page","title":"My Home","id":"my-home",""" +
      """"children":[{"point":"home.top","type":"text","title":"Hello"}]}],""" +
      """"screenReplacements":[{"screen":"HOME","pageId":"my-home","priority":5}],""" +
      """"navTabs":[{"id":"mine","label":"Mine","iconAsset":"icons/mine.png","order":1,""" +
      """"pageId":"my-home"}]$extra}"""

  private fun powerBundle(
    manifestJson: String = powerManifestJson(),
    withIcon: Boolean = true,
  ): ByteArray =
    zipOf(
      buildList {
        add("manifest.json" to manifestJson.encodeToByteArray())
        add("main.mjs" to "export function onAction(ctx) { return {}; }".encodeToByteArray())
        if (withIcon) add("icons/mine.png" to byteArrayOf(1, 2, 3))
      },
    )

  @Test
  fun manifestScreenAndNavDeclarationsInspectAndNormalize() {
    val inspected = PluginPlatformV2.inspectBundleArchive(powerBundle()).getOrThrow()
    assertEquals(1, inspected.manifest.screenReplacements.size)
    assertEquals(1, inspected.manifest.navTabs.size)
    // pluginId omitted in JSON: host forces the manifest id on candidates.
    val screens = PluginUiPowerHost.screenCandidates(listOf(inspected))
    val tabs = PluginUiPowerHost.navTabCandidates(listOf(inspected))
    assertEquals("dev.test.power", screens.single().pluginId)
    assertEquals(PluginReplaceableScreen.HOME, screens.single().screen)
    assertEquals("dev.test.power/mine", tabs.single().qualifiedId)
    assertTrue(PluginUiPowerHost.isWired(PluginReplaceableScreen.HOME))
    assertTrue(PluginUiPowerHost.isWired(PluginReplaceableScreen.SETTINGS))
  }

  @Test
  fun declarationsWithoutPermissionsAreRejected() {
    val noScreenPerm =
      powerBundle(powerManifestJson(permissions = """"player.read","ui.action","ui.navTab""""))
    assertTrue(PluginPlatformV2.inspectBundleArchive(noScreenPerm).isFailure)
    val noTabPerm =
      powerBundle(powerManifestJson(permissions = """"player.read","ui.action","ui.screen""""))
    assertTrue(PluginPlatformV2.inspectBundleArchive(noTabPerm).isFailure)
  }

  @Test
  fun impersonatingPluginIdAndMissingIconOrPageAreRejected() {
    val impersonating =
      powerManifestJson().replace(
        """"screenReplacements":[{"screen":"HOME"""",
        """"screenReplacements":[{"pluginId":"dev.other.plugin","screen":"HOME"""",
      )
    assertTrue(
      PluginPlatformV2.inspectBundleArchive(powerBundle(impersonating)).isFailure,
    )
    assertTrue(
      PluginPlatformV2.inspectBundleArchive(powerBundle(withIcon = false)).isFailure,
    )
    val missingPage =
      powerManifestJson().replace(""""pageId":"my-home","priority":5""", """"pageId":"nope","priority":5""")
    assertTrue(
      PluginPlatformV2.inspectBundleArchive(powerBundle(missingPage)).isFailure,
    )
  }

  @Test
  fun fullThemeDocumentInspectsAndMissingAssetsAreRejected() {
    val manifestJson =
      """{"schemaVersion":1,"id":"dev.test.fulltheme","name":"Full","version":"1.0.0",""" +
        """"hostApi":{"min":1,"max":1},"runtime":"theme-json","entry":"theme.json",""" +
        """"permissions":["ui.theme"],"actions":[]}"""
    val themeJson =
      """{"background":"#101418","onSurface":"#F2F5F7","primary":"#7CC4FF",""" +
        """"secondary":"#FFB86B","error":"#FF6B6B","cornerRadiusDp":20,""" +
        """"fontAsset":"fonts/main.ttf","iconPack":{"home":"icons/home.png"}}"""
    val good =
      zipOf(
        listOf(
          "manifest.json" to manifestJson.encodeToByteArray(),
          "theme.json" to themeJson.encodeToByteArray(),
          "fonts/main.ttf" to byteArrayOf(0, 1, 0, 0),
          "icons/home.png" to byteArrayOf(1, 2, 3),
        ),
      )
    val inspected = PluginPlatformV2.inspectBundleArchive(good).getOrThrow()
    assertTrue(PluginThemeBundle.isEligible(inspected.manifest))
    val tokens = PluginFullTheme.parse(inspected.manifest.id, themeJson).getOrThrow()
    assertEquals(20, tokens.cornerRadiusDp)
    assertEquals("fonts/main.ttf", tokens.fontAsset)

    val missingFont =
      zipOf(
        listOf(
          "manifest.json" to manifestJson.encodeToByteArray(),
          "theme.json" to themeJson.encodeToByteArray(),
          "icons/home.png" to byteArrayOf(1, 2, 3),
        ),
      )
    assertTrue(PluginPlatformV2.inspectBundleArchive(missingFont).isFailure)

    // Accent is no longer mandatory: a background-only theme is valid.
    val backgroundOnly =
      zipOf(
        listOf(
          "manifest.json" to manifestJson.encodeToByteArray(),
          "theme.json" to """{"background":"#101418"}""".encodeToByteArray(),
        ),
      )
    assertTrue(PluginPlatformV2.inspectBundleArchive(backgroundOnly).isSuccess)
  }

  @Test
  fun newPermissionsAreKnownAndEnforced() {
    assertTrue("ui.screen" in PluginPlatformV2.knownPermissions)
    assertTrue("ui.navTab" in PluginPlatformV2.knownPermissions)
    assertTrue("ui.screen" in PluginPermissionBroker.enforcedPermissions)
    assertTrue("ui.navTab" in PluginPermissionBroker.enforcedPermissions)
    assertTrue(PluginPermissionBroker.declarativePermissions.isEmpty())
  }
}
