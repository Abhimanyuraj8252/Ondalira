// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable

/**
 * Plugin kernel: permission broker, ID-catalog registry validation and error
 * isolation for V2 bundles. Pure logic (no Android types) so it is unit-testable
 * and reusable by every execution path.
 *
 * Permission enforcement status: 22 of 22 enforced with real host
 * capabilities (network.request included, via PluginNetworkBridge);
 * no declarative-only or enforced-by-absence permissions remain.
 * ENFORCED in the existing execution paths (checked before the action runs;
 * a deny is a clear error result, never a crash):
 *  - `player.read`    — bundle receives playback position/duration/title context.
 *  - `player.control` — mediated play/pause/toggle/seek/speed commands applied
 *                       by the host to the existing PlaybackSession.
 *  - `queue.write`    — mediated queue add/remove/move against the existing
 *                       PlaybackSession queue; queue snapshot in ctx.
 *  - `library.read`   — read-only media-library snapshot in ctx (host query).
 *  - `library.edit`   — mediated rename/delete/move of library items only,
 *                       executed by the host (StorageOps/CopyPasteOps) after an
 *                       explicit user-confirmation surface; never silently.
 *  - `files.pick`     — host shows the SAF document picker; the picked file's
 *                       URI/name/mime/size are delivered in ctx.pickedFile on
 *                       the next invocation (and persisted host-side).
 *  - `files.export`   — host shows the SAF create-document picker and writes
 *                       plugin text content, or copies a library item, to the
 *                       user-chosen location. No arbitrary path writes.
 *  - `ui.action`      — bundle may contribute/run a player action button.
 *  - `ui.panel`       — bundle may return panel lines rendered in the player
 *                       chapters drawer surface; `player.panel` slot actions.
 *  - `ui.theme`       — mediated accent/surface tokens applied by the host
 *                       theme (contrast-safe derivation) only while the bundle
 *                       is enabled and granted; disabling reverts immediately.
 *  - `markers.write`  — bundle may write a playback bookmark.
 *  - `subtitles.read` — current subtitle tracks + active line snapshot in ctx.
 *  - `subtitles.write`— mediated add (file/content URI or inline text written
 *                       to the plugin's private cache) / select subtitle track
 *                       via the existing mpv sub-add / sid path.
 *  - `downloads.read` — read-only downloads snapshot in ctx (no URLs/headers).
 *  - `downloads.enqueue` — mediated enqueue into the existing download engine
 *                       (LinkDownloadCoordinator) with URL validation.
 *  - `settings.own`   — plugin-scoped declared settings: host storage + UI,
 *                       snapshot in ctx, mediated settingsSet mutations.
 *  - `storage.private`— bundle may read its mediated KV snapshot and apply
 *                       storage mutations. Without it the snapshot is empty and
 *                       mutations are denied.
 *  - `events.subscribe`— bundle may run an `onEvent(ctx, event)` entry point.
 *  - `tools.run`      — mediated request to open a whitelisted in-app tool
 *                       (ToolsHubCatalog IDs) after user confirmation.
 *  - `ui.screen`      — replace a hosted stock screen (home/audio/tools/
 *                       settings) with an approved declarative page; per-screen
 *                       user approval, Safe Mode / revoke restores stock, and
 *                       settings keeps a host-drawn stock escape hatch.
 *  - `ui.navTab`      — contribute an approved bottom-navigation tab rendering
 *                       a declarative page inline; capped, Safe Mode hides it.
 *  - `network.request`— mediated https GET/POST bridge (PluginNetworkBridge):
 *                       only manifest `allowedDomains` hosts (exact or
 *                       `*.domain`), redirects re-validated per hop, private/
 *                       local targets always refused, timeout + streamed
 *                       response-size budgets, result delivered as
 *                       ctx.networkResult on the next invocation. Declaring
 *                       the permission without allowedDomains is a deny.
 * Read capabilities are host-built snapshots in ctx at invocation time (the JS
 * sandbox has no synchronous host callback); write capabilities are mediated
 * commands in the script result, validated and applied by the host. Async
 * capabilities (SAF pickers, destructive library edits, tool navigation) use
 * a pending-request pattern: the command is broker-gated at creation, then a
 * host surface asks the user to confirm/choose before anything happens.
 * network.request is async without a confirmation surface: the manifest
 * allowedDomains plus the grant scope are the consent.
 */
internal object PluginPermissionBroker {
  val enforcedPermissions: Set<String> =
    setOf(
      "player.read", "player.control", "queue.write", "library.read", "library.edit",
      "files.pick", "files.export", "ui.action", "ui.panel", "ui.theme",
      "markers.write", "subtitles.read", "subtitles.write", "downloads.read",
      "downloads.enqueue", "settings.own", "storage.private",
      "events.subscribe", "tools.run", "network.request",
      "ui.screen", "ui.navTab",
    )

  val declarativePermissions: Set<String> =
    PluginPlatformV2.knownPermissions - enforcedPermissions

