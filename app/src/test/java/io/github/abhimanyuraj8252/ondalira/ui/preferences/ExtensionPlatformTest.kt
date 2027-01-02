// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Extension platform P2: registry integrity, dynamic UI contribution
 * validation, and Plugin Studio generation (no-code spec -> packed bundle
 * that the host inspection accepts and BundleActions can execute-decode).
 */
class ExtensionPlatformTest {
  @Test
  fun registryIdsAreUniqueAndComplete() {
    val ids = ExtensionPointRegistry.points.map { it.id }
    assertEquals(ids.size, ids.distinct().size)
    // Every player slot, event and UI point the host renders is catalogued.
    assertTrue(
      ids.containsAll(
        listOf(
          "home.top", "settings.top", "profile.top", "tools.top", "plugins.top",
          "player.more", "player.chapters", "player.panel",
        ),
      ),
    )
    assertTrue(ids.containsAll(BundleActions.EVENT_ACTION_IDS))
    // Every catalogued permission is a real known permission.
    ExtensionPointRegistry.points.forEach { point ->
      point.requiredPermissions.forEach { permission ->
        assertTrue(
          "$permission for ${point.id}",
          permission in PluginPlatformV2.knownPermissions,
        )
      }
      assertTrue(point.location.isNotBlank() && point.capability.isNotBlank())
      assertTrue(point.usage.isNotBlank())
    }
    assertEquals(
      ExtensionPointRegistry.uiPoints.map { it.id }.toSet(),
      setOf(
        "home.top", "settings.top", "profile.top", "tools.top", "plugins.top",
        "downloads.top", "playlists.top", "recents.top",
        "music.top", "library.top", "network.top",
        "about.top", "developer.top", "appearance.top", "player.top", "search.top",
        "player.more", "player.chapters", "player.panel",
        "library.sort", "library.sort.fields", "library.sort.mediaTypes",
        "library.sort.filters",
        "settings.section.plugins", "settings.section.appearance",
        "settings.section.playback", "settings.section.controls",
        "settings.section.storage", "settings.section.network",
        "settings.section.ai", "settings.section.advanced",
        "settings.section.about",
      ),
    )
  }

  private fun manifestWith(contributions: List<PluginContribution>) =
    PluginManifestV2(
      id = "dev.ondalira.contrib",
      name = "Contrib",
      runtime = "js-module",
      entry = "index.mjs",
      permissions = listOf("player.read", "ui.action", "storage.private"),
      actions = listOf(PluginActionSpec("act", "player.more", "Act")),
      contributions = contributions,
    )

  @Test
  fun contributionValidationRejectsFakePointsAndBadShapes() {
    assertTrue(
      BundleActions.supported(
        manifestWith(
          listOf(
            PluginContribution(
              point = "home.top", type = "button", title = "Hi",
              actionId = "act", colorHex = "#FF6B35", backgroundHex = "#101820",
            ),
            PluginContribution(point = "settings.top", type = "text", title = "Note"),
            PluginContribution(
              point = "tools.top", type = "slider", title = "Level",
              actionId = "act", minValue = 0.0, maxValue = 10.0, initialValue = 5.0,
            ),
          ),
        ),
      ),
    )
    // Unknown point, unknown type, bad color, dangling action, bad slider.
    assertFalse(
      BundleActions.supported(
        manifestWith(listOf(PluginContribution("home.bottom", "button", "Hi", actionId = "act"))),
      ),
    )
    assertFalse(
      BundleActions.supported(
        manifestWith(listOf(PluginContribution("home.top", "carousel", "Hi", actionId = "act"))),
      ),
    )
    assertFalse(
      BundleActions.supported(
        manifestWith(
          listOf(
            PluginContribution("home.top", "button", "Hi", actionId = "act", colorHex = "red"),
          ),
        ),
      ),
    )
    assertFalse(
      BundleActions.supported(
        manifestWith(listOf(PluginContribution("home.top", "button", "Hi", actionId = "nope"))),
      ),
    )
    assertFalse(
      BundleActions.supported(
        manifestWith(
          listOf(
            PluginContribution(
              "home.top", "slider", "Hi", actionId = "act",
              minValue = 10.0, maxValue = 10.0,
            ),
          ),
        ),
      ),
    )
  }

  @Test
  fun studioNoCodeSpecPacksInstallableExecutableBundle() {
    val spec =
      StudioSpec(
        pluginId = "dev.you.seek-button",
        name = "Seek Button",
        point = "home.top",
        elementType = "button",
        title = "Seek +10",
        colorHex = "#FF6B35",
        backgroundHex = "#101820",
        function = StudioFunction.SEEK_FORWARD,
        condition = StudioCondition.POSITION_AFTER,
        conditionValue = "30",
      )
    assertNull(PluginStudioGenerator.validate(spec))
    val bytes = PluginStudioGenerator.pack(spec)
    val inspected = PluginPlatformV2.inspectBundleArchive(bytes).getOrThrow()
    assertEquals(PluginStudioGenerator.manifest(spec), inspected.manifest)
    assertTrue(BundleActions.supported(inspected.manifest))
    assertEquals("home.top", inspected.manifest.contributions.single().point)
    assertTrue("player.control" in inspected.manifest.permissions)
    // The generated entry decodes through the real execute-path decoder.
    val record = PluginStudioGenerator.installedRecord(spec, bytes)
    val decoded = BundleActions.decodeAction(record, bytes, "studio-action")
    assertEquals(BundleActions.JsEntryKind.ON_ACTION, decoded.jsEntryKind)
    assertTrue(decoded.playerAction.source!!.contains("seekBy"))
    assertTrue(decoded.playerAction.source.contains("30000"))
  }

