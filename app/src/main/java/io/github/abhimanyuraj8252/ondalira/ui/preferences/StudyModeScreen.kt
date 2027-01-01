// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import io.github.abhimanyuraj8252.ondalira.ui.components.AppSlider
import io.github.abhimanyuraj8252.ondalira.ui.components.IconSwitch
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

@Serializable
data class StudyVocabEntry(
  val id: String,
  val phrase: String,
  val translation: String,
  val sourceMedia: String = "",
)

@Serializable
data class StudyModeConfig(
  val enabled: Boolean = false,
  val repeatCount: Int = 3,
  val pauseGapMs: Int = 800,
  val speedRamp: Float = 0.85f,
  val bilingualSubtitles: Boolean = true,
)

object StudyModeStore {
  private const val PREFS = "ondalira_study_mode"
  private const val KEY_CONFIG = "config"
  private const val KEY_VOCAB = "vocab"
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

  fun loadConfig(context: Context): StudyModeConfig =
    runCatching {
      val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CONFIG, null)
      if (raw.isNullOrBlank()) StudyModeConfig() else json.decodeFromString<StudyModeConfig>(raw)
    }.getOrDefault(StudyModeConfig())

  fun saveConfig(context: Context, config: StudyModeConfig) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_CONFIG, json.encodeToString(config))
      .apply()
  }

  fun loadVocab(context: Context): List<StudyVocabEntry> =
    runCatching {
      val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_VOCAB, null)
      if (raw.isNullOrBlank()) emptyList() else json.decodeFromString<List<StudyVocabEntry>>(raw)
    }.getOrDefault(emptyList())

  fun saveVocab(context: Context, list: List<StudyVocabEntry>) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_VOCAB, json.encodeToString(list))
      .apply()
  }

  fun exportVocabMarkdown(entries: List<StudyVocabEntry>): String =
    buildString {
      appendLine("# Ondalira Study Vocabulary")
      appendLine()
      entries.forEachIndexed { i, item ->
        appendLine("${i + 1}. **${item.phrase}** — ${item.translation}")
        if (item.sourceMedia.isNotBlank()) appendLine("   _Source: ${item.sourceMedia}_")
      }
    }
}