  /** Grant scopes that authorize execution. "Deny" (install default) never does. */
  val grantingScopes: Set<String> = setOf("Allow once", "While enabled", "Always")

  sealed interface Decision {
    data object Allowed : Decision
    data class Denied(val permission: String, val reason: String) : Decision
  }

  /**
   * Deny-by-default check for one permission of one installed bundle.
   * All three must hold: the manifest declares the permission, the user grant
   * scope authorizes execution, and the bundle is enabled.
   */
  fun check(bundle: InstalledBundleV2, permission: String): Decision {
    val id = bundle.manifest.id
    if (permission !in PluginPlatformV2.knownPermissions) {
      return Decision.Denied(permission, "Unknown permission '$permission' requested by $id.")
    }
    if (permission in declarativePermissions) {
      return Decision.Denied(
        permission,
        "Permission denied: '$permission' is declarative only; the host capability does not exist yet.",
      )
    }
    if (permission !in bundle.manifest.permissions) {
      return Decision.Denied(
        permission,
        "Permission denied: $id did not declare '$permission' in its manifest.",
      )
    }
    if (permission == "network.request" &&
      PluginNetworkPolicy.usableAllowedDomains(bundle.manifest.allowedDomains).isEmpty()
    ) {
      return Decision.Denied(
        permission,
        "Permission denied: $id declared network.request but no usable allowedDomains in its manifest.",
      )
    }
    if (permission in bundle.deniedPermissions) {
      return Decision.Denied(
        permission,
        "Permission denied: you revoked '$permission' for $id in Plugins. " +
          "Re-allow it under Individual Permissions to use it again.",
      )
    }
    if (!bundle.enabled) {
      return Decision.Denied(permission, "Permission denied: $id is disabled.")
    }
    if (bundle.grantScope !in grantingScopes) {
      return Decision.Denied(
        permission,
        "Permission denied: $id has grant scope '${bundle.grantScope}'. Allow it in Plugins first.",
      )
    }
    return Decision.Allowed
  }

  /** First denial wins; [Decision.Allowed] only when every permission passes. */
  fun checkAll(bundle: InstalledBundleV2, permissions: Collection<String>): Decision {
    for (permission in permissions) {
      val decision = check(bundle, permission)
      if (decision is Decision.Denied) return decision
    }
    return Decision.Allowed
  }

  fun isAllowed(bundle: InstalledBundleV2, permission: String): Boolean =
    check(bundle, permission) is Decision.Allowed
}

/** A manifest dependency on another installed plugin, with an optional minimum version. */
@Serializable
data class PluginDependency(
  val id: String,
  val minVersion: String = "",
)

/**
 * Registry / ID-catalog validation over the installed bundle set.
 * Pure functions over [InstalledBundleV2] lists; persistence stays in
 * [PluginBundleV2Store], which delegates enable/disable decisions here.
 */
internal object PluginRegistry {
  private val idRegex = Regex("""^[a-z][a-z0-9._-]{2,79}$""")
  private val semverRegex = Regex("""^(\d+)\.(\d+)\.(\d+)(?:[-+].*)?$""")

  /** Parses `major.minor.patch` (suffix ignored); null when not semver-shaped. */
  fun parseVersion(version: String): Triple<Int, Int, Int>? {
    val match = semverRegex.matchEntire(version.trim()) ?: return null
    return Triple(match.groupValues[1].toInt(), match.groupValues[2].toInt(), match.groupValues[3].toInt())
  }

  /** Negative/zero/positive like [Comparable.compareTo]; null when either side is unparseable. */
  fun compareVersions(a: String, b: String): Int? {
    val va = parseVersion(a) ?: return null
    val vb = parseVersion(b) ?: return null
    return compareValuesBy(va, vb, { it.first }, { it.second }, { it.third })
  }

