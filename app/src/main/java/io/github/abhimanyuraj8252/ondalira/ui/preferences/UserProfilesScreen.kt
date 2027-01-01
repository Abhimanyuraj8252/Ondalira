// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import io.github.abhimanyuraj8252.ondalira.ui.components.IconSwitch
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.serialization.Serializable
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

enum class AppUserProfile(
  val id: String,
  val displayName: String,
  val summary: String,
  val historyFree: Boolean,
  val kidSafeDefault: Boolean,
) {
  DEFAULT("default", "Personal (Default)", "Full library, history, bookmarks & sync enabled", false, false),
  ANIME("anime", "Anime", "Auto intro/outro skip + stylized subtitles", false, false),
  STUDY("study", "Study & Lectures", "Dialogue boost + bilingual study focus", false, false),
  KIDS("kids", "Kids", "Allow-listed folders only · downloads hidden · lock recommended", false, true),
  GUEST("guest", "Guest", "History-free ephemeral session · downloads hidden · private", true, true),
}

object UserProfileStore {
  const val DEFAULT_PROFILE_ID = "default"
  private const val PREFS = "ondalira_user_profiles"
  private const val KEY_ACTIVE = "active_profile"
  private const val KEY_PIN_LOCK = "pin_lock_switch"
  private const val KEY_KIDS_FOLDERS = "kids_allowed_folders"

  @Volatile
  var currentProfileId: String = DEFAULT_PROFILE_ID
    private set

  private val _activeProfileFlow = kotlinx.coroutines.flow.MutableStateFlow(AppUserProfile.DEFAULT)
  val activeProfileFlow: kotlinx.coroutines.flow.StateFlow<AppUserProfile> = _activeProfileFlow

  private val switchListeners =
    java.util.concurrent.CopyOnWriteArrayList<(previous: AppUserProfile, next: AppUserProfile) -> Unit>()
  private val guestCleanupListeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

  internal val changes = kotlinx.coroutines.flow.MutableStateFlow(0)

  fun registerSwitchListener(listener: (previous: AppUserProfile, next: AppUserProfile) -> Unit) {
    if (listener !in switchListeners) switchListeners.add(listener)
  }

  fun registerGuestCleanupListener(listener: () -> Unit) {
    if (listener !in guestCleanupListeners) guestCleanupListeners.add(listener)
  }

  fun getActive(context: Context): AppUserProfile {
    val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ACTIVE, null)
    val resolved = AppUserProfile.entries.firstOrNull { it.id == id } ?: AppUserProfile.DEFAULT
    if (currentProfileId != resolved.id) currentProfileId = resolved.id
    if (_activeProfileFlow.value != resolved) _activeProfileFlow.value = resolved
    return resolved
  }

  fun getActiveId(context: Context): String = getActive(context).id

  fun setActive(context: Context, profile: AppUserProfile) {
    val prev = getActive(context)
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_ACTIVE, profile.id)
      .commit()
    currentProfileId = profile.id
    _activeProfileFlow.value = profile
    if (prev == AppUserProfile.GUEST && profile != AppUserProfile.GUEST) {
      clearGuestSession(context)
    }
    if (prev != profile) {
      // Clear ephemeral caches tied to the previous profile before observers rebind.
      val _ = runCatching {
        context.noBackupFilesDir.resolve("video_list_cache").deleteRecursively()
        context.getSharedPreferences("media_library_cache", Context.MODE_PRIVATE).edit().clear().apply()
      }
      if (profile.kidSafeDefault) {
        val _ = runCatching {
          context.getSharedPreferences("ondalira_short_feed", Context.MODE_PRIVATE).edit().clear().apply()
        }
      }
      switchListeners.forEach { listener -> val _ = runCatching { listener(prev, profile) } }
    }
    changes.value++
  }

  fun isPinLockEnabled(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PIN_LOCK, false)

  fun setPinLockEnabled(context: Context, enabled: Boolean) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_PIN_LOCK, enabled)
      .apply()
  }

  fun getKidsAllowedFolders(context: Context): Set<String> =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .getStringSet(KEY_KIDS_FOLDERS, emptySet())
      .orEmpty()
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .toSet()

  fun setKidsAllowedFolders(context: Context, folders: Set<String>) {
    val clean = folders.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putStringSet(KEY_KIDS_FOLDERS, clean)
      .apply()
    changes.value++
  }

  fun shouldRecordHistory(profile: AppUserProfile): Boolean = !profile.historyFree

  /** Clears transient guest session markers and notifies listeners to purge guest-scoped rows/caches. */
  fun clearGuestSession(context: Context) {
    context.getSharedPreferences("ondalira_guest_session", Context.MODE_PRIVATE)
      .edit()
      .clear()
      .commit()
    context.getSharedPreferences("ondalira_short_feed", Context.MODE_PRIVATE)
      .edit()
      .clear()
      .apply()
    WatchInboxStore.clearProfile(context, AppUserProfile.GUEST.id)
    val _ = runCatching {
      java.io.File(context.filesDir, "ondalira_plugin_storage/${AppUserProfile.GUEST.id}").deleteRecursively()
    }
    guestCleanupListeners.forEach { listener -> val _ = runCatching { listener() } }
  }

  /** Reset in-memory state for isolated JVM unit tests. */
  internal fun resetForTests(profile: AppUserProfile = AppUserProfile.DEFAULT) {
    currentProfileId = profile.id
    _activeProfileFlow.value = profile
    switchListeners.clear()
    guestCleanupListeners.clear()
    changes.value = 0
  }

  /**
   * Pure fail-closed isolation check for Kids / Guest surfaces.
   * For Kids, an empty allow-list denies all local/media paths (fail closed), and hidden/vault paths
   * are always denied regardless of allow-list rules.
   */
  fun isPathAllowedForProfile(
    profile: AppUserProfile,
    path: String,
    kidsAllowedFolders: Set<String>,
  ): Boolean {
    if (profile != AppUserProfile.KIDS) return true
    if (kidsAllowedFolders.isEmpty()) return false
    val normalizedPath = path.replace('\\', '/').lowercase()
    if (io.github.abhimanyuraj8252.ondalira.utils.history.HiddenPath.isSecureVaultPath(normalizedPath)) return false
    if (io.github.abhimanyuraj8252.ondalira.utils.history.HiddenPath.hasDotComponent(normalizedPath)) return false
    return kidsAllowedFolders.any { rule ->
      val clean = rule.replace('\\', '/').trim().trimEnd('/').lowercase()
      if (clean.isEmpty()) return@any false
      if (clean.startsWith("/")) {
        normalizedPath.startsWith("$clean/") || normalizedPath == clean
      } else {
        normalizedPath.split('/').any { segment -> segment == clean }
      }
    }
  }
}

