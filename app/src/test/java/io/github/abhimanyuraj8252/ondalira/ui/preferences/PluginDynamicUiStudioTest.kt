// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 3+4: declarative card/list/dialog contributions, user placement
 * (pin/move/reorder/hide/reset), visibility rules, and Plugin Studio
 * multi-step workflow / manifest-JSON low-code / diagnostics / templates.
 * Pure logic only — no Android runtime needed.
 */
class PluginDynamicUiStudioTest {
  private fun bundle(
    id: String,
    contributions: List<PluginContribution>,
    permissions: List<String> = listOf("player.read", "ui.action", "storage.private"),
  ) =
    InstalledBundleV2(
      manifest =
        PluginManifestV2(
          id = id,
          name = id,
          runtime = "js-module",
          entry = "index.mjs",
          permissions = permissions,
          actions = listOf(PluginActionSpec("act", "player.more", "Act")),
          contributions = contributions,
        ),
      sha256 = "0".repeat(64),
      sizeBytes = 1L,
      files = listOf("manifest.json", "index.mjs"),
      entryPreview = "",
    )

  private fun contribution(
    title: String,
    point: String = "home.top",
    type: String = "button",
    id: String = "",
  ) =
    PluginContribution(
      point = point, type = type, title = title, actionId = "act", id = id,
    )

  // ── Declarative components ────────────────────

  @Test
  fun cardListDialogAndNestedChildrenValidate() {
    val manifest =
      bundle(
        "dev.test.ui",
        listOf(
          PluginContribution(
            point = "home.top", type = "card", title = "Card", actionId = "act",
            id = "card1", items = listOf("One", "Two"), confirmLabel = "Go",
            children =
              listOf(
                PluginContribution(
                  point = "home.top", type = "toggle", title = "Inner", actionId = "act",
                ),
              ),
          ),
          PluginContribution(
            point = "tools.top", type = "list", title = "Pick", actionId = "act",
            items = listOf("A", "B"), visibility = "hasMedia",
          ),
          PluginContribution(
            point = "settings.top", type = "dialog", title = "Sure?", actionId = "act",
            text = "Really?", confirmLabel = "Yes",
          ),
        ),
      ).manifest
    assertTrue(BundleActions.supported(manifest))
  }

  @Test
  fun invalidDeclarativeShapesAreRejected() {
    fun supported(c: PluginContribution) =
      BundleActions.supported(bundle("dev.test.ui", listOf(c)).manifest)
    // List without items, unknown visibility, duplicate explicit ids.
    assertFalse(supported(contribution("L", type = "list")))
    assertFalse(
      supported(contribution("B").copy(visibility = "sometimes")),
    )
    assertFalse(
      BundleActions.supported(
        bundle(
          "dev.test.ui",
          listOf(contribution("A", id = "same"), contribution("B", id = "same")),
        ).manifest,
      ),
    )
    // Dialog nested in a card, child at another point, too many items.
    assertFalse(
      supported(
        contribution("C", type = "card").copy(
          children = listOf(contribution("D", type = "dialog")),
        ),
      ),
    )
    assertFalse(
      supported(
        contribution("C", type = "card").copy(
          children = listOf(contribution("X", point = "tools.top")),
        ),
      ),
    )
    assertFalse(
      supported(
        contribution("L", type = "list").copy(items = List(51) { "item$it" }),
      ),
    )
    // Depth beyond the bound.
    var deep = contribution("leaf", type = "text").copy(actionId = "")
    repeat(PluginContributionTypes.MAX_DEPTH + 1) { deep = contribution("card$it", type = "card").copy(children = listOf(deep)) }
    assertFalse(supported(deep))
  }

  @Test
  fun visibilityRulesFollowPlaybackState() {
    assertTrue(PluginUiPlacementLogic.isVisible("always", hasMedia = false, paused = true))
    assertTrue(PluginUiPlacementLogic.isVisible("playing", hasMedia = true, paused = false))
    assertFalse(PluginUiPlacementLogic.isVisible("playing", hasMedia = true, paused = true))
    assertTrue(PluginUiPlacementLogic.isVisible("paused", hasMedia = true, paused = true))
    assertFalse(PluginUiPlacementLogic.isVisible("paused", hasMedia = false, paused = true))
    assertTrue(PluginUiPlacementLogic.isVisible("hasMedia", hasMedia = true, paused = true))
    assertTrue(PluginUiPlacementLogic.isVisible("noMedia", hasMedia = false, paused = true))
    assertFalse(PluginUiPlacementLogic.isVisible("noMedia", hasMedia = true, paused = false))
  }

  // ── User placement ────────────────────

  private fun twoBundles() =
    listOf(
      bundle("dev.test.a", listOf(contribution("Alpha", id = "a1"))),
      bundle(
        "dev.test.b",
        listOf(contribution("Beta", id = "b1"), contribution("Gamma", id = "b2")),
      ),
    )

  @Test
  fun placementDefaultsToManifestOrder() {
    val placed = PluginUiPlacementLogic.resolve(twoBundles(), emptyMap(), "home.top")
    assertEquals(listOf("Alpha", "Beta", "Gamma"), placed.map { it.contribution.title })
  }