  /**
   * Validates the whole installed catalog. Returns human-readable issues;
   * empty means the catalog is consistent. Checks: duplicate plugin IDs,
   * ID format, host-API compatibility, known runtime/permissions, semver
   * version, duplicate action IDs inside a bundle, and the dependency graph
   * (self-dependency, missing dependency, minimum-version, cycles).
   */
  fun validateCatalog(bundles: List<InstalledBundleV2>): List<String> {
    val issues = mutableListOf<String>()
    val byId = bundles.groupBy { it.manifest.id }
    byId.filterValues { it.size > 1 }.keys.forEach { id ->
      issues += "Duplicate plugin ID in catalog: $id (${byId.getValue(id).size} entries)"
    }
    for (bundle in bundles) {
      val m = bundle.manifest
      if (!idRegex.matches(m.id)) issues += "Invalid plugin ID: '${m.id}'"
      if (m.hostApi.min > PluginPlatformV2.SUPPORTED_HOST_API || m.hostApi.max < PluginPlatformV2.SUPPORTED_HOST_API) {
        issues += "${m.id}: incompatible hostApi range ${m.hostApi.min}..${m.hostApi.max} (host supports ${PluginPlatformV2.SUPPORTED_HOST_API})"
      }
      if (m.runtime !in PluginPlatformV2.supportedRuntimes) {
        issues += "${m.id}: unsupported runtime '${m.runtime}'"
      }
      m.permissions.filter { it !in PluginPlatformV2.knownPermissions }.forEach {
        issues += "${m.id}: unknown permission '$it'"
      }
      if (parseVersion(m.version) == null) {
        issues += "${m.id}: version '${m.version}' is not semantic (major.minor.patch)"
      }
      val actionIds = m.actions.map { it.id }
      if (actionIds.distinct().size != actionIds.size) {
        issues += "${m.id}: duplicate action IDs ${actionIds.groupBy { it }.filterValues { it.size > 1 }.keys}"
      }
      for (dep in m.dependencies) {
        when {
          dep.id == m.id -> issues += "${m.id}: depends on itself"
          dep.id !in byId -> issues += "${m.id}: missing dependency '${dep.id}'"
          dep.minVersion.isNotBlank() -> {
            val installed = byId.getValue(dep.id).first().manifest.version
            val cmp = compareVersions(installed, dep.minVersion)
            if (cmp == null || cmp < 0) {
              issues += "${m.id}: dependency '${dep.id}' needs >= ${dep.minVersion}, installed $installed"
            }
          }
        }
      }
    }
    findDependencyCycle(bundles)?.let { cycle ->
      issues += "Dependency cycle: ${cycle.joinToString(" -> ")}"
    }
    return issues
  }

  private fun findDependencyCycle(bundles: List<InstalledBundleV2>): List<String>? {
    val edges = bundles.associate { b ->
      b.manifest.id to b.manifest.dependencies.map { it.id }.filter { dep -> bundles.any { it.manifest.id == dep } }
    }
    val visiting = mutableSetOf<String>()
    val done = mutableSetOf<String>()
    val stack = mutableListOf<String>()
    fun dfs(node: String): List<String>? {
      if (node in done) return null
      if (node in visiting) return stack.dropWhile { it != node } + node
      visiting += node
      stack += node
      for (next in edges[node].orEmpty()) {
        dfs(next)?.let { return it }
      }
      stack.removeAt(stack.lastIndex)
      visiting -= node
      done += node
      return null
    }
    for (id in edges.keys) dfs(id)?.let { return it }
    return null
  }

  /**
   * Whether [bundle]'s dependencies are present, version-satisfied and enabled.
   * Used by the execution path: a bundle whose dependency is missing/disabled
   * is not offered or run.
   */
  fun dependenciesSatisfied(bundle: InstalledBundleV2, catalog: List<InstalledBundleV2>): Boolean {
    val byId = catalog.associateBy { it.manifest.id }
    return bundle.manifest.dependencies.all { dep ->
      val target = byId[dep.id] ?: return@all false
      if (!target.enabled) return@all false
      if (dep.minVersion.isBlank()) return@all true
      val cmp = compareVersions(target.manifest.version, dep.minVersion)
      cmp != null && cmp >= 0
    }
  }

  /**
   * Pure enable/disable transition. Enabling is refused (failure Result with a
   * clear reason) when the catalog is inconsistent for this plugin or its
   * dependencies are not satisfied; disabling always succeeds. The caller
   * persists the returned list, so enable/disable state survives restarts.
   */
  fun withEnabled(
    bundles: List<InstalledBundleV2>,
    pluginId: String,
    enabled: Boolean,
  ): Result<List<InstalledBundleV2>> = runCatching {
    val target = bundles.firstOrNull { it.manifest.id == pluginId }
      ?: error("Plugin not installed: $pluginId")
    if (enabled) {
      val issues = validateCatalog(bundles).filter { it.startsWith("$pluginId:") || it.contains("Duplicate plugin ID in catalog: $pluginId") }
      require(issues.isEmpty()) { issues.joinToString("; ") }
      require(dependenciesSatisfied(target, bundles)) {
        "$pluginId cannot be enabled: a dependency is missing, disabled or below its minimum version."
      }
    }
    bundles.map { if (it.manifest.id == pluginId) it.copy(enabled = enabled) else it }
  }
}

/**
 * Error isolation boundary: plugin-originated failures become [Result.failure]
 * with the original exception preserved for logging/quarantine bookkeeping.
 * Cancellation and fatal VM errors are never swallowed.
 */
internal object PluginErrorIsolation {
  inline fun <T> run(block: () -> T): Result<T> =
    try {
      Result.success(block())
    } catch (e: CancellationException) {
      throw e
    } catch (e: VirtualMachineError) {
      throw e
    } catch (e: ThreadDeath) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }

  suspend fun <T> runSuspend(block: suspend () -> T): Result<T> =
    try {
      Result.success(block())
    } catch (e: CancellationException) {
      throw e
    } catch (e: VirtualMachineError) {
      throw e
    } catch (e: ThreadDeath) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
}
