// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.math.pow

/**
 * Plugin UI "power" surface, kept as pure logic so every rule is
 * unit-testable without Android. Nothing here renders, persists or executes;
 * it decides *whether* a powerful UI contribution may take over, and the host
 * wiring (screen hosts, bottom navigation, theme application) consumes the
 * verdicts. Four pieces:
 *
 * 1. [PluginScreenReplacements] — a plugin may replace a whole stock screen
 *    (home / library / audio / lyrics / tools / settings / video controls)
 *    with one of its own declarative `page` contributions, but only after the
 *    user explicitly approves that exact replacement. Approval is bound to
 *    the page id, so an update that swaps the page needs fresh approval.
 *    Conflicts resolve by priority (user-set priority wins over the
 *    plugin-declared one); Safe Mode, disable, deny, quarantine, unsatisfied
 *    dependencies or revoking approval all fall back to the stock screen.
 *    Settings and video-controls replacements always require a host-drawn
 *    stock escape hatch, so a plugin can never trap the user away from
 *    Plugins / Restore Stock UI or from leaving the player.
 * 2. [PluginNavTabs] — a plugin may contribute a bottom-navigation tab
 *    (id, label, icon asset, order, page) under the same approval model.
 *    Caps keep the bar usable: at most [PluginNavTabs.MAX_TABS_PER_PLUGIN]
 *    per plugin and [PluginNavTabs.MAX_PLUGIN_TABS] plugin tabs in total.
 * 3. [PluginFullTheme] — the full theme-token document (accent, surface,
 *    background, onSurface, primary, secondary, error, corner radius, font
 *    asset, icon pack), a strict superset of the two-token document
 *    [PluginThemeBundle] already applies live. Unknown keys, wrong types and
 *    malformed values are rejected whole; no token is ever half-applied.
 * 4. [PluginAssetValidator] — custom font / icon asset validation by magic
 *    bytes (never by extension alone), with size caps and an SVG policy that
 *    rejects script, event handlers and every external reference.
 *
 * Honest limits: a replacement screen / nav tab renders the plugin's existing
 * declarative `page` contribution through the current host renderer — this
 * model grants placement power, not new component types or plugin code
 * execution during rendering. Host wiring lives in PluginUiPowerHost.kt:
 * home / audio / tools / settings replacements and bottom-nav tabs render
 * for real after approval; library / lyrics / video-controls replacements
 * are declared + approvable in the model but not yet hosted (the approval
 * UI says so and does not offer approval for them).
 */

// ── Permissions ─────────────────────────────────────────────────────────────

internal object PluginUiPowerPermissions {
  /** Replace a stock screen with a plugin page (plus per-screen user approval). */
  const val SCREEN_REPLACE = "ui.screen"

  /** Contribute a bottom-navigation tab (plus per-tab user approval). */
  const val NAV_TAB = "ui.navTab"

  /** Full theme tokens / font / icon pack reuse the existing theme permission. */
  const val THEME = "ui.theme"

  /** Declarative UI itself; required alongside every power permission above. */
  const val UI_ACTION = "ui.action"
}

/** Shared eligibility gate: enabled, granted, declared, not revoked, healthy. */
private fun powerEligibilityIssues(
  bundle: InstalledBundleV2,
  catalog: List<InstalledBundleV2>,
  powerPermission: String,
): List<String> {
  val issues = mutableListOf<String>()
  if (!bundle.enabled) issues += "'${bundle.manifest.name}' is disabled."
  if (bundle.grantScope !in PluginPermissionBroker.grantingScopes) {
    issues += "'${bundle.manifest.name}' has no granting scope ('${bundle.grantScope}')."
  }
  for (permission in listOf(powerPermission, PluginUiPowerPermissions.UI_ACTION)) {
    if (permission !in bundle.manifest.permissions) {
      issues += "'${bundle.manifest.name}' did not declare $permission."
    }
    if (permission in bundle.deniedPermissions) {
      issues += "You revoked $permission for '${bundle.manifest.name}'."
    }
  }
  if (bundle.pendingConsent.isNotEmpty()) {
    issues += "'${bundle.manifest.name}' has consent pending for an update."
  }
  if (PluginWatchdog.isQuarantined(bundle)) {
    issues += "'${bundle.manifest.name}' is quarantined after repeated failures."
  }
  if (!PluginRegistry.dependenciesSatisfied(bundle, catalog)) {
    issues += "'${bundle.manifest.name}' has unsatisfied dependencies."
  }
  return issues
}

/** The declarative `page` contribution [pageId] names, or null. */
private fun pageContribution(bundle: InstalledBundleV2, pageId: String): PluginContribution? =
  bundle.manifest.contributions.firstOrNull { it.id == pageId && it.type == "page" }

private val POWER_ID_REGEX = Regex("^[a-z][a-z0-9_-]{1,63}$")

// ── 1. Screen replacement registry ──────────────────────────────────────────

/**
 * Stock screens a plugin page may replace. [stockHostPoint] is the existing
 * additive contribution point on that screen (null where none exists yet —
 * lyrics), kept so the integrator can see where stock content lives today.
 * [escapeHatchRequired] screens must keep a host-drawn stock affordance
 * (open stock settings / leave the player) above any replacement.
 */
enum class PluginReplaceableScreen(
  val id: String,
  val stockHostPoint: String?,
  val escapeHatchRequired: Boolean,
) {
  HOME("home", "home.top", false),
  LIBRARY("library", "library.top", false),
  AUDIO("audio", "music.top", false),
  LYRICS("lyrics", null, false),
  TOOLS("tools", "tools.top", false),
  SETTINGS("settings", "settings.top", true),
  VIDEO_CONTROLS("videoControls", "player.top", true),
  ;

  companion object {
    fun byId(id: String): PluginReplaceableScreen? = entries.firstOrNull { it.id == id }
  }
}