@Serializable
object StudyModeScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme

    var config by remember { mutableStateOf(StudyModeStore.loadConfig(context)) }
    var vocab by remember { mutableStateOf(StudyModeStore.loadVocab(context)) }
    var phraseInput by rememberSaveable { mutableStateOf("") }
    var meaningInput by rememberSaveable { mutableStateOf("") }
    var repeatSlider by remember { mutableIntStateOf(config.repeatCount) }
    var gapSlider by remember { mutableIntStateOf(config.pauseGapMs) }
    var speedSlider by remember { mutableFloatStateOf(config.speedRamp) }
    var exportStatus by rememberSaveable { mutableStateOf("") }

    val exportMd =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri: Uri? ->
        if (uri != null) {
          runCatching {
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
              out.write(StudyModeStore.exportVocabMarkdown(vocab).encodeToByteArray())
            }
          }.onSuccess {
            exportStatus = "Exported ${vocab.size} vocabulary cards as Markdown."
          }.onFailure {
            exportStatus = "Export failed: ${it.message}"
          }
        }
      }

    fun updateConfig(next: StudyModeConfig) {
      config = next
      StudyModeStore.saveConfig(context, next)
    }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(title = "Study Mode & Dialogue Loop", onBack = { backstack.popSafely() })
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
          icon = Icons.RoundedFilled.Translate,
          title = "Study Mode",
          summary = "Loop sentences, slow the ramp and collect vocabulary while you watch.",
          category = "Media · Learning",
          accentKey = "study translate",
          stats = listOf(if (config.enabled) "Study mode on" else "Study mode off", "${vocab.size} phrases saved"),
        )
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = OndaliraSurface.cardColor(),
          border = OndaliraSurface.cardBorder(),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Enable Study Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("While playing subtitles, open Chapters → Replay current line", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
              }
              IconSwitch(checked = config.enabled, onCheckedChange = { updateConfig(config.copy(enabled = it)) })
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
              Text("Bilingual Dual Subtitles", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
              IconSwitch(checked = config.bilingualSubtitles, onCheckedChange = { updateConfig(config.copy(bilingualSubtitles = it)) })
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Text(
                "Sentence repeats: ${repeatSlider}×",
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.weight(1f),
              )
              if (repeatSlider != 3) {
                IconButton(
                  onClick = {
                    repeatSlider = 3
                    updateConfig(config.copy(repeatCount = 3))
                  },
                  modifier = Modifier.size(30.dp),
                ) {
                  Icon(Icons.RoundedFilled.Refresh, contentDescription = "Reset repeats to 3×", modifier = Modifier.size(16.dp), tint = cs.primary)
                }
              }
            }
            AppSlider(
              value = repeatSlider.toFloat(),
              onValueChange = {
                repeatSlider = it.toInt().coerceIn(1, 10)
                updateConfig(config.copy(repeatCount = repeatSlider))
              },
              valueRange = 1f..10f,
              steps = 8,
            )

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Text(
                "Pause gap between repeats: ${gapSlider} ms",
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.weight(1f),
              )
              if (gapSlider != 800) {
                IconButton(
                  onClick = {
                    gapSlider = 800
                    updateConfig(config.copy(pauseGapMs = 800))
                  },
                  modifier = Modifier.size(30.dp),
                ) {
                  Icon(Icons.RoundedFilled.Refresh, contentDescription = "Reset pause gap to 800 ms", modifier = Modifier.size(16.dp), tint = cs.primary)
                }
              }
            }
            AppSlider(
              value = gapSlider.toFloat(),
              onValueChange = {
                gapSlider = (it.toInt() / 100 * 100).coerceIn(0, 3000)
                updateConfig(config.copy(pauseGapMs = gapSlider))
              },
              valueRange = 0f..3000f,
              steps = 29,
            )

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Text(
                "Study speed ramp: ${"%.2f".format(speedSlider)}×",
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.weight(1f),
              )
              if (kotlin.math.abs(speedSlider - 0.85f) > 0.005f) {
                IconButton(
                  onClick = {
                    speedSlider = 0.85f
                    updateConfig(config.copy(speedRamp = 0.85f))
                  },
                  modifier = Modifier.size(30.dp),
                ) {
                  Icon(Icons.RoundedFilled.Refresh, contentDescription = "Reset speed ramp to 0.85×", modifier = Modifier.size(16.dp), tint = cs.primary)
                }
              }
            }
            AppSlider(
              value = speedSlider,
              onValueChange = {
                speedSlider = ((it * 20).toInt() / 20f).coerceIn(0.5f, 1.25f)
                updateConfig(config.copy(speedRamp = speedSlider))
              },
              valueRange = 0.5f..1.25f,
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(18.dp),
          color = OndaliraSurface.cardColor(),
          border = OndaliraSurface.cardBorder(),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Vocabulary & Phrase Deck (${vocab.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            AppTextField(
              value = phraseInput,
              onValueChange = { phraseInput = it.take(160) },
              label = { Text("Dialogue phrase / word", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            AppTextField(
              value = meaningInput,
              onValueChange = { meaningInput = it.take(200) },
              label = { Text("Meaning / translation", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              Button(
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                onClick = {
                  val next =
                    listOf(
                      StudyVocabEntry(
                        id = "v_${System.currentTimeMillis()}",
                        phrase = phraseInput.trim(),
                        translation = meaningInput.trim(),
                      ),
                    ) + vocab
                  vocab = next
                  StudyModeStore.saveVocab(context, next)
                  phraseInput = ""
                  meaningInput = ""
                },
                enabled = phraseInput.isNotBlank() && meaningInput.isNotBlank(),
                modifier = Modifier.weight(1f),
              ) {
                Text("Add Card", maxLines = 2, overflow = TextOverflow.Ellipsis)
              }
              OutlinedButton(
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                onClick = { exportMd.launch("ondalira_vocab.md") },
                enabled = vocab.isNotEmpty(),
                modifier = Modifier.weight(1f),
              ) {
                Text("Export .md", maxLines = 2, overflow = TextOverflow.Ellipsis)
              }
            }
            if (exportStatus.isNotBlank()) {
              Text(exportStatus, style = MaterialTheme.typography.bodySmall, color = cs.primary)
            }
            vocab.forEach { card ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = OndaliraSurface.cardColor(elevated = true),
                border = OndaliraSurface.cardBorder(),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(card.phrase, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(card.translation, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                  }
                  TextButton(onClick = {
                    val next = vocab.filterNot { it.id == card.id }
                    vocab = next
                    StudyModeStore.saveVocab(context, next)
                  }) {
                    Text("Remove", maxLines = 2, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
