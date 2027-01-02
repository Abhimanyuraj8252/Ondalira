// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Advanced plugin platform additions, kept as pure logic so every rule is
 * unit-testable without Android:
 *
 * 1. [PluginThemeBundle] — `theme-json` bundles are no longer validation-only
 *    decoration. A declarative theme bundle (no code, no actions) whose entry
 *    is a strict accent/surface token document applies those tokens live
 *    through the existing [PluginThemeStore] when the user enables it with a
 *    granting scope, and reverts to the stock theme on disable / deny /
 *    uninstall / Safe Mode (the store already gates on enabled + grant).
 * 2. [PluginHealth] — dependency, conflict and failure surfacing for the
 *    manager UI: why a plugin is blocked, who depends on it, the safe enable
 *    order, theme conflicts, and an honest health summary. Nothing here
 *    enables, grants or executes anything; it only explains state the host
 *    already enforces elsewhere.
 * 3. [PluginCatalogFilter] — extension-ID catalog search/filter over every
 *    field a developer actually searches by (ID, title, location, capability,
 *    usage, required permissions, kind), plus a permission filter.
 *
 * Honest limits stay limits: `lua-restricted` and `wasm` still do not
 * execute, and only one plugin theme can be live at a time. The theme entry
 * is now the full PluginFullTheme token document (colors, corner radius,
 * font asset, icon pack); [parseTokens] remains the legacy two-token view
 * for previews/tests.
 */

// ── 1. theme-json: declarative tokens, applied live ─────────────────────────

internal object PluginThemeBundle {
  /** A token document is tiny; anything larger is not a theme. */
  const val MAX_ENTRY_BYTES = 64 * 1024

  private val allowedKeys = setOf("accent", "accentHex", "surface", "surfaceHex")
  private val json = Json { ignoreUnknownKeys = false }

  /**
   * Why [manifest] cannot apply as a live theme; empty means it can (once the
   * user enables it with a granting scope and its dependencies are satisfied).
   * A theme bundle is declarative only: exactly the `ui.theme` permission, no
   * actions, contributions, settings or network domains — anything else would
   * be a capability this runtime does not have, so it is refused rather than
   * silently ignored.
   */
  fun eligibilityIssues(manifest: PluginManifestV2): List<String> {
    if (manifest.runtime != "theme-json") {
      return listOf("Runtime '${manifest.runtime}' is not theme-json.")
    }
    val issues = mutableListOf<String>()
    if ("ui.theme" !in manifest.permissions) {
      issues += "Declare the ui.theme permission so the host may apply your colors."
    }
    val extra = manifest.permissions.filter { it != "ui.theme" }
    if (extra.isNotEmpty()) {
      issues += "A theme bundle may only declare ui.theme (found: ${extra.joinToString()})."
    }
    if (manifest.actions.isNotEmpty()) {
      issues += "A theme bundle cannot declare actions; it runs no code."
    }
    if (manifest.contributions.isNotEmpty()) {
      issues += "A theme bundle cannot declare UI contributions; it only sets colors."
    }
    if (manifest.settings.isNotEmpty()) {
      issues += "A theme bundle cannot declare settings."
    }
    if (manifest.screenReplacements.isNotEmpty() || manifest.navTabs.isNotEmpty()) {
      issues += "A theme bundle cannot declare screen replacements or navigation tabs."
    }
    if (manifest.allowedDomains.isNotEmpty()) {
      issues += "A theme bundle cannot declare network domains."
    }
    return issues
  }

  fun isEligible(manifest: PluginManifestV2): Boolean = eligibilityIssues(manifest).isEmpty()

  /**
   * Parses and strictly validates a theme entry document:
   * `{"accent": "#RRGGBB", "surface": "#RRGGBB"}` (`accentHex`/`surfaceHex`
   * accepted as aliases, `surface` optional). Unknown keys, duplicate
   * accent/surface spellings, non-string values and malformed hex are all
   * rejected with a clear reason — no token is ever half-applied.
   */
  fun parseTokens(pluginId: String, entryText: String): Result<PluginThemeTokens> =
    runCatching {
      require(entryText.encodeToByteArray().size <= MAX_ENTRY_BYTES) {
        "Theme entry is larger than ${MAX_ENTRY_BYTES / 1024} KiB; a theme is two colors."
      }
      val root =
        runCatching { json.parseToJsonElement(entryText) }.getOrElse {
          error("Theme entry is not valid JSON: ${it.message ?: "parse error"}")
        }
      val obj = root as? JsonObject ?: error("Theme entry must be a JSON object.")
      val unknown = obj.keys - allowedKeys
      require(unknown.isEmpty()) {
        "Unknown theme key(s): ${unknown.joinToString()}. Only accent and surface are supported."
      }
      fun color(vararg keys: String): String? {
        val present = keys.filter { it in obj }
        require(present.size <= 1) { "Use only one of ${keys.joinToString(" / ")}." }
        val key = present.firstOrNull() ?: return null
        val value = (obj[key] as? JsonPrimitive)?.contentOrNull
          ?: error("Theme '$key' must be a hex color string like \"#FF6B35\".")
        require(PluginThemeStore.isValidHexColor(value)) {
          "Theme '$key' must be #RRGGBB or #AARRGGBB (got \"$value\")."
        }
        return value.trim()
      }
      val accent = color("accent", "accentHex")
        ?: error("Theme entry needs an \"accent\" color, e.g. {\"accent\": \"#FF6B35\"}.")
      PluginThemeTokens(
        pluginId = pluginId,
        accentHex = accent,
        surfaceHex = color("surface", "surfaceHex"),
      )
    }
}

