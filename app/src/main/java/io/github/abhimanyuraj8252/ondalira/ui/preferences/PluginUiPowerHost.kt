// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppBulletTextList
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppSecondaryText
import io.github.abhimanyuraj8252.ondalira.ui.browser.LocalNavigationBarHeight
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Host wiring for the PluginUiPower model: approvals persistence, candidate
 * collection from installed manifests, package-asset extraction (icons /
 * fonts, magic-validated), the full-theme store, and the composables that
 * actually render approved screen replacements / nav-tab pages / approval
 * controls. The pure verdicts stay in PluginUiPower.kt; this file only
 * feeds them real state and draws the result.
 *
 * Hosted replacement screens today: home, audio, tools, settings (settings
 * keeps a host-drawn "Stock settings" escape bar above any replacement, as
 * do the others). Library / lyrics / video-controls replacements can be
 * declared but are not hosted yet — the approval UI says so instead of
 * offering an approval that would do nothing.
 */
internal object PluginUiPowerHost {
  val WIRED_SCREENS =
    setOf(
      PluginReplaceableScreen.HOME,
      PluginReplaceableScreen.AUDIO,
      PluginReplaceableScreen.TOOLS,
      PluginReplaceableScreen.SETTINGS,
    )

  fun isWired(screen: PluginReplaceableScreen): Boolean = screen in WIRED_SCREENS

  /**
   * Declares screen replacements and/or nav tabs. Such bundles are
   * activatable for placement (enable/grant/approve/render) even though
   * BundleActions.supported does not list ui.screen/ui.navTab yet — page
   * rendering is declarative; interactive children still need that
   * supported() update to execute their actions.
   */
  fun hasUiPowerDeclarations(manifest: PluginManifestV2): Boolean =
    manifest.screenReplacements.isNotEmpty() || manifest.navTabs.isNotEmpty()

  /** Declared replacements across the catalog, pluginId host-forced. */
  fun screenCandidates(catalog: List<InstalledBundleV2>): List<ScreenReplacement> =
    catalog.flatMap { bundle ->
      bundle.manifest.screenReplacements.map { it.copy(pluginId = bundle.manifest.id) }
    }

  /** Declared nav tabs across the catalog, pluginId host-forced. */
  fun navTabCandidates(catalog: List<InstalledBundleV2>): List<PluginNavTab> =
    catalog.flatMap { bundle ->
      bundle.manifest.navTabs.map { it.copy(pluginId = bundle.manifest.id) }
    }

  fun resolveScreen(
    context: Context,
    screen: PluginReplaceableScreen,
    catalog: List<InstalledBundleV2> = PluginBundleV2Store.all(context),
  ): ResolvedScreen =
    PluginScreenReplacements.resolve(
      screen = screen,
      candidates = screenCandidates(catalog),
      approvals = PluginUiPowerApprovals.screenApprovals(context),
      catalog = catalog,
      safeModeActive = PluginSafeMode.isActive(context),
    )

  fun resolveNavTabs(
    context: Context,
    catalog: List<InstalledBundleV2> = PluginBundleV2Store.all(context),
  ): PluginNavTabResolution =
    PluginNavTabs.resolve(
      tabs = navTabCandidates(catalog),
      approvals = PluginUiPowerApprovals.navTabApprovals(context),
      catalog = catalog,
      safeModeActive = PluginSafeMode.isActive(context),
    )

  fun pageFor(bundle: InstalledBundleV2, pageId: String): PluginContribution? =
    bundle.manifest.contributions.firstOrNull { it.id == pageId && it.type == "page" }

  fun bundleFor(catalog: List<InstalledBundleV2>, pluginId: String): InstalledBundleV2? =
    catalog.firstOrNull { it.manifest.id == pluginId }

  // ── Package asset extraction (icons / fonts) ─────────────────────────────

  private fun packageFile(context: Context, pluginId: String): File {
    val safeFolder = pluginId.replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
    return File(File(File(context.filesDir, "ondalira_plugins_v2"), safeFolder), "package.vqp")
  }

