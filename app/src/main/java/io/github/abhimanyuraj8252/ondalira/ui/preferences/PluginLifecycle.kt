// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Plugin lifecycle management (Phase 7): update consent diffing, previous
 * version preservation/rollback planning, crash-watchdog transitions, Safe
 * Mode and backup/restore of the plugin list + settings.
 *
 * The decision logic ([PluginConsentDiff], [PluginUpdatePolicy],
 * [PluginWatchdog], [PluginBackupCodec], [PluginRestorePlanner]) is pure and
 * unit-tested; persistence stays in [PluginBundleV2Store] and the thin
 * Android-facing wrappers at the bottom of this file. Nothing here grants a
 * permission, enables a plugin or executes plugin code on its own: fresh
 * installs and consent-requiring updates land disabled with grant "Deny",
 * and only an explicit user grant in Plugins activates them.
 */

/** Snapshot of the currently installed record, kept for one-step rollback. */
internal fun InstalledBundleV2.snapshot(): PreviousBundleV2 =
  PreviousBundleV2(
    manifest = manifest,
    sha256 = sha256,
    sizeBytes = sizeBytes,
    files = files,
    entryPreview = entryPreview,
    sourceLabel = sourceLabel,
    installedAtMs = installedAtMs,
  )

/**
 * Record restored by rollback. Always disabled with grant "Deny": the user
 * re-activates explicitly, so a rollback never silently re-grants anything.
 * [previous] is the version just rolled back from, making rollback reversible.
 */
internal fun PreviousBundleV2.toBundle(previous: PreviousBundleV2?): InstalledBundleV2 =
  InstalledBundleV2(
    manifest = manifest,
    sha256 = sha256,
    sizeBytes = sizeBytes,
    files = files,
    entryPreview = entryPreview,
    sourceLabel = sourceLabel,
    enabled = false,
    grantScope = "Deny",
    failureCount = 0,
    lastError = null,
    installedAtMs = installedAtMs,
    previous = previous,
    pendingConsent = emptyList(),
  )

/**
 * What an update changes about the consent the user already gave. Added
 * permissions and added network domains widen what the plugin may do, so
 * they require fresh explicit consent; removals never do. A version
 * downgrade imported by hand also requires consent (the supported way back
 * is rollback, which keeps the newer package for redo).
 */
internal data class PluginConsentDiff(
  val addedPermissions: List<String>,
  val removedPermissions: List<String>,
  val addedDomains: List<String>,
  val removedDomains: List<String>,
  val isDowngrade: Boolean,
  val fromVersion: String,
  val toVersion: String,
) {
  val requiresConsent: Boolean
    get() = addedPermissions.isNotEmpty() || addedDomains.isNotEmpty() || isDowngrade

  /** Human-readable items stored on the record until the user consents. */
  val pendingConsentItems: List<String>
    get() =
      buildList {
        addAll(addedPermissions)
        addedDomains.forEach { add("domain:$it") }
        if (isDowngrade) add("version downgrade (v$fromVersion → v$toVersion)")
      }

  companion object {
    fun between(old: PluginManifestV2, new: PluginManifestV2): PluginConsentDiff {
      fun domains(manifest: PluginManifestV2): Set<String> =
        manifest.allowedDomains.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
      val oldDomains = domains(old)
      val newDomains = domains(new)
      val versionCmp = PluginRegistry.compareVersions(new.version, old.version)
      return PluginConsentDiff(
        addedPermissions = (new.permissions.toSet() - old.permissions.toSet()).sorted(),
        removedPermissions = (old.permissions.toSet() - new.permissions.toSet()).sorted(),
        addedDomains = (newDomains - oldDomains).sorted(),
        removedDomains = (oldDomains - newDomains).sorted(),
        isDowngrade = versionCmp != null && versionCmp < 0,
        fromVersion = old.version,
        toVersion = new.version,
      )
    }
  }
}

/** Pure install/update decision; [PluginBundleV2Store] persists the result. */
internal data class PluginInstallPlan(
  val isUpdate: Boolean,
  val samePackage: Boolean,
  val diff: PluginConsentDiff?,
  /** Copy the current package file aside before overwriting it. */
  val preservePrevious: Boolean,
  val enabled: Boolean,
  val grantScope: String,
  val pendingConsent: List<String>,
  /** New code gets a fresh watchdog budget; identical code keeps its record. */
  val resetFailures: Boolean,
)

