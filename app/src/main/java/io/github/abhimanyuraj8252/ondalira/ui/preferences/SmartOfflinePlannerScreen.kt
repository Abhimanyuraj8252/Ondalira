// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import android.content.Context
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.domain.download.formatBytes
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.preferences.DownloadPreferences
import java.io.File
import kotlin.math.roundToInt
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

private data class StorageSnapshot(
  val totalBytes: Long = 0L,
  val freeBytes: Long = 0L,
  val appCacheBytes: Long = 0L,
  val tempBytes: Long = 0L,
  val tempCount: Int = 0,
)

private fun dirSize(dir: File?): Long {
  if (dir == null || !dir.exists()) return 0L
  var total = 0L
  dir.walkTopDown().onFail { _, _ -> }.forEach { file ->
    if (file.isFile) total += file.length()
  }
  return total
}

private fun findTempFiles(dirs: List<File?>): List<File> =
  dirs
    .filterNotNull()
    .filter { it.exists() }
    .flatMap { root ->
      root
        .walkTopDown()
        .onFail { _, _ -> }
        .filter { f ->
          f.isFile && (f.name.endsWith(".tmp") || f.name.endsWith(".part") || f.name.endsWith(".partial"))
        }.toList()
    }

@Serializable
object SmartOfflinePlannerScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("ondalira_offline_planner", Context.MODE_PRIVATE) }
    val downloadPrefs = koinInject<DownloadPreferences>()

    var budgetMb by remember { mutableIntStateOf(downloadPrefs.storageBudgetMb.get()) }
    var keepNextEpisodes by remember { mutableIntStateOf(prefs.getInt("keep_next_episodes", 3)) }
    var snapshot by remember { mutableStateOf(StorageSnapshot()) }
    var isScanning by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var confirmClearCache by remember { mutableStateOf(false) }
    var confirmClearTemp by remember { mutableStateOf(false) }

    LaunchedEffect(refreshKey) {
      isScanning = true
      snapshot =
        withContext(Dispatchers.IO) {
          val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
          val total = stat?.totalBytes ?: 0L
          val free = stat?.availableBytes ?: 0L
          val cacheDirs = listOf(context.cacheDir, context.externalCacheDir)
          val cacheTotal = cacheDirs.sumOf { dirSize(it) }
          val temps = findTempFiles(cacheDirs)
          StorageSnapshot(
            totalBytes = total,
            freeBytes = free,
            appCacheBytes = cacheTotal,
            tempBytes = temps.sumOf { it.length() },
            tempCount = temps.size,
          )
        }
      isScanning = false
    }

    val budgetBytes = budgetMb.toLong() * 1024L * 1024L
    val overBudget = snapshot.totalBytes > 0L && budgetBytes > snapshot.freeBytes
    val usedFraction =
      if (snapshot.totalBytes > 0L) {
        ((snapshot.totalBytes - snapshot.freeBytes).toFloat() / snapshot.totalBytes.toFloat()).coerceIn(0f, 1f)
      } else {
        0f
      }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = "Offline Planner & Cleanup",
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        val cs = MaterialTheme.colorScheme
        LazyColumn(
          contentPadding = settingsContentPadding(),
          modifier = Modifier.fillMaxSize().settingsScaffoldPadding(padding),
        ) {
          item {
            ToolHero(
              icon = Icons.RoundedFilled.Delete,
              title = "Offline Planner",
              summary = "Set a storage budget, see what is eating space and clean caches safely.",
              category = "Storage",
              accentKey = "storage cleanup",
              modifier = Modifier.padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
              stats = listOf("Budget ${budgetMb} MB", "Keep next $keepNextEpisodes episodes"),
            )
          }
          item {
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = OndaliraSurface.cardColor(),
              border = BorderStroke(1.dp, (if (overBudget) cs.error else cs.primary).copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
            ) {
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    "DEVICE STORAGE",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = cs.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  Text(
                    if (isScanning) "Scanning…" else "${formatBytes(snapshot.freeBytes)} free",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                  )
                }
                LinearProgressIndicator(
                  progress = { usedFraction },
                  modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                  color = if (overBudget) cs.error else cs.primary,
                )
                Text(
                  text =
                    if (snapshot.totalBytes > 0L) {
                      "Total ${formatBytes(snapshot.totalBytes)} · Used ${formatBytes(snapshot.totalBytes - snapshot.freeBytes)}"
                    } else {
                      "Unable to read device storage info."
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color = cs.onSurfaceVariant,
                )
                if (overBudget) {
                  Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.errorContainer.copy(alpha = 0.65f),
                  ) {
                    Text(
                      text = "Budget (${formatBytes(budgetBytes)}) exceeds free space. Lower your budget or clear cache below — Ondalira never silently deletes pinned or personal files.",
                      style = MaterialTheme.typography.bodySmall,
                      color = cs.onErrorContainer,
                      modifier = Modifier.padding(12.dp),
                    )
                  }
                }
              }
            }
          }

          item { PreferenceSectionHeader(title = "Offline Queue Budget", position = PreferenceSectionPosition.First) }

          item {
            PreferenceCard {
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Target Offline Budget: ${formatBytes(budgetBytes)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  listOf(512 to "512 MB", 1024 to "1 GB", 2048 to "2 GB", 5120 to "5 GB").forEach { (mb, label) ->
                    FilterChip(
                      colors = OndaliraControls.filterColors(),
                      shape = CircleShape,
                      selected = budgetMb == mb,
                      onClick = {
                        budgetMb = mb
                        downloadPrefs.storageBudgetMb.set(mb)
                        prefs.edit().putInt("budget_mb", mb).apply()
                      },
                      label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                }
              }
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    "Keep Next Unwatched Episodes: $keepNextEpisodes",
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                  )
                  if (keepNextEpisodes != 3) {
                    IconButton(
                      onClick = {
                        keepNextEpisodes = 3
                        prefs.edit().putInt("keep_next_episodes", 3).apply()
                      },
                      modifier = Modifier.size(32.dp),
                    ) {
                      Icon(
                        Icons.RoundedFilled.Refresh,
                        contentDescription = "Reset to default (3)",
                        modifier = Modifier.size(18.dp),
                        tint = cs.primary,
                      )
                    }
                  }
                }
                @Suppress("DEPRECATION")
                Slider(
                  value = keepNextEpisodes.toFloat(),
                  onValueChange = { keepNextEpisodes = it.roundToInt() },
                  onValueChangeFinished = { prefs.edit().putInt("keep_next_episodes", keepNextEpisodes).apply() },
                  valueRange = 1f..20f,
                  steps = 18,
                )
                Text(
                  "Protects pinned items and personal originals. Use Folder Tools → Copies inside any folder to compare duplicate videos safely.",
                  style = MaterialTheme.typography.bodySmall,
                  color = cs.onSurfaceVariant,
                )
              }
            }
          }

          item { PreferenceSectionHeader(title = "Media Cleanup & Savings", position = PreferenceSectionPosition.Last) }

          item {
            PreferenceCard {
              CleanupActionRow(
                title = "Temporary Files",
                summary = if (snapshot.tempCount == 0) "No abandoned .tmp / .part files found" else "${snapshot.tempCount} files · Save ${formatBytes(snapshot.tempBytes)}",
                buttonLabel = "Clean",
                enabled = snapshot.tempBytes > 0L && !isScanning,
                onClick = { confirmClearTemp = true },
              )
              CleanupActionRow(
                title = "App & Thumbnail Cache",
                summary = "Projected savings: ${formatBytes(snapshot.appCacheBytes)} (rebuilt automatically)",
                buttonLabel = "Clear",
                enabled = snapshot.appCacheBytes > 0L && !isScanning,
                onClick = { confirmClearCache = true },
              )
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.End,
              ) {
                OutlinedButton(onClick = { refreshKey++ }, shape = RoundedCornerShape(50)) {
                  Icon(Icons.RoundedFilled.Refresh, null, Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Rescan Storage", maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }
        }
      }
    }

    if (confirmClearTemp) {
      AppAlertDialog(
        onDismissRequest = { confirmClearTemp = false },
        title = { Text("Clean temporary files?") },
        text = { Text("Removes ${snapshot.tempCount} incomplete cache files (${formatBytes(snapshot.tempBytes)}). Your videos and pinned items stay untouched.") },
        confirmButton = {
          AppDialogTextButton(onClick = {
            confirmClearTemp = false
            scope.launch {
              val freed =
                withContext(Dispatchers.IO) {
                  findTempFiles(listOf(context.cacheDir, context.externalCacheDir)).sumOf { file ->
                    val len = file.length()
                    if (file.delete()) len else 0L
                  }
                }
              AppToast.makeText(context, "Freed ${formatBytes(freed)}", AppToast.LENGTH_SHORT).show()
              refreshKey++
            }
          }) { Text("Clean") }
        },
        dismissButton = { AppDialogTextButton(onClick = { confirmClearTemp = false }) { Text("Cancel") } },
      )
    }

    if (confirmClearCache) {
      AppAlertDialog(
        onDismissRequest = { confirmClearCache = false },
        title = { Text("Clear app cache?") },
        text = { Text("Clears ${formatBytes(snapshot.appCacheBytes)} of cached thumbnails and temporary network buffers. Media files are never deleted.") },
        confirmButton = {
          AppDialogTextButton(onClick = {
            confirmClearCache = false
            scope.launch {
              val freed =
                withContext(Dispatchers.IO) {
                  var bytes = 0L
                  listOf(context.cacheDir, context.externalCacheDir).filterNotNull().forEach { dir ->
                    dir.listFiles()?.forEach { child ->
                      bytes += dirSize(child)
                      child.deleteRecursively()
                    }
                  }
                  bytes
                }
              AppToast.makeText(context, "Cleared ${formatBytes(freed)}", AppToast.LENGTH_SHORT).show()
              refreshKey++
            }
          }) { Text("Clear") }
        },
        dismissButton = { AppDialogTextButton(onClick = { confirmClearCache = false }) { Text("Cancel") } },
      )
    }
  }
}

@Composable
private fun CleanupActionRow(
  title: String,
  summary: String,
  buttonLabel: String,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
      Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Button(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(50),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
      colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
    ) {
      Text(buttonLabel)
    }
  }
}
