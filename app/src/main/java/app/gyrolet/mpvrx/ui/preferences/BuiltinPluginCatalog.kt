// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import app.gyrolet.mpvrx.ui.components.IconSwitch
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.Debanding
import app.gyrolet.mpvrx.ui.player.controls.components.panels.SubtitlesBorderStyle
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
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
  val trigger: String = "Manual Tap",
  val condition: String = "Always",
  val conditionValue: String = "",
  val restoreOnEnd: Boolean = false,
  val customCode: String = "",
  val runtime: String = "ondalira-action-macro-v1",
) {
  fun toJsonString(): String = macroJsonPretty.encodeToString(serializer(), this)
}

private val macroJsonPretty = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

internal object AutomationMacroParser {
  fun parseFromCode(raw: String): Result<AutomationMacro> =
    runCatching {
      val trimmed = raw.trim()
      require(trimmed.isNotBlank()) { "Paste JSON macro or JS snippet first." }
      if (trimmed.startsWith("{")) {
        val parsed = macroJsonPretty.decodeFromString(AutomationMacro.serializer(), trimmed)
        require(parsed.name.isNotBlank()) { "Macro 'name' is required." }
        require(parsed.steps.isNotEmpty() || parsed.customCode.isNotBlank()) {
          "Provide at least one action step or customCode."
        }
        parsed.copy(
          id = parsed.id.ifBlank { "user_${System.currentTimeMillis()}" },
          starter = false,
        )
      } else {
        // Treat non-JSON input as a JS snippet / custom script macro wrapped cleanly.
        require(trimmed.length <= 4096) { "Code snippet exceeds 4096 chars." }
        AutomationMacro(
          id = "user_js_${System.currentTimeMillis()}",
          name = "Custom Code Macro",
          targetSlot = "Player Action",
          description = "Imported from user JS/script snippet",
          steps = listOf("precise_seek"),
          trigger = "Manual Tap",
          condition = "Always",
          customCode = trimmed,
          starter = false,
        )
      }
    }
}

internal object AutomationStepCatalog {
  val labels: Map<String, String> =
    linkedMapOf(
      "cinema_hdr" to "Enable Cinema HDR + Debanding",
      "anime4k_on" to "Enable Anime4K Mode A",
      "anime4k_b" to "Enable Anime4K Mode B (Balanced)",
      "anime4k_off" to "Disable Anime4K (Battery Save)",
      "gpu_next_on" to "Enable GPU Next Renderer",
      "precise_seek" to "Enable Precise Frame Seeking",
      "dialogue_boost" to "Enable Dialogue Boost & DRC",
      "skip_silence_on" to "Turn On Silence Trimmer",
      "pitch_correct_on" to "Enable Audio Pitch Correction",
      "speed_0_75" to "Set Speed → 0.75× (Study Slow)",
      "speed_1_0" to "Set Speed → 1.0×",
      "speed_1_25" to "Set Speed → 1.25×",
      "speed_1_5" to "Set Speed → 1.5×",
      "speed_1_75" to "Set Speed → 1.75×",
      "speed_2_0" to "Set Speed → 2.0×",
      "high_contrast_subs" to "Apply High-Contrast Captions",
      "normal_subs" to "Reset Captions to Standard",
      "open_media_studio" to "Open Local Media Studio",
      "open_study_mode" to "Open Study Mode & Vocab",
      "open_scene_notebook" to "Open Scene Notebook",
      "open_watch_inbox" to "Open Watch Inbox",
      "open_diagnostics" to "Open Player Diagnostics",
      "open_reels" to "Open Short-Video Feed",
      "open_link_analyzer" to "Open Safe Link Analyzer",
      "open_lan_share" to "Open Local Sharing (LAN)",
      "open_offline_planner" to "Open Offline Planner",
      "open_tools_hub" to "Open Tools Hub",
    )