/** One plugin's declared wish to replace [screen] with its [pageId] page. */
@Serializable
data class ScreenReplacement(
  /** Host-forced to the declaring manifest's id; authors may omit it. */
  val pluginId: String = "",
  val screen: PluginReplaceableScreen,
  /** Id of a top-level `page` contribution in the plugin's manifest. */
  val pageId: String,
  /** Plugin-declared priority; higher wins. User priority overrides it. */
  val priority: Int = 0,
)

/**
 * The user's explicit approval of one replacement. Bound to [pageId]: if an
 * update changes which page replaces the screen, this approval no longer
 * matches and the stock screen shows until the user approves again.
 * [userPriority], when set, replaces the plugin-declared priority.
 */
@Serializable
internal data class ScreenReplacementApproval(
  val pluginId: String,
  val screen: PluginReplaceableScreen,
  val pageId: String,
  val userPriority: Int? = null,
)

/** Resolution verdict for one screen: a winner, or stock with the reason. */
internal data class ResolvedScreen(
  val screen: PluginReplaceableScreen,
  /** Winning replacement; null means render the stock screen. */
  val winner: ScreenReplacement?,
  /** Approved + eligible contenders, best first (winner is first). */
  val contenders: List<ScreenReplacement>,
  /** Why stock is shown; null when a replacement won. */
  val fallbackReason: String?,
) {
  val isStock: Boolean get() = winner == null
  /** More than one approved contender: the manager UI should surface this. */
  val hasConflict: Boolean get() = contenders.size > 1
  val escapeHatchRequired: Boolean get() = screen.escapeHatchRequired
}

internal object PluginScreenReplacements {
  const val MIN_PRIORITY = -100
  const val MAX_PRIORITY = 100

  /** Structural problems with one declared replacement (no catalog needed). */
  fun validate(candidate: ScreenReplacement): List<String> {
    val issues = mutableListOf<String>()
    if (candidate.pluginId.isBlank()) issues += "Screen replacement has no plugin id."
    if (!POWER_ID_REGEX.matches(candidate.pageId)) {
      issues +=
        "Screen replacement page id '${candidate.pageId}' must match ${POWER_ID_REGEX.pattern}."
    }
    if (candidate.priority !in MIN_PRIORITY..MAX_PRIORITY) {
      issues +=
        "Screen replacement priority ${candidate.priority} is outside " +
          "$MIN_PRIORITY..$MAX_PRIORITY."
    }
    return issues
  }

  /**
   * Problems with a whole declared set: structural issues plus duplicates
   * (one plugin may declare at most one replacement per screen) and, when
   * [catalog] is given, unknown plugins / missing pages / missing permission.
   */
  fun validateAll(
    candidates: List<ScreenReplacement>,
    catalog: List<InstalledBundleV2> = emptyList(),
  ): List<String> {
    val issues = candidates.flatMap { validate(it) }.toMutableList()
    candidates
      .groupBy { it.pluginId to it.screen }
      .filterValues { it.size > 1 }
      .keys
      .forEach { (pluginId, screen) ->
        issues += "'$pluginId' declares more than one replacement for ${screen.id}."
      }
    if (catalog.isNotEmpty()) {
      val byId = catalog.associateBy { it.manifest.id }
      for (candidate in candidates) {
        val bundle = byId[candidate.pluginId]
        if (bundle == null) {
          issues += "Screen replacement names uninstalled plugin '${candidate.pluginId}'."
          continue
        }
        if (PluginUiPowerPermissions.SCREEN_REPLACE !in bundle.manifest.permissions) {
          issues +=
            "'${bundle.manifest.name}' must declare ${PluginUiPowerPermissions.SCREEN_REPLACE} " +
              "to replace ${candidate.screen.id}."
        }
        if (pageContribution(bundle, candidate.pageId) == null) {
          issues +=
            "'${bundle.manifest.name}' has no top-level page contribution " +
              "'${candidate.pageId}' to replace ${candidate.screen.id} with."
        }
      }
    }
    return issues
  }

  // Approval bookkeeping: every operation returns a new set; the caller
  // persists it. Approving replaces any earlier approval for the same
  // plugin + screen, so re-approval after an update is one step.

  fun approve(
    approvals: Set<ScreenReplacementApproval>,
    candidate: ScreenReplacement,
    userPriority: Int? = null,
  ): Set<ScreenReplacementApproval> =
    approvals.filterNot { it.pluginId == candidate.pluginId && it.screen == candidate.screen }
      .toSet() +
      ScreenReplacementApproval(
        pluginId = candidate.pluginId,
        screen = candidate.screen,
        pageId = candidate.pageId,
        userPriority = userPriority?.coerceIn(MIN_PRIORITY, MAX_PRIORITY),
      )

  fun revoke(
    approvals: Set<ScreenReplacementApproval>,
    pluginId: String,
    screen: PluginReplaceableScreen,
  ): Set<ScreenReplacementApproval> =
    approvals.filterNot { it.pluginId == pluginId && it.screen == screen }.toSet()

  /** Fallback restore: stock screen back for [screen], whoever replaced it. */
  fun restoreScreen(
    approvals: Set<ScreenReplacementApproval>,
    screen: PluginReplaceableScreen,
  ): Set<ScreenReplacementApproval> = approvals.filterNot { it.screen == screen }.toSet()

  /** Fallback restore: drop every approval belonging to one plugin. */
  fun restorePlugin(
    approvals: Set<ScreenReplacementApproval>,
    pluginId: String,
  ): Set<ScreenReplacementApproval> = approvals.filterNot { it.pluginId == pluginId }.toSet()