internal object PluginUpdatePolicy {
  /**
   * Rules:
   * - Fresh install: disabled + "Deny" (explicit activation only).
   * - Reinstall of the identical package (same SHA-256): state untouched.
   * - Update asking for nothing new: the consent already given covers
   *   exactly this permission/domain set, so enabled + grant carry over —
   *   except "Allow once", a single-use grant for the reviewed code, which
   *   never carries across a code change.
   * - Update with added permissions/domains or a downgrade: disabled +
   *   "Deny" with the new items recorded as pending consent. New
   *   permissions are never silently auto-granted.
   */
  fun plan(existing: InstalledBundleV2?, incoming: InstalledBundleV2): PluginInstallPlan {
    if (existing == null) {
      return PluginInstallPlan(
        isUpdate = false,
        samePackage = false,
        diff = null,
        preservePrevious = false,
        enabled = false,
        grantScope = "Deny",
        pendingConsent = emptyList(),
        resetFailures = true,
      )
    }
    if (existing.sha256 == incoming.sha256) {
      return PluginInstallPlan(
        isUpdate = true,
        samePackage = true,
        diff = PluginConsentDiff.between(existing.manifest, incoming.manifest),
        preservePrevious = false,
        enabled = existing.enabled,
        grantScope = existing.grantScope,
        pendingConsent = existing.pendingConsent,
        resetFailures = false,
      )
    }
    val diff = PluginConsentDiff.between(existing.manifest, incoming.manifest)
    val carryConsent = !diff.requiresConsent && existing.grantScope != "Allow once"
    return PluginInstallPlan(
      isUpdate = true,
      samePackage = false,
      diff = diff,
      preservePrevious = true,
      enabled = carryConsent && existing.enabled,
      grantScope = if (carryConsent) existing.grantScope else "Deny",
      pendingConsent = if (diff.requiresConsent) diff.pendingConsentItems else emptyList(),
      resetFailures = true,
    )
  }
}

/**
 * Crash watchdog transitions for V2 bundles. A bundle that keeps failing is
 * auto-disabled and denied at [QUARANTINE_THRESHOLD] consecutive failures
 * (the same threshold [PluginInvocationBroker] persists); a success clears
 * the streak. [reset] is the user's recovery path out of quarantine: the
 * bundle stays disabled + denied until explicitly re-activated.
 */
internal object PluginWatchdog {
  const val QUARANTINE_THRESHOLD = 3

  fun isQuarantined(bundle: InstalledBundleV2): Boolean =
    bundle.failureCount >= QUARANTINE_THRESHOLD

  fun onFailure(bundle: InstalledBundleV2, error: String): InstalledBundleV2 {
    val failures = bundle.failureCount + 1
    val quarantined = failures >= QUARANTINE_THRESHOLD
    return bundle.copy(
      failureCount = failures,
      lastError = error,
      enabled = bundle.enabled && !quarantined,
      grantScope = if (quarantined) "Deny" else bundle.grantScope,
    )
  }

  fun onSuccess(bundle: InstalledBundleV2): InstalledBundleV2 =
    if (bundle.failureCount == 0 && bundle.lastError == null) {
      bundle
    } else {
      bundle.copy(failureCount = 0, lastError = null)
    }

  fun reset(bundle: InstalledBundleV2): InstalledBundleV2 =
    bundle.copy(failureCount = 0, lastError = null, enabled = false, grantScope = "Deny")
}

// ── Backup / restore: plugin list + settings ────────────────────────────────

/**
 * One backed-up V2 bundle: identity + manifest + the user's settings values
 * and recorded state. The package bytes are deliberately not embedded (they
 * can be large assets); [sha256] identifies the exact package to re-import,
 * and restore never applies grants to code it cannot verify.
 */
@Serializable
internal data class PluginBackupBundle(
  val manifest: PluginManifestV2,
  val sha256: String,
  val sizeBytes: Long,
  val sourceLabel: String,
  val enabled: Boolean,
  val grantScope: String,
  val settings: Map<String, String> = emptyMap(),
)

@Serializable
internal data class PluginBackup(
  val schemaVersion: Int = 1,
  val exportedAtMs: Long,
  val bundles: List<PluginBackupBundle> = emptyList(),
  /** API 1 actions are self-contained JSON, so they restore in full. */
  val api1Actions: List<InstalledAction> = emptyList(),
)

internal object PluginBackupCodec {
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
  private val idRegex = Regex("""^[a-z][a-z0-9._-]{2,79}$""")
  private val shaRegex = Regex("""^[0-9a-f]{64}$""")
  private val grantScopes = setOf("Deny", "Allow once", "While enabled", "Always")

  fun encode(backup: PluginBackup): String = json.encodeToString(backup)

