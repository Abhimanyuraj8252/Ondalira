// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import app.gyrolet.mpvrx.ui.theme.OndaliraControls
import app.gyrolet.mpvrx.ui.theme.AppShapeScale
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gyrolet.mpvrx.BuildConfig
import app.gyrolet.mpvrx.domain.download.formatBytes
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import kotlinx.serialization.Serializable

@Serializable
object PlayerDiagnosticsScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme

    val hwdec by PlaybackSession.propString["hwdec-current"].collectAsStateWithLifecycle()
    val vCodec by PlaybackSession.propString["video-codec"].collectAsStateWithLifecycle()
    val aCodec by PlaybackSession.propString["audio-codec-name"].collectAsStateWithLifecycle()
    val vo by PlaybackSession.propString["current-vo"].collectAsStateWithLifecycle()
    val dropped by PlaybackSession.propString["frame-drop-count"].collectAsStateWithLifecycle()
    val fps by PlaybackSession.propString["estimated-vf-fps"].collectAsStateWithLifecycle()

    val thermalLabel =
      remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
          when (pm?.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "Normal (cool)"
            PowerManager.THERMAL_STATUS_LIGHT -> "Light warm"
            PowerManager.THERMAL_STATUS_MODERATE -> "Moderate warm"
            PowerManager.THERMAL_STATUS_SEVERE -> "Severe thermal throttling"
            PowerManager.THERMAL_STATUS_CRITICAL -> "Critical heat"
            else -> "Unavailable"
          }
        } else {
          "Android 10+ required"
        }
      }

    val audioRoute =
      remember {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val devices = am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.toList().orEmpty()
        devices.firstOrNull {
          it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }?.productName?.toString()
          ?: devices.firstOrNull()?.productName?.toString()
          ?: "Device Speaker"
      }

    val freeSpace =
      remember {
        runCatching {
          val stat = StatFs(Environment.getDataDirectory().absolutePath)
          formatBytes(stat.availableBytes)
        }.getOrDefault("--")
      }

    var copied by remember { mutableStateOf(false) }

    val rows =
      listOf(
        "App version" to "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        "Active decoder (hwdec)" to (hwdec ?: "Idle / Not playing"),
        "Video output (vo)" to (vo ?: "Idle"),
        "Video codec" to (vCodec ?: "--"),
        "Audio codec" to (aCodec ?: "--"),
        "Estimated FPS" to (fps ?: "--"),
        "Dropped frames" to (dropped ?: "0"),
        "Audio output route" to audioRoute,
        "Thermal state" to thermalLabel,
        "Free storage" to freeSpace,
        "Device ABI" to Build.SUPPORTED_ABIS.joinToString(", "),
      )

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(title = "Player Diagnostics", onBack = { backstack.popSafely() })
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
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Live Engine & Hardware Telemetry", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            rows.forEach { (k, v) ->
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(k, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                Text(
                  v,
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum"),
                  color = cs.onSurface,
                )
              }
            }
          }
        }

        Button(
          shape = AppShapeScale.large,
          onClick = {
            val report = rows.joinToString("\n") { (k, v) -> "$k: $v" }
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Ondalira Diagnostics", report))
            copied = true
          },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(if (copied) "Redacted Report Copied" else "Copy Redacted Diagnostics")
        }
      }
    }
  }
}