// ── 2. Health, dependencies and conflicts ───────────────────────────────────

/** One reason a plugin cannot run right now, in user-facing words. */
internal data class PluginDependencyIssue(
  val dependencyId: String,
  val message: String,
)

/** Per-plugin health snapshot for the manager UI. Pure derivation, no I/O. */
internal data class PluginHealthEntry(
  val pluginId: String,
  /** Executable (js-module/recipe-json) or a live-applying theme bundle. */
  val activatable: Boolean,
  val isTheme: Boolean,
  val enabled: Boolean,
  val granting: Boolean,
  val quarantined: Boolean,
  val failureCount: Int,
  val lastError: String?,
  val pendingConsent: List<String>,
  val dependencyIssues: List<PluginDependencyIssue>,
  /** Plugins that declare this one as a dependency (disabling affects them). */
  val dependents: List<String>,
  /** Short badge for the installed list; null when nothing needs attention. */
  val badge: String?,
) {
  val blocked: Boolean
    get() = dependencyIssues.isNotEmpty() || pendingConsent.isNotEmpty()
}

internal data class PluginHealthSummary(
  val total: Int,
  val active: Int,
  val disabled: Int,
  val quarantined: Int,
  val blocked: Int,
  val importOnly: Int,
  /** Enabled theme bundles; more than one is a conflict (only one applies). */
  val enabledThemes: List<String>,
  /** Plugin whose theme tokens are stored as live, if any. */
  val themeOwnerId: String?,
  val entries: List<PluginHealthEntry>,
) {
  val themeConflict: Boolean get() = enabledThemes.size > 1
}

internal object PluginHealth {
  /**
   * Structured dependency problems for [bundle] against [catalog]: missing,
   * disabled, or below the declared minimum version. Mirrors
   * [PluginRegistry.dependenciesSatisfied] but says *which* dependency and
   * *why*, so the manager can show it instead of a generic refusal.
   */
  fun dependencyIssues(
    bundle: InstalledBundleV2,
    catalog: List<InstalledBundleV2>,
  ): List<PluginDependencyIssue> {
    val byId = catalog.associateBy { it.manifest.id }
    return bundle.manifest.dependencies.mapNotNull { dep ->
      val target = byId[dep.id]
      when {
        dep.id == bundle.manifest.id ->
          PluginDependencyIssue(dep.id, "Depends on itself — this can never be satisfied.")
        target == null ->
          PluginDependencyIssue(dep.id, "Missing: '${dep.id}' is not installed.")
        dep.minVersion.isNotBlank() &&
          (PluginRegistry.compareVersions(target.manifest.version, dep.minVersion) ?: -1) < 0 ->
          PluginDependencyIssue(
            dep.id,
            "Needs '${target.manifest.name}' v${dep.minVersion} or newer; " +
              "v${target.manifest.version} is installed.",
          )
        !target.enabled ->
          PluginDependencyIssue(
            dep.id,
            "'${target.manifest.name}' is installed but disabled — enable it first.",
          )
        else -> null
      }
    }
  }

  /** IDs of installed plugins that depend on [pluginId], sorted for stable UI. */
  fun dependentsOf(pluginId: String, catalog: List<InstalledBundleV2>): List<String> =
    catalog
      .filter { bundle -> bundle.manifest.dependencies.any { it.id == pluginId } }
      .map { it.manifest.id }
      .sorted()

  /**
   * Safe enable order for the whole catalog: every plugin after the plugins
   * it depends on (Kahn's algorithm, alphabetical tie-break so the order is
   * stable). Plugins in a dependency cycle — or depending on one — cannot be
   * ordered; they are returned separately in [EnableOrder.cyclic] instead of
   * being silently dropped or looping forever.
   */
  data class EnableOrder(val ordered: List<String>, val cyclic: List<String>)