  /** Fallback restore: every screen back to stock (Restore Stock UI). */
  fun restoreAll(): Set<ScreenReplacementApproval> = emptySet()

  /**
   * Who, if anyone, replaces [screen] right now. A contender must be
   * structurally valid, user-approved for its exact page, and eligible
   * (enabled, granted, declared, not revoked/quarantined, dependencies met,
   * page still present). Highest effective priority wins; ties break by
   * plugin id then page id so the result is deterministic. Safe Mode always
   * restores stock. Anything short of a winner is stock with a plain reason.
   */
  fun resolve(
    screen: PluginReplaceableScreen,
    candidates: List<ScreenReplacement>,
    approvals: Set<ScreenReplacementApproval>,
    catalog: List<InstalledBundleV2>,
    safeModeActive: Boolean,
  ): ResolvedScreen {
    fun stock(reason: String) = ResolvedScreen(screen, null, emptyList(), reason)
    if (safeModeActive) return stock("Safe Mode is on; the stock ${screen.id} screen is shown.")
    val declared = candidates.filter { it.screen == screen && validate(it).isEmpty() }
    if (declared.isEmpty()) return stock("No plugin replaces the ${screen.id} screen.")
    val byId = catalog.associateBy { it.manifest.id }
    val approved =
      declared.mapNotNull { candidate ->
        val approval =
          approvals.firstOrNull {
            it.pluginId == candidate.pluginId &&
              it.screen == screen &&
              it.pageId == candidate.pageId
          } ?: return@mapNotNull null
        candidate to approval
      }
    if (approved.isEmpty()) {
      return stock("A plugin wants to replace ${screen.id}, but you have not approved it.")
    }
    val eligible =
      approved.filter { (candidate, _) ->
        val bundle = byId[candidate.pluginId] ?: return@filter false
        powerEligibilityIssues(bundle, catalog, PluginUiPowerPermissions.SCREEN_REPLACE)
          .isEmpty() && pageContribution(bundle, candidate.pageId) != null
      }
    if (eligible.isEmpty()) {
      return stock(
        "The approved ${screen.id} replacement is unavailable (disabled, denied, " +
          "quarantined or its page is gone); the stock screen is shown.",
      )
    }
    val contenders =
      eligible
        .sortedWith(
          compareByDescending<Pair<ScreenReplacement, ScreenReplacementApproval>> {
              it.second.userPriority ?: it.first.priority
            }
            .thenBy { it.first.pluginId }
            .thenBy { it.first.pageId },
        )
        .map { it.first }
    return ResolvedScreen(screen, contenders.first(), contenders, null)
  }

  /** Every replaceable screen resolved at once, in enum order. */
  fun resolveAll(
    candidates: List<ScreenReplacement>,
    approvals: Set<ScreenReplacementApproval>,
    catalog: List<InstalledBundleV2>,
    safeModeActive: Boolean,
  ): List<ResolvedScreen> =
    PluginReplaceableScreen.entries.map {
      resolve(it, candidates, approvals, catalog, safeModeActive)
    }
}

// ── 2. Bottom-navigation tab contributions ──────────────────────────────────

/** One plugin's declared bottom-navigation tab. */
@Serializable
data class PluginNavTab(
  /** Host-forced to the declaring manifest's id; authors may omit it. */
  val pluginId: String = "",
  /** Bare tab id, unique per plugin; qualified form is `pluginId/id`. */
  val id: String,
  val label: String,
  /** Package-relative icon asset (png/webp/svg), validated by [PluginAssetValidator]. */
  val iconAsset: String,
  /** Visual order among plugin tabs; lower first. Stock tabs keep user order. */
  val order: Int = 0,
  /** Id of a top-level `page` contribution shown when the tab is selected. */
  val pageId: String,
) {
  val qualifiedId: String get() = "$pluginId/$id"
}

/** User approval of one tab, bound to its page like screen approvals. */
@Serializable
internal data class PluginNavTabApproval(
  val pluginId: String,
  val tabId: String,
  val pageId: String,
)

/** Visible plugin tabs after approval/eligibility/caps, plus what was cut. */
internal data class PluginNavTabResolution(
  val visible: List<PluginNavTab>,
  /** Approved + eligible tabs cut only by the total cap, best first. */
  val droppedByCap: List<PluginNavTab>,
  /** Why nothing (or less) shows, when that needs explaining; else null. */
  val note: String?,
)

internal object PluginNavTabs {
  const val MAX_TABS_PER_PLUGIN = 3
  const val MAX_PLUGIN_TABS = 4
  const val MAX_LABEL_LENGTH = 24
  const val MIN_ORDER = -1000
  const val MAX_ORDER = 1000

  /** Bare ids the stock bar already owns; a plugin tab may not shadow them. */
  val STOCK_TAB_IDS = setOf("home", "music", "tools", "network", "jellyfin", "profile")

  /** Structural problems with one declared tab (no catalog needed). */
  fun validate(tab: PluginNavTab): List<String> {
    val issues = mutableListOf<String>()
    if (tab.pluginId.isBlank()) issues += "Navigation tab has no plugin id."
    if (!POWER_ID_REGEX.matches(tab.id)) {
      issues += "Navigation tab id '${tab.id}' must match ${POWER_ID_REGEX.pattern}."
    }
    if (tab.id in STOCK_TAB_IDS) {
      issues += "Navigation tab id '${tab.id}' is a stock tab; choose another id."
    }
    val label = tab.label.trim()
    if (label.isEmpty() || label.length > MAX_LABEL_LENGTH) {
      issues += "Navigation tab label must be 1..$MAX_LABEL_LENGTH characters."
    }
    if (tab.label.any { it.isISOControl() }) {
      issues += "Navigation tab label must not contain control characters."
    }
    issues +=
      PluginAssetValidator.validateAssetPath(tab.iconAsset, setOf("png", "webp", "svg"))
        .map { "Navigation tab icon: $it" }
    if (tab.order !in MIN_ORDER..MAX_ORDER) {
      issues += "Navigation tab order ${tab.order} is outside $MIN_ORDER..$MAX_ORDER."
    }
    if (!POWER_ID_REGEX.matches(tab.pageId)) {
      issues += "Navigation tab page id '${tab.pageId}' must match ${POWER_ID_REGEX.pattern}."
    }
    return issues
  }

