// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * User-controlled placement for dynamic UI contributions (Phase 3).
 *
 * A plugin's manifest point/order is only a suggestion: the user can pin a
 * contribution to the top of its point, move it to any other compatible
 * registered UI point, reorder it within a point, or hide it. Overrides are
 * host-side only (the plugin package is never rewritten) and every override
 * is reversible: reset one item, one plugin, or everything back to the
 * manifest defaults. If an override names a point that no longer exists the
 * contribution falls back to its manifest point instead of disappearing.
 */
@Serializable
internal data class PluginUiOverride(
  /** Replacement extension point; empty = manifest point. */
  val point: String = "",
  val pinned: Boolean = false,
  val hidden: Boolean = false,
  /** Explicit order within the effective point; -1 = manifest order. */
  val order: Int = -1,
) {
  val isDefault: Boolean
    get() = point.isEmpty() && !pinned && !hidden && order < 0
}

/** One contribution plus the bundle that declared it and its manifest index. */
internal data class PlacedContribution(
  val bundle: InstalledBundleV2,
  val contribution: PluginContribution,
  val manifestIndex: Int,
  val key: String,
  val effectivePoint: String,
  val pinned: Boolean,
  val hidden: Boolean,
  val order: Int,
)

internal object PluginUiPlacementLogic {
  /**
   * Stable override key for one contribution. Uses the manifest-declared
   * contribution id when present; older manifests derive one from
   * action+type+title so overrides survive plugin updates that keep the
   * same element.
   */
  fun keyFor(pluginId: String, c: PluginContribution): String {
    val local =
      c.id.ifBlank { "${c.actionId}|${c.type}|${c.title}" }
    return "$pluginId|$local"
  }

  fun effectivePoint(c: PluginContribution, override: PluginUiOverride?): String {
    val moved = override?.point.orEmpty()
    return if (moved.isNotEmpty() && ExtensionPointRegistry.isUiPoint(moved)) moved else c.point
  }

  /**
   * All contributions from [bundles] with overrides applied, in render
   * order for [pointId] (hidden ones excluded unless [includeHidden]).
   * Pinned first, then explicit user order, then manifest order; plugin id
   * + title break ties so the order is deterministic across recompositions.
   */
  fun resolve(
    bundles: List<InstalledBundleV2>,
    overrides: Map<String, PluginUiOverride>,
    pointId: String,
    includeHidden: Boolean = false,
  ): List<PlacedContribution> {
    val placed = mutableListOf<PlacedContribution>()
    var index = 0
    for (bundle in bundles) {
      for (c in bundle.manifest.contributions) {
        val key = keyFor(bundle.manifest.id, c)
        val override = overrides[key]
        val item =
          PlacedContribution(
            bundle = bundle,
            contribution = c,
            manifestIndex = index,
            key = key,
            effectivePoint = effectivePoint(c, override),
            pinned = override?.pinned == true,
            hidden = override?.hidden == true,
            order = override?.order ?: -1,
          )
        index++
        if (item.effectivePoint == pointId && (includeHidden || !item.hidden)) {
          placed += item
        }
      }
    }
    return placed.sortedWith(
      compareByDescending<PlacedContribution> { it.pinned }
        .thenBy { if (it.order >= 0) it.order else Int.MAX_VALUE }
        .thenBy { it.manifestIndex }
        .thenBy { it.bundle.manifest.id }
        .thenBy { it.contribution.title },
    )
  }

  /** Every contribution (any point), grouped render order per point. */
  fun resolveAll(
    bundles: List<InstalledBundleV2>,
    overrides: Map<String, PluginUiOverride>,
  ): List<PlacedContribution> =
    ExtensionPointRegistry.uiPoints.flatMap { point ->
      resolve(bundles, overrides, point.id, includeHidden = true)
    }

  /**
   * New overrides after moving [key] one step ([delta] -1/+1) inside its
   * current point list. The whole visible list gets explicit orders so the
   * move sticks even when neighbours had no override yet. Moving past an
   * end is a no-op returning [overrides] unchanged.
   */
  fun move(
    bundles: List<InstalledBundleV2>,
    overrides: Map<String, PluginUiOverride>,
    key: String,
    delta: Int,
  ): Map<String, PluginUiOverride> {
    val all = resolveAll(bundles, overrides)
    val target = all.firstOrNull { it.key == key } ?: return overrides
    val siblings = all.filter { it.effectivePoint == target.effectivePoint }
    val from = siblings.indexOfFirst { it.key == key }
    val to = from + delta
    if (from < 0 || to !in siblings.indices) return overrides
    // Pinning dominates order; moving across the pinned boundary would look
    // like a no-op, so swap the pinned flag along with the position.
    val reordered = siblings.toMutableList()
    val moved = reordered.removeAt(from)
    reordered.add(to, moved)
    val next = overrides.toMutableMap()
    reordered.forEachIndexed { position, item ->
      val current = next[item.key] ?: PluginUiOverride()
      val pinned =
        when (item.key) {
          key -> siblings[to].pinned
          siblings[to].key -> target.pinned
          else -> item.pinned
        }
      next[item.key] = current.copy(order = position, pinned = pinned)
    }
    return next
  }

