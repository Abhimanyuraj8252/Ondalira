// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Dynamic UI v2: layout containers (row/column/grid), input/progress/divider
 * and the full-screen `page` custom page/tool type — validation, catalog
 * coverage and Plugin Studio no-code child-builder generation. Pure logic.
 */
class PluginDynamicUiV2Test {
  private fun manifest(contributions: List<PluginContribution>) =
    PluginManifestV2(
      id = "dev.test.page",
      name = "Page",
      runtime = "js-module",
      entry = "index.mjs",
      permissions = listOf("player.read", "ui.action", "storage.private"),
      actions = listOf(PluginActionSpec("act", "player.more", "Act")),
      contributions = contributions,
    )

  private fun leaf(type: String, title: String = "Leaf") =
    PluginContribution(
      point = "tools.top",
      type = type,
      title = title,
      actionId = if (type in PluginContributionTypes.INTERACTIVE) "act" else "",
      initialValue = if (type == "progress") 40.0 else 0.0,
    )

  @Test
  fun pageToolDesignValidates() {
    val page =
      PluginContribution(
        point = "tools.top",
        type = "page",
        title = "My Tool",
        text = "Open my tool",
        spacingDp = 12,
        children =
          listOf(
            leaf("text", "Welcome"),
            PluginContribution(
              point = "tools.top",
              type = "row",
              title = "",
              spacingDp = 8,
              children = listOf(leaf("button", "A"), leaf("button", "B")),
            ),
            PluginContribution(
              point = "tools.top",
              type = "grid",
              title = "Actions",
              columns = 3,
              children = listOf(leaf("toggle", "T"), leaf("slider", "S"), leaf("progress", "P")),
            ),
            leaf("divider", ""),
            leaf("input", "Your note").copy(placeholder = "Type here", confirmLabel = "Save"),
          ),
      )
    assertTrue(BundleActions.supported(manifest(listOf(page))))
  }

  @Test
  fun invalidV2ShapesAreRejected() {
    fun supported(c: PluginContribution) = BundleActions.supported(manifest(listOf(c)))
    // Layout/page without children designs nothing.
    assertFalse(supported(leaf("page", "Empty")))
    assertFalse(supported(leaf("row", "")))
    assertFalse(supported(leaf("column", "")))
    assertFalse(supported(leaf("grid", "")))
    // Page/dialog nested inside a container would stack surfaces.
    assertFalse(
      supported(
        leaf("column", "").copy(children = listOf(leaf("page", "Nested").copy(
          children = listOf(leaf("text")),
        ))),
      ),
    )
    // Input must name a declared action; progress needs a real range.
    assertFalse(supported(leaf("input").copy(actionId = "")))
    assertFalse(supported(leaf("progress").copy(minValue = 10.0, maxValue = 10.0)))
    // Style fields are bounded; align/columns are enums/ranges, not free text.
    assertFalse(supported(leaf("button").copy(cornerRadiusDp = 99)))
    assertFalse(supported(leaf("button").copy(paddingDp = -1)))
    assertFalse(supported(leaf("button").copy(align = "justify")))
    assertFalse(
      supported(leaf("grid", "").copy(columns = 9, children = listOf(leaf("text")))),
    )
    assertFalse(supported(leaf("input").copy(placeholder = "x".repeat(61))))
    // Blank title only for pure-layout types.
    assertFalse(supported(leaf("button", "")))
    assertTrue(supported(leaf("divider", "")))
  }

  @Test
  fun catalogDescriptionsCoverEveryType() {
    assertEquals(PluginContributionTypes.ALL, PluginContributionTypes.DESCRIPTIONS.keys)
    assertTrue(PluginContributionTypes.DESCRIPTIONS.values.all { it.isNotBlank() })
    val json = extensionCatalogJson()
    PluginContributionTypes.ALL.forEach { type ->
      assertTrue("catalog export missing type $type", json.contains("\"$type\""))
    }
    ExtensionPointRegistry.points.forEach { point ->
      assertTrue("catalog export missing id ${point.id}", json.contains(point.id))
    }
  }

  @Test
  fun studioNoCodePageDesignBuildsSupportedBundle() {
    val spec =
      StudioSpec(
        pluginId = "dev.you.my-tool",
        name = "My Tool",
        point = "tools.top",
        elementType = "page",
        title = "My Tool",
        text = "Open",
        children =
          listOf(
            StudioChild(type = "text", title = "Hello", text = "Design yours"),
            StudioChild(type = "input", title = "Note"),
            StudioChild(type = "button", title = "Run"),
            StudioChild(type = "progress", title = "Level"),
            StudioChild(type = "divider", title = ""),
          ),
      )
    assertEquals(null, PluginStudioGenerator.validate(spec))
    val manifest = PluginStudioGenerator.manifest(spec)
    assertTrue(BundleActions.supported(manifest))
    val page = manifest.contributions.single()
    assertEquals("page", page.type)
    assertEquals(5, page.children.size)
    // Interactive children run the generated action; input pulls storage.
    assertEquals("studio-action", page.children[1].actionId)
    assertTrue("storage.private" in manifest.permissions)
    // Packed bundle round-trips through the real importer checks.
    val bytes = PluginStudioGenerator.pack(spec)
    val inspected = PluginPlatformV2.inspectBundleArchive(bytes).getOrThrow()
    assertEquals(manifest, inspected.manifest)
    assertNotNull(PluginStudioGenerator.decodeDraft(PluginStudioGenerator.encodeDraft(
      StudioDraft(children = spec.children),
    )))
  }

  @Test
  fun studioRejectsEmptyPageAndBadChild() {
    val empty =
      StudioSpec(
        pluginId = "dev.you.empty",
        name = "Empty",
        elementType = "page",
        title = "Empty",
      )
    assertNotNull(PluginStudioGenerator.validate(empty))
    val badChild = empty.copy(children = listOf(StudioChild(type = "page", title = "X")))
    assertNotNull(PluginStudioGenerator.validate(badChild))
  }
}
