// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.preferences.DecoderPreferences
import app.gyrolet.mpvrx.preferences.PlayerPreferences
import app.gyrolet.mpvrx.preferences.SubtitlesPreferences
import app.gyrolet.mpvrx.presentation.components.AppAlertDialog
import app.gyrolet.mpvrx.presentation.components.AppDialogTextButton
import app.gyrolet.mpvrx.presentation.components.AppTextField
import app.gyrolet.mpvrx.ui.components.AppToast
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.Debanding
import app.gyrolet.mpvrx.ui.player.controls.components.panels.SubtitlesBorderStyle
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject

@Serializable
data class AutomationMacro(
  val id: String,
  val name: String,
  val targetSlot: String,
  val description: String,
  val steps: List<String>,
  val enabled: Boolean = true,
  val starter: Boolean = false,
) {
  fun toJsonString(): String =
    """
    {
      "id": "$id",
      "name": "${name.replace("\"", "\\\"")}",
      "targetSlot": "$targetSlot",
      "description": "${description.replace("\"", "\\\"")}",
      "runtime": "ondalira-action-macro-v1",
      "steps": [${steps.joinToString { "\"$it\"" }}]
    }
    """.trimIndent()
}

internal object AutomationStepCatalog {
  val labels: Map<String, String> =
    linkedMapOf(
      "cinema_hdr" to "Enable Cinema HDR + Debanding",
      "anime4k_on" to "Enable Anime4K Mode A",
      "anime4k_off" to "Disable Anime4K (Battery Save)",
      "dialogue_boost" to "Enable Dialogue Boost & DRC",
      "skip_silence_on" to "Turn On Silence Trimmer",
      "speed_1_0" to "Set Speed → 1.0×",
      "speed_1_25" to "Set Speed → 1.25×",
      "speed_1_5" to "Set Speed → 1.5×",
      "speed_2_0" to "Set Speed → 2.0×",
      "high_contrast_subs" to "Apply High-Contrast Captions",
      "normal_subs" to "Reset Captions to Standard",
      "precise_seek" to "Enable Precise Frame Seeking",
      "open_reels" to "Open Short-Video Feed",
      "open_link_analyzer" to "Open Safe Link Analyzer",
      "open_lan_share" to "Open Local Sharing (LAN)",
      "open_offline_planner" to "Open Offline Planner",
      "open_tools_hub" to "Open Tools Hub",
    )

  val targets = listOf("Player Action", "Workflow Macro", "Study Shortcut", "Quick Launch")
}

internal object BuiltinPluginCatalog {
  const val PREFS_KEY_USER_MACROS = "user_automation_macros_json"

  val starterMacros: List<AutomationMacro> =
    listOf(
      AutomationMacro(
        id = "macro.anime_binge",
        name = "Anime Night Combo",
        targetSlot = "Workflow Macro",
        description = "Turns on Anime4K Mode A, sharp bold subtitles, and normal 1.0× speed for crisp late-night episodes.",
        steps = listOf("anime4k_on", "high_contrast_subs", "speed_1_0"),
        starter = true,
      ),
      AutomationMacro(
        id = "macro.cinema_night",
        name = "Late-Night Cinema",
        targetSlot = "Workflow Macro",
        description = "Enables HDR + Debanding with Dialogue Boost so quiet voices stay clear without waking others.",
        steps = listOf("cinema_hdr", "dialogue_boost", "precise_seek"),
        starter = true,
      ),
      AutomationMacro(
        id = "macro.lecture_sprint",
        name = "Lecture Speed-Study",
        targetSlot = "Study Shortcut",
        description = "Cuts dead pauses, boosts speech clarity, jumps to 1.5× speed, and applies high-contrast captions.",
        steps = listOf("skip_silence_on", "dialogue_boost", "speed_1_5", "high_contrast_subs"),
        starter = true,
      ),
      AutomationMacro(
        id = "macro.battery_commute",
        name = "Battery Saver Watch",
        targetSlot = "Player Action",
        description = "Disables heavy shaders and resets speed & captions for cool, low-drain playback on budget phones.",
        steps = listOf("anime4k_off", "normal_subs", "speed_1_0"),
        starter = true,
      ),
      AutomationMacro(
        id = "macro.outdoor_clarity",
        name = "Outdoor Clarity Toggle",
        targetSlot = "Player Action",
        description = "Makes captions bold with an opaque dark box and raises spoken dialogue volume outdoors.",
        steps = listOf("high_contrast_subs", "dialogue_boost"),
        starter = true,
      ),
      AutomationMacro(
        id = "macro.quick_link_flow",
        name = "Download & Share Prep",
        targetSlot = "Quick Launch",
        description = "Opens the Safe Link Analyzer so you can strip trackers, pick quality and launch immediately.",
        steps = listOf("open_link_analyzer"),
        starter = true,
      ),
    )