  /**
   * Problems with a whole declared set: structural issues, per-plugin cap,
   * duplicate qualified ids, and — when [catalog] is given — unknown
   * plugins / missing pages / missing permission / icon not in the package.
   */
  fun validateAll(
    tabs: List<PluginNavTab>,
    catalog: List<InstalledBundleV2> = emptyList(),
  ): List<String> {
    val issues = tabs.flatMap { validate(it) }.toMutableList()
    tabs.groupBy { it.qualifiedId }.filterValues { it.size > 1 }.keys.forEach {
      issues += "Duplicate navigation tab '$it'."
    }
    tabs.groupBy { it.pluginId }.forEach { (pluginId, own) ->
      if (own.size > MAX_TABS_PER_PLUGIN) {
        issues +=
          "'$pluginId' declares ${own.size} navigation tabs; at most " +
            "$MAX_TABS_PER_PLUGIN are allowed."
      }
    }
    if (catalog.isNotEmpty()) {
      val byId = catalog.associateBy { it.manifest.id }
      for (tab in tabs) {
        val bundle = byId[tab.pluginId]
        if (bundle == null) {
          issues += "Navigation tab names uninstalled plugin '${tab.pluginId}'."
          continue
        }
        if (PluginUiPowerPermissions.NAV_TAB !in bundle.manifest.permissions) {
          issues +=
            "'${bundle.manifest.name}' must declare ${PluginUiPowerPermissions.NAV_TAB} " +
              "to add a navigation tab."
        }
        if (pageContribution(bundle, tab.pageId) == null) {
          issues +=
            "'${bundle.manifest.name}' has no top-level page contribution " +
              "'${tab.pageId}' for tab '${tab.id}'."
        }
        if (tab.iconAsset !in bundle.files) {
          issues +=
            "Navigation tab icon '${tab.iconAsset}' is not in '${bundle.manifest.name}'s package."
        }
      }
    }
    return issues
  }

  fun approve(
    approvals: Set<PluginNavTabApproval>,
    tab: PluginNavTab,
  ): Set<PluginNavTabApproval> =
    approvals.filterNot { it.pluginId == tab.pluginId && it.tabId == tab.id }.toSet() +
      PluginNavTabApproval(tab.pluginId, tab.id, tab.pageId)

  fun revoke(
    approvals: Set<PluginNavTabApproval>,
    pluginId: String,
    tabId: String,
  ): Set<PluginNavTabApproval> =
    approvals.filterNot { it.pluginId == pluginId && it.tabId == tabId }.toSet()

  /** Fallback restore: drop every tab approval of one plugin. */
  fun restorePlugin(
    approvals: Set<PluginNavTabApproval>,
    pluginId: String,
  ): Set<PluginNavTabApproval> = approvals.filterNot { it.pluginId == pluginId }.toSet()

  /** Fallback restore: stock bar only (Restore Stock UI). */
  fun restoreAll(): Set<PluginNavTabApproval> = emptySet()

  /**
   * Plugin tabs that may show right now: structurally valid, user-approved
   * for their exact page, eligible, icon present in the package, ordered by
   * (order, plugin id, tab id) and cut to [MAX_PLUGIN_TABS]. Safe Mode shows
   * none. The host interleaves [PluginNavTabResolution.visible] with the
   * stock tabs; stock order/visibility stays the user's.
   */
  fun resolve(
    tabs: List<PluginNavTab>,
    approvals: Set<PluginNavTabApproval>,
    catalog: List<InstalledBundleV2>,
    safeModeActive: Boolean,
  ): PluginNavTabResolution {
    if (safeModeActive) {
      return PluginNavTabResolution(emptyList(), emptyList(), "Safe Mode is on; stock tabs only.")
    }
    val byId = catalog.associateBy { it.manifest.id }
    val eligible =
      tabs
        .filter { validate(it).isEmpty() }
        .filter { tab ->
          approvals.any {
            it.pluginId == tab.pluginId && it.tabId == tab.id && it.pageId == tab.pageId
          }
        }
        .filter { tab ->
          val bundle = byId[tab.pluginId] ?: return@filter false
          powerEligibilityIssues(bundle, catalog, PluginUiPowerPermissions.NAV_TAB).isEmpty() &&
            pageContribution(bundle, tab.pageId) != null &&
            tab.iconAsset in bundle.files
        }
        // Per-plugin cap enforced again here so a hand-edited store cannot
        // flood the bar even if install-time validation was bypassed.
        .groupBy { it.pluginId }
        .values
        .flatMap { own ->
          own.sortedWith(compareBy({ it.order }, { it.id })).take(MAX_TABS_PER_PLUGIN)
        }
        .sortedWith(compareBy({ it.order }, { it.pluginId }, { it.id }))
    val visible = eligible.take(MAX_PLUGIN_TABS)
    val dropped = eligible.drop(MAX_PLUGIN_TABS)
    return PluginNavTabResolution(
      visible = visible,
      droppedByCap = dropped,
      note =
        if (dropped.isEmpty()) null
        else
          "${dropped.size} approved plugin tab(s) hidden: at most $MAX_PLUGIN_TABS " +
            "plugin tabs fit the navigation bar.",
    )
  }
}