  /**
   * Deterministic cache location for one extracted asset. Keyed by the
   * bundle's package hash + asset path, so an update never serves the old
   * version's icon/font and a warm cache needs no re-extraction.
   */
  fun cachedAssetFile(context: Context, bundle: InstalledBundleV2, asset: String): File {
    val safeFolder = bundle.manifest.id.replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
    val key =
      PluginPlatformV2.sha256Hex("${bundle.sha256}|$asset".encodeToByteArray()).take(24)
    val extension = asset.substringAfterLast('.', "").lowercase()
    return File(
      File(File(context.filesDir, "ondalira_plugin_ui_assets"), safeFolder),
      "$key.$extension",
    )
  }

  /**
   * Extracts [asset] from the installed package after re-verifying the
   * package hash, magic-validates it as an icon or font, and caches it.
   * Returns null (caller falls back to stock) on any mismatch — a bad asset
   * never renders and never crashes the host. Blocking I/O: call off the
   * main thread, or at apply time where the caller already does file work.
   */
  fun extractAsset(
    context: Context,
    bundle: InstalledBundleV2,
    asset: String,
    font: Boolean,
  ): File? {
    val cached = cachedAssetFile(context, bundle, asset)
    if (cached.isFile && cached.length() > 0L) return cached
    return runCatching {
      val packageFile = packageFile(context, bundle.manifest.id)
      require(packageFile.isFile) { "Installed package missing." }
      require(PluginPlatformV2.sha256Hex(packageFile) == bundle.sha256) {
        "Installed package failed its integrity check."
      }
      val bytes =
        checkNotNull(PluginPlatformV2.readEntryBytes(packageFile, asset)) {
          "Asset '$asset' missing from package."
        }
      val verdict =
        if (font) {
          PluginAssetValidator.validateFont(bytes, asset)
        } else {
          PluginAssetValidator.validateIcon(bytes, asset)
        }
      require(verdict.isValid) { verdict.issues.joinToString(" ") }
      cached.parentFile?.mkdirs()
      val tmp = File(cached.parentFile, cached.name + ".tmp")
      tmp.writeBytes(bytes)
      if (!tmp.renameTo(cached)) {
        tmp.copyTo(cached, overwrite = true)
        tmp.delete()
      }
      cached
    }.getOrNull()
  }
}

// ── Approvals store (SharedPreferences JSON) ────────────────────────────────

/**
 * The user's per-screen / per-tab approvals, persisted as JSON. Approvals
 * are bound to the exact page id (see PluginUiPower), so an update that
 * swaps the page falls back to stock until re-approved. [generation] bumps
 * on every change so hosts recompose immediately.
 */
internal object PluginUiPowerApprovals {
  private const val PREFS = "ondalira_plugin_ui_power"
  private const val KEY_SCREENS = "screen_approvals"
  private const val KEY_TABS = "nav_tab_approvals"
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
  private val revision = mutableIntStateOf(0)
  val generation: Int get() = revision.intValue

  private fun prefs(context: Context) =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  fun screenApprovals(context: Context): Set<ScreenReplacementApproval> =
    runCatching {
      val raw = prefs(context).getString(KEY_SCREENS, "[]") ?: "[]"
      json.decodeFromString(ListSerializer(ScreenReplacementApproval.serializer()), raw).toSet()
    }.getOrDefault(emptySet())

  fun navTabApprovals(context: Context): Set<PluginNavTabApproval> =
    runCatching {
      val raw = prefs(context).getString(KEY_TABS, "[]") ?: "[]"
      json.decodeFromString(ListSerializer(PluginNavTabApproval.serializer()), raw).toSet()
    }.getOrDefault(emptySet())

  private fun saveScreens(context: Context, approvals: Set<ScreenReplacementApproval>) {
    prefs(context)
      .edit()
      .putString(
        KEY_SCREENS,
        json.encodeToString(
          ListSerializer(ScreenReplacementApproval.serializer()),
          approvals.toList(),
        ),
      )
      .apply()
    revision.intValue++
  }

