// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import app.gyrolet.mpvrx.presentation.components.AppTextField
import app.gyrolet.mpvrx.ui.components.IconSwitch
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import kotlinx.serialization.Serializable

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
  private const val PREFS = "ondalira_user_profiles"
  private const val KEY_ACTIVE = "active_profile"
  private const val KEY_PIN_LOCK = "pin_lock_switch"
  private const val KEY_KIDS_FOLDERS = "kids_allowed_folders"

  fun getActive(context: Context): AppUserProfile {
    val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ACTIVE, null)
    return AppUserProfile.entries.firstOrNull { it.id == id } ?: AppUserProfile.DEFAULT
  }

  internal val changes = kotlinx.coroutines.flow.MutableStateFlow(0)

  fun setActive(context: Context, profile: AppUserProfile) {
    val prev = getActive(context)
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_ACTIVE, profile.id)
      .apply()
    if (prev == AppUserProfile.GUEST && profile != AppUserProfile.GUEST) {
      clearGuestSession(context)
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

  /** Clears transient guest session markers so nothing leaks back into the owner profile. */
  fun clearGuestSession(context: Context) {
    context.getSharedPreferences("ondalira_guest_session", Context.MODE_PRIVATE)
      .edit()
      .clear()
      .apply()
  }

  /**
   * Pure isolation check for Kids / Guest surfaces.
   * For Kids, when allow-listed folder names/paths are configured, only matching paths are visible.
   */
  fun isPathAllowedForProfile(
    profile: AppUserProfile,
    path: String,
    kidsAllowedFolders: Set<String>,
  ): Boolean {
    if (profile != AppUserProfile.KIDS) return true
    if (kidsAllowedFolders.isEmpty()) return true
    val normalizedPath = path.replace('\\', '/').lowercase()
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
    }

    val authenticate = app.gyrolet.mpvrx.ui.securefolder.rememberDeviceCredentialPrompt(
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
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(title = "Profiles & Guest Privacy", onBack = { backstack.popSafely() })
      },
    ) { padding ->
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .settingsScaffoldPadding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Active Profile Privacy Boundary Summary
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = cs.surfaceContainer,
          border = BorderStroke(0.9.dp, cs.primary.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                  append(" · Allow-list: ${if (kidsFolders.isEmpty()) "All public folders" else "${kidsFolders.size} allowed"}")
                }
              },
              style = MaterialTheme.typography.bodySmall,
              color = cs.onSurfaceVariant,
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(20.dp),
          color = cs.surfaceContainer,
          border = BorderStroke(0.85.dp, cs.outlineVariant.copy(alpha = 0.28f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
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
          shape = RoundedCornerShape(20.dp),
          color = cs.surfaceContainer,
          border = BorderStroke(0.85.dp, cs.outlineVariant.copy(alpha = 0.28f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("Kids Safe Allowed Folders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
              Surface(shape = CircleShape, color = cs.surfaceContainerHigh) {
                Text(
                  if (kidsFolders.isEmpty()) "All" else "${kidsFolders.size}",
                  style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                  color = cs.primary,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
              }
            }
            Text(
              "Add folder names (e.g. Cartoons) or full paths (e.g. /storage/emulated/0/Kids). When non-empty, Kids mode hides items outside this allow-list from Watch Inbox and Command Search.",
              style = MaterialTheme.typography.bodySmall,
              color = cs.onSurfaceVariant,
            )
            AppTextField(
              value = folderInput,
              onValueChange = { folderInput = it.take(180) },
              singleLine = true,
              label = { Text("Folder name or path") },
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
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("Add Allowed Folder")
            }
            kidsFolders.sorted().forEach { rule ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.surfaceContainerHigh,
                border = BorderStroke(0.75.dp, cs.outlineVariant.copy(alpha = 0.24f)),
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
            shape = RoundedCornerShape(20.dp),
            color = if (isActive) cs.surfaceContainerHigh else cs.surfaceContainer,
            border = BorderStroke(0.9.dp, if (isActive) cs.primary.copy(alpha = 0.65f) else cs.outlineVariant.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                  Text("Active Profile")
                }
              } else {
                Button(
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
                  Text("Switch to ${profile.displayName}")
                }
              }
            }
          }
        }
      }
    }
  }
}