// ── 3. Full theme tokens ────────────────────────────────────────────────────

/**
 * The full theme-token set. Every field is optional individually, but the
 * document must set at least one token; unset tokens keep the stock value.
 * Colors are `#RRGGBB` / `#AARRGGBB`, exactly as [PluginThemeStore] accepts.
 */
@Serializable
internal data class PluginFullThemeTokens(
  val pluginId: String,
  val accentHex: String? = null,
  val surfaceHex: String? = null,
  val backgroundHex: String? = null,
  val onSurfaceHex: String? = null,
  val primaryHex: String? = null,
  val secondaryHex: String? = null,
  val errorHex: String? = null,
  /** Corner radius in dp for themed surfaces; null keeps the stock radius. */
  val cornerRadiusDp: Int? = null,
  /** Package-relative ttf/otf font asset; null keeps the stock font. */
  val fontAsset: String? = null,
  /** Icon-pack overrides: known icon name -> package-relative icon asset. */
  val iconPack: Map<String, String> = emptyMap(),
) {
  val isEmpty: Boolean
    get() =
      accentHex == null && surfaceHex == null && backgroundHex == null &&
        onSurfaceHex == null && primaryHex == null && secondaryHex == null &&
        errorHex == null && cornerRadiusDp == null && fontAsset == null &&
        iconPack.isEmpty()

  /** Bridge to the live two-token store; null when no accent is set. */
  fun toLegacyTokens(): PluginThemeTokens? =
    accentHex?.let { PluginThemeTokens(pluginId, it, surfaceHex) }
}

internal object PluginFullTheme {
  /** A token document is tiny; anything larger is not a theme. */
  const val MAX_ENTRY_BYTES = 64 * 1024
  const val MAX_CORNER_RADIUS_DP = 48
  const val MAX_ICON_PACK_ENTRIES = 32

  /** Icon names a pack may override; anything else is rejected, not ignored. */
  val ICON_PACK_KEYS =
    setOf(
      "home", "music", "tools", "network", "profile", "library", "lyrics",
      "play", "pause", "next", "previous", "search", "settings", "download",
      "playlist", "heart", "more",
    )

  private val colorKeys =
    mapOf(
      "accent" to "accentHex", "accentHex" to "accentHex",
      "surface" to "surfaceHex", "surfaceHex" to "surfaceHex",
      "background" to "backgroundHex", "backgroundHex" to "backgroundHex",
      "onSurface" to "onSurfaceHex", "onSurfaceHex" to "onSurfaceHex",
      "primary" to "primaryHex", "primaryHex" to "primaryHex",
      "secondary" to "secondaryHex", "secondaryHex" to "secondaryHex",
      "error" to "errorHex", "errorHex" to "errorHex",
    )
  private val allowedKeys = colorKeys.keys + setOf("cornerRadiusDp", "fontAsset", "iconPack")
  private val hexRegex = Regex("^#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")
  private val json = Json { ignoreUnknownKeys = false }

  fun isValidHexColor(value: String): Boolean = hexRegex.matches(value.trim())

  /**
   * Parses and strictly validates a full theme document. Unknown keys,
   * duplicate spellings of one token (`accent` + `accentHex`), non-string
   * colors, a non-integer or out-of-range corner radius, unsafe asset paths
   * and unknown icon-pack names are all rejected with a clear reason.
   * When [packageFiles] is given, font/icon assets must exist in the package.
   */
  fun parse(
    pluginId: String,
    entryText: String,
    packageFiles: Set<String>? = null,
  ): Result<PluginFullThemeTokens> =
    runCatching {
      require(entryText.encodeToByteArray().size <= MAX_ENTRY_BYTES) {
        "Theme entry is larger than ${MAX_ENTRY_BYTES / 1024} KiB; a theme is tokens, not data."
      }
      val root =
        runCatching { json.parseToJsonElement(entryText) }.getOrElse {
          error("Theme entry is not valid JSON: ${it.message ?: "parse error"}")
        }
      val obj = root as? JsonObject ?: error("Theme entry must be a JSON object.")
      val unknown = obj.keys - allowedKeys
      require(unknown.isEmpty()) {
        "Unknown theme key(s): ${unknown.joinToString()}. Supported: " +
          "accent, surface, background, onSurface, primary, secondary, error, " +
          "cornerRadiusDp, fontAsset, iconPack."
      }
      val colors = mutableMapOf<String, String>()
      for ((key, value) in obj) {
        val field = colorKeys[key] ?: continue
        require(field !in colors) { "Use only one spelling of the $field token." }
        val primitive = value as? JsonPrimitive
        require(primitive != null && primitive.isString) {
          "Theme '$key' must be a hex color string like \"#FF6B35\"."
        }
        val hex = primitive.contentOrNull!!.trim()
        require(isValidHexColor(hex)) { "Theme '$key' must be #RRGGBB or #AARRGGBB (got \"$hex\")." }
        colors[field] = hex
      }
      val cornerRadius =
        obj["cornerRadiusDp"]?.let { value ->
          val primitive = value as? JsonPrimitive
          require(primitive != null && !primitive.isString) {
            "Theme 'cornerRadiusDp' must be an integer number of dp."
          }
          primitive.intOrNull
            ?: error("Theme 'cornerRadiusDp' must be an integer number of dp.")
        }
      val fontAsset =
        obj["fontAsset"]?.let { value ->
          val primitive = value as? JsonPrimitive
          require(primitive != null && primitive.isString) {
            "Theme 'fontAsset' must be a package-relative font path string."
          }
          primitive.contentOrNull!!.trim()
        }
      val iconPack =
        obj["iconPack"]?.let { value ->
          val pack = value as? JsonObject
            ?: error("Theme 'iconPack' must be an object of icon name to asset path.")
          pack.mapValues { (name, asset) ->
            val primitive = asset as? JsonPrimitive
            require(primitive != null && primitive.isString) {
              "Theme iconPack['$name'] must be a package-relative icon path string."
            }
            primitive.contentOrNull!!.trim()
          }
        } ?: emptyMap()
      val tokens =
        PluginFullThemeTokens(
          pluginId = pluginId,
          accentHex = colors["accentHex"],
          surfaceHex = colors["surfaceHex"],
          backgroundHex = colors["backgroundHex"],
          onSurfaceHex = colors["onSurfaceHex"],
          primaryHex = colors["primaryHex"],
          secondaryHex = colors["secondaryHex"],
          errorHex = colors["errorHex"],
          cornerRadiusDp = cornerRadius,
          fontAsset = fontAsset,
          iconPack = iconPack,
        )
      val issues = validate(tokens, packageFiles)
      require(issues.isEmpty()) { issues.joinToString(" ") }
      tokens
    }