  private fun saveTabs(context: Context, approvals: Set<PluginNavTabApproval>) {
    prefs(context)
      .edit()
      .putString(
        KEY_TABS,
        json.encodeToString(ListSerializer(PluginNavTabApproval.serializer()), approvals.toList()),
      )
      .apply()
    revision.intValue++
  }

  fun approveScreen(context: Context, candidate: ScreenReplacement) {
    saveScreens(
      context,
      PluginScreenReplacements.approve(screenApprovals(context), candidate),
    )
    PluginActivityLog.record(
      context,
      candidate.pluginId,
      "screen_replacement_approved",
      "${candidate.screen.id} → page '${candidate.pageId}'",
    )
  }

  fun revokeScreen(context: Context, pluginId: String, screen: PluginReplaceableScreen) {
    saveScreens(context, PluginScreenReplacements.revoke(screenApprovals(context), pluginId, screen))
    PluginActivityLog.record(context, pluginId, "screen_replacement_revoked", screen.id)
  }

  fun approveTab(context: Context, tab: PluginNavTab) {
    saveTabs(context, PluginNavTabs.approve(navTabApprovals(context), tab))
    PluginActivityLog.record(
      context,
      tab.pluginId,
      "nav_tab_approved",
      "'${tab.label}' → page '${tab.pageId}'",
    )
  }

  fun revokeTab(context: Context, pluginId: String, tabId: String) {
    saveTabs(context, PluginNavTabs.revoke(navTabApprovals(context), pluginId, tabId))
    PluginActivityLog.record(context, pluginId, "nav_tab_revoked", tabId)
  }

  /** Restore Stock UI for placement power only; plugins stay installed/enabled. */
  fun restoreAll(context: Context) {
    saveScreens(context, PluginScreenReplacements.restoreAll())
    saveTabs(context, PluginNavTabs.restoreAll())
    PluginActivityLog.record(
      context,
      "host",
      "ui_power_restored",
      "All screen-replacement and nav-tab approvals cleared",
    )
  }

  fun hasAnyApproval(context: Context): Boolean =
    screenApprovals(context).isNotEmpty() || navTabApprovals(context).isNotEmpty()
}

// ── Full theme store ────────────────────────────────────────────────────────

/**
 * Live full-theme tokens (PluginFullThemeTokens), persisted like the legacy
 * two-token store and gated the same way: only applied while the owning
 * bundle is installed, enabled, granting ui.theme, dependency-satisfied and
 * Safe Mode is off. The legacy store keeps carrying accent/surface for the
 * existing derivation; this store carries the rest (background, onSurface,
 * primary, secondary, error, corner radius, font asset, icon pack).
 */
internal object PluginFullThemeStore {
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
  private val _tokens = MutableStateFlow<PluginFullThemeTokens?>(null)
  val tokens: StateFlow<PluginFullThemeTokens?> = _tokens.asStateFlow()
  @Volatile private var loaded = false

  private fun fileFor(baseDir: File): File = File(baseDir, "ondalira_plugin_full_theme.json")

  fun ensureLoaded(context: Context) {
    if (loaded) return
    loaded = true
    val file = fileFor(context.filesDir)
    if (file.isFile) {
      _tokens.value =
        runCatching {
          json.decodeFromString(
            PluginFullThemeTokens.serializer(),
            file.readText(Charsets.UTF_8),
          )
        }.getOrNull()
    }
  }

  /** Broker-gated apply; replaces any previous plugin's full theme. */
  fun apply(
    context: Context,
    bundle: InstalledBundleV2,
    tokens: PluginFullThemeTokens,
  ): Result<Unit> =
    runCatching {
      val decision = PluginPermissionBroker.check(bundle, "ui.theme")
      if (decision is PluginPermissionBroker.Decision.Denied) error(decision.reason)
      require(tokens.pluginId == bundle.manifest.id) { "Theme tokens plugin mismatch." }
      val issues = PluginFullTheme.validate(tokens, bundle.files.toSet())
      require(issues.isEmpty()) { issues.joinToString(" ") }
      ensureLoaded(context)
      fileFor(context.filesDir).writeText(json.encodeToString(tokens), Charsets.UTF_8)
      _tokens.value = tokens
    }

