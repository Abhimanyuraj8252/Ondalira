/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.fonts.GoogleFontFamily
import io.github.abhimanyuraj8252.ondalira.domain.fonts.GoogleFontsRepository
import io.github.abhimanyuraj8252.ondalira.domain.fonts.InstalledGoogleFont
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.presentation.components.PlayerSheetSearchField
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppFontChoice
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.serialization.Serializable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog as AlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton as TextButton

/**
 * App font, as a real full-screen page (not a bottom sheet): the compact
 * live preview and the search field stay pinned under the top bar while
 * the font list scrolls beneath them, so many fonts are visible at once
 * and every tap re-typesets the preview instantly. Picking applies and
 * saves immediately — Back simply returns to Appearance.
 */
@Serializable
object AppFontPreferencesScreen : ScrollableSettingsScreen {
  @Composable
  override fun Content() {
    val preferences = koinInject<AppearancePreferences>()
    val backstack = LocalBackStack.current
    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = stringResource(R.string.pref_appearance_app_font_title),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      Box(
        modifier = Modifier.fillMaxSize().settingsScaffoldPadding(padding),
        contentAlignment = Alignment.TopCenter,
      ) {
        AppFontPage(
          preferences = preferences,
          modifier =
            Modifier
              .widthIn(max = 640.dp)
              .fillMaxSize()
              .padding(horizontal = 16.dp),
        )
      }
    }
  }
}

