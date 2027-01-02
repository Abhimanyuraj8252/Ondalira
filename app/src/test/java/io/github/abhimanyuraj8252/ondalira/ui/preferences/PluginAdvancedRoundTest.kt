// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Plugin advanced round: new UI points (music/library/network), live data
 * binding for text/progress contributions, per-permission revoke in the
 * broker, and Plugin Studio bind generation. Pure logic.
 */
class PluginAdvancedRoundTest {
  private fun bundle(
    permissions: List<String> = listOf("player.read", "ui.action", "network.request"),
    denied: List<String> = emptyList(),
  ) = InstalledBundleV2(
    manifest =
      PluginManifestV2(
        id = "dev.test.advanced",
        name = "Advanced",
        runtime = "js-module",
        entry = "index.mjs",
        permissions = permissions,
        allowedDomains = listOf("example.com"),
        actions = listOf(PluginActionSpec("act", "player.more", "Act")),
      ),
    sha256 = "abc",
    sizeBytes = 10L,
    files = listOf("manifest.json", "index.mjs"),
    entryPreview = "",
    enabled = true,
    grantScope = "While enabled",
    deniedPermissions = denied,
  )

  @Test
  fun registryHas71IdsIncludingNewUiPoints() {
    assertEquals(71, ExtensionPointRegistry.points.size)
    listOf(
        "music.top",
        "library.top",
        "network.top",
        // Inside-options points: sort sheet + its sections, Settings categories.
        "library.sort",
        "library.sort.fields",
        "library.sort.mediaTypes",
        "library.sort.filters",
        "settings.section.plugins",
        "settings.section.appearance",
        "settings.section.playback",
        "settings.section.controls",
        "settings.section.storage",
        "settings.section.network",
        "settings.section.ai",
        "settings.section.advanced",
        "settings.section.about",
      )
      .forEach { id ->
        val point = ExtensionPointRegistry.byId(id)
        assertTrue(id, point != null)
        assertEquals(ExtensionPointKind.UI_POINT, point!!.kind)
        assertTrue(ExtensionPointRegistry.isUiPoint(id))
      }
  }

  @Test
  fun revokedPermissionIsBrokerDeniedDespiteGrant() {
    val b = bundle(denied = listOf("network.request"))
    val decision = PluginPermissionBroker.check(b, "network.request")
    assertTrue(decision is PluginPermissionBroker.Decision.Denied)
    assertTrue(
      (decision as PluginPermissionBroker.Decision.Denied).reason.contains("revoked"),
    )
    // Other declared permissions still pass.
    assertTrue(
      PluginPermissionBroker.check(b, "player.read")
        is PluginPermissionBroker.Decision.Allowed,
    )
  }

  @Test
  fun bindLogicFormatsLiveValues() {
    assertEquals("0:00", PluginBindLogic.formatClock(0))
    assertEquals("12:34", PluginBindLogic.formatClock(754))
    assertEquals("1:02:03", PluginBindLogic.formatClock(3723))
    assertEquals(42, PluginBindLogic.percent(42.0, 100.0))
    assertEquals(0, PluginBindLogic.percent(10.0, 0.0))
    assertEquals(100, PluginBindLogic.percent(200.0, 100.0))
    assertEquals(0.5f, PluginBindLogic.fraction(30.0, 60.0), 0.001f)
    assertEquals(
      "Song",
      PluginBindLogic.text("media.title", "Song", false, 0.0, 0.0),
    )
    assertEquals(
      "Nothing playing",
      PluginBindLogic.text("media.title", null, true, 0.0, 0.0),
    )
    assertEquals(
      "Paused",
      PluginBindLogic.text("playback.state", "Song", true, 0.0, 0.0),
    )
    assertEquals(
      "No media",
      PluginBindLogic.text("playback.state", null, false, 0.0, 0.0),
    )
    assertEquals(
      "1:05 / 2:00",
      PluginBindLogic.text("playback.position", "Song", false, 65.0, 120.0),
    )
    assertEquals(
      "54%",
      PluginBindLogic.text("playback.percent", "Song", false, 65.0, 120.0),
    )
    assertNull(PluginBindLogic.text("", "Song", false, 0.0, 0.0))
    assertNull(PluginBindLogic.text("bogus", "Song", false, 0.0, 0.0))
  }

  private fun manifestWith(c: PluginContribution) =
    PluginManifestV2(
      id = "dev.test.bind",
      name = "Bind",
      runtime = "js-module",
      entry = "index.mjs",
      permissions = listOf("player.read", "ui.action"),
      actions = listOf(PluginActionSpec("act", "player.more", "Act")),
      contributions = listOf(c),
    )

  @Test
  fun bindValidationAcceptsTextAndProgressOnly() {
    assertTrue(
      BundleActions.supported(
        manifestWith(
          PluginContribution(
            point = "music.top", type = "text", title = "Now",
            bind = "media.title",
          ),
        ),
      ),
    )
    assertTrue(
      BundleActions.supported(
        manifestWith(
          PluginContribution(
            point = "library.top", type = "progress", title = "Played",
            bind = "playback.position",
          ),
        ),
      ),
    )
    // Unknown binding, binding on a button, wrong progress binding: rejected.
    assertFalse(
      BundleActions.supported(
        manifestWith(
          PluginContribution(
            point = "music.top", type = "text", title = "Now", bind = "cpu.load",
          ),
        ),
      ),
    )
    assertFalse(
      BundleActions.supported(
        manifestWith(
          PluginContribution(
            point = "network.top", type = "button", title = "Go",
            actionId = "act", bind = "media.title",
          ),
        ),
      ),
    )
    assertFalse(
      BundleActions.supported(
        manifestWith(
          PluginContribution(
            point = "music.top", type = "progress", title = "Played",
            bind = "media.title",
          ),
        ),
      ),
    )
  }

  @Test
  fun studioGeneratesBoundElementAndValidatesBind() {
    val spec =
      StudioSpec(
        pluginId = "dev.test.studio-bind",
        name = "Studio Bind",
        point = "music.top",
        elementType = "text",
        title = "Now playing",
        bind = "media.title",
      )
    assertNull(PluginStudioGenerator.validate(spec))
    val manifest = PluginStudioGenerator.manifest(spec)
    assertEquals("media.title", manifest.contributions.single().bind)
    assertEquals("music.top", manifest.contributions.single().point)
    assertTrue(
      PluginStudioGenerator.validate(spec.copy(elementType = "button")) != null,
    )
    assertTrue(PluginStudioGenerator.validate(spec.copy(bind = "bogus")) != null)
  }
}