  fun enableOrder(catalog: List<InstalledBundleV2>): EnableOrder {
    val ids = catalog.map { it.manifest.id }.toSet()
    // Only edges inside the catalog constrain order; a missing dependency is
    // reported by dependencyIssues, it does not make the plugin "cyclic".
    val waitingOn =
      catalog.associate { bundle ->
        bundle.manifest.id to
          bundle.manifest.dependencies.map { it.id }.filter { it in ids && it != bundle.manifest.id }
            .toMutableSet()
      }.toMutableMap()
    val ordered = mutableListOf<String>()
    while (true) {
      val ready = waitingOn.filterValues { it.isEmpty() }.keys.sorted()
      if (ready.isEmpty()) break
      val next = ready.first()
      ordered += next
      waitingOn.remove(next)
      waitingOn.values.forEach { it.remove(next) }
    }
    return EnableOrder(ordered = ordered, cyclic = waitingOn.keys.sorted())
  }

  fun entryFor(bundle: InstalledBundleV2, catalog: List<InstalledBundleV2>): PluginHealthEntry {
    val manifest = bundle.manifest
    val isTheme = PluginThemeBundle.isEligible(manifest)
    val activatable =
      BundleActions.supported(manifest) || isTheme ||
        PluginUiPowerHost.hasUiPowerDeclarations(manifest)
    val quarantined = PluginWatchdog.isQuarantined(bundle)
    val issues = dependencyIssues(bundle, catalog)
    val badge =
      when {
        quarantined -> "Quarantined · ${bundle.failureCount} failures"
        bundle.failureCount > 0 -> "${bundle.failureCount} failure(s) · last error saved"
        issues.isNotEmpty() -> "Blocked · needs ${issues.first().dependencyId}"
        bundle.pendingConsent.isNotEmpty() -> "Consent needed"
        !activatable -> null // the import-only badge already says this
        isTheme && bundle.enabled -> "Theme applies live"
        else -> null
      }
    return PluginHealthEntry(
      pluginId = manifest.id,
      activatable = activatable,
      isTheme = isTheme,
      enabled = bundle.enabled,
      granting = bundle.grantScope in PluginPermissionBroker.grantingScopes,
      quarantined = quarantined,
      failureCount = bundle.failureCount,
      lastError = bundle.lastError,
      pendingConsent = bundle.pendingConsent,
      dependencyIssues = issues,
      dependents = dependentsOf(manifest.id, catalog),
      badge = badge,
    )
  }

  /**
   * Whole-catalog summary for the Installed/Recovery health card.
   * [themeOwnerId] is the plugin whose tokens are currently stored live
   * (from [PluginThemeStore]); it is passed in so this stays pure.
   */
  fun summarize(
    catalog: List<InstalledBundleV2>,
    themeOwnerId: String?,
    safeModeActive: Boolean,
  ): PluginHealthSummary {
    val entries = catalog.map { entryFor(it, catalog) }
    val active =
      if (safeModeActive) {
        0
      } else {
        entries.count {
          it.activatable && it.enabled && it.granting && !it.quarantined && !it.blocked
        }
      }
    return PluginHealthSummary(
      total = catalog.size,
      active = active,
      disabled = entries.count { !it.enabled },
      quarantined = entries.count { it.quarantined },
      blocked = entries.count { it.blocked && !it.quarantined },
      importOnly = entries.count { !it.activatable },
      enabledThemes =
        entries.filter { it.isTheme && it.enabled && it.granting }.map { it.pluginId },
      themeOwnerId = themeOwnerId,
      entries = entries,
    )
  }
}

// ── 3. Extension-ID catalog search/filter ───────────────────────────────────

internal object PluginCatalogFilter {
  /** Every permission any catalog point requires, sorted — the filter chips. */
  fun permissions(points: List<ExtensionPoint>): List<String> =
    points.flatMap { it.requiredPermissions }.distinct().sorted()

  /**
   * Filters [points] by kind, required permission and a free-text query.
   * The query matches ID, title, location, capability, usage, kind and
   * required permissions (case-insensitive, all whitespace-separated terms
   * must match somewhere), so "ui.theme", "player panel" and "network" all
   * find the right IDs. [permission] is null for "any", "" for points that
   * need no permission, or an exact permission name.
   */
  fun filter(
    points: List<ExtensionPoint>,
    query: String,
    kind: ExtensionPointKind?,
    permission: String?,
  ): List<ExtensionPoint> {
    val terms = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return points.filter { point ->
      (kind == null || point.kind == kind) &&
        when (permission) {
          null -> true
          "" -> point.requiredPermissions.isEmpty()
          else -> permission in point.requiredPermissions
        } &&
        terms.all { term ->
          term in point.id.lowercase() ||
            term in point.title.lowercase() ||
            term in point.location.lowercase() ||
            term in point.capability.lowercase() ||
            term in point.usage.lowercase() ||
            term in point.kind.name.lowercase() ||
            point.requiredPermissions.any { term in it.lowercase() }
        }
    }
  }
}