  fun iconFor(slot: String): AppIcon =
    when (slot) {
      "Player Action" -> Icons.RoundedFilled.PlayArrow
      "Study Shortcut" -> Icons.RoundedFilled.Speed
      "Quick Launch" -> Icons.RoundedFilled.Language
      else -> Icons.RoundedFilled.AutoAwesome
    }
}

@Composable
internal fun BuiltinPluginsGallery(
  query: String,
  paused: Boolean,
) {
  val context = LocalContext.current
  val backstack = LocalBackStack.current
  val decoder = koinInject<DecoderPreferences>()
  val audio = koinInject<AudioPreferences>()
  val player = koinInject<PlayerPreferences>()
  val subtitles = koinInject<SubtitlesPreferences>()
  val json = remember { Json { ignoreUnknownKeys = true; encodeDefaults = true } }
  val prefs = remember { QuickScene.prefs(context) }

  var userMacros by remember {
    mutableStateOf(
      runCatching {
        val raw = prefs.getString(BuiltinPluginCatalog.PREFS_KEY_USER_MACROS, "[]") ?: "[]"
        json.decodeFromString(ListSerializer(AutomationMacro.serializer()), raw)
      }.getOrDefault(emptyList()),
    )
  }
  var selectedMacro by remember { mutableStateOf<AutomationMacro?>(null) }
  var builderOpen by remember { mutableStateOf(false) }
  var draftName by remember { mutableStateOf("") }
  var draftDesc by remember { mutableStateOf("") }
  var draftSlot by remember { mutableStateOf(AutomationStepCatalog.targets.first()) }
  val draftSteps = remember { mutableStateListOf<String>() }

  fun saveUserMacros(next: List<AutomationMacro>) {
    userMacros = next
    prefs
      .edit()
      .putString(
        BuiltinPluginCatalog.PREFS_KEY_USER_MACROS,
        json.encodeToString(ListSerializer(AutomationMacro.serializer()), next),
      ).apply()
  }

  fun executeMacro(macro: AutomationMacro) {
    if (paused) {
      AppToast.makeText(context, "Resume plugins first using the top switch.", AppToast.LENGTH_SHORT).show()
      return
    }
    var navigated = false
    macro.steps.forEach { step ->
      when (step) {
        "cinema_hdr" -> {
          decoder.profile.set("high-quality")
          decoder.gpuNext.set(true)
          decoder.hdrScreenOutput.set(true)
          decoder.debanding.set(Debanding.CPU)
        }
        "anime4k_on" -> {
          decoder.enableAnime4K.set(true)
          decoder.gpuNext.set(true)
          decoder.anime4kMode.set("A")
        }
        "anime4k_off" -> decoder.enableAnime4K.set(false)
        "dialogue_boost" -> {
          audio.volumeNormalization.set(true)
          audio.drcEnabled.set(true)
        }
        "skip_silence_on" -> {
          audio.skipSilence.set(true)
          audio.audioPitchCorrection.set(true)
        }
        "speed_1_0" -> player.defaultSpeed.set(1f)
        "speed_1_25" -> player.defaultSpeed.set(1.25f)
        "speed_1_5" -> player.defaultSpeed.set(1.5f)
        "speed_2_0" -> player.defaultSpeed.set(2f)
        "high_contrast_subs" -> {
          subtitles.bold.set(true)
          subtitles.textColor.set(Color.White.toArgb())
          subtitles.backgroundColor.set(Color(0xE6000000).toArgb())
          subtitles.borderSize.set(4)
          subtitles.borderStyle.set(SubtitlesBorderStyle.OpaqueBox)
          subtitles.subScale.set(1.2f)
        }
        "normal_subs" -> {
          subtitles.bold.set(false)
          subtitles.backgroundColor.set(Color.Transparent.toArgb())
          subtitles.borderSize.set(3)
          subtitles.borderStyle.set(SubtitlesBorderStyle.OutlineAndShadow)
          subtitles.subScale.set(1f)
        }
        "precise_seek" -> player.usePreciseSeeking.set(true)
        "open_reels" -> {
          backstack.navigateTo(ShortVideoFeedScreen)
          navigated = true
        }
        "open_link_analyzer" -> {
          backstack.navigateTo(MediaLinkAnalyzerScreen)
          navigated = true
        }
        "open_lan_share" -> {
          backstack.navigateTo(LocalSharingScreen)
          navigated = true
        }
        "open_offline_planner" -> {
          backstack.navigateTo(SmartOfflinePlannerScreen)
          navigated = true
        }
        "open_tools_hub" -> {
          backstack.navigateTo(ToolsHubScreen)
          navigated = true
        }
      }
    }
    if (!navigated) {
      AppToast.makeText(context, "Ran '${macro.name}' (${macro.steps.size} steps)", AppToast.LENGTH_SHORT).show()
    }
  }

  val allMacros = remember(userMacros) { userMacros + BuiltinPluginCatalog.starterMacros }
  val filtered =
    remember(query, allMacros) {
      val q = query.trim().lowercase()
      allMacros.filter {
        q.isBlank() ||
          it.name.lowercase().contains(q) ||
          it.description.lowercase().contains(q) ||
          it.targetSlot.lowercase().contains(q)
      }
    }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val cs = MaterialTheme.colorScheme
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = cs.surfaceContainer,
      border = BorderStroke(0.85.dp, cs.outlineVariant.copy(alpha = 0.22f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("CUSTOM ACTION & MACRO BUILDER", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = cs.primary)
        Text(
          "Build your own custom Ondalira features by chaining real player, audio, subtitle, shader and tool actions — then run, clone or export them as JSON.",
          style = MaterialTheme.typography.bodySmall,
          color = cs.onSurfaceVariant,
        )
        Button(
          onClick = {
            draftName = ""
            draftDesc = ""
            draftSlot = AutomationStepCatalog.targets.first()
            draftSteps.clear()
            builderOpen = true
          },
          shape = RoundedCornerShape(50),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.RoundedFilled.Add, null, Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Create Custom Macro")
        }
      }
    }

    PreferenceSectionHeader(
      title = "Your Macros (${userMacros.size}) & Starters (${BuiltinPluginCatalog.starterMacros.size})",
      topPadding = 4.dp,
    )

    filtered.chunked(2).forEach { pair ->
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        pair.forEach { macro ->
          val shape = RoundedCornerShape(20.dp)
          Surface(
            modifier = Modifier.weight(1f).clip(shape).clickable { selectedMacro = macro },
            shape = shape,
            color = cs.surfaceContainer,
            border = BorderStroke(0.85.dp, cs.outlineVariant.copy(alpha = 0.22f)),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(12.dp), color = cs.primaryContainer.copy(alpha = 0.85f)) {
                  Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Icon(BuiltinPluginCatalog.iconFor(macro.targetSlot), null, Modifier.size(19.dp), tint = cs.onPrimaryContainer)
                  }
                }
                Surface(shape = RoundedCornerShape(50), color = cs.surfaceContainerHigh) {
                  Text(
                    if (macro.starter) "STARTER" else "CUSTOM",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (macro.starter) cs.onSurfaceVariant else cs.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }
              Text(macro.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
              val stepWord = if (macro.steps.size == 1) "step" else "steps"
              Text("${macro.steps.size} $stepWord · ${macro.targetSlot}", style = MaterialTheme.typography.labelSmall, color = cs.primary)
              Text(macro.description, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 3, minLines = 3, overflow = TextOverflow.Ellipsis)
            }
          }
        }
        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
      }
    }
  }

  selectedMacro?.let { macro ->
    var showJson by remember(macro.id) { mutableStateOf(false) }
    PluginDetails(
      title = macro.name,
      subtitle = "${if (macro.starter) "Starter Macro" else "Custom User Macro"}  ·  ${macro.targetSlot}  ·  ${macro.steps.size} ${if (macro.steps.size == 1) "step" else "steps"}",
      dismiss = { selectedMacro = null },
    ) {
      PluginGroup("What it does") {
        Text(macro.description, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
      }
      PluginGroup("Action Steps (runs in order)") {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          macro.steps.forEachIndexed { idx, step ->
            Text("${idx + 1}. ${AutomationStepCatalog.labels[step] ?: step}", style = MaterialTheme.typography.bodySmall)
          }
        }
      }
      Button(
        onClick = {
          executeMacro(macro)
          selectedMacro = null
        },
        enabled = !paused,
        shape = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth(),
      ) { Text("Run Macro Now") }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = {
            val clone = macro.copy(id = "user_${System.currentTimeMillis()}", name = "${macro.name} (Custom)", starter = false)
            saveUserMacros(listOf(clone) + userMacros)
            AppToast.makeText(context, "Cloned to Your Macros", AppToast.LENGTH_SHORT).show()
            selectedMacro = null
          },
          shape = RoundedCornerShape(50),
          modifier = Modifier.weight(1f),
        ) { Text("Clone") }
        OutlinedButton(
          onClick = {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("${macro.id}.json", macro.toJsonString()))
            AppToast.makeText(context, "Macro JSON copied", AppToast.LENGTH_SHORT).show()
          },
          shape = RoundedCornerShape(50),
          modifier = Modifier.weight(1f),
        ) { Text("Copy JSON") }
      }
      PluginGroup("Manifest JSON") {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
          OutlinedButton(onClick = { showJson = !showJson }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()) {
            Text(if (showJson) "Hide JSON" else "Preview JSON")
          }
        }
        if (showJson) {
          HorizontalDivider(Modifier.padding(horizontal = 16.dp))
          SelectionContainer {
            Text(macro.toJsonString(), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(16.dp))
          }
        }
      }
      if (!macro.starter) {
        PluginRow("Delete macro", Icons.RoundedFilled.Delete, destructive = true) {
          saveUserMacros(userMacros.filterNot { it.id == macro.id })
          selectedMacro = null
        }
      }
    }
  }

  if (builderOpen) {
    AppAlertDialog(
      onDismissRequest = { builderOpen = false },
      title = { Text("Create Custom Macro") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          AppTextField(draftName, { draftName = it.take(40) }, label = { Text("Feature / Macro Name") }, singleLine = true)
          AppTextField(draftDesc, { draftDesc = it.take(140) }, label = { Text("What does it do?") }, maxLines = 2)
          Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AutomationStepCatalog.targets.forEach { t ->
              FilterChip(selected = draftSlot == t, onClick = { draftSlot = t }, label = { Text(t) })
            }
          }
          Text("Tap actions to chain (${draftSteps.size} selected):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AutomationStepCatalog.labels.entries.take(10).forEach { (key, label) ->
              val picked = key in draftSteps
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clickable {
                      if (picked) draftSteps.remove(key) else draftSteps.add(key)
                    }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(if (picked) "✓ Added" else "+ Add", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
              }
            }
          }
        }
      },
      confirmButton = {
        AppDialogTextButton(
          enabled = draftName.isNotBlank() && draftSteps.isNotEmpty(),
          onClick = {
            val created =
              AutomationMacro(
                id = "user_${System.currentTimeMillis()}",
                name = draftName.trim(),
                targetSlot = draftSlot,
                description = draftDesc.trim().ifBlank { "Custom user automation workflow" },
                steps = draftSteps.toList(),
                starter = false,
              )
            saveUserMacros(listOf(created) + userMacros)
            builderOpen = false
            AppToast.makeText(context, "Saved '${created.name}'", AppToast.LENGTH_SHORT).show()
          },
        ) { Text("Save Macro") }
      },
      dismissButton = { AppDialogTextButton(onClick = { builderOpen = false }) { Text("Cancel") } },
    )
  }
}