  /** Semantic problems with an already-parsed token set. */
  fun validate(
    tokens: PluginFullThemeTokens,
    packageFiles: Set<String>? = null,
  ): List<String> {
    val issues = mutableListOf<String>()
    if (tokens.pluginId.isBlank()) issues += "Theme tokens have no plugin id."
    if (tokens.isEmpty) issues += "Theme sets no tokens; there is nothing to apply."
    val namedColors =
      listOf(
        "accent" to tokens.accentHex, "surface" to tokens.surfaceHex,
        "background" to tokens.backgroundHex, "onSurface" to tokens.onSurfaceHex,
        "primary" to tokens.primaryHex, "secondary" to tokens.secondaryHex,
        "error" to tokens.errorHex,
      )
    for ((name, hex) in namedColors) {
      if (hex != null && !isValidHexColor(hex)) {
        issues += "Theme '$name' must be #RRGGBB or #AARRGGBB (got \"$hex\")."
      }
    }
    if (tokens.cornerRadiusDp != null && tokens.cornerRadiusDp !in 0..MAX_CORNER_RADIUS_DP) {
      issues +=
        "Theme cornerRadiusDp ${tokens.cornerRadiusDp} is outside 0..$MAX_CORNER_RADIUS_DP."
    }
    tokens.fontAsset?.let { asset ->
      issues +=
        PluginAssetValidator.validateAssetPath(asset, setOf("ttf", "otf"))
          .map { "Theme fontAsset: $it" }
      if (packageFiles != null && asset !in packageFiles) {
        issues += "Theme fontAsset '$asset' is not in the plugin package."
      }
    }
    if (tokens.iconPack.size > MAX_ICON_PACK_ENTRIES) {
      issues +=
        "Theme iconPack has ${tokens.iconPack.size} entries; at most " +
          "$MAX_ICON_PACK_ENTRIES are allowed."
    }
    for ((name, asset) in tokens.iconPack) {
      if (name !in ICON_PACK_KEYS) {
        issues += "Theme iconPack name '$name' is not a known icon (${ICON_PACK_KEYS.joinToString()})."
      }
      issues +=
        PluginAssetValidator.validateAssetPath(asset, setOf("png", "webp", "svg"))
          .map { "Theme iconPack['$name']: $it" }
      if (packageFiles != null && asset !in packageFiles) {
        issues += "Theme iconPack['$name'] asset '$asset' is not in the plugin package."
      }
    }
    return issues
  }

  /**
   * Non-blocking readability warnings: onSurface text over the theme's own
   * surface/background below the WCAG AA 4.5:1 ratio. Warnings, not errors —
   * the user may still choose the theme, but the manager should say so.
   */
  fun contrastWarnings(tokens: PluginFullThemeTokens): List<String> {
    val onSurface = tokens.onSurfaceHex?.let { luminance(it) } ?: return emptyList()
    val warnings = mutableListOf<String>()
    for ((name, hex) in listOf("surface" to tokens.surfaceHex, "background" to tokens.backgroundHex)) {
      val other = hex?.let { luminance(it) } ?: continue
      val ratio = (maxOf(onSurface, other) + 0.05) / (minOf(onSurface, other) + 0.05)
      if (ratio < 4.5) {
        warnings +=
          "onSurface text on $name has contrast ${"%.1f".format(ratio)}:1, below the " +
            "readable 4.5:1 — text may be hard to read."
      }
    }
    return warnings
  }