  val targets = listOf("Player Action", "Workflow Macro", "Study Shortcut", "Quick Launch")
  val triggers = listOf("Manual Tap", "On Playback Start", "On Folder Match", "Night Window (21–06)", "Low Battery (<20%)")
  val conditions = listOf("Always", "Folder Contains", "Video Only", "Audio Only", "HD / 4K (>=1080p)", "Offline Mode")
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
        trigger = "Night Window (21–06)",
        condition = "Folder Contains",
        conditionValue = "Anime",
        restoreOnEnd = true,
        starter = true,
      ),
      AutomationMacro(
        id = "macro.cinema_night",
        name = "Late-Night Cinema",
        targetSlot = "Workflow Macro",
        description = "Enables HDR + Debanding with Dialogue Boost so quiet voices stay clear without waking others.",
        steps = listOf("cinema_hdr", "dialogue_boost", "precise_seek"),
        trigger = "On Playback Start",
        condition = "Video Only",
        restoreOnEnd = true,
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
        trigger = "Low Battery (<20%)",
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
  val prefs = remember { QuickScene.prefs(context) }

  var userMacros by remember {
    mutableStateOf(
      runCatching {
        val raw = prefs.getString(BuiltinPluginCatalog.PREFS_KEY_USER_MACROS, "[]") ?: "[]"
        macroJsonPretty.decodeFromString(ListSerializer(AutomationMacro.serializer()), raw)
      }.getOrDefault(emptyList()),
    )
  }
  var selectedMacro by remember { mutableStateOf<AutomationMacro?>(null) }
  var builderOpen by remember { mutableStateOf(false) }
  var builderMode by remember { mutableIntStateOf(0) } // 0=Visual Builder, 1=Code / JSON Import
  var editingMacroId by remember { mutableStateOf<String?>(null) }
  var draftName by remember { mutableStateOf("") }
  var draftDesc by remember { mutableStateOf("") }
  var draftSlot by remember { mutableStateOf(AutomationStepCatalog.targets.first()) }
  var draftTrigger by remember { mutableStateOf(AutomationStepCatalog.triggers.first()) }
  var draftCondition by remember { mutableStateOf(AutomationStepCatalog.conditions.first()) }
  var draftConditionValue by remember { mutableStateOf("") }
  var draftRestoreOnEnd by remember { mutableStateOf(false) }
  var draftStepFilter by remember { mutableStateOf("") }
  var draftCodeText by remember { mutableStateOf("") }
  var codeParseError by remember { mutableStateOf("") }
  val draftSteps = remember { mutableStateListOf<String>() }

  fun saveUserMacros(next: List<AutomationMacro>) {
    userMacros = next
    prefs
      .edit()
      .putString(
        BuiltinPluginCatalog.PREFS_KEY_USER_MACROS,
        macroJsonPretty.encodeToString(ListSerializer(AutomationMacro.serializer()), next),
      ).apply()
  }

  val importJsonPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
      if (uri != null) {
        runCatching {
          val text = checkNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use { it.readText() }
          AutomationMacroParser.parseFromCode(text).getOrThrow()
        }.onSuccess { parsed ->
          saveUserMacros(listOf(parsed) + userMacros)
          AppToast.makeText(context, "Imported '${parsed.name}'", AppToast.LENGTH_SHORT).show()
        }.onFailure { err ->
          AppToast.makeText(context, "Import failed: ${err.message}", AppToast.LENGTH_SHORT).show()
        }
      }
    }

  fun openBuilderFor(existing: AutomationMacro?) {
    editingMacroId = existing?.id
    draftName = existing?.name.orEmpty()
    draftDesc = existing?.description.orEmpty()
    draftSlot = existing?.targetSlot ?: AutomationStepCatalog.targets.first()
    draftTrigger = existing?.trigger ?: AutomationStepCatalog.triggers.first()
    draftCondition = existing?.condition ?: AutomationStepCatalog.conditions.first()
    draftConditionValue = existing?.conditionValue.orEmpty()
    draftRestoreOnEnd = existing?.restoreOnEnd ?: false
    draftStepFilter = ""
    draftSteps.clear()
    if (existing != null) draftSteps.addAll(existing.steps)
    draftCodeText =
      existing?.toJsonString()
        ?: """
        {
          "name": "My Custom Feature",
          "targetSlot": "Workflow Macro",
          "description": "Custom JSON workflow",
          "trigger": "On Playback Start",
          "condition": "Folder Contains",
          "conditionValue": "Anime",
          "restoreOnEnd": true,
          "steps": ["anime4k_on", "high_contrast_subs", "speed_1_0"]
        }
        """.trimIndent()
    codeParseError = ""
    builderMode = 0
    builderOpen = true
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
        "anime4k_b" -> {
          decoder.enableAnime4K.set(true)
          decoder.gpuNext.set(true)
          decoder.anime4kMode.set("B")
        }
        "anime4k_off" -> decoder.enableAnime4K.set(false)
        "gpu_next_on" -> decoder.gpuNext.set(true)
        "precise_seek" -> player.usePreciseSeeking.set(true)
        "dialogue_boost" -> {
          audio.volumeNormalization.set(true)
          audio.drcEnabled.set(true)
        }
        "skip_silence_on" -> {
          audio.skipSilence.set(true)
          audio.audioPitchCorrection.set(true)
        }
        "pitch_correct_on" -> audio.audioPitchCorrection.set(true)
        "speed_0_75" -> player.defaultSpeed.set(0.75f)
        "speed_1_0" -> player.defaultSpeed.set(1f)
        "speed_1_25" -> player.defaultSpeed.set(1.25f)
        "speed_1_5" -> player.defaultSpeed.set(1.5f)
        "speed_1_75" -> player.defaultSpeed.set(1.75f)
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
        "open_media_studio" -> {
          backstack.navigateTo(LocalMediaStudioScreen)
          navigated = true
        }
        "open_study_mode" -> {
          backstack.navigateTo(StudyModeScreen)
          navigated = true
        }
        "open_scene_notebook" -> {
          backstack.navigateTo(SceneNotebookScreen)
          navigated = true
        }
        "open_watch_inbox" -> {
          backstack.navigateTo(WatchInboxScreen)
          navigated = true
        }
        "open_diagnostics" -> {
          backstack.navigateTo(PlayerDiagnosticsScreen)
          navigated = true
        }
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
          it.targetSlot.lowercase().contains(q) ||
          it.trigger.lowercase().contains(q)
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
        Text("ADVANCED CUSTOM MACRO & CODE STUDIO", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = cs.primary)
        Text(
          "Build full custom Ondalira features with triggers, conditions, session-restore, step ordering, or paste/import raw JSON & JS code.",
          style = MaterialTheme.typography.bodySmall,
          color = cs.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Button(
            onClick = { openBuilderFor(null) },
            shape = RoundedCornerShape(50),
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.RoundedFilled.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Create Custom Macro")
          }
          OutlinedButton(
            onClick = { importJsonPicker.launch(arrayOf("application/json", "text/*")) },
            shape = RoundedCornerShape(50),
          ) {
            Text("Import Code")
          }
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
              Text("${macro.steps.size} $stepWord · ${macro.trigger}", style = MaterialTheme.typography.labelSmall, color = cs.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
      PluginGroup("Trigger & Condition") {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text("Trigger: ${macro.trigger}", style = MaterialTheme.typography.bodySmall)
          val condLine = if (macro.conditionValue.isNotBlank()) "${macro.condition} (${macro.conditionValue})" else macro.condition
          Text("Condition: $condLine", style = MaterialTheme.typography.bodySmall)
          Text("Restore on session end: ${if (macro.restoreOnEnd) "Yes" else "No"}", style = MaterialTheme.typography.bodySmall)
        }
      }
      PluginGroup("What it does") {
        Text(macro.description, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
      }
      PluginGroup("Action Steps (runs in order)") {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          macro.steps.forEachIndexed { idx, step ->
            Text("${idx + 1}. ${AutomationStepCatalog.labels[step] ?: step}", style = MaterialTheme.typography.bodySmall)
          }
          if (macro.customCode.isNotBlank()) {
            Text("Custom Code: ${macro.customCode.take(120)}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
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
            if (!macro.starter) {
              selectedMacro = null
              openBuilderFor(macro)
            } else {
              val clone = macro.copy(id = "user_${System.currentTimeMillis()}", name = "${macro.name} (Custom)", starter = false)
              saveUserMacros(listOf(clone) + userMacros)
              AppToast.makeText(context, "Cloned to Your Macros", AppToast.LENGTH_SHORT).show()
              selectedMacro = null
            }
          },
          shape = RoundedCornerShape(50),
          modifier = Modifier.weight(1f),
        ) { Text(if (macro.starter) "Clone & Edit" else "Edit Macro") }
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
      scrollableBody = true,
      title = { Text(if (editingMacroId == null) "Create Custom Macro" else "Edit Custom Macro") },
      text = {
        Column(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = builderMode == 0, onClick = { builderMode = 0 }, label = { Text("Visual Builder") })
            FilterChip(selected = builderMode == 1, onClick = { builderMode = 1 }, label = { Text("Code / JSON") })
          }

          if (builderMode == 0) {
            AppTextField(draftName, { draftName = it.take(48) }, label = { Text("Feature / Macro Name") }, singleLine = true)
            AppTextField(draftDesc, { draftDesc = it.take(160) }, label = { Text("Description") }, maxLines = 2)

            Text("Target Slot", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              AutomationStepCatalog.targets.forEach { t ->
                FilterChip(selected = draftSlot == t, onClick = { draftSlot = t }, label = { Text(t) })
              }
            }

            Text("Trigger", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              AutomationStepCatalog.triggers.forEach { tr ->
                FilterChip(selected = draftTrigger == tr, onClick = { draftTrigger = tr }, label = { Text(tr) })
              }
            }

            Text("Condition", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              AutomationStepCatalog.conditions.forEach { cond ->
                FilterChip(selected = draftCondition == cond, onClick = { draftCondition = cond }, label = { Text(cond) })
              }
            }
            if (draftCondition == "Folder Contains") {
              AppTextField(
                draftConditionValue,
                { draftConditionValue = it.take(40) },
                label = { Text("Folder keyword (e.g. Anime)") },
                singleLine = true,
              )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
              Text("Restore defaults on session end", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
              IconSwitch(checked = draftRestoreOnEnd, onCheckedChange = { draftRestoreOnEnd = it })
            }

            if (draftSteps.isNotEmpty()) {
              Text("Selected Steps (${draftSteps.size}) — Reorder:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
              draftSteps.forEachIndexed { idx, key ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                  Text("${idx + 1}. ${AutomationStepCatalog.labels[key] ?: key}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                  if (idx > 0) {
                    TextButton(onClick = {
                      val item = draftSteps.removeAt(idx)
                      draftSteps.add(idx - 1, item)
                    }) { Text("↑") }
                  }
                  TextButton(onClick = { draftSteps.removeAt(idx) }) { Text("×") }
                }
              }
            }

            AppTextField(
              draftStepFilter,
              { draftStepFilter = it },
              label = { Text("Search all ${AutomationStepCatalog.labels.size} actions...") },
              singleLine = true,
            )
            val fq = draftStepFilter.trim().lowercase()
            AutomationStepCatalog.labels.entries
              .filter { fq.isEmpty() || it.value.lowercase().contains(fq) || it.key.lowercase().contains(fq) }
              .forEach { (key, label) ->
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
          } else {
            Text(
              "Paste a full JSON macro OR a custom JavaScript snippet. Validated before saving.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AppTextField(
              value = draftCodeText,
              onValueChange = {
                draftCodeText = it
                codeParseError = ""
              },
              label = { Text("Macro JSON or Code") },
              minLines = 8,
              maxLines = 14,
              modifier = Modifier.fillMaxWidth(),
            )
            if (codeParseError.isNotBlank()) {
              Text(codeParseError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
          }
        }
      },
      confirmButton = {
        AppDialogTextButton(
          enabled = if (builderMode == 0) draftName.isNotBlank() && draftSteps.isNotEmpty() else draftCodeText.isNotBlank(),
          onClick = {
            if (builderMode == 0) {
              val id = editingMacroId ?: "user_${System.currentTimeMillis()}"
              val created =
                AutomationMacro(
                  id = id,
                  name = draftName.trim(),
                  targetSlot = draftSlot,
                  description = draftDesc.trim().ifBlank { "Custom user automation workflow" },
                  steps = draftSteps.toList(),
                  trigger = draftTrigger,
                  condition = draftCondition,
                  conditionValue = draftConditionValue.trim(),
                  restoreOnEnd = draftRestoreOnEnd,
                  starter = false,
                )
              val next = listOf(created) + userMacros.filterNot { it.id == id }
              saveUserMacros(next)
              builderOpen = false
              AppToast.makeText(context, "Saved '${created.name}'", AppToast.LENGTH_SHORT).show()
            } else {
              AutomationMacroParser.parseFromCode(draftCodeText).fold(
                onSuccess = { parsed ->
                  val next = listOf(parsed) + userMacros.filterNot { it.id == parsed.id }
                  saveUserMacros(next)
                  builderOpen = false
                  AppToast.makeText(context, "Imported '${parsed.name}'", AppToast.LENGTH_SHORT).show()
                },
                onFailure = { err ->
                  codeParseError = err.message ?: "Invalid macro code"
                },
              )
            }
          },
        ) { Text(if (builderMode == 0) "Save Macro" else "Import & Save") }
      },
      dismissButton = { AppDialogTextButton(onClick = { builderOpen = false }) { Text("Cancel") } },
    )
  }
}