  fun withOverride(
    overrides: Map<String, PluginUiOverride>,
    key: String,
    transform: (PluginUiOverride) -> PluginUiOverride,
  ): Map<String, PluginUiOverride> {
    val updated = transform(overrides[key] ?: PluginUiOverride())
    val next = overrides.toMutableMap()
    if (updated.isDefault) next.remove(key) else next[key] = updated
    return next
  }

  /** Reversible fallback: drop every override for one plugin. */
  fun resetPlugin(
    overrides: Map<String, PluginUiOverride>,
    pluginId: String,
  ): Map<String, PluginUiOverride> =
    overrides.filterKeys { !it.startsWith("$pluginId|") }

  /** Visibility rule vs live playback state (host-evaluated, no plugin code). */
  fun isVisible(visibility: String, hasMedia: Boolean, paused: Boolean): Boolean =
    when (visibility) {
      "playing" -> hasMedia && !paused
      "paused" -> hasMedia && paused
      "hasMedia" -> hasMedia
      "noMedia" -> !hasMedia
      else -> true
    }
}

/** Persisted overrides; [generation] lets every host surface recompose. */
internal object PluginUiPlacementStore {
  private const val PREFS = "ondalira_plugin_ui_placement"
  private const val KEY = "overrides_v1"
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
  private val serializer = MapSerializer(String.serializer(), PluginUiOverride.serializer())
  private val revision = mutableIntStateOf(0)
  internal val generation: Int
    get() = revision.intValue

  fun load(context: Context): Map<String, PluginUiOverride> =
    runCatching {
      val raw =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
          ?: return emptyMap()
      json.decodeFromString(serializer, raw)
    }.getOrDefault(emptyMap())

  fun save(context: Context, overrides: Map<String, PluginUiOverride>) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY, json.encodeToString(serializer, overrides))
      .apply()
    revision.intValue++
  }

  fun resetAll(context: Context) = save(context, emptyMap())
}

/**
 * Placement manager shown on the Plugins screen: every installed bundle's
 * contributions with pin / hide / move-to-point / reorder / reset controls.
 * Changes apply immediately to the live host surfaces and are fully
 * reversible ("Reset all" restores every manifest default).
 */
@Composable
internal fun PluginUiPlacementManager(modifier: Modifier = Modifier) {
  val context = LocalContext.current
  var localRevision by remember { mutableIntStateOf(0) }
  val bundles =
    remember(context, PluginBundleV2Store.generation, localRevision) {
      PluginBundleV2Store.all(context).filter { it.manifest.contributions.isNotEmpty() }
    }
  if (bundles.isEmpty()) return
  val overrides =
    remember(context, PluginUiPlacementStore.generation, localRevision) {
      PluginUiPlacementStore.load(context)
    }
  val placed = PluginUiPlacementLogic.resolveAll(bundles, overrides)

  fun apply(next: Map<String, PluginUiOverride>) {
    PluginUiPlacementStore.save(context, next)
    localRevision++
  }

  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
          Text(
            "Plugin UI placement",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            "Pin, move, reorder or hide plugin elements. Reset restores the plugin's own layout.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (overrides.isNotEmpty()) {
          TextButton(onClick = { apply(emptyMap()) }) { Text("Reset all") }
        }
      }
      placed.forEach { item ->
        val c = item.contribution
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            "${c.title} · ${c.type} · ${item.bundle.manifest.name}" +
              if (item.hidden) " · hidden" else "",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
          )
          Text(
            "At ${item.effectivePoint}" +
              if (item.effectivePoint != c.point) " (plugin default: ${c.point})" else "" +
              if (item.pinned) " · pinned" else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
              selected = item.pinned,
              onClick = {
                apply(
                  PluginUiPlacementLogic.withOverride(overrides, item.key) {
                    it.copy(pinned = !item.pinned)
                  },
                )
              },
              label = { Text("Pin") },
            )
            FilterChip(
              selected = item.hidden,
              onClick = {
                apply(
                  PluginUiPlacementLogic.withOverride(overrides, item.key) {
                    it.copy(hidden = !item.hidden)
                  },
                )
              },
              label = { Text("Hide") },
            )
            OutlinedButton(
              onClick = {
                apply(PluginUiPlacementLogic.move(bundles, overrides, item.key, -1))
              },
            ) { Text("Up") }
            OutlinedButton(
              onClick = {
                apply(PluginUiPlacementLogic.move(bundles, overrides, item.key, 1))
              },
            ) { Text("Down") }
          }
          Text(
            "Move to",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ExtensionPointRegistry.uiPoints.chunked(3).forEach { rowPoints ->
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowPoints.forEach { point ->
                  FilterChip(
                    selected = item.effectivePoint == point.id,
                    onClick = {
                      apply(
                        PluginUiPlacementLogic.withOverride(overrides, item.key) {
                          it.copy(point = if (point.id == c.point) "" else point.id)
                        },
                      )
                    },
                    label = { Text(point.id) },
                  )
                }
              }
            }
          }
          if (overrides.containsKey(item.key)) {
            TextButton(
              onClick = {
                apply(PluginUiPlacementLogic.withOverride(overrides, item.key) {
                  PluginUiOverride()
                })
              },
            ) { Text("Reset this element") }
          }
        }
      }
    }
  }
}