@Composable
private fun AppFontPage(
  preferences: AppearancePreferences,
  modifier: Modifier = Modifier,
) {
  val repository = koinInject<GoogleFontsRepository>()
  val selectedFamily by preferences.googleFontFamily.collectAsState()
  val appFontChoice by preferences.appFontChoice.collectAsState()

  // Selecting applies immediately and keeps the page open: the preview card
  // and the whole app are the live preview. Legacy mirrors stay in
  // sync for subtitles/backups; appFontChoice is the remembered choice.
  fun selectChoice(choice: AppFontChoice) {
    preferences.appFontChoice.set(choice)
    preferences.useSystemFont.set(choice == AppFontChoice.System)
    preferences.googleFontFamily.set("")
  }

  fun selectDownloaded(family: String) {
    preferences.appFontChoice.set(AppFontChoice.Downloaded)
    preferences.googleFontFamily.set(family)
    preferences.useSystemFont.set(false)
  }
  val scope = rememberCoroutineScope()
  var searchQuery by rememberSaveable { mutableStateOf("") }
  var catalog by remember { mutableStateOf<List<GoogleFontFamily>>(emptyList()) }
  var isLoading by remember { mutableStateOf(true) }
  var catalogFailed by remember { mutableStateOf(false) }
  var downloadingFamily by remember { mutableStateOf<String?>(null) }
  var downloadFailedFamily by remember { mutableStateOf<String?>(null) }
  var installedFonts by remember { mutableStateOf<List<InstalledGoogleFont>>(emptyList()) }
  var refreshKey by remember { mutableIntStateOf(0) }
  var pendingDeletion by remember { mutableStateOf<InstalledGoogleFont?>(null) }

  pendingDeletion?.let { font ->
    AlertDialog(
      onDismissRequest = { pendingDeletion = null },
      title = { Text(stringResource(R.string.app_font_delete_title)) },
      text = { Text(stringResource(R.string.app_font_delete_message, font.family)) },
      confirmButton = {
        TextButton(
          onClick = {
            pendingDeletion = null
            scope.launch {
              withContext(Dispatchers.IO) { repository.uninstall(font.appFamily) }
              if (preferences.googleFontFamily.get() == font.appFamily) {
                selectChoice(AppFontChoice.Rounded)
              }
              preferences.googleFontRevision.set(preferences.googleFontRevision.get() + 1)
              installedFonts =
                withContext(Dispatchers.IO) {
                  repository.installedFonts(preferences.googleFontFamily.get())
                }
            }
          },
        ) {
          Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeletion = null }) {
          Text(stringResource(R.string.generic_cancel))
        }
      },
    )
  }

  LaunchedEffect(selectedFamily) {
    installedFonts =
      withContext(Dispatchers.IO) {
        repository.installedFonts(selectedFamily)
      }
  }

  LaunchedEffect(refreshKey) {
    isLoading = true
    catalogFailed = false
    repository.loadCatalog(forceRefresh = refreshKey > 0).fold(
      onSuccess = { catalog = it },
      onFailure = { catalogFailed = true },
    )
    isLoading = false
  }

  val installedSet = remember(installedFonts) { installedFonts.mapTo(mutableSetOf(), InstalledGoogleFont::appFamily) }
  val catalogByFamily = remember(catalog) { catalog.associateBy(GoogleFontFamily::family) }
  // One search field at the top filters every section — built-in choices,
  // downloaded fonts and the Google catalog — so typing a name jumps
  // straight to it instead of scrolling past sections that cannot match.
  val query = searchQuery.trim()
  val searching = query.isNotBlank()
  val choiceLabels =
    AppFontChoice.selectable.map { choice ->
      choice to (stringResource(choice.titleRes) to stringResource(choice.subtitleRes))
    }
  val filteredChoices =
    if (!searching) {
      choiceLabels
    } else {
      choiceLabels.filter { (_, labels) ->
        labels.first.contains(query, ignoreCase = true) ||
          labels.second.contains(query, ignoreCase = true)
      }
    }
  val filteredInstalled =
    if (!searching) {
      installedFonts
    } else {
      installedFonts.filter { font ->
        font.family.contains(query, ignoreCase = true) ||
          catalogByFamily[font.appFamily]?.category?.contains(query, ignoreCase = true) == true
      }
    }
  val filteredFonts =
    remember(catalog, query, installedSet) {
      catalog.filter { font ->
        font.family != BUILT_IN_FONT_FAMILY &&
          font.family !in installedSet &&
          (
            query.isBlank() ||
              font.family.contains(query, ignoreCase = true) ||
              font.category.contains(query, ignoreCase = true)
          )
      }
    }
  val noMatches =
    searching && filteredChoices.isEmpty() && filteredInstalled.isEmpty() &&
      filteredFonts.isEmpty() && !isLoading

  val bottomClearance = settingsContentPadding().calculateBottomPadding()
  Column(modifier = modifier) {
    // One short instruction line, then the pinned compact live preview +
    // search; the list scrolls under them and keeps the rest of the page.
    Text(
      text = stringResource(R.string.pref_appearance_app_font_summary_search),
      style = OndaliraText.secondaryText,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp),
    )
    FontLivePreview()
    Spacer(Modifier.height(10.dp))
    PlayerSheetSearchField(
      query = searchQuery,
      onQueryChange = { searchQuery = it },
      placeholder = stringResource(R.string.app_font_search_hint),
    )
    Spacer(Modifier.height(6.dp))

    LazyColumn(
      modifier = Modifier.fillMaxWidth().weight(1f),
      contentPadding = settingsContentPadding(PaddingValues(bottom = 16.dp)),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (filteredChoices.isNotEmpty()) {
        item(key = "app-fonts-label") {
          FontSectionLabel(stringResource(R.string.app_font_section_app_fonts))
        }
        // Built-in cuts + Android generic families: every device, no download.
        // Each row is typeset in its own candidate font as an instant preview.
        items(filteredChoices, key = { "choice:${it.first.name}" }, contentType = { "font" }) { (choice, labels) ->
          AppFontRow(
            title = labels.first,
            subtitle = labels.second,
            selected = appFontChoice == choice,
            previewFamily = choice.fontFamily(),
            onClick = { selectChoice(choice) },
          )
        }
      }
      if (!searching || filteredInstalled.isNotEmpty()) {
        item(key = "downloaded-divider") {
          HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
        }
        item(key = "downloaded-label") {
          FontSectionLabel(stringResource(R.string.app_font_section_downloaded))
        }
      }
      if (installedFonts.isEmpty() && !searching) {
        item(key = "no-downloads") {
          Text(
            text = stringResource(R.string.app_font_no_downloaded),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
          )
        }
      } else {
        items(filteredInstalled, key = { font -> "installed:${font.appFamily}" }, contentType = { "font" }) { font ->
          AppFontRow(
            title = font.family,
            subtitle = catalogByFamily[font.appFamily]?.category ?: stringResource(R.string.app_font_downloaded),
            selected =
              appFontChoice == AppFontChoice.Downloaded && selectedFamily == font.appFamily,
            enabled = downloadingFamily == null,
            previewFamily =
              remember(font.appFamily) {
                repository
                  .fontFile(font.appFamily)
                  ?.let { file ->
                    runCatching { FontFamily(Typeface.createFromFile(file)) }.getOrNull()
                  }
              },
            onClick = { selectDownloaded(font.appFamily) },
            onDelete = { pendingDeletion = font },
          )
        }
      }
      if (!searching || filteredFonts.isNotEmpty() || isLoading || catalogFailed) {
        item(key = "browse-divider") {
          HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
        }
        item(key = "browse-label") {
          FontSectionLabel(stringResource(R.string.app_font_section_browse))
        }
      }
      if (noMatches) {
        item(key = "no-matches") {
          Text(
            text = stringResource(R.string.ui_no_results_found),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 28.dp),
          )
        }
      }
      when {
        isLoading -> {
          item(key = "loading") {
            Box(
              modifier = Modifier.fillMaxWidth().padding(28.dp),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
          }
        }
        catalogFailed -> {
          item(key = "catalog-error") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = stringResource(R.string.app_font_catalog_error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 12.dp),
              )
              TextButton(onClick = { refreshKey++ }) {
                Text(stringResource(R.string.ui_retry))
              }
            }
          }
        }
        filteredFonts.isEmpty() && !searching -> {
          item(key = "empty") {
            Text(
              text = stringResource(R.string.ui_no_results_found),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 28.dp),
            )
          }
        }
        else -> {
          items(filteredFonts, key = GoogleFontFamily::family, contentType = { "font" }) { font ->
            AppFontRow(
              title = font.family,
              subtitle = font.category,
              selected =
                appFontChoice == AppFontChoice.Downloaded && selectedFamily == font.family,
              downloading = downloadingFamily == font.family,
              enabled = downloadingFamily == null,
              onClick = {
                downloadingFamily = font.family
                downloadFailedFamily = null
                scope.launch {
                  repository.install(font.family).fold(
                    onSuccess = {
                      selectDownloaded(font.family)
                      preferences.googleFontRevision.set(preferences.googleFontRevision.get() + 1)
                      installedFonts =
                        withContext(Dispatchers.IO) {
                          repository.installedFonts(font.family)
                        }
                    },
                    onFailure = { downloadFailedFamily = font.family },
                  )
                  downloadingFamily = null
                }
              },
            )
          }
        }
      }
    }

    downloadFailedFamily?.let { family ->
      Text(
        text = stringResource(R.string.app_font_download_error, family),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = bottomClearance + 12.dp),
      )
    }
  }
}