  @Test
  fun studioEventAndNetworkSpecsGenerateCorrectPermissions() {
    val eventSpec =
      StudioSpec(
        pluginId = "dev.you.on-start",
        name = "On Start",
        title = "Started",
        function = StudioFunction.TOAST,
        message = "Playback started",
        eventId = "playback_started",
      )
    val eventBytes = PluginStudioGenerator.pack(eventSpec)
    val eventManifest = PluginPlatformV2.inspectBundleArchive(eventBytes).getOrThrow().manifest
    assertTrue(BundleActions.supported(eventManifest))
    assertTrue("events.subscribe" in eventManifest.permissions)
    assertEquals("playback_started", eventManifest.actions.single().id)
    val decoded =
      BundleActions.decodeAction(
        PluginStudioGenerator.installedRecord(eventSpec, eventBytes),
        eventBytes,
        "playback_started",
      )
    assertEquals(BundleActions.JsEntryKind.ON_EVENT, decoded.jsEntryKind)

    val networkSpec =
      StudioSpec(
        pluginId = "dev.you.fetcher",
        name = "Fetcher",
        point = "tools.top",
        elementType = "toggle",
        title = "Fetch",
        function = StudioFunction.NETWORK,
        networkUrl = "https://api.example.com/info",
      )
    val networkManifest = PluginStudioGenerator.manifest(networkSpec)
    assertEquals(listOf("api.example.com"), networkManifest.allowedDomains)
    assertTrue("network.request" in networkManifest.permissions)
    assertTrue("storage.private" in networkManifest.permissions) // toggle value
    assertTrue(BundleActions.supported(networkManifest))
    assertTrue(PluginStudioGenerator.source(networkSpec).contains("network.request"))
    assertTrue(PluginStudioGenerator.source(networkSpec).contains("ctx.networkResult"))
  }

  @Test
  fun studioValidationRejectsBadSpecs() {
    val base =
      StudioSpec(pluginId = "dev.you.x", name = "X", title = "X")
    assertTrue(PluginStudioGenerator.validate(base.copy(pluginId = "Bad ID")) != null)
    assertTrue(PluginStudioGenerator.validate(base.copy(point = "nowhere.top")) != null)
    assertTrue(PluginStudioGenerator.validate(base.copy(colorHex = "orange")) != null)
    assertTrue(
      PluginStudioGenerator.validate(
        base.copy(function = StudioFunction.NETWORK, networkUrl = "http://api.example.com"),
      ) != null,
    )
    assertTrue(
      PluginStudioGenerator.validate(
        base.copy(
          condition = StudioCondition.POSITION_AFTER,
          conditionValue = "soon",
        ),
      ) != null,
    )
  }

  @Test
  fun inspectorIdentifyPicksSmallestTaggedElement() {
    ExtensionPointBounds.bounds.clear()
    val outer = ExtensionPointBounds.register("home.top")
    ExtensionPointBounds.update(
      outer, "home.top",
      androidx.compose.ui.geometry.Rect(0f, 0f, 400f, 400f),
    )
    val inner = ExtensionPointBounds.register("player.more")
    ExtensionPointBounds.update(
      inner, "player.more",
      androidx.compose.ui.geometry.Rect(100f, 100f, 200f, 160f),
    )
    val window = androidx.compose.ui.geometry.Rect(0f, 0f, 1080f, 2400f)
    assertEquals(
      "player.more",
      ExtensionPointBounds.identify(
        androidx.compose.ui.geometry.Offset(150f, 130f), 150f, 52f, window,
      ),
    )
    assertEquals(
      "home.top",
      ExtensionPointBounds.identify(
        androidx.compose.ui.geometry.Offset(20f, 20f), 150f, 52f, window,
      ),
    )
    assertNull(
      ExtensionPointBounds.identify(
        androidx.compose.ui.geometry.Offset(500f, 500f), 150f, 52f, window,
      ),
    )
    ExtensionPointBounds.unregister(outer)
    ExtensionPointBounds.unregister(inner)
  }

  @Test
  fun inspectorIdentifyFindsZeroSizeSlot() {
    // Regression: an empty contribution host is a 0x0 box; the inspector must
    // still offer it as a tappable, highlighted target around its position.
    ExtensionPointBounds.bounds.clear()
    val slot = ExtensionPointBounds.register("home.top")
    ExtensionPointBounds.update(
      slot, "home.top",
      androidx.compose.ui.geometry.Rect(540f, 600f, 540f, 600f),
    )
    val window = androidx.compose.ui.geometry.Rect(0f, 0f, 1080f, 2400f)
    val targets = ExtensionPointBounds.targets(450f, 156f, window)
    assertEquals(1, targets.size)
    assertTrue(targets.single().second.width >= 450f)
    assertTrue(targets.single().second.height >= 156f)
    assertEquals(
      "home.top",
      ExtensionPointBounds.identify(
        androidx.compose.ui.geometry.Offset(540f, 600f), 450f, 156f, window,
      ),
    )
    // Off-screen composed elements are not offered.
    val offscreen = ExtensionPointBounds.register("tools.top")
    ExtensionPointBounds.update(
      offscreen, "tools.top",
      androidx.compose.ui.geometry.Rect(0f, 3000f, 1080f, 3200f),
    )
    assertEquals(1, ExtensionPointBounds.targets(450f, 156f, window).size)
    ExtensionPointBounds.unregister(slot)
    ExtensionPointBounds.unregister(offscreen)
  }
}
