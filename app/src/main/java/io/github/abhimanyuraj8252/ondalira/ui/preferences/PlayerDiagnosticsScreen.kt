// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.abhimanyuraj8252.ondalira.BuildConfig
import io.github.abhimanyuraj8252.ondalira.domain.download.formatBytes
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackSession
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.serialization.Serializable
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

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
            .padding(horizontal = SettingsLayout.horizontalMargin, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        ToolHero(
          icon = Icons.RoundedFilled.Info,
          title = "Player Diagnostics",
          summary = "Live decoder, codec, audio route and frame-drop telemetry from the engine.",
          category = "Power · Health",
          accentKey = "diagnostics engine",
        )
        ToolGroupedCard {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            ToolEmblem(icon = Icons.RoundedFilled.Speed, accentKey = "diagnostics engine", size = 40.dp)
            Text(
              "Live Engine & Hardware Telemetry",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.ExtraBold,
              color = cs.onSurface,
              modifier = Modifier.weight(1f),
            )
          }
          rows.forEach { (k, v) ->
            ToolRowDivider(inset = 64.dp)
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                  k,
                  style = MaterialTheme.typography.bodySmall,
                  color = cs.onSurfaceVariant,
                  modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                  v,
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum"),
                  color = cs.onSurface,
                  textAlign = androidx.compose.ui.text.style.TextAlign.End,
                  modifier = Modifier.weight(1f),
                )
            }
          }
        }

        Button(
          shape = RoundedCornerShape(50),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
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
