// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.components.IconSwitch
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
  KIDS("kids", "Kids", "Shared library · parental supervision required", false, true),
  GUEST("guest", "Guest", "Shared library · use private playback for sensitive media", true, true),
}

object UserProfileStore {
  private const val PREFS = "ondalira_user_profiles"
  private const val KEY_ACTIVE = "active_profile"
  private const val KEY_PIN_LOCK = "pin_lock_switch"

  fun getActive(context: Context): AppUserProfile {
    val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ACTIVE, null)
    return AppUserProfile.entries.firstOrNull { it.id == id } ?: AppUserProfile.DEFAULT
  }

  internal val changes = kotlinx.coroutines.flow.MutableStateFlow(0)

  fun setActive(context: Context, profile: AppUserProfile) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_ACTIVE, profile.id)
      .apply()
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

  fun shouldRecordHistory(profile: AppUserProfile): Boolean = !profile.historyFree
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

    var pending by remember { mutableStateOf<AppUserProfile?>(null) }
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
        android.widget.Toast.makeText(context, "Set a device screen lock first", android.widget.Toast.LENGTH_LONG).show()
      },
      onSuccess = {
        val target = pending
        pending = null
        if (target != null) switchTo(target)
        else if (changingLock) {
          changingLock = false
          pinProtected = !pinProtected
          UserProfileStore.setPinLockEnabled(context, pinProtected)
        }
      },
    )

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
              Text("Require the device screen lock to change profiles or this setting", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            IconSwitch(
              checked = pinProtected,
              onCheckedChange = {
                pending = null
                changingLock = true
                authenticate()
              },
            )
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