  fun clearOwnedByHost(context: Context, pluginId: String) {
    ensureLoaded(context)
    if (_tokens.value?.pluginId == pluginId) {
      fileFor(context.filesDir).delete()
      _tokens.value = null
    }
  }

  fun clearAllByHost(context: Context) {
    ensureLoaded(context)
    if (_tokens.value != null) {
      fileFor(context.filesDir).delete()
      _tokens.value = null
    }
  }

  /** Full tokens that may actually be applied right now, or null for stock. */
  fun activeTokens(context: Context): PluginFullThemeTokens? {
    if (PluginSafeMode.isActive(context)) return null
    ensureLoaded(context)
    val tokens = _tokens.value ?: return null
    val catalog = PluginBundleV2Store.all(context)
    val bundle = catalog.firstOrNull { it.manifest.id == tokens.pluginId } ?: return null
    return tokens.takeIf {
      PluginPermissionBroker.isAllowed(bundle, "ui.theme") &&
        PluginRegistry.dependenciesSatisfied(bundle, catalog)
    }
  }

  /**
   * The active theme's font file, extracted + magic-validated, or null.
   * Extraction normally already happened when the theme was applied, so
   * this is a cache hit; a missing/invalid font falls back to the stock
   * font rather than failing the theme.
   */
  fun activeFontFile(context: Context): File? {
    val tokens = activeTokens(context) ?: return null
    val asset = tokens.fontAsset ?: return null
    val bundle =
      PluginBundleV2Store.all(context).firstOrNull { it.manifest.id == tokens.pluginId }
        ?: return null
    val cached = PluginUiPowerHost.cachedAssetFile(context, bundle, asset)
    if (cached.isFile && cached.length() > 0L) return cached
    return PluginUiPowerHost.extractAsset(context, bundle, asset, font = true)
  }

  /**
   * Cache-only variant for composition (Theme): never extracts on the main
   * thread. Apply-time extraction warms the cache, and it persists across
   * process restarts, so a cold cache simply means stock font this frame.
   */
  fun cachedFontFile(context: Context): File? {
    val tokens = activeTokens(context) ?: return null
    val asset = tokens.fontAsset ?: return null
    val bundle =
      PluginBundleV2Store.all(context).firstOrNull { it.manifest.id == tokens.pluginId }
        ?: return null
    return PluginUiPowerHost.cachedAssetFile(context, bundle, asset)
      .takeIf { it.isFile && it.length() > 0L }
  }
}

// ── Rendering: plugin page, screen gate, icons ──────────────────────────────

/**
 * One declarative `page` contribution rendered inline as a full screen:
 * title, text, bullets and children through the existing contribution
 * renderer. No plugin code runs during rendering; interactive children run
 * their manifest actions through the same broker-checked path as elsewhere.
 */