@Composable
private fun FontSectionLabel(text: String) {
  Text(
    text = text.uppercase(),
    style = OndaliraText.eyebrow,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
  )
}

/**
 * The live preview: the exact semantic hierarchy used across the app (page
 * title, card title, meta line, chip) in the currently applied font and
 * the current light/dark/glass colors. Selecting a row re-typesets this card
 * and the whole app instantly.
 */
@Composable
private fun FontLivePreview() {
  // Compact by design: the preview proves the font (page title, card title,
  // meta, chip — the app's real hierarchy) in one slim card so the list
  // below keeps most of the page and many fonts stay visible at once.
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = OndaliraSurface.cardColor(elevated = true),
    border = OndaliraSurface.cardBorder(),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = stringResource(R.string.app_font_preview_title).uppercase(),
          style = OndaliraText.eyebrow,
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
        )
        Text(
          text = stringResource(R.string.app_font_preview_page),
          style = OndaliraText.pageTitle.copy(fontSize = 21.sp, lineHeight = 25.sp),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = stringResource(R.string.app_font_preview_card),
          style = OndaliraText.cardTitle,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = stringResource(R.string.app_font_preview_meta),
          style = OndaliraText.cardMeta,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(Modifier.width(10.dp))
      Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer,
      ) {
        Text(
          text = stringResource(R.string.app_font_preview_chip),
          style = OndaliraText.chipLabel,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
      }
    }
  }
}

@Composable
private fun AppFontRow(
  title: String,
  subtitle: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  downloading: Boolean = false,
  enabled: Boolean = true,
  previewFamily: FontFamily? = null,
  onDelete: (() -> Unit)? = null,
) {
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(18.dp),
    color = OndaliraSurface.cardColor(selected = selected),
    // Dense but readable rows so many fonts share the screen, with the font
    // name itself large and clear in its own candidate face. Selection is
    // carried by the tinted fill, the primary ring and the filled radio.
    border =
      if (selected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
      } else {
        OndaliraSurface.cardBorder()
      },
    modifier = modifier.fillMaxWidth().heightIn(min = 62.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (downloading) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
        }
      } else {
        RadioButton(selected = selected, onClick = null)
      }
      Spacer(Modifier.width(4.dp))
      Column(modifier = Modifier.weight(1f)) {
        // The candidate font typesets its own row: what you see is the choice.
        Text(
          text = title,
          style =
            OndaliraText.cardTitle.copy(fontSize = 19.sp, lineHeight = 23.sp),
          fontFamily = previewFamily,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (subtitle.isNotBlank()) {
          Text(
            text = subtitle,
            style = OndaliraText.cardMeta.copy(fontSize = 12.5.sp, lineHeight = 15.sp),
            fontFamily = previewFamily,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (previewFamily != null) {
        Text(
          text = stringResource(R.string.app_font_sample),
          style =
            MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 18.sp),
          fontFamily = previewFamily,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          modifier = Modifier.padding(horizontal = 6.dp),
        )
      }
      if (onDelete != null) {
        IconButton(onClick = onDelete, enabled = enabled) {
          Icon(
            imageVector = Icons.RoundedFilled.Delete,
            contentDescription = stringResource(R.string.app_font_delete_title),
            tint = MaterialTheme.colorScheme.error,
          )
        }
      }
    }
  }
}

private const val BUILT_IN_FONT_FAMILY = "Google Sans Flex"