  /** WCAG relative luminance of a valid hex color (alpha ignored). */
  private fun luminance(hex: String): Double? {
    if (!isValidHexColor(hex)) return null
    val digits = hex.trim().drop(1).takeLast(6)
    fun channel(offset: Int): Double {
      val srgb = digits.substring(offset, offset + 2).toInt(16) / 255.0
      return if (srgb <= 0.03928) srgb / 12.92 else ((srgb + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(0) + 0.7152 * channel(2) + 0.0722 * channel(4)
  }
}

// ── 4. Custom font / icon asset validation ──────────────────────────────────

internal enum class PluginAssetKind { FONT_TTF, FONT_OTF, ICON_PNG, ICON_WEBP, ICON_SVG }

/** Verdict for one asset's bytes; [kind] is what the magic bytes prove. */
internal data class PluginAssetVerdict(
  val kind: PluginAssetKind?,
  val sizeBytes: Int,
  val issues: List<String>,
) {
  val isValid: Boolean get() = kind != null && issues.isEmpty()
}

internal object PluginAssetValidator {
  const val MAX_FONT_BYTES = 8 * 1024 * 1024
  const val MAX_RASTER_ICON_BYTES = 512 * 1024
  const val MAX_SVG_BYTES = 256 * 1024
  const val MAX_ICON_DIMENSION_PX = 1024
  const val MAX_ASSET_PATH_LENGTH = 200

  /**
   * A package-relative asset path: no absolute paths, drive letters,
   * backslashes, `..` / `.` segments, empty segments, control characters or
   * surprising extensions. The extension must be one of [allowedExtensions]
   * (lowercase, no dot) — and byte validation must still agree with it.
   */
  fun validateAssetPath(path: String, allowedExtensions: Set<String>): List<String> {
    val issues = mutableListOf<String>()
    if (path.isBlank()) return listOf("Asset path is empty.")
    if (path.length > MAX_ASSET_PATH_LENGTH) {
      issues += "Asset path is longer than $MAX_ASSET_PATH_LENGTH characters."
    }
    if (path != path.trim()) issues += "Asset path '$path' has surrounding whitespace."
    if (path.startsWith("/") || path.startsWith("\\")) {
      issues += "Asset path '$path' must be package-relative, not absolute."
    }
    if (path.contains('\\')) issues += "Asset path '$path' must use '/' separators."
    if (path.length >= 2 && path[1] == ':') {
      issues += "Asset path '$path' must not name a drive."
    }
    if (path.any { it.isISOControl() }) {
      issues += "Asset path must not contain control characters."
    }
    val segments = path.split('/')
    if (segments.any { it.isEmpty() || it == "." || it == ".." }) {
      issues += "Asset path '$path' must not contain empty, '.' or '..' segments."
    }
    val extension = path.substringAfterLast('.', "").lowercase()
    if (extension.isEmpty() || extension !in allowedExtensions) {
      issues +=
        "Asset '$path' must end in ${allowedExtensions.joinToString("/") { ".$it" }}."
    }
    return issues
  }

  /**
   * Font bytes must prove themselves: TrueType (`00 01 00 00` or `true`) or
   * OpenType/CFF (`OTTO`) sfnt with a sane table directory. Font collections
   * (`ttcf`) are rejected — the host loads one face, not a collection. The
   * declared name's extension must agree with the magic.
   */
  fun validateFont(bytes: ByteArray, declaredName: String): PluginAssetVerdict {
    val issues = validateAssetPath(declaredName, setOf("ttf", "otf")).toMutableList()
    if (bytes.isEmpty()) issues += "Font asset is empty."
    if (bytes.size > MAX_FONT_BYTES) {
      issues += "Font asset is ${bytes.size} bytes; at most $MAX_FONT_BYTES are allowed."
    }
    val kind =
      when {
        bytes.hasMagic(0x00, 0x01, 0x00, 0x00) || bytes.hasAsciiMagic("true") ->
          PluginAssetKind.FONT_TTF
        bytes.hasAsciiMagic("OTTO") -> PluginAssetKind.FONT_OTF
        bytes.hasAsciiMagic("ttcf") -> {
          issues += "Font collections (.ttc) are not supported; ship a single ttf/otf face."
          null
        }
        else -> {
          issues += "Font asset is not a TrueType/OpenType font (bad magic bytes)."
          null
        }
      }
    if (kind != null) {
      val expectedExtension = if (kind == PluginAssetKind.FONT_TTF) "ttf" else "otf"
      val declaredExtension = declaredName.substringAfterLast('.', "").lowercase()
      if (declaredExtension in setOf("ttf", "otf") && declaredExtension != expectedExtension) {
        issues +=
          "Font asset '$declaredName' is really .$expectedExtension data; " +
            "the extension must match the content."
      }
      // sfnt header: scaler type (4) + numTables (2) + search params (6),
      // then 16 bytes per table record. A directory that overruns the file
      // is truncated or crafted; either way the host must not load it.
      if (bytes.size < 12) {
        issues += "Font asset is truncated (shorter than an sfnt header)."
      } else {
        val numTables = bytes.u16be(4)
        if (numTables !in 1..64) {
          issues += "Font asset declares $numTables tables; a real font has 1..64."
        } else if (12L + 16L * numTables > bytes.size) {
          issues += "Font asset table directory overruns the file (truncated font)."
        }
      }
    }
    return PluginAssetVerdict(kind, bytes.size, issues)
  }

  /**
   * Icon bytes must prove themselves: PNG signature + IHDR with sane
   * dimensions, WebP RIFF container with a VP8/VP8L/VP8X chunk, or SVG text
   * passing [validateSvg]. Extension must agree with the magic.
   */
  fun validateIcon(bytes: ByteArray, declaredName: String): PluginAssetVerdict {
    val issues =
      validateAssetPath(declaredName, setOf("png", "webp", "svg")).toMutableList()
    if (bytes.isEmpty()) issues += "Icon asset is empty."
    val declaredExtension = declaredName.substringAfterLast('.', "").lowercase()
    val kind =
      when {
        bytes.hasMagic(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> {
          if (bytes.size > MAX_RASTER_ICON_BYTES) {
            issues +=
              "Icon asset is ${bytes.size} bytes; at most $MAX_RASTER_ICON_BYTES are allowed."
          }
          if (bytes.size < 24 || !bytes.hasAsciiMagic("IHDR", offset = 12)) {
            issues += "PNG icon is truncated or missing its IHDR chunk."
          } else {
            val width = bytes.u32be(16)
            val height = bytes.u32be(20)
            if (width !in 1..MAX_ICON_DIMENSION_PX || height !in 1..MAX_ICON_DIMENSION_PX) {
              issues +=
                "PNG icon is ${width}x$height; icons must be " +
                  "1..$MAX_ICON_DIMENSION_PX px per side."
            }
          }
          PluginAssetKind.ICON_PNG
        }
        bytes.hasAsciiMagic("RIFF") && bytes.hasAsciiMagic("WEBP", offset = 8) -> {
          if (bytes.size > MAX_RASTER_ICON_BYTES) {
            issues +=
              "Icon asset is ${bytes.size} bytes; at most $MAX_RASTER_ICON_BYTES are allowed."
          }
          val chunk =
            if (bytes.size >= 16) String(bytes, 12, 4, Charsets.US_ASCII) else ""
          if (chunk !in setOf("VP8 ", "VP8L", "VP8X")) {
            issues += "WebP icon has no VP8/VP8L/VP8X image chunk."
          }
          PluginAssetKind.ICON_WEBP
        }
        declaredExtension == "svg" -> {
          issues += validateSvg(bytes)
          if (issues.isEmpty()) PluginAssetKind.ICON_SVG else null
        }
        else -> {
          issues += "Icon asset is not a PNG, WebP or SVG image (bad magic bytes)."
          null
        }
      }
    if (kind != null && declaredExtension in setOf("png", "webp", "svg")) {
      val expectedExtension =
        when (kind) {
          PluginAssetKind.ICON_PNG -> "png"
          PluginAssetKind.ICON_WEBP -> "webp"
          else -> "svg"
        }
      if (declaredExtension != expectedExtension) {
        issues +=
          "Icon asset '$declaredName' is really .$expectedExtension data; " +
            "the extension must match the content."
      }
    }
    return PluginAssetVerdict(kind, bytes.size, issues)
  }

  /**
   * SVG policy: reject, never strip. An icon SVG must be a self-contained
   * drawing — no DOCTYPE/entities (XXE / billion-laughs), no script,
   * foreignObject, links, images or animation elements, no event-handler
   * attributes, and no reference that leaves the document (`href`/`url(...)`
   * may only point at `#fragment`s). Numeric character references are
   * rejected outright so `&#x6a;avascript:`-style smuggling cannot hide from
   * the text checks. The host must still parse with a non-fetching parser;
   * this gate is what makes that safe to attempt.
   */
  fun validateSvg(bytes: ByteArray): List<String> {
    val issues = mutableListOf<String>()
    if (bytes.isEmpty()) return listOf("SVG icon is empty.")
    if (bytes.size > MAX_SVG_BYTES) {
      issues += "SVG icon is ${bytes.size} bytes; at most $MAX_SVG_BYTES are allowed."
    }
    val text =
      runCatching { String(bytes, Charsets.UTF_8) }.getOrElse {
        return issues + "SVG icon is not valid UTF-8 text."
      }
    if (text.contains('\u0000')) issues += "SVG icon contains NUL bytes."
    val lower = text.lowercase()
    if ("<svg" !in lower) issues += "SVG icon has no <svg> root element."
    if ("<!doctype" in lower || "<!entity" in lower) {
      issues += "SVG icon must not declare a DOCTYPE or entities."
    }
    if ("&#" in text) {
      issues += "SVG icon must not use numeric character references."
    }
    for (element in
      listOf(
        "script", "foreignobject", "iframe", "object", "embed", "image", "a",
        "animate", "animatetransform", "animatemotion", "set", "handler",
        "listener", "audio", "video",
      )) {
      if (Regex("<\\s*$element(?=[\\s>/])").containsMatchIn(lower)) {
        issues += "SVG icon must not contain <$element> elements."
      }
    }
    if (Regex("\\son[a-z]+\\s*=").containsMatchIn(lower)) {
      issues += "SVG icon must not contain event-handler attributes (on*)."
    }
    // Every href / xlink:href must be an in-document fragment.
    for (match in Regex("""(?:xlink:)?href\s*=\s*("[^"]*"|'[^']*')""").findAll(lower)) {
      val value = match.groupValues[1].trim('"', '\'').trim()
      if (!value.startsWith("#")) {
        issues += "SVG icon references '$value'; only in-document #fragment references are allowed."
      }
    }
    for (match in Regex("""url\(\s*([^)]*)\)""").findAll(lower)) {
      val value = match.groupValues[1].trim().trim('"', '\'')
      if (!value.startsWith("#")) {
        issues += "SVG icon references url($value); only in-document #fragment references are allowed."
      }
    }
    // Namespace declarations are names, not fetches: the two standard SVG
    // xmlns values are allowed, every other http(s) reference is not.
    val withoutNamespaces =
      lower
        .replace(Regex("""xmlns(:xlink)?\s*=\s*("http://www\.w3\.org/(2000/svg|1999/xlink)"|'http://www\.w3\.org/(2000/svg|1999/xlink)')"""), "")
    for (needle in listOf("javascript:", "data:", "http:", "https:", "@import", "expression(")) {
      if (needle in withoutNamespaces) issues += "SVG icon must not contain '$needle'."
    }
    return issues
  }

  private fun ByteArray.hasMagic(vararg magic: Int, offset: Int = 0): Boolean =
    size >= offset + magic.size &&
      magic.indices.all { (this[offset + it].toInt() and 0xFF) == magic[it] }

  private fun ByteArray.hasAsciiMagic(magic: String, offset: Int = 0): Boolean =
    size >= offset + magic.length &&
      magic.indices.all { this[offset + it] == magic[it].code.toByte() }

  private fun ByteArray.u16be(offset: Int): Int =
    ((this[offset].toInt() and 0xFF) shl 8) or (this[offset + 1].toInt() and 0xFF)

  private fun ByteArray.u32be(offset: Int): Long =
    (0..3).fold(0L) { acc, i -> (acc shl 8) or (this[offset + i].toInt() and 0xFF).toLong() }
}