@Composable
internal fun PluginPageContent(
  bundle: InstalledBundleV2,
  page: PluginContribution,
  modifier: Modifier = Modifier,
) {
  val bottomClearance = LocalNavigationBarHeight.current
  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy((if (page.spacingDp > 0) page.spacingDp else 10).dp),
  ) {
    if (page.title.isNotBlank()) {
      Text(
        page.title,
        style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.pageTitle,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (page.text.isNotBlank()) {
      AppSecondaryText(page.text)
    }
    if (page.items.isNotEmpty()) {
      AppBulletTextList(page.items)
    }
    page.children.forEach { child ->
      PluginContributionElement(bundle, child)
    }
    Spacer(Modifier.height(bottomClearance + 24.dp))
  }
}

private fun stockLabel(screen: PluginReplaceableScreen): String =
  when (screen) {
    PluginReplaceableScreen.HOME -> "Stock home"
    PluginReplaceableScreen.LIBRARY -> "Stock library"
    PluginReplaceableScreen.AUDIO -> "Stock music"
    PluginReplaceableScreen.LYRICS -> "Stock lyrics"
    PluginReplaceableScreen.TOOLS -> "Stock tools"
    PluginReplaceableScreen.SETTINGS -> "Stock settings"
    PluginReplaceableScreen.VIDEO_CONTROLS -> "Stock controls"
  }

/**
 * Gate for one replaceable stock screen. Renders the approved winning
 * plugin page when the model resolves one; otherwise the stock screen,
 * untouched. A host-drawn escape bar always sits above a replacement
 * (required for settings, offered everywhere) so the user can flip back to
 * stock for this visit without revoking approval in Plugins.
 */
@Composable
internal fun PluginScreenGate(
  screen: PluginReplaceableScreen,
  modifier: Modifier = Modifier,
  stock: @Composable () -> Unit,
) {
  val context = LocalContext.current
  // Reading both generations recomposes the gate on any install/enable/
  // grant/approval/Safe-Mode change, so stock returns immediately.
  val bundleGeneration = PluginBundleV2Store.generation
  val approvalGeneration = PluginUiPowerApprovals.generation
  val resolved =
    remember(context, screen, bundleGeneration, approvalGeneration) {
      PluginUiPowerHost.resolveScreen(context, screen)
    }
  val winner = resolved.winner
  val bundle =
    remember(context, winner, bundleGeneration) {
      winner?.let {
        PluginUiPowerHost.bundleFor(PluginBundleV2Store.all(context), it.pluginId)
      }
    }
  val page = if (winner != null && bundle != null) {
    PluginUiPowerHost.pageFor(bundle, winner.pageId)
  } else {
    null
  }
  if (winner == null || bundle == null || page == null) {
    Box(modifier.fillMaxSize()) { stock() }
    return
  }
  var showStock by
    rememberSaveable(screen.id, winner.pluginId, winner.pageId) { mutableStateOf(false) }
  Column(modifier.fillMaxSize()) {
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainer,
      shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
          Text(
            if (showStock) stockLabel(screen) else page.title.ifBlank { bundle.manifest.name },
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowTitle,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            if (showStock) {
              "Plugin page by ${bundle.manifest.name} is paused for this visit."
            } else {
              "Plugin page by ${bundle.manifest.name} · approved by you in Plugins."
            },
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        TextButton(onClick = { showStock = !showStock }) {
          Text(if (showStock) "Plugin page" else stockLabel(screen), maxLines = 1)
        }
      }
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
      if (showStock) {
        stock()
      } else {
        PluginPageContent(bundle, page)
      }
    }
  }
}

/** Decoded bitmap for one extracted icon asset; null while loading/invalid/SVG. */
@Composable
private fun rememberPluginIconBitmap(
  bundle: InstalledBundleV2?,
  asset: String?,
): androidx.compose.ui.graphics.ImageBitmap? {
  val context = LocalContext.current
  val file by
    produceState<File?>(null, bundle?.manifest?.id, bundle?.sha256, asset) {
      value =
        if (bundle == null || asset == null || asset.endsWith(".svg", ignoreCase = true)) {
          // SVG icons are validated but not rendered yet (no SVG renderer in
          // the host); callers fall back to a stock icon.
          null
        } else {
          withContext(Dispatchers.IO) {
            PluginUiPowerHost.extractAsset(context, bundle, asset, font = false)
          }
        }
    }
  return remember(file) {
    file?.let {
      runCatching { BitmapFactory.decodeFile(it.absolutePath)?.asImageBitmap() }.getOrNull()
    }
  }
}

/**
 * Icon for a plugin nav tab: the active full theme's icon-pack override for
 * this tab id when present, else the tab's own package icon asset, else a
 * stock fallback icon. Raster assets render as-is (not tinted).
 */