  /** Strict decode: a malformed or foreign file is rejected whole, never half-applied. */
  fun decode(text: String): Result<PluginBackup> =
    runCatching {
      val backup = json.decodeFromString<PluginBackup>(text)
      require(backup.schemaVersion == 1) {
        "Unsupported plugin backup schemaVersion: ${backup.schemaVersion}"
      }
      for (entry in backup.bundles) {
        val manifest = entry.manifest
        require(idRegex.matches(manifest.id)) { "Invalid plugin ID in backup: '${manifest.id}'" }
        require(shaRegex.matches(entry.sha256)) {
          "Invalid package checksum in backup for ${manifest.id}"
        }
        require(PluginRegistry.parseVersion(manifest.version) != null) {
          "Non-semantic version in backup for ${manifest.id}: '${manifest.version}'"
        }
        require(manifest.permissions.all { it in PluginPlatformV2.knownPermissions }) {
          "Unknown permission in backup for ${manifest.id}"
        }
        require(entry.grantScope in grantScopes) {
          "Unknown grant scope in backup for ${manifest.id}: '${entry.grantScope}'"
        }
      }
      backup
    }
}

internal enum class PluginRestoreOutcome {
  /** Installed package matches the backup checksum; settings applied. */
  SETTINGS_APPLIED,

  /** Not installed: settings are stashed, the package must be re-imported. */
  NEEDS_REIMPORT,

  /** Installed, but different code than backed up; only shared settings applied. */
  HASH_MISMATCH,
}

internal data class PluginRestoreEntry(
  val pluginId: String,
  val outcome: PluginRestoreOutcome,
  val settingsToApply: Map<String, String>,
  val skippedSettingKeys: List<String>,
  /** State recorded in the backup, for the report only — never auto-applied. */
  val backupEnabled: Boolean,
  val backupGrantScope: String,
)

internal data class PluginRestorePlan(
  val entries: List<PluginRestoreEntry>,
  val api1ToInstall: List<InstalledAction>,
  val api1AlreadyPresent: List<String>,
  val duplicateBundleIds: List<String>,
)

/**
 * Pure restore planning. Restore applies settings only; it never enables a
 * bundle or grants a permission from a backup file, and never revokes the
 * current state either — activation stays an explicit user action in
 * Plugins. Settings are filtered to keys the relevant manifest declares,
 * with values re-validated against the declared types.
 */
internal object PluginRestorePlanner {
  fun plan(
    backup: PluginBackup,
    installed: List<InstalledBundleV2>,
    installedApi1Ids: Set<String>,
  ): PluginRestorePlan {
    val installedById = installed.associateBy { it.manifest.id }
    val seen = mutableSetOf<String>()
    val duplicates = mutableListOf<String>()
    val entries = mutableListOf<PluginRestoreEntry>()
    for (entry in backup.bundles) {
      val id = entry.manifest.id
      if (!seen.add(id)) {
        duplicates += id
        continue
      }
      val current = installedById[id]
      val outcome =
        when {
          current == null -> PluginRestoreOutcome.NEEDS_REIMPORT
          current.sha256 == entry.sha256 -> PluginRestoreOutcome.SETTINGS_APPLIED
          else -> PluginRestoreOutcome.HASH_MISMATCH
        }
      // Validate against the manifest that will actually read the values:
      // the installed one when present, the backed-up one when stashing
      // settings for a package that still has to be re-imported.
      val effectiveManifest = current?.manifest ?: entry.manifest
      val specs = effectiveManifest.settings.associateBy { it.key }
      val apply = mutableMapOf<String, String>()
      val skipped = mutableListOf<String>()
      for ((key, value) in entry.settings) {
        val spec = specs[key]
        val valid =
          spec != null &&
            runCatching { PluginSettingsStore.validateValue(spec, value) }.isSuccess
        if (valid) apply[key] = value else skipped += key
      }
      entries +=
        PluginRestoreEntry(
          pluginId = id,
          outcome = outcome,
          settingsToApply = apply,
          skippedSettingKeys = skipped.sorted(),
          backupEnabled = entry.enabled,
          backupGrantScope = entry.grantScope,
        )
    }
    val api1Seen = mutableSetOf<String>()
    val api1ToInstall = mutableListOf<InstalledAction>()
    val api1Present = mutableListOf<String>()
    for (action in backup.api1Actions) {
      if (!api1Seen.add(action.action.id)) continue
      if (action.action.id in installedApi1Ids) {
        api1Present += action.action.id
      } else {
        // Restored disabled with no failure state: explicit activation only.
        api1ToInstall += action.copy(enabled = false, failure = null)
      }
    }
    return PluginRestorePlan(
      entries = entries,
      api1ToInstall = api1ToInstall,
      api1AlreadyPresent = api1Present,
      duplicateBundleIds = duplicates,
    )
  }
}

// ── Android-facing wrappers ─────────────────────────────────────────────────

/**
 * Safe Mode: every plugin surface off, stock UI restored, nothing deleted
 * and no enabled/grant state destroyed. The persisted `paused` flag is the
 * single gate already checked by bundle execution, contributions, events,
 * API 1 actions and Quick Scene; entering also drops temporary grants,
 * pending confirmation requests and any published panel, and the theme
 * store refuses plugin tokens while paused. Exiting restores exactly the
 * state from before, because that state was never modified.
 */