  @Test
  fun pinHideMoveAndReorderApplyAndResetReverts() {
    val bundles = twoBundles()
    val betaKey = PluginUiPlacementLogic.keyFor("dev.test.b", bundles[1].manifest.contributions[0])
    val gammaKey = PluginUiPlacementLogic.keyFor("dev.test.b", bundles[1].manifest.contributions[1])
    val alphaKey = PluginUiPlacementLogic.keyFor("dev.test.a", bundles[0].manifest.contributions[0])

    // Pin Beta -> first.
    var overrides =
      PluginUiPlacementLogic.withOverride(emptyMap(), betaKey) { it.copy(pinned = true) }
    assertEquals(
      listOf("Beta", "Alpha", "Gamma"),
      PluginUiPlacementLogic.resolve(bundles, overrides, "home.top")
        .map { it.contribution.title },
    )
    // Hide Alpha -> gone from render list, still in manager list.
    overrides =
      PluginUiPlacementLogic.withOverride(overrides, alphaKey) { it.copy(hidden = true) }
    assertEquals(
      listOf("Beta", "Gamma"),
      PluginUiPlacementLogic.resolve(bundles, overrides, "home.top")
        .map { it.contribution.title },
    )
    assertEquals(
      3,
      PluginUiPlacementLogic.resolve(bundles, overrides, "home.top", includeHidden = true).size,
    )
    // Move Gamma to tools.top -> renders there, not at home.
    overrides =
      PluginUiPlacementLogic.withOverride(overrides, gammaKey) { it.copy(point = "tools.top") }
    assertEquals(
      listOf("Gamma"),
      PluginUiPlacementLogic.resolve(bundles, overrides, "tools.top")
        .map { it.contribution.title },
    )
    // Unknown target point falls back to the manifest point.
    val bogus =
      PluginUiPlacementLogic.withOverride(emptyMap(), gammaKey) { it.copy(point = "nope.top") }
    assertEquals(
      "home.top",
      PluginUiPlacementLogic.resolve(bundles, bogus, "home.top")
        .first { it.contribution.title == "Gamma" }.effectivePoint,
    )
    // Reorder: move Gamma up twice from defaults -> first.
    var reordered = PluginUiPlacementLogic.move(bundles, emptyMap(), gammaKey, -1)
    reordered = PluginUiPlacementLogic.move(bundles, reordered, gammaKey, -1)
    assertEquals(
      listOf("Gamma", "Alpha", "Beta"),
      PluginUiPlacementLogic.resolve(bundles, reordered, "home.top")
        .map { it.contribution.title },
    )
    // Moving past the end is a no-op.
    assertEquals(reordered, PluginUiPlacementLogic.move(bundles, reordered, gammaKey, -1))
    // Reset one plugin / everything restores manifest defaults.
    val resetB = PluginUiPlacementLogic.resetPlugin(overrides, "dev.test.b")
    assertTrue(resetB.keys.none { it.startsWith("dev.test.b|") })
    assertEquals(
      listOf("Alpha", "Beta", "Gamma"),
      PluginUiPlacementLogic.resolve(bundles, emptyMap(), "home.top")
        .map { it.contribution.title },
    )
    // Clearing an override removes it entirely (reversible fallback).
    val cleared =
      PluginUiPlacementLogic.withOverride(overrides, betaKey) { PluginUiOverride() }
    assertFalse(cleared.containsKey(betaKey))
  }

  @Test
  fun legacyContributionKeyIsStableWithoutExplicitId() {
    val c = contribution("Old Button")
    assertEquals(
      PluginUiPlacementLogic.keyFor("dev.test.a", c),
      PluginUiPlacementLogic.keyFor("dev.test.a", c.copy(point = "tools.top")),
    )
  }

  // ── Studio: multi-step workflow ────────────────────

  @Test
  fun studioMultiStepWorkflowGeneratesCombinedEntryAndPermissions() {
    val spec =
      StudioSpec(
        pluginId = "dev.you.workflow",
        name = "Workflow",
        point = "player.more",
        elementType = "dialog",
        title = "Skip & mark",
        text = "Do both?",
        confirmLabel = "Do it",
        steps =
          listOf(
            StudioStep(
              function = StudioFunction.SEEK_FORWARD,
              condition = StudioCondition.POSITION_AFTER,
              conditionValue = "30",
            ),
            StudioStep(function = StudioFunction.BOOKMARK, message = "Marked"),
            StudioStep(function = StudioFunction.TOAST, message = "Done"),
          ),
      )
    assertNull(PluginStudioGenerator.validate(spec))
    val manifest = PluginStudioGenerator.manifest(spec)
    assertTrue("player.control" in manifest.permissions)
    assertTrue("markers.write" in manifest.permissions)
    val contribution = manifest.contributions.single()
    assertEquals("dialog", contribution.type)
    assertEquals("Do it", contribution.confirmLabel)
    assertEquals("studio-element", contribution.id)
    val source = PluginStudioGenerator.source(spec)
    assertTrue(source.contains("seekBy"))
    assertTrue(source.contains("__bookmark"))
    assertTrue(source.contains("Condition not met"))
    // Real host entry shape + packed bundle round-trips and is executable.
    BundleActions.wrapJsEntry(source)
    val bytes = PluginStudioGenerator.pack(spec)
    val inspected = PluginPlatformV2.inspectBundleArchive(bytes).getOrThrow()
    assertEquals(manifest, inspected.manifest)
    assertTrue(BundleActions.supported(inspected.manifest))
  }