@Serializable
object UserProfilesScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme

    var active by remember { mutableStateOf(UserProfileStore.getActive(context)) }
    var pinProtected by remember { mutableStateOf(UserProfileStore.isPinLockEnabled(context)) }
    var kidsFolders by remember { mutableStateOf(UserProfileStore.getKidsAllowedFolders(context)) }
    var folderInput by remember { mutableStateOf("") }

    var pending by remember { mutableStateOf<AppUserProfile?>(null) }
    var pendingKidsUpdate by remember { mutableStateOf<Set<String>?>(null) }
    var changingLock by remember { mutableStateOf(false) }

    fun switchTo(profile: AppUserProfile) {
      UserProfileStore.setActive(context, profile)
      active = profile
      // Pop back to root on profile change so no stale screens from the previous profile remain.
      while (backstack.size > 1) {
        backstack.popSafely()
      }
    }

    val authenticate = io.github.abhimanyuraj8252.ondalira.ui.securefolder.rememberDeviceCredentialPrompt(
      title = "Protect profile switching",
      subtitle = "Confirm your device screen lock",
      onUnavailable = {
        pending = null
        pendingKidsUpdate = null
        changingLock = false
        android.widget.Toast.makeText(context, "Set a device screen lock first", android.widget.Toast.LENGTH_LONG).show()
      },
      onSuccess = {
        val target = pending
        val updatedFolders = pendingKidsUpdate
        pending = null
        pendingKidsUpdate = null
        when {
          target != null -> switchTo(target)
          updatedFolders != null -> {
            kidsFolders = updatedFolders
            UserProfileStore.setKidsAllowedFolders(context, updatedFolders)
          }
          changingLock -> {
            changingLock = false
            pinProtected = !pinProtected
            UserProfileStore.setPinLockEnabled(context, pinProtected)
          }
        }
      },
    )

    fun updateKidsFoldersGuarded(next: Set<String>) {
      if (pinProtected) {
        pending = null
        changingLock = false
        pendingKidsUpdate = next
        authenticate()
      } else {
        kidsFolders = next
        UserProfileStore.setKidsAllowedFolders(context, next)
      }
    }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_title_profiles),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .settingsScaffoldPadding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SettingsLayout.horizontalMargin, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        ToolHero(
          icon = Icons.RoundedFilled.AccountCircle,
          title = "Profiles & Guest Mode",
          summary = "Separate viewing profiles for family, kids and history-free guest sessions.",
          category = "Power · Privacy",
          accentKey = "profiles person",
          stats = listOf("Active: ${active.displayName}"),
        )
        // Active Profile Privacy Boundary Summary
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = OndaliraSurface.cardColor(),
          border = BorderStroke(0.9.dp, cs.primary.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              "ACTIVE PRIVACY BOUNDARIES",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = cs.primary,
            )
            Text(active.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
              buildString {
                append(if (active.historyFree) "History & resume: OFF (ephemeral)" else "History & resume: ON")
                append(" · ")
                append(if (active.kidSafeDefault) "Downloads in Inbox: Hidden" else "Downloads in Inbox: Visible")
                if (active == AppUserProfile.KIDS) {
                  append(" · Allow-list: ${if (kidsFolders.isEmpty()) "None (local folders blocked)" else "${kidsFolders.size} allowed"}")
                }
              },
              style = MaterialTheme.typography.bodySmall,
              color = cs.onSurfaceVariant,
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(18.dp),
          color = OndaliraSurface.cardColor(),
          border = OndaliraSurface.cardBorder(),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text("Protect Profile Switching", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
              Text("Require the device screen lock to change profiles, lock, or Kids allow-list", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            IconSwitch(
              checked = pinProtected,
              onCheckedChange = {
                pending = null
                pendingKidsUpdate = null
                changingLock = true
                authenticate()
              },
            )
          }
        }

        // Kids Safe Folder Allow-List
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = OndaliraSurface.cardColor(),
          border = OndaliraSurface.cardBorder(),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("Kids Safe Allowed Folders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
              Surface(shape = CircleShape, color = OndaliraSurface.cardColor(elevated = true)) {
                Text(
                  if (kidsFolders.isEmpty()) "None" else "${kidsFolders.size}",
                  style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                  color = cs.primary,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
              }
            }
            Text(
              "Add folder names (e.g. Cartoons) or full paths (e.g. /storage/emulated/0/Kids). Kids mode fails closed: when empty, all local folders are hidden across Watch Inbox, Command Search, Short-Video Feed, and external intents.",
              style = MaterialTheme.typography.bodySmall,
              color = cs.onSurfaceVariant,
            )
            AppTextField(
              value = folderInput,
              onValueChange = { folderInput = it.take(180) },
              singleLine = true,
              label = { Text("Folder name or path", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
              modifier = Modifier.fillMaxWidth(),
            )
            Button(
              onClick = {
                val clean = folderInput.trim()
                if (clean.isNotEmpty()) {
                  folderInput = ""
                  updateKidsFoldersGuarded(kidsFolders + clean)
                }
              },
              enabled = folderInput.isNotBlank(),
              shape = RoundedCornerShape(50),
              contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("Add Allowed Folder", maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            kidsFolders.sorted().forEach { rule ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = OndaliraSurface.cardColor(elevated = true),
                border = OndaliraSurface.cardBorder(),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(Icons.RoundedFilled.Folder, null, Modifier.size(18.dp), tint = cs.primary)
                  Spacer(Modifier.width(10.dp))
                  Text(
                    rule,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  IconButton(onClick = { updateKidsFoldersGuarded(kidsFolders - rule) }) {
                    Icon(Icons.RoundedFilled.Delete, contentDescription = "Remove allowed folder", modifier = Modifier.size(18.dp))
                  }
                }
              }
            }
          }
        }

        AppUserProfile.entries.forEach { profile ->
          val isActive = active == profile
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (isActive) cs.surfaceContainerHigh else cs.surfaceContainer,
            border = BorderStroke(0.9.dp, if (isActive) cs.primary.copy(alpha = 0.65f) else cs.outlineVariant.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(profile.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (profile.historyFree) {
                  Text("History-Free", style = MaterialTheme.typography.labelSmall, color = cs.primary)
                } else if (profile.kidSafeDefault) {
                  Text("Restricted", style = MaterialTheme.typography.labelSmall, color = cs.secondary)
                }
              }
              Text(profile.summary, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
              if (isActive) {
                OutlinedButton(shape = RoundedCornerShape(50), onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                  Text("Active Profile", maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
              } else {
                Button(
                  shape = RoundedCornerShape(50),
                  contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                  onClick = {
                    if (pinProtected) {
                      changingLock = false
                      pendingKidsUpdate = null
                      pending = profile
                      authenticate()
                    } else switchTo(profile)
                  },
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text("Switch to ${profile.displayName}", maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }
        }
      }
    }
  }
}