@Composable
internal fun PluginNavTabIcon(
  tab: PluginNavTab,
  tint: Color,
  contentDescription: String?,
  iconSize: Dp = 24.dp,
) {
  val context = LocalContext.current
  val bundleGeneration = PluginBundleV2Store.generation
  val fullTheme by PluginFullThemeStore.tokens.collectAsState()
  val catalog = remember(context, bundleGeneration) { PluginBundleV2Store.all(context) }
  val activeTheme =
    remember(context, fullTheme, bundleGeneration) {
      PluginFullThemeStore.activeTokens(context)
    }
  val packAsset = activeTheme?.iconPack?.get(tab.id)
  val packBundle = activeTheme?.let { PluginUiPowerHost.bundleFor(catalog, it.pluginId) }
  val ownBundle = PluginUiPowerHost.bundleFor(catalog, tab.pluginId)
  val bitmap =
    rememberPluginIconBitmap(
      bundle = if (packAsset != null) packBundle else ownBundle,
      asset = packAsset ?: tab.iconAsset,
    )
  if (bitmap != null) {
    Image(
      bitmap = bitmap,
      contentDescription = contentDescription,
      contentScale = ContentScale.Fit,
      modifier = Modifier.size(iconSize),
    )
  } else {
    Icon(
      Icons.RoundedFilled.GridView,
      contentDescription = contentDescription,
      tint = tint,
      modifier = Modifier.size(iconSize),
    )
  }
}

/**
 * Stock nav-tab icon override from the active full theme's icon pack
 * (home/music/tools/network/profile). Returns true when a pack icon was
 * drawn; false means the caller draws its stock icon.
 */
@Composable
internal fun PluginIconPackIcon(
  name: String,
  contentDescription: String?,
  iconSize: Dp = 24.dp,
): Boolean {
  val context = LocalContext.current
  val bundleGeneration = PluginBundleV2Store.generation
  val fullTheme by PluginFullThemeStore.tokens.collectAsState()
  val activeTheme =
    remember(context, fullTheme, bundleGeneration) {
      PluginFullThemeStore.activeTokens(context)
    }
  val asset = activeTheme?.iconPack?.get(name)
  val bundle =
    remember(context, activeTheme, bundleGeneration) {
      activeTheme?.let {
        PluginUiPowerHost.bundleFor(PluginBundleV2Store.all(context), it.pluginId)
      }
    }
  val bitmap = rememberPluginIconBitmap(bundle, asset)
  if (bitmap == null) return false
  Image(
    bitmap = bitmap,
    contentDescription = contentDescription,
    contentScale = ContentScale.Fit,
    modifier = Modifier.size(iconSize),
  )
  return true
}

// ── Approval UI (Plugins → Installed) ───────────────────────────────────────

/**
 * Simple approval section: every declared screen replacement / nav tab with
 * its live status and Approve/Revoke. Renders nothing when no installed
 * plugin declares either, so the Installed tab is unchanged for most users.
 */