  @Test
  fun studioListCardAndVisibilityManifest() {
    val spec =
      StudioSpec(
        pluginId = "dev.you.picker",
        name = "Picker",
        point = "home.top",
        elementType = "list",
        title = "Jump to",
        items = listOf("Intro", "Chorus"),
        visibility = "hasMedia",
        function = StudioFunction.SEEK_FORWARD,
      )
    assertNull(PluginStudioGenerator.validate(spec))
    val manifest = PluginStudioGenerator.manifest(spec)
    assertEquals(listOf("Intro", "Chorus"), manifest.contributions.single().items)
    assertEquals("hasMedia", manifest.contributions.single().visibility)
    assertTrue("storage.private" in manifest.permissions)
    assertTrue(BundleActions.supported(manifest))
    // List without items and bogus visibility are refused in the form.
    assertNotNull(PluginStudioGenerator.validate(spec.copy(items = emptyList())))
    assertNotNull(PluginStudioGenerator.validate(spec.copy(visibility = "sometimes")))
    assertNotNull(
      PluginStudioGenerator.validate(
        spec.copy(steps = List(PluginStudioGenerator.MAX_STEPS + 1) { StudioStep() }),
      ),
    )
  }

  // ── Studio: low-code manifest JSON ────────────────────

  @Test
  fun studioManifestJsonLowCodeRoundTripsAndRejectsBadManifests() {
    val spec =
      StudioSpec(
        pluginId = "dev.you.lowcode",
        name = "Low Code",
        title = "Tap",
        function = StudioFunction.TOAST,
        message = "Hi",
      )
    val generatedJson = PluginStudioGenerator.manifestJson(spec)
    val edited = spec.copy(customManifestJson = generatedJson)
    assertNull(PluginStudioGenerator.validate(edited))
    assertEquals(PluginStudioGenerator.manifest(spec), PluginStudioGenerator.manifest(edited))
    val bytes = PluginStudioGenerator.pack(edited)
    assertTrue(
      BundleActions.supported(
        PluginPlatformV2.inspectBundleArchive(bytes).getOrThrow().manifest,
      ),
    )
    // Broken JSON, wrong runtime/entry and non-executable manifests refuse.
    assertTrue(PluginStudioGenerator.parseManifestJson("{nope").isFailure)
    assertTrue(
      PluginStudioGenerator.parseManifestJson(
        generatedJson.replace("\"js-module\"", "\"wasm\""),
      ).isFailure,
    )
    assertTrue(
      PluginStudioGenerator.parseManifestJson(
        generatedJson.replace("\"index.mjs\"", "\"other.mjs\""),
      ).isFailure,
    )
    assertNotNull(
      PluginStudioGenerator.validate(spec.copy(customManifestJson = "{nope")),
    )
  }

  // ── Studio: code diagnostics, templates, draft ────────────────────

  @Test
  fun studioDiagnosticsAndTemplatesAreReal() {
    assertTrue(PluginStudioGenerator.diagnostics("").isNotEmpty())
    assertTrue(
      PluginStudioGenerator.diagnostics("export function onAction(ctx) { return 'x';")
        .any { it.contains("Unclosed") },
    )
    assertTrue(
      PluginStudioGenerator.diagnostics(
        "export function onAction(ctx) { return '}'; } // } in string/comment",
      ).isEmpty(),
    )
    assertTrue(
      PluginStudioGenerator.diagnostics("import x from 'y';").isNotEmpty(),
    )
    assertNull(PluginStudioGenerator.bracketProblem("var a=[1,{b:(2)}];"))
    assertNotNull(PluginStudioGenerator.bracketProblem("var a=[1};"))
    // Every shipped template is a valid host entry as-is.
    PluginStudioGenerator.templates.forEach { (name, source) ->
      assertTrue(name, PluginStudioGenerator.diagnostics(source).isEmpty())
      BundleActions.wrapJsEntry(source)
    }
  }

  @Test
  fun studioDraftRoundTrips() {
    val draft =
      StudioDraft(
        mode = "Low-code",
        name = "Drafty",
        steps = listOf(StudioStep(function = StudioFunction.SEEK_BACK, message = "Back")),
        itemsText = "One\nTwo",
        visibility = "playing",
      )
    assertEquals(
      draft,
      PluginStudioGenerator.decodeDraft(PluginStudioGenerator.encodeDraft(draft)),
    )
    assertNull(PluginStudioGenerator.decodeDraft("not json"))
  }
}