internal object PluginSafeMode {
  fun isActive(context: Context): Boolean =
    QuickScene.prefs(context).getBoolean("paused", false)

  fun set(context: Context, active: Boolean) {
    QuickScene.prefs(context).edit().putBoolean("paused", active).apply()
    if (active) {
      ActionStore.clearTemporary()
      PluginPendingRequests.clear()
      PluginPanelState.clear()
    }
    // Bump the bundle generation (same list rewritten) so theme,
    // contribution and player surfaces recompose to stock UI on entry and
    // back to the plugin state on exit; an in-flight plugin invocation
    // also fails its generation check instead of completing under Safe Mode.
    PluginBundleV2Store.saveAll(context, PluginBundleV2Store.all(context))
    PluginActivityLog.record(
      context,
      "host",
      if (active) "safe_mode_on" else "safe_mode_off",
      if (active) "All plugins paused; stock UI restored" else "Plugins resumed as before",
    )
  }
}

/** User-facing summary of one restore, for the status line and activity log. */
internal data class PluginRestoreReport(
  val settingsApplied: Int,
  val needsReimport: List<String>,
  val hashMismatch: List<String>,
  val api1Installed: Int,
  val api1Skipped: Int,
) {
  fun describe(): String =
    buildString {
      append("Plugin backup restored: settings applied for $settingsApplied plugin(s)")
      if (api1Installed > 0) append(", $api1Installed API 1 action(s) installed disabled")
      if (needsReimport.isNotEmpty()) {
        append(". Re-import these packages to finish: ${needsReimport.joinToString()}")
      }
      if (hashMismatch.isNotEmpty()) {
        append(". Different package installed than backed up: ${hashMismatch.joinToString()}")
      }
      if (api1Skipped > 0) append(". $api1Skipped API 1 action(s) skipped (limit reached)")
      append(". Nothing was enabled or granted — activate plugins explicitly.")
    }
}

internal object PluginBackupStore {
  /** Serializes the installed plugin list + settings; safe to write to a user-chosen file. */
  fun export(context: Context): String {
    val bundles =
      PluginBundleV2Store.all(context).map { bundle ->
        PluginBackupBundle(
          manifest = bundle.manifest,
          sha256 = bundle.sha256,
          sizeBytes = bundle.sizeBytes,
          sourceLabel = bundle.sourceLabel,
          enabled = bundle.enabled,
          grantScope = bundle.grantScope,
          settings =
            if (bundle.manifest.settings.isEmpty()) {
              emptyMap()
            } else {
              PluginSettingsStore.read(context.filesDir, bundle.manifest)
            },
        )
      }
    return PluginBackupCodec.encode(
      PluginBackup(
        exportedAtMs = System.currentTimeMillis(),
        bundles = bundles,
        api1Actions = ActionStore.all(context),
      ),
    )
  }

  fun restore(context: Context, text: String): Result<PluginRestoreReport> =
    PluginBackupCodec.decode(text).mapCatching { backup ->
      val installed = PluginBundleV2Store.all(context)
      val installedById = installed.associateBy { it.manifest.id }
      val backupById = backup.bundles.associateBy { it.manifest.id }
      val plan =
        PluginRestorePlanner.plan(
          backup,
          installed,
          ActionStore.all(context).map { it.action.id }.toSet(),
        )
      var settingsApplied = 0
      for (entry in plan.entries) {
        if (entry.settingsToApply.isEmpty()) continue
        val manifest =
          installedById[entry.pluginId]?.manifest
            ?: backupById.getValue(entry.pluginId).manifest
        val applied =
          PluginSettingsStore.applyMutations(context.filesDir, manifest, entry.settingsToApply)
        check(applied.isSuccess) { "settings restore failed for ${entry.pluginId}" }
        settingsApplied++
      }
      var api1Installed = 0
      var api1Skipped = 0
      if (plan.api1ToInstall.isNotEmpty()) {
        val current = ActionStore.all(context)
        val room = (24 - current.size).coerceAtLeast(0)
        val fitting = plan.api1ToInstall.take(room)
        api1Skipped = plan.api1ToInstall.size - fitting.size
        if (fitting.isNotEmpty()) {
          ActionStore.save(context, current + fitting)
          api1Installed = fitting.size
        }
      }
      val report =
        PluginRestoreReport(
          settingsApplied = settingsApplied,
          needsReimport =
            plan.entries
              .filter { it.outcome == PluginRestoreOutcome.NEEDS_REIMPORT }
              .map { it.pluginId },
          hashMismatch =
            plan.entries
              .filter { it.outcome == PluginRestoreOutcome.HASH_MISMATCH }
              .map { it.pluginId },
          api1Installed = api1Installed,
          api1Skipped = api1Skipped,
        )
      PluginActivityLog.record(context, "host", "backup_restored", report.describe())
      report
    }
}