@Composable
internal fun PluginUiPowerApprovalSection(
  bundles: List<InstalledBundleV2>,
  paused: Boolean,
) {
  val context = LocalContext.current
  val approvalGeneration = PluginUiPowerApprovals.generation
  val screenCandidates = remember(bundles) { PluginUiPowerHost.screenCandidates(bundles) }
  val tabCandidates = remember(bundles) { PluginUiPowerHost.navTabCandidates(bundles) }
  if (screenCandidates.isEmpty() && tabCandidates.isEmpty()) return
  val screenApprovals =
    remember(context, approvalGeneration) { PluginUiPowerApprovals.screenApprovals(context) }
  val tabApprovals =
    remember(context, approvalGeneration) { PluginUiPowerApprovals.navTabApprovals(context) }
  val cs = MaterialTheme.colorScheme

  fun bundleName(pluginId: String): String =
    bundles.firstOrNull { it.manifest.id == pluginId }?.manifest?.name ?: pluginId

  fun blockedReason(bundle: InstalledBundleV2?, permission: String): String? =
    when {
      bundle == null -> "Plugin not installed."
      paused -> "Safe Mode is on — stock UI is shown."
      !bundle.enabled -> "Plugin is disabled; enable it to use this."
      bundle.grantScope !in PluginPermissionBroker.grantingScopes ->
        "Plugin has no granting scope yet."
      permission in bundle.deniedPermissions -> "You revoked $permission for this plugin."
      "ui.action" in bundle.deniedPermissions -> "You revoked ui.action for this plugin."
      bundle.pendingConsent.isNotEmpty() -> "Consent pending for an update."
      PluginWatchdog.isQuarantined(bundle) -> "Plugin is quarantined after failures."
      !PluginRegistry.dependenciesSatisfied(bundle, bundles) ->
        "Dependencies are not satisfied."
      else -> null
    }

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = cs.surfaceContainer,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          "Screen & Tab Approvals",
          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitle,
          color = cs.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        AppSecondaryText(
          "Plugins below ask to replace a stock screen or add a navigation " +
            "tab. Nothing changes until you approve that exact page here; " +
            "revoking, disabling or Safe Mode restores the stock UI.",
        )
      }

      screenCandidates.forEach { candidate ->
        val bundle = bundles.firstOrNull { it.manifest.id == candidate.pluginId }
        val approved =
          screenApprovals.any {
            it.pluginId == candidate.pluginId &&
              it.screen == candidate.screen &&
              it.pageId == candidate.pageId
          }
        val wired = PluginUiPowerHost.isWired(candidate.screen)
        val blocked = blockedReason(bundle, PluginUiPowerPermissions.SCREEN_REPLACE)
        ApprovalRow(
          title = "${bundleName(candidate.pluginId)} · ${candidate.screen.id} screen",
          summary =
            when {
              !wired ->
                "Declared for the ${candidate.screen.id} screen, which the host " +
                  "does not replace yet — approval is not offered."
              approved && blocked == null ->
                "Approved — page '${candidate.pageId}' replaces the stock " +
                  "${candidate.screen.id} screen."
              approved -> "Approved, but inactive: $blocked"
              blocked != null -> "Waiting for approval. $blocked"
              else ->
                "Waiting for approval — page '${candidate.pageId}' would replace " +
                  "the stock ${candidate.screen.id} screen."
            },
          approved = approved,
          approveEnabled = wired,
          onApprove = { PluginUiPowerApprovals.approveScreen(context, candidate) },
          onRevoke = {
            PluginUiPowerApprovals.revokeScreen(context, candidate.pluginId, candidate.screen)
          },
        )
      }

      tabCandidates.forEach { tab ->
        val bundle = bundles.firstOrNull { it.manifest.id == tab.pluginId }
        val approved =
          tabApprovals.any {
            it.pluginId == tab.pluginId && it.tabId == tab.id && it.pageId == tab.pageId
          }
        val blocked = blockedReason(bundle, PluginUiPowerPermissions.NAV_TAB)
        ApprovalRow(
          title = "${bundleName(tab.pluginId)} · “${tab.label}” tab",
          summary =
            when {
              approved && blocked == null ->
                "Approved — the tab shows in the navigation bar."
              approved -> "Approved, but inactive: $blocked"
              blocked != null -> "Waiting for approval. $blocked"
              else -> "Waiting for approval — adds a “${tab.label}” navigation tab."
            },
          approved = approved,
          approveEnabled = true,
          onApprove = { PluginUiPowerApprovals.approveTab(context, tab) },
          onRevoke = { PluginUiPowerApprovals.revokeTab(context, tab.pluginId, tab.id) },
        )
      }

      if (screenApprovals.isNotEmpty() || tabApprovals.isNotEmpty()) {
        OutlinedButton(
          onClick = { PluginUiPowerApprovals.restoreAll(context) },
          shape = RoundedCornerShape(50),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Restore stock screens & tabs", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }
}

@Composable
private fun ApprovalRow(
  title: String,
  summary: String,
  approved: Boolean,
  approveEnabled: Boolean,
  onApprove: () -> Unit,
  onRevoke: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        title,
        style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowTitle,
        color = cs.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        summary,
        style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
        color = cs.onSurfaceVariant,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (approved) {
      OutlinedButton(onClick = onRevoke, shape = RoundedCornerShape(50)) {
        Text("Revoke", maxLines = 1)
      }
    } else if (approveEnabled) {
      FilledTonalButton(onClick = onApprove, shape = RoundedCornerShape(50)) {
        Text("Approve", maxLines = 1)
      }
    }
  }
}
