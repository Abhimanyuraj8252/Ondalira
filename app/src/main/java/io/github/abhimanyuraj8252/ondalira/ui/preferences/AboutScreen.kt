/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.abhimanyuraj8252.ondalira.BuildConfig
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.update.UpdateManager
import io.github.abhimanyuraj8252.ondalira.presentation.crash.CrashActivity.Companion.collectDeviceInfo
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.SwitchPreference
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraGlassSheen
import io.github.abhimanyuraj8252.ondalira.ui.update.UpdateViewModel
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.navigateTo
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import io.github.abhimanyuraj8252.ondalira.utils.clipboard.SafeClipboard
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/**
 * About — the developer's showcase page.
 *
 * Soft Optical Glass reference styling: a layered-gradient hero identity card, a
 * centred developer showcase stage (portrait, verified name, twin CTAs), then calm,
 * clearly separated sections (Legal, Updates, Device) built from grouped 24dp cards
 * with gradient icon chips, bold titles, quiet subtitles and chevrons.
 * Every color comes from the theme / [OndaliraSurface] tokens and every text style
 * from the app type scale, so the page stays premium in light, dark, gray and
 * Liquid Glass modes without a single hardcoded color or font size.
 */
@Serializable
object AboutScreen : ScrollableSettingsScreen {
  @Suppress("DEPRECATION")
  @OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val cs = MaterialTheme.colorScheme
    // A binder call to the package manager, and the installed version cannot change while this shows.
    val versionName =
      remember(context) {
        context.packageManager
          .getPackageInfo(context.packageName, 0)
          .versionName
          ?.substringBefore('-') ?: BuildConfig.VERSION_NAME
      }
    val buildType = BuildConfig.BUILD_TYPE
    val githubRepoUrl = stringResource(R.string.github_repo_url)
    val privacyPolicyUrl = stringResource(R.string.privacy_policy_url)
    val author = stringResource(R.string.ond_author)
    val settingsScrollState = rememberScrollState()
    val palette = OndaliraSurface.folderPalette

    fun openLink(url: String) {
      try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
      } catch (_: android.content.ActivityNotFoundException) {
        Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show()
      }
    }

    var panel by rememberSaveable { mutableStateOf("") }
    if (panel.isNotEmpty()) {
      BackHandler { panel = "" }
      Scaffold(
        containerColor = OndaliraControls.pageColor(),
        topBar = { SettingsTopAppBar(panel, { panel = "" }) },
      ) { inset ->
        Column(
          Modifier
            .settingsScaffoldPadding(inset)
            .verticalScroll(rememberScrollState())
            .padding(settingsContentPadding())
            .padding(top = 12.dp, bottom = 32.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          AboutGroupCard(elevated = true, showcase = true) {
            Row(
              Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              AboutIconChip(
                if (panel == "Legal") Icons.RoundedFilled.Security else Icons.RoundedFilled.Smartphone,
                if (panel == "Legal") palette[5] else palette[1],
              )
              Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                  panel,
                  style = MaterialTheme.typography.headlineSmall,
                  fontWeight = FontWeight.ExtraBold,
                  color = cs.onSurface,
                )
                Text(
                  if (panel == "Legal") {
                    "Trademark, source license and credits"
                  } else {
                    "Android, decoder and playback versions"
                  },
                  style = MaterialTheme.typography.bodyMedium,
                  color = cs.onSurfaceVariant,
                )
              }
            }
          }
          if (panel == "Legal") {
            val policy =
              remember {
                context.resources.openRawResource(R.raw.trademark).bufferedReader().use { it.readText() }
              }
            val sections =
              remember(policy) {
                policy.trim().split(Regex("(?m)^#{1,2} ")).filter { it.isNotBlank() }
              }
            sections.forEachIndexed { index, section ->
              AboutGroupCard(elevated = index == 0) {
                Column(
                  Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Text(
                    section.substringBefore('\n').trim(),
                    style =
                      if (index == 0) {
                        MaterialTheme.typography.headlineSmall
                      } else {
                        MaterialTheme.typography.titleMedium
                      },
                    fontWeight = FontWeight.ExtraBold,
                    color = if (index == 0) cs.onSurface else cs.primary,
                  )
                  com.mikepenz.markdown.m3.Markdown(
                    content = section.substringAfter('\n', "").trim(),
                    modifier = Modifier.fillMaxWidth(),
                  )
                }
              }
            }
            AboutGroupCard(elevated = true) {
              Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                  AboutIconChip(Icons.RoundedFilled.Favorite, palette[4])
                  Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      "Open source",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.ExtraBold,
                      color = cs.onSurface,
                    )
                    Text(
                      "AGPL-3.0-or-later · Modified by Abhimanyu Raj, 2026 · Based on mpvRx by Ritesh Pandit and contributors",
                      style = MaterialTheme.typography.bodyMedium,
                      color = cs.onSurfaceVariant,
                    )
                  }
                }
                Spacer(Modifier.height(4.dp))
                AboutPrimaryButton("Third-party licenses", Icons.RoundedFilled.MenuBook) {
                  backstack.navigateTo(LibrariesScreen)
                }
              }
            }
          } else {
            val info =
              remember {
                collectDeviceInfo(includeFongMiFfmpegSuffix = !BuildConfig.IS_PLAY_STORE_BUILD)
              }
            AboutGroupCard {
              Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                info.lines().filter { it.isNotBlank() }.forEachIndexed { index, line ->
                  if (index > 0) AboutRowDivider()
                  Column(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                  ) {
                    Text(
                      line.substringBefore(':').trim().uppercase(),
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.ExtraBold,
                      letterSpacing = 1.1.sp,
                      color = cs.primary,
                    )
                    if (':' in line) {
                      Text(
                        line.substringAfter(':').trim(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                      )
                    }
                  }
                }
              }
            }
            Box(Modifier.padding(horizontal = 16.dp)) {
              AboutPrimaryButton("Copy device info", Icons.RoundedFilled.ContentCopy) {
                SafeClipboard.copyPlainText(context, "Device info", info)
              }
            }
          }
        }
      }
      return
    }

    // Conditionally initialize update feature based on build config
    val updateViewModel: UpdateViewModel? =
      if (BuildConfig.ENABLE_UPDATE_FEATURE) {
        viewModel(context as androidx.activity.ComponentActivity)
      } else {
        null
      }
    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      topBar = {
        SettingsTopAppBar(
          title = stringResource(id = R.string.pref_about_title),
          onBack = { backstack.popSafely() },
          titleModifier = Modifier.settingsSearchTarget(R.string.pref_about_title),
        )
      },
    ) { paddingValues ->
      Column(
        modifier =
          Modifier
            .settingsScaffoldPadding(paddingValues)
            .verticalScroll(settingsScrollState)
            .padding(settingsContentPadding())
            .padding(top = 16.dp, bottom = 40.dp),
      ) {
        // ── App hero ──────────────────────────────────────────────────────────
        PluginContributionHost("about.top")
        val heroShape = AppShapeScale.extraExtraLarge
        Surface(
          modifier =
            Modifier
              .padding(horizontal = 16.dp)
              .fillMaxWidth()
              .shadow(
                elevation = 22.dp,
                shape = heroShape,
                clip = false,
                ambientColor = cs.primary.copy(alpha = 0.38f),
                spotColor = cs.primary.copy(alpha = 0.38f),
              )
              .ondaliraGlassSheen(heroShape),
          shape = heroShape,
          color = OndaliraSurface.cardColor(elevated = true),
          border =
            BorderStroke(
              1.2.dp,
              Brush.horizontalGradient(
                listOf(
                  cs.primary.copy(alpha = 0.70f),
                  cs.secondary.copy(alpha = 0.48f),
                  cs.tertiary.copy(alpha = 0.38f),
                  cs.primary.copy(alpha = 0.55f),
                ),
              ),
            ),
        ) {
          Box(
            Modifier
              .fillMaxWidth()
              .clip(heroShape)
              .background(
                Brush.linearGradient(
                  listOf(
                    cs.primary.copy(alpha = 0.22f),
                    cs.secondary.copy(alpha = 0.11f),
                    cs.tertiary.copy(alpha = 0.06f),
                    Color.Transparent,
                  ),
                ),
              ),
          ) {
            // Layered optical glows behind the identity, kept inside the card:
            // three soft colour pools so light, dark, gray and glass all get
            // depth without any hardcoded colour.
            Box(
              Modifier
                .align(Alignment.TopEnd)
                .offset(x = 64.dp, y = (-78).dp)
                .size(200.dp)
                .clip(CircleShape)
                .background(cs.secondary.copy(alpha = 0.16f)),
            )
            Box(
              Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-76).dp, y = 84.dp)
                .size(188.dp)
                .clip(CircleShape)
                .background(cs.tertiary.copy(alpha = 0.13f)),
            )
            Box(
              Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-118).dp)
                .size(220.dp)
                .clip(CircleShape)
                .background(cs.primary.copy(alpha = 0.12f)),
            )
            // Specular hairline along the top edge.
            Box(
              Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(1.dp)
                .background(
                  Brush.horizontalGradient(
                    listOf(
                      Color.Transparent,
                      cs.onSurface.copy(alpha = 0.22f),
                      Color.Transparent,
                    ),
                  ),
                ),
            )
            Column(
              Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 30.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              AboutEyebrow("OPEN SOURCE  ·  PREMIUM PLAYER")
              Spacer(Modifier.height(22.dp))
              // Logo in a double optical ring: sweep-gradient rim, card-tone
              // inner ring, soft coloured shadow. The logo itself is untouched.
              Box(
                Modifier
                  .size(142.dp)
                  .shadow(
                    elevation = 20.dp,
                    shape = CircleShape,
                    clip = false,
                    ambientColor = cs.primary.copy(alpha = 0.50f),
                    spotColor = cs.primary.copy(alpha = 0.50f),
                  )
                  .clip(CircleShape)
                  .background(
                    Brush.sweepGradient(
                      listOf(cs.primary, cs.secondary, cs.tertiary, cs.primary),
                    ),
                  )
                  .padding(3.dp),
              ) {
                Box(
                  Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(OndaliraSurface.cardColor(elevated = true))
                    .border(1.dp, cs.onSurface.copy(alpha = 0.10f), CircleShape),
                  contentAlignment = Alignment.Center,
                ) {
                  io.github.abhimanyuraj8252.ondalira.presentation.components.OndaliraLogo(
                    size = 112.dp,
                    contentDescription = "Ondalira logo",
                  )
                }
              }
              Spacer(Modifier.height(20.dp))
              Text(
                "Ondalira",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                color = cs.onSurface,
                textAlign = TextAlign.Center,
              )
              Spacer(Modifier.height(8.dp))
              Text(
                "Cinema-grade video. Beautiful music.\nOne player, crafted in the open.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
              Spacer(Modifier.height(20.dp))
              AboutOrnament()
              Spacer(Modifier.height(20.dp))
              // Inset glass info strip: version / build / license at a glance.
              Row(
                Modifier
                  .fillMaxWidth()
                  .clip(AppShapeScale.large)
                  .background(OndaliraSurface.insetColor())
                  .border(
                    1.dp,
                    Brush.horizontalGradient(
                      listOf(
                        cs.primary.copy(alpha = 0.35f),
                        cs.outlineVariant.copy(alpha = 0.45f),
                        cs.tertiary.copy(alpha = 0.30f),
                      ),
                    ),
                    AppShapeScale.large,
                  )
                  .padding(horizontal = 8.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                AboutInfoColumn("VERSION", "v$versionName", Modifier.weight(1f)) {
                  SafeClipboard.copyPlainText(context, "Ondalira version", "Ondalira v$versionName")
                  Toast.makeText(context, "Version copied", Toast.LENGTH_SHORT).show()
                }
                AboutInfoDivider()
                AboutInfoColumn(
                  "BUILD",
                  buildType.replaceFirstChar { it.uppercase() },
                  Modifier.weight(1f),
                )
                AboutInfoDivider()
                AboutInfoColumn("LICENSE", "AGPL-3.0", Modifier.weight(1f))
              }
              Spacer(Modifier.height(18.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                AboutFeatureChip(Icons.RoundedFilled.Movie, "Video", palette[1])
                AboutFeatureChip(Icons.RoundedFilled.Audiotrack, "Music", palette[4])
                AboutFeatureChip(Icons.RoundedFilled.Subtitles, "Subtitles", palette[3])
                AboutFeatureChip(Icons.RoundedFilled.AutoAwesome, "Plugins", palette[5])
              }
            }
          }
        }

        // ── Developer ─────────────────────────────────────────────────────────
        // The showcase card of the whole app: centred portrait over a layered
        // gradient stage, verified name, handle, bio and twin calls to action,
        // then the organised link rows underneath.
        AboutSectionHeader("Developer", "The person behind Ondalira")
        AboutGroupCard(elevated = true, showcase = true) {
          Column(Modifier.fillMaxWidth()) {
            Box(
              Modifier
                .fillMaxWidth()
                .background(
                  Brush.linearGradient(
                    listOf(
                      cs.primary.copy(alpha = 0.24f),
                      cs.secondary.copy(alpha = 0.13f),
                      cs.tertiary.copy(alpha = 0.07f),
                      Color.Transparent,
                    ),
                  ),
                ),
            ) {
              Box(
                Modifier
                  .align(Alignment.TopEnd)
                  .offset(x = 58.dp, y = (-70).dp)
                  .size(184.dp)
                  .clip(CircleShape)
                  .background(cs.secondary.copy(alpha = 0.16f)),
              )
              Box(
                Modifier
                  .align(Alignment.BottomStart)
                  .offset(x = (-66).dp, y = 76.dp)
                  .size(172.dp)
                  .clip(CircleShape)
                  .background(cs.tertiary.copy(alpha = 0.13f)),
              )
              Box(
                Modifier
                  .align(Alignment.TopCenter)
                  .fillMaxWidth()
                  .height(1.dp)
                  .background(
                    Brush.horizontalGradient(
                      listOf(
                        Color.Transparent,
                        cs.onSurface.copy(alpha = 0.22f),
                        Color.Transparent,
                      ),
                    ),
                  ),
              )
              Column(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                AboutEyebrow("CREATOR  ·  LEAD DEVELOPER")
                Spacer(Modifier.height(20.dp))
                DeveloperAvatar(author = author, size = 126.dp) {
                  openLink(DEVELOPER_GITHUB_PROFILE_URL)
                }
                Spacer(Modifier.height(18.dp))
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                  Text(
                    author,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Icon(
                    Icons.RoundedFilled.Verified,
                    contentDescription = "Verified developer",
                    tint = cs.primary,
                    modifier = Modifier.size(25.dp),
                  )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                  "@$DEVELOPER_GITHUB_USERNAME",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.4.sp,
                  color = cs.primary,
                  modifier =
                    Modifier
                      .clip(AppShapeScale.full)
                      .clickable { openLink(DEVELOPER_GITHUB_PROFILE_URL) }
                      .padding(horizontal = 10.dp, vertical = 4.dp),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                  "Building Ondalira in the open — a fast,\nbeautiful player made for everyone.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = cs.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(22.dp))
                Row(
                  Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  AboutPrimaryButton(
                    "GitHub profile",
                    Icons.RoundedFilled.Code,
                    Modifier.weight(1.25f),
                  ) { openLink(DEVELOPER_GITHUB_PROFILE_URL) }
                  AboutSecondaryButton(
                    "Repository",
                    Icons.RoundedFilled.Star,
                    Modifier.weight(1f),
                  ) { openLink(githubRepoUrl) }
                }
              }
            }
            HorizontalDivider(
              color = cs.outlineVariant.copy(alpha = 0.35f),
            )
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
              AboutRow(
                icon = Icons.RoundedFilled.Code,
                accent = palette[2],
                title = "GitHub",
                subtitle = "Abhimanyuraj8252 / Ondalira · source, issues & releases",
              ) { openLink(githubRepoUrl) }
              AboutRowDivider()
              AboutRow(
                icon = Icons.RoundedFilled.Favorite,
                accent = palette[4],
                title = "Built in the open",
                subtitle = "Free and open source under AGPL-3.0-or-later",
              ) { panel = "Legal" }
            }
          }
        }

        // ── Legal ─────────────────────────────────────────────────────────────
        AboutSectionHeader("Legal", "Licenses, trademark & your privacy")
        AboutGroupCard {
          Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            AboutRow(
              icon = Icons.RoundedFilled.Security,
              accent = palette[5],
              title = "Legal",
              subtitle = "Trademark policy and source license",
            ) { panel = "Legal" }
            AboutRowDivider()
            AboutRow(
              icon = Icons.RoundedFilled.Lock,
              accent = palette[0],
              title = "Privacy policy",
              subtitle = "How your data is handled · read on GitHub",
            ) { openLink(privacyPolicyUrl) }
            AboutRowDivider()
            AboutRow(
              icon = Icons.RoundedFilled.MenuBook,
              accent = palette[3],
              title = "Libraries",
              subtitle = "Open-source components and their licenses",
            ) { backstack.navigateTo(LibrariesScreen) }
          }
        }

        // ── Updates ───────────────────────────────────────────────────────────
        if (BuildConfig.ENABLE_UPDATE_FEATURE && updateViewModel != null) {
          AboutSectionHeader(
            stringResource(R.string.pref_section_updates),
            "Stay on the latest Ondalira",
          )
          PreferenceCard {
            val isAutoUpdateEnabled by updateViewModel.isAutoUpdateEnabled.collectAsState()
            val isAutoInstallEnabled by updateViewModel.isAutoInstallEnabled.collectAsState()
            val usesCiUpdates by updateViewModel.usesCiUpdates.collectAsState()
            if (UpdateManager.supportsCiUpdates) {
              val updateState by updateViewModel.uiState.collectAsState()
              SwitchPreference(
                title = { Text(stringResource(R.string.update_use_ci_builds)) },
                summary = { Text(stringResource(R.string.update_use_ci_builds_summary)) },
                value = usesCiUpdates,
                onValueChange = updateViewModel::toggleCiUpdates,
                enabled = !updateState.isDownloading && !updateState.isInstalling && !updateState.awaitingApproval,
                modifier = Modifier.settingsSearchTarget(R.string.update_use_ci_builds),
              )
              if (!usesCiUpdates) {
                PreferenceDivider()
              }
            }
            if (!usesCiUpdates) {
              SwitchPreference(
                value = isAutoUpdateEnabled,
                onValueChange = updateViewModel::toggleAutoUpdate,
                title = { Text(stringResource(R.string.ui_auto_check_for_updates)) },
                summary = { Text(stringResource(R.string.ui_check_on_startup)) },
                modifier = Modifier.settingsSearchTarget(R.string.ui_auto_check_for_updates),
              )
            }
            if (!usesCiUpdates && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
              PreferenceDivider()
              SwitchPreference(
                value = isAutoInstallEnabled,
                onValueChange = updateViewModel::toggleAutoInstall,
                title = { Text(stringResource(R.string.update_auto_install)) },
                enabled = isAutoUpdateEnabled,
                modifier = Modifier.settingsSearchTarget(R.string.update_auto_install),
              )
            }
            PreferenceDivider()
            Box(
              Modifier.padding(
                horizontal = SettingsLayout.rowHorizontalPadding,
                vertical = 14.dp,
              ),
            ) {
              AboutPrimaryButton(
                stringResource(R.string.ui_check_for_updates_now),
                Icons.RoundedFilled.Update,
              ) { updateViewModel.checkForUpdate(manual = true) }
            }
          }
        }

        // ── Device ────────────────────────────────────────────────────────────
        AboutSectionHeader("Device", "This phone and its playback engine")
        AboutGroupCard {
          Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            AboutRow(
              icon = Icons.RoundedFilled.Smartphone,
              accent = palette[1],
              title = "Device info",
              subtitle = "Android, decoder and playback versions",
            ) { panel = "Device info" }
          }
        }
        Spacer(Modifier.height(12.dp))
        val systemStats = remember { collectSystemStats(context) }
        PreferenceCard {
          systemStats.forEachIndexed { index, (label, value) ->
            SystemStatRow(label = label, value = value)
            if (index < systemStats.lastIndex) PreferenceDivider()
          }
        }

        // ── Footer ────────────────────────────────────────────────────────────
        Spacer(Modifier.height(34.dp))
        Column(
          Modifier.fillMaxWidth().padding(horizontal = 24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AboutOrnament()
          Spacer(Modifier.height(6.dp))
          Box(
            Modifier
              .size(58.dp)
              .clip(CircleShape)
              .background(OndaliraSurface.softAccentPillColor(cs.primary))
              .border(1.dp, cs.primary.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            io.github.abhimanyuraj8252.ondalira.presentation.components.OndaliraLogo(size = 44.dp)
          }
          Text(
            "Ondalira v$versionName · Made by $author",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            color = cs.onSurface,
            textAlign = TextAlign.Center,
          )
          Text(
            "OPEN SOURCE  ·  AGPL-3.0-OR-LATER",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp,
            color = cs.onSurfaceVariant.copy(alpha = 0.80f),
            textAlign = TextAlign.Center,
          )
        }
      }
    }
  }
}

/** Bold section heading: gradient bar, strong title, quiet subtitle, fading rule. */
@Composable
private fun AboutSectionHeader(
  title: String,
  subtitle: String? = null,
) {
  val cs = MaterialTheme.colorScheme
  Row(
    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 32.dp, bottom = 13.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(13.dp),
  ) {
    Box(
      Modifier
        .width(5.dp)
        .height(42.dp)
        .clip(AppShapeScale.full)
        .background(
          Brush.verticalGradient(listOf(cs.primary, cs.secondary, cs.tertiary)),
        ),
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        title,
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.3).sp,
        color = cs.onSurface,
      )
      if (subtitle != null) {
        Text(
          subtitle,
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Medium,
          color = cs.onSurfaceVariant,
        )
      }
    }
    Box(
      Modifier
        .weight(1f)
        .height(1.dp)
        .background(
          Brush.horizontalGradient(
            listOf(cs.outlineVariant.copy(alpha = 0.55f), Color.Transparent),
          ),
        ),
    )
  }
}

/** Letterspaced eyebrow pill that crowns the hero and the developer stage. */
@Composable
private fun AboutEyebrow(label: String) {
  val cs = MaterialTheme.colorScheme
  Row(
    Modifier
      .clip(AppShapeScale.full)
      .background(OndaliraSurface.softAccentPillColor(cs.primary))
      .border(
        1.dp,
        Brush.horizontalGradient(
          listOf(cs.primary.copy(alpha = 0.55f), cs.secondary.copy(alpha = 0.40f)),
        ),
        AppShapeScale.full,
      )
      .padding(horizontal = 14.dp, vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box(
      Modifier
        .size(7.dp)
        .clip(CircleShape)
        .background(Brush.linearGradient(listOf(cs.primary, cs.secondary))),
    )
    Text(
      label,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.ExtraBold,
      letterSpacing = 1.6.sp,
      color = lerp(cs.primary, cs.onSurface, 0.25f),
      maxLines = 1,
    )
  }
}

/** Hairline — diamond — hairline ornament between identity and details. */
@Composable
private fun AboutOrnament() {
  val cs = MaterialTheme.colorScheme
  Row(
    Modifier.fillMaxWidth().padding(horizontal = 34.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      Modifier
        .weight(1f)
        .height(1.dp)
        .background(
          Brush.horizontalGradient(listOf(Color.Transparent, cs.primary.copy(alpha = 0.55f))),
        ),
    )
    Box(
      Modifier
        .size(7.dp)
        .clip(RoundedCornerShape(2.dp))
        .background(Brush.linearGradient(listOf(cs.primary, cs.secondary))),
    )
    Box(
      Modifier
        .weight(1f)
        .height(1.dp)
        .background(
          Brush.horizontalGradient(listOf(cs.secondary.copy(alpha = 0.55f), Color.Transparent)),
        ),
    )
  }
}

/** One cell of the hero info strip: tiny letterspaced label over a bold value. */
@Composable
private fun AboutInfoColumn(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
) {
  val cs = MaterialTheme.colorScheme
  Column(
    modifier
      .clip(AppShapeScale.medium)
      .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
      .padding(horizontal = 4.dp, vertical = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Text(
      label,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.ExtraBold,
      letterSpacing = 1.3.sp,
      color = cs.onSurfaceVariant,
      maxLines = 1,
    )
    Text(
      value,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.ExtraBold,
      color = cs.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun AboutInfoDivider() {
  Box(
    Modifier
      .width(1.dp)
      .height(38.dp)
      .background(
        Brush.verticalGradient(
          listOf(
            Color.Transparent,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.60f),
            Color.Transparent,
          ),
        ),
      ),
  )
}

/**
 * Grouped 24dp card on the shared surface tokens (solid or Liquid Glass).
 * [showcase] cards (hero-adjacent panels, the developer stage) get a gradient
 * rim and a deeper coloured shadow; every card carries a faint top-light wash
 * so the face reads as a material, not a flat fill, in all modes.
 */
@Composable
private fun AboutGroupCard(
  elevated: Boolean = false,
  showcase: Boolean = false,
  content: @Composable () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  val shape = AppShapeScale.largeIncreased
  Surface(
    modifier =
      Modifier
        .padding(horizontal = 16.dp)
        .fillMaxWidth()
        .shadow(
          elevation = if (showcase) 18.dp else 10.dp,
          shape = shape,
          clip = false,
          ambientColor = cs.primary.copy(alpha = if (showcase) 0.32f else 0.16f),
          spotColor = cs.primary.copy(alpha = if (showcase) 0.32f else 0.16f),
        )
        .ondaliraGlassSheen(shape),
    shape = shape,
    color = OndaliraSurface.cardColor(elevated = elevated),
    border =
      if (showcase) {
        BorderStroke(
          1.2.dp,
          Brush.horizontalGradient(
            listOf(
              cs.primary.copy(alpha = 0.65f),
              cs.secondary.copy(alpha = 0.45f),
              cs.tertiary.copy(alpha = 0.35f),
              cs.primary.copy(alpha = 0.50f),
            ),
          ),
        )
      } else {
        OndaliraSurface.cardBorder()
      },
  ) {
    Box(
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(
          Brush.verticalGradient(
            0f to cs.onSurface.copy(alpha = 0.045f),
            0.22f to Color.Transparent,
            1f to Color.Transparent,
          ),
        ),
    ) {
      content()
    }
  }
}

private const val DEVELOPER_GITHUB_USERNAME = "Abhimanyuraj8252"
private const val DEVELOPER_GITHUB_PROFILE_URL = "https://github.com/$DEVELOPER_GITHUB_USERNAME"

/**
 * GitHub serves the account's current profile picture at this stable URL and
 * redirects it to the avatar CDN, so the About photo follows the GitHub
 * profile automatically — changing the picture on GitHub is all it takes,
 * no app update needed. `size=256` asks GitHub for a small rendition.
 */
private const val DEVELOPER_AVATAR_URL =
  "https://github.com/$DEVELOPER_GITHUB_USERNAME.png?size=256"

/** How long a downloaded avatar is trusted before GitHub is asked again. */
private const val DEVELOPER_AVATAR_REFRESH_MS = 24L * 60 * 60 * 1000

private const val DEVELOPER_AVATAR_CACHE_FILE = "developer_avatar.img"
private const val DEVELOPER_AVATAR_PREFS = "about_developer_avatar"
private const val DEVELOPER_AVATAR_ETAG_KEY = "etag"

/** Sanity cap so a broken/hostile response can never fill the cache. */
private const val DEVELOPER_AVATAR_MAX_BYTES = 2 * 1024 * 1024

/**
 * The bundled fallback photo, stored as a base64 *text* asset instead of a
 * binary drawable: the repository is pushed through a text-only snapshot, so
 * a binary `developer_photo.jpg` would never reach GitHub and CI would break
 * on the missing resource. Decoding this asset keeps the exact same photo
 * available offline with no manual upload. To change the photo, replace this
 * file with `base64 -w 76` output of the new JPEG.
 */
private const val DEVELOPER_PHOTO_ASSET = "developer_photo.jpg.b64"

/**
 * Process-wide cache of the decoded bundled photo, so the base64 + JPEG
 * decode happens at most once per process however often About is opened.
 * The bitmap is down-sampled to ~512px (see [decodeAvatarBytes]), so holding
 * it for the process lifetime costs well under a megabyte.
 */
@Volatile private var bundledDeveloperPhotoCache: Bitmap? = null

/**
 * The developer's photo in a premium gradient ring with a small GitHub badge.
 *
 * The bundled photo (decoded from [DEVELOPER_PHOTO_ASSET]) shows as soon as
 * its one-time decode finishes — instantly on later visits, from
 * [bundledDeveloperPhotoCache] — and stays as the offline/failure fallback;
 * the live GitHub avatar crossfades in over it once [loadDeveloperAvatar]
 * returns (from disk cache, or freshly synced). Tapping opens the GitHub
 * profile.
 */
@Composable
private fun DeveloperAvatar(
  author: String,
  size: Dp = 76.dp,
  onClick: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  val context = LocalContext.current
  // Seed from the process cache so repeat visits show the photo instantly,
  // with no decode on the composition thread.
  var bundledPhoto by remember { mutableStateOf(bundledDeveloperPhotoCache) }
  var syncedAvatar by remember { mutableStateOf<Bitmap?>(null) }
  LaunchedEffect(Unit) {
    if (bundledPhoto == null) bundledPhoto = loadBundledDeveloperPhoto(context)
  }
  LaunchedEffect(Unit) { syncedAvatar = loadDeveloperAvatar(context) }

  val badgeSize = if (size > 100.dp) 37.dp else 24.dp
  Box(Modifier.size(size)) {
    Box(
      Modifier
        .fillMaxSize()
        .shadow(
          elevation = 20.dp,
          shape = CircleShape,
          clip = false,
          ambientColor = cs.primary.copy(alpha = 0.52f),
          spotColor = cs.primary.copy(alpha = 0.52f),
        )
        .clip(CircleShape)
        .background(
          Brush.sweepGradient(
            listOf(cs.primary, cs.secondary, cs.tertiary, cs.primary),
          ),
        )
        .clickable(onClick = onClick)
        .padding(if (size > 100.dp) 4.dp else 3.dp),
    ) {
      Box(
        Modifier
          .fillMaxSize()
          .clip(CircleShape)
          .background(OndaliraSurface.cardColor(elevated = true))
          .padding(2.5.dp),
      ) {
        // Synced GitHub avatar wins; the bundled photo is the fallback
        // until it arrives, and whenever sync is offline/failing.
        Crossfade(
          targetState = syncedAvatar ?: bundledPhoto,
          animationSpec = tween(durationMillis = 450),
          label = "developerAvatar",
        ) { avatar ->
          if (avatar != null) {
            Image(
              bitmap = avatar.asImageBitmap(),
              contentDescription = "$author photo",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
          } else {
            // Only while the bundled photo's first decode is still running
            // (or if it ever failed): keep the ring's inner surface.
            Box(
              Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(OndaliraSurface.cardColor(elevated = true)),
            )
          }
        }
      }
    }
    // GitHub badge: signals the photo is synced from the GitHub profile.
    Box(
      Modifier
        .align(Alignment.BottomEnd)
        .size(badgeSize)
        .shadow(elevation = 6.dp, shape = CircleShape, clip = false)
        .clip(CircleShape)
        .background(OndaliraSurface.cardColor(elevated = true))
        .border(1.dp, cs.primary.copy(alpha = 0.40f), CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Image(
        painter = painterResource(R.drawable.ic_github),
        contentDescription = null,
        colorFilter = ColorFilter.tint(cs.onSurface),
        modifier = Modifier.size(if (size > 100.dp) 21.dp else 14.dp),
      )
    }
  }
}

/**
 * Decodes the bundled fallback photo from [DEVELOPER_PHOTO_ASSET] off the
 * main thread, at most once per process (see [bundledDeveloperPhotoCache]).
 * The JPEG is down-sampled to ~512px by [decodeAvatarBytes] — the avatar is
 * shown at 126dp at most, so a larger bitmap would only waste memory on
 * low-end devices. Returns null only if the asset is missing/corrupt, in
 * which case the ring simply stays empty until the GitHub sync lands.
 */
private suspend fun loadBundledDeveloperPhoto(context: Context): Bitmap? {
  bundledDeveloperPhotoCache?.let {
    return it
  }
  return withContext(Dispatchers.IO) {
    // Re-check inside IO: a concurrent About visit may have filled it.
    bundledDeveloperPhotoCache?.let {
      return@withContext it
    }
    try {
      val encoded =
        context.assets.open(DEVELOPER_PHOTO_ASSET).bufferedReader().use { it.readText() }
      val bytes = Base64.decode(encoded, Base64.DEFAULT)
      decodeAvatarBytes(bytes)?.also { bundledDeveloperPhotoCache = it }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      null
    }
  }
}

/**
 * Returns the developer's current GitHub avatar, or null to keep the bundled
 * photo. Cache policy, so the picture is neither re-downloaded on every visit
 * nor stuck stale after a profile change:
 *
 * 1. A cached copy younger than [DEVELOPER_AVATAR_REFRESH_MS] (24h) is shown
 *    with no network request at all.
 * 2. An older copy is revalidated with `If-None-Match`: GitHub answers 304
 *    when the picture is unchanged (a few hundred bytes, cache clock resets),
 *    or 200 with the new picture, which replaces the cache atomically.
 * 3. Offline / any failure keeps showing the cached copy if one exists,
 *    otherwise the bundled photo; the cache clock is only advanced on a
 *    successful check, so the next About visit retries the sync.
 */
private suspend fun loadDeveloperAvatar(context: Context): Bitmap? =
  withContext(Dispatchers.IO) {
    val cacheFile = File(context.cacheDir, DEVELOPER_AVATAR_CACHE_FILE)
    val cached = if (cacheFile.isFile) decodeAvatarFile(cacheFile) else null
    if (cached != null &&
      System.currentTimeMillis() - cacheFile.lastModified() < DEVELOPER_AVATAR_REFRESH_MS
    ) {
      return@withContext cached
    }

    val prefs = context.getSharedPreferences(DEVELOPER_AVATAR_PREFS, Context.MODE_PRIVATE)
    var connection: HttpURLConnection? = null
    try {
      connection =
        (URL(DEVELOPER_AVATAR_URL).openConnection() as HttpURLConnection).apply {
          connectTimeout = 8_000
          readTimeout = 8_000
          setRequestProperty("User-Agent", "Ondalira-About")
          if (cached != null) {
            prefs.getString(DEVELOPER_AVATAR_ETAG_KEY, null)?.let {
              setRequestProperty("If-None-Match", it)
            }
          }
        }
      when (connection.responseCode) {
        HttpURLConnection.HTTP_NOT_MODIFIED -> {
          cacheFile.setLastModified(System.currentTimeMillis())
          cached
        }
        HttpURLConnection.HTTP_OK -> {
          val bytes = connection.inputStream.use { it.readBytes() }
          val bitmap = if (bytes.size in 1..DEVELOPER_AVATAR_MAX_BYTES) {
            decodeAvatarBytes(bytes)
          } else {
            null
          }
          if (bitmap == null) {
            cached
          } else {
            // Write beside the cache and rename, so an interrupted download
            // can never leave a half-written picture behind.
            val tempFile = File(context.cacheDir, "$DEVELOPER_AVATAR_CACHE_FILE.tmp")
            tempFile.writeBytes(bytes)
            if (!tempFile.renameTo(cacheFile)) {
              tempFile.copyTo(cacheFile, overwrite = true)
              tempFile.delete()
            }
            cacheFile.setLastModified(System.currentTimeMillis())
            prefs.edit()
              .putString(DEVELOPER_AVATAR_ETAG_KEY, connection.getHeaderField("ETag"))
              .apply()
            bitmap
          }
        }
        else -> cached
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      cached
    } finally {
      connection?.disconnect()
    }
  }

/** Decodes [file] down-sampled to at most ~512px, or null if unreadable. */
private fun decodeAvatarFile(file: File): Bitmap? =
  try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    BitmapFactory.decodeFile(
      file.absolutePath,
      BitmapFactory.Options().apply { inSampleSize = avatarSampleSize(bounds) },
    )
  } catch (_: Exception) {
    null
  }

/** Decodes [bytes] down-sampled to at most ~512px, or null if not an image. */
private fun decodeAvatarBytes(bytes: ByteArray): Bitmap? =
  try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
      null
    } else {
      BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply { inSampleSize = avatarSampleSize(bounds) },
      )
    }
  } catch (_: Exception) {
    null
  }

private fun avatarSampleSize(bounds: BitmapFactory.Options): Int {
  var sampleSize = 1
  while (maxOf(bounds.outWidth, bounds.outHeight) / (sampleSize * 2) >= 512) {
    sampleSize *= 2
  }
  return sampleSize
}

@Composable
private fun AboutIconChip(
  icon: AppIcon,
  accent: Color,
) {
  val cs = MaterialTheme.colorScheme
  val shape = RoundedCornerShape(16.dp)
  Box(
    Modifier
      .size(50.dp)
      .shadow(
        elevation = 7.dp,
        shape = shape,
        clip = false,
        ambientColor = accent.copy(alpha = 0.35f),
        spotColor = accent.copy(alpha = 0.35f),
      )
      .clip(shape)
      .background(
        Brush.linearGradient(
          listOf(
            OndaliraSurface.softAccentPillColor(accent),
            accent.copy(alpha = 0.24f),
          ),
        ),
      )
      .border(
        1.dp,
        Brush.linearGradient(
          listOf(accent.copy(alpha = 0.55f), accent.copy(alpha = 0.22f)),
        ),
        shape,
      ),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      icon,
      contentDescription = null,
      tint = lerp(accent, cs.onSurface, 0.16f),
      modifier = Modifier.size(24.dp),
    )
  }
}

/** One organized row: gradient icon chip, bold title, quiet subtitle, chevron. */
@Composable
private fun AboutRow(
  icon: AppIcon,
  accent: Color,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(20.dp),
    color = Color.Transparent,
    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
  ) {
    Row(
      Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(15.dp),
    ) {
      AboutIconChip(icon, accent)
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = cs.onSurface,
        )
        Text(
          subtitle,
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Medium,
          color = cs.onSurfaceVariant,
        )
      }
      Box(
        Modifier
          .size(34.dp)
          .clip(CircleShape)
          .background(OndaliraSurface.softAccentPillColor(accent))
          .border(1.dp, accent.copy(alpha = 0.30f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          Icons.RoundedFilled.ChevronRight,
          contentDescription = null,
          tint = lerp(accent, cs.onSurface, 0.25f),
          modifier = Modifier.size(19.dp),
        )
      }
    }
  }
}

@Composable
private fun AboutRowDivider() {
  HorizontalDivider(
    modifier = Modifier.padding(start = 89.dp, end = 18.dp),
    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
  )
}

/** Feature chip: tinted gradient face, coloured icon, bold label. */
@Composable
private fun AboutFeatureChip(
  icon: AppIcon,
  label: String,
  accent: Color,
) {
  val cs = MaterialTheme.colorScheme
  Row(
    Modifier
      .shadow(
        elevation = 5.dp,
        shape = AppShapeScale.full,
        clip = false,
        ambientColor = accent.copy(alpha = 0.28f),
        spotColor = accent.copy(alpha = 0.28f),
      )
      .clip(AppShapeScale.full)
      .background(
        Brush.linearGradient(
          listOf(OndaliraSurface.softAccentPillColor(accent), accent.copy(alpha = 0.16f)),
        ),
      )
      .border(
        1.dp,
        Brush.horizontalGradient(
          listOf(accent.copy(alpha = 0.50f), accent.copy(alpha = 0.24f)),
        ),
        AppShapeScale.full,
      )
      .padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(7.dp),
  ) {
    Icon(
      icon,
      contentDescription = null,
      tint = lerp(accent, cs.onSurface, 0.15f),
      modifier = Modifier.size(17.dp),
    )
    Text(
      label,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.ExtraBold,
      color = cs.onSurface,
    )
  }
}

/** Full-width gradient pill primary action, matching the reference boards' CTA. */
@Composable
private fun AboutPrimaryButton(
  label: String,
  icon: AppIcon,
  modifier: Modifier = Modifier.fillMaxWidth(),
  onClick: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  Surface(
    onClick = onClick,
    shape = AppShapeScale.full,
    color = Color.Transparent,
    modifier =
      modifier
        .height(56.dp)
        .shadow(
          elevation = 14.dp,
          shape = AppShapeScale.full,
          clip = false,
          ambientColor = cs.primary.copy(alpha = 0.48f),
          spotColor = cs.primary.copy(alpha = 0.48f),
        ),
  ) {
    Row(
      Modifier
        .fillMaxSize()
        .clip(AppShapeScale.full)
        .background(
          Brush.horizontalGradient(
            listOf(cs.primary, lerp(cs.primary, cs.secondary, 0.55f), cs.secondary),
          ),
        )
        .border(
          1.dp,
          Brush.verticalGradient(
            listOf(cs.onPrimary.copy(alpha = 0.35f), Color.Transparent),
          ),
          AppShapeScale.full,
        )
        .padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(icon, contentDescription = null, tint = cs.onPrimary, modifier = Modifier.size(20.dp))
      Spacer(Modifier.width(9.dp))
      Text(
        label,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.2.sp,
        color = cs.onPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/** Outlined glass companion to [AboutPrimaryButton] for paired actions. */
@Composable
private fun AboutSecondaryButton(
  label: String,
  icon: AppIcon,
  modifier: Modifier = Modifier.fillMaxWidth(),
  onClick: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  Surface(
    onClick = onClick,
    shape = AppShapeScale.full,
    color = OndaliraSurface.insetColor(),
    border =
      BorderStroke(
        1.2.dp,
        Brush.horizontalGradient(
          listOf(cs.primary.copy(alpha = 0.60f), cs.secondary.copy(alpha = 0.40f)),
        ),
      ),
    modifier = modifier.height(56.dp).ondaliraGlassSheen(AppShapeScale.full),
  ) {
    Row(
      Modifier.fillMaxSize().padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(20.dp))
      Spacer(Modifier.width(9.dp))
      Text(
        label,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.2.sp,
        color = cs.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun SystemStatRow(
  label: String,
  value: String,
) {
  val cs = MaterialTheme.colorScheme
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 14.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label.uppercase(),
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.ExtraBold,
      letterSpacing = 0.9.sp,
      color = cs.onSurfaceVariant,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Bold,
      color = cs.onSurface,
      textAlign = TextAlign.End,
      modifier = Modifier.weight(1.3f),
    )
  }
}

private fun collectSystemStats(context: Context): List<Pair<String, String>> {
  val pm = context.packageManager
  val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

  // RAM
  val memInfo = ActivityManager.MemoryInfo()
  am.getMemoryInfo(memInfo)
  val totalRamMb = memInfo.totalMem / (1024 * 1024)
  val ramStr = if (totalRamMb >= 1024) "${"%.1f".format(totalRamMb / 1024f)} GB" else "$totalRamMb MB"

  // GLES version
  val configInfo = am.deviceConfigurationInfo
  val glesVersion =
    if (configInfo.reqGlEsVersion != android.content.pm.ConfigurationInfo.GL_ES_VERSION_UNDEFINED) {
      configInfo.glEsVersion
    } else {
      "Unknown"
    }

  // Vulkan
  val vulkanStr =
    when {
      pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL, 1) -> {
        // Try to get Vulkan version from system features
        val features = pm.systemAvailableFeatures
        val vulkanVersionFeature =
          features.firstOrNull {
            it.name?.startsWith("android.hardware.vulkan.version") == true
          }
        if (vulkanVersionFeature != null && Build.VERSION.SDK_INT >= 26) {
          val ver = vulkanVersionFeature.version
          val major = (ver shr 22) and 0x3FF
          val minor = (ver shr 12) and 0x3FF
          "Vulkan $major.$minor (Level 1)"
        } else {
          "Vulkan 1.1+ (Level 1)"
        }
      }
      pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL, 0) -> "Vulkan 1.0 (Level 0)"
      pm.hasSystemFeature("android.hardware.vulkan.compute") -> "Vulkan (compute)"
      else -> "Not supported"
    }

  // CPU ABIs
  val abis = Build.SUPPORTED_ABIS.take(2).joinToString(", ")

  // CPU cores
  val cores = Runtime.getRuntime().availableProcessors()

  return listOf(
    "Manufacturer" to Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
    "Device" to "${Build.MODEL} (${Build.DEVICE})",
    "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
    "CPU ABI" to abis,
    "CPU Cores" to "$cores cores",
    "RAM" to ramStr,
    "OpenGL ES" to glesVersion,
    "mpv Renderer Build" to
      if (BuildConfig.MPV_SUPPORTS_VULKAN) {
        "OpenGL + Vulkan"
      } else {
        "OpenGL only (non-Vulkan)"
      },
    "Vulkan" to vulkanStr,
    "GPU Renderer" to (Build.HARDWARE.ifBlank { "Unknown" }),
    "Board" to Build.BOARD,
    "Kernel" to System.getProperty("os.version", "Unknown"),
  )
}

internal data class OpenSourceLibrary(
  val name: String,
  val artifact: String,
  @StringRes val descriptionRes: Int,
  val license: String,
  val url: String,
)

internal val OPEN_SOURCE_LIBRARIES =
  listOf(
    OpenSourceLibrary(
      name = "Jetpack Compose",
      artifact = "androidx.compose",
      descriptionRes = R.string.oss_jetpack_compose_description,
      license = "Apache-2.0",
      url = "https://developer.android.com/jetpack/compose",
    ),
    OpenSourceLibrary(
      name = "AndroidX Activity",
      artifact = "androidx.activity:activity-compose",
      descriptionRes = R.string.oss_androidx_activity_description,
      license = "Apache-2.0",
      url = "https://developer.android.com/jetpack/androidx/releases/activity",
    ),
    OpenSourceLibrary(
      name = "Material 3",
      artifact = "androidx.compose.material3:material3",
      descriptionRes = R.string.oss_material_3_description,
      license = "Apache-2.0",
      url = "https://developer.android.com/jetpack/androidx/releases/compose-material3",
    ),
    OpenSourceLibrary(
      name = "Kmp-Vibrate",
      artifact = "io.github.jmseb3:vibrate",
      descriptionRes = R.string.oss_kmp_vibrate_description,
      license = "Apache-2.0",
      url = "https://github.com/jmseb3/Kmp-Vibrate",
    ),
    OpenSourceLibrary(
      name = "Navigation 3",
      artifact = "androidx.navigation3:navigation3-runtime",
      descriptionRes = R.string.oss_navigation_3_description,
      license = "Apache-2.0",
      url = "https://developer.android.com/jetpack/androidx/releases/navigation3",
    ),
    OpenSourceLibrary(
      name = "Koin",
      artifact = "io.insert-koin",
      descriptionRes = R.string.oss_koin_description,
      license = "Apache-2.0",
      url = "https://insert-koin.io/",
    ),
    OpenSourceLibrary(
      name = "Room",
      artifact = "androidx.room",
      descriptionRes = R.string.oss_room_description,
      license = "Apache-2.0",
      url = "https://developer.android.com/jetpack/androidx/releases/room",
    ),
    OpenSourceLibrary(
      name = "OkHttp",
      artifact = "com.squareup.okhttp3:okhttp",
      descriptionRes = R.string.oss_okhttp_description,
      license = "Apache-2.0",
      url = "https://square.github.io/okhttp/",
    ),
    OpenSourceLibrary(
      name = "kotlinx.serialization",
      artifact = "org.jetbrains.kotlinx:kotlinx-serialization-json",
      descriptionRes = R.string.oss_kotlinx_serialization_description,
      license = "Apache-2.0",
      url = "https://github.com/Kotlin/kotlinx.serialization",
    ),
    OpenSourceLibrary(
      name = "Accompanist Permissions",
      artifact = "com.google.accompanist:accompanist-permissions",
      descriptionRes = R.string.oss_accompanist_permissions_description,
      license = "Apache-2.0",
      url = "https://github.com/google/accompanist",
    ),
    OpenSourceLibrary(
      name = "MediaInfo Android",
      artifact = "io.github.marlboro-advance:mediainfo-android",
      descriptionRes = R.string.oss_mediainfo_android_description,
      license = "BSD-2-Clause",
      url = "https://github.com/marlboro-advance/mediainfoAndroid",
    ),
    OpenSourceLibrary(
      name = "SMBJ",
      artifact = "com.hierynomus:smbj",
      descriptionRes = R.string.oss_smbj_description,
      license = "Apache-2.0",
      url = "https://github.com/hierynomus/smbj",
    ),
    OpenSourceLibrary(
      name = "Commons Net",
      artifact = "commons-net:commons-net",
      descriptionRes = R.string.oss_commons_net_description,
      license = "Apache-2.0",
      url = "https://commons.apache.org/proper/commons-net/",
    ),
    OpenSourceLibrary(
      name = "Sardine Android",
      artifact = "com.github.thegrizzlylabs:sardine-android",
      descriptionRes = R.string.oss_sardine_android_description,
      license = "Apache-2.0",
      url = "https://github.com/thegrizzlylabs/sardine-android",
    ),
    OpenSourceLibrary(
      name = "NanoHTTPD",
      artifact = "org.nanohttpd:nanohttpd",
      descriptionRes = R.string.oss_nanohttpd_description,
      license = "BSD-3-Clause",
      url = "https://github.com/NanoHttpd/nanohttpd",
    ),
    OpenSourceLibrary(
      name = "FSAF",
      artifact = "com.github.K1rakishou:Fuck-Storage-Access-Framework",
      descriptionRes = R.string.oss_fsaf_description,
      license = "Apache-2.0",
      url = "https://github.com/K1rakishou/Fuck-Storage-Access-Framework",
    ),
    OpenSourceLibrary(
      name = "TrueType Parser",
      artifact = "io.github.yubyf:truetypeparser-light",
      descriptionRes = R.string.oss_truetype_parser_description,
      license = "Apache-2.0",
      url = "https://github.com/yubyf/truetypeparser",
    ),
    OpenSourceLibrary(
      name = "Compose Preference",
      artifact = "me.zhanghai.compose.preference:preference",
      descriptionRes = R.string.oss_compose_preference_description,
      license = "Apache-2.0",
      url = "https://github.com/zhanghai/ComposePreference",
    ),
    OpenSourceLibrary(
      name = "Reorderable",
      artifact = "sh.calvin.reorderable:reorderable",
      descriptionRes = R.string.oss_reorderable_description,
      license = "Apache-2.0",
      url = "https://github.com/Calvin-LL/Reorderable",
    ),
    OpenSourceLibrary(
      name = "Seeker",
      artifact = "com.github.abdallahmehiz:seeker",
      descriptionRes = R.string.oss_seeker_description,
      license = "Apache-2.0",
      url = "https://github.com/abdallahmehiz/seeker",
    ),
    OpenSourceLibrary(
      name = "Sora Editor",
      artifact = "io.github.rosemoe:editor",
      descriptionRes = R.string.oss_sora_editor_description,
      license = "LGPL-2.1",
      url = "https://github.com/Rosemoe/sora-editor",
    ),
    OpenSourceLibrary(
      name = "Media3",
      artifact = "androidx.media3",
      descriptionRes = R.string.oss_media3_description,
      license = "Apache-2.0",
      url = "https://developer.android.com/jetpack/androidx/releases/media3",
    ),
    OpenSourceLibrary(
      name = "Jsoup",
      artifact = "org.jsoup:jsoup",
      descriptionRes = R.string.oss_jsoup_description,
      license = "MIT",
      url = "https://jsoup.org/",
    ),
    OpenSourceLibrary(
      name = "AndroidX Core KTX",
      artifact = "androidx.core:core-ktx",
      descriptionRes = R.string.oss_androidx_core_ktx_description,
      license = "Apache-2.0",
      url = "https://developer.android.com/jetpack/androidx/releases/core",
    ),
    OpenSourceLibrary(
      name = "AndroidX Appcompat",
      artifact = "androidx.appcompat:appcompat",
      descriptionRes = R.string.oss_androidx_appcompat_description,
      license = "Apache-2.0",
      url = "https://developer.android.com/jetpack/androidx/releases/appcompat",
    ),
    OpenSourceLibrary(
      name = "AndroidX ConstraintLayout",
      artifact = "androidx.constraintlayout:constraintlayout",
      descriptionRes = R.string.oss_androidx_constraintlayout_description,
      license = "Apache-2.0",
      url = "https://developer.android.com/jetpack/androidx/releases/constraintlayout",
    ),
    OpenSourceLibrary(
      name = "AndroidX DocumentFile",
      artifact = "androidx.documentfile:documentfile",
      descriptionRes = R.string.oss_androidx_documentfile_description,
      license = "Apache-2.0",
      url = "https://developer.android.com/jetpack/androidx/releases/documentfile",
    ),
    OpenSourceLibrary(
      name = "AndroidX Media",
      artifact = "androidx.media:media",
      descriptionRes = R.string.oss_androidx_media_description,
      license = "Apache-2.0",
      url = "https://developer.android.com/jetpack/androidx/releases/media",
    ),
    OpenSourceLibrary(
      name = "AndroidX Palette",
      artifact = "androidx.palette:palette-ktx",
      descriptionRes = R.string.oss_androidx_palette_description,
      license = "Apache-2.0",
      url = "https://developer.android.com/jetpack/androidx/releases/palette",
    ),
    OpenSourceLibrary(
      name = "Google Material",
      artifact = "com.google.android.material:material",
      descriptionRes = R.string.oss_google_material_description,
      license = "Apache-2.0",
      url = "https://material.io/develop/android",
    ),
    OpenSourceLibrary(
      name = "Google Cast",
      artifact = "com.google.android.gms:play-services-cast-framework",
      descriptionRes = R.string.oss_google_cast_description,
      license = "Apache-2.0",
      url = "https://developers.google.com/cast",
    ),
    OpenSourceLibrary(
      name = "Material Symbols",
      artifact = "com.composables:icons-material-symbols",
      descriptionRes = R.string.oss_material_symbols_description,
      license = "Apache-2.0",
      url = "https://github.com/compose-icons/compose-icons",
    ),
    OpenSourceLibrary(
      name = "Kotlinx Immutable Collections",
      artifact = "org.jetbrains.kotlinx:kotlinx-collections-immutable",
      descriptionRes = R.string.oss_kotlinx_immutable_collections_description,
      license = "Apache-2.0",
      url = "https://github.com/Kotlin/kotlinx.collections.immutable",
    ),
    OpenSourceLibrary(
      name = "Curl Android",
      artifact = "io.github.vvb2060.ndk:curl",
      descriptionRes = R.string.oss_curl_android_description,
      license = "curl",
      url = "https://github.com/vvb2060/curl-android",
    ),
    OpenSourceLibrary(
      name = "Desugar JDK Libs",
      artifact = "com.android.tools:desugar_jdk_libs",
      descriptionRes = R.string.oss_desugar_jdk_libs_description,
      license = "Apache-2.0",
      url = "https://github.com/google/desugar_jdk_libs",
    ),
    OpenSourceLibrary(
      name = "AndroidX Biometric",
      artifact = "androidx.biometric:biometric",
      descriptionRes = R.string.oss_androidx_biometric_description,
      license = "Apache-2.0",
      url = "https://developer.android.com/jetpack/androidx/releases/biometric",
    ),
    OpenSourceLibrary(
      name = "JSch",
      artifact = "com.github.mwiede:jsch",
      descriptionRes = R.string.oss_jsch_description,
      license = "BSD-3-Clause",
      url = "https://github.com/mwiede/jsch",
    ),
    OpenSourceLibrary(
      name = "libarchive-android",
      artifact = "me.zhanghai.android.libarchive:library",
      descriptionRes = R.string.oss_libarchive_android_description,
      license = "Apache-2.0",
      url = "https://github.com/zhanghai/libarchive-android",
    ),
    OpenSourceLibrary(
      name = "libtorrent4j",
      artifact = "org.libtorrent4j:libtorrent4j",
      descriptionRes = R.string.oss_libtorrent4j_description,
      license = "MIT",
      url = "https://github.com/aldenml/libtorrent4j",
    ),
    OpenSourceLibrary(
      name = "Multiplatform Markdown Renderer",
      artifact = "com.mikepenz:multiplatform-markdown-renderer-m3",
      descriptionRes = R.string.oss_markdown_renderer_description,
      license = "Apache-2.0",
      url = "https://github.com/mikepenz/multiplatform-markdown-renderer",
    ),
    OpenSourceLibrary(
      name = "mpv",
      artifact = "libmpv",
      descriptionRes = R.string.oss_mpv_description,
      license = "GPL-2.0-or-later / LGPL-2.1-or-later",
      url = "https://github.com/mpv-player/mpv",
    ),
    OpenSourceLibrary(
      name = "mpvlib Android",
      artifact = "app.gyrolet.mpvlib: mpvlib / mpvlib-no-vulkan / mpvlib-fongmi",
      descriptionRes = R.string.oss_mpvlib_android_description,
      license = "MIT",
      url = "https://github.com/Riteshp2001/mpvlibAndroid",
    ),
    OpenSourceLibrary(
      name = "FFmpeg",
      artifact = "libavcodec / libavformat / libavutil (via libmpv)",
      descriptionRes = R.string.oss_ffmpeg_description,
      license = "LGPL-2.1-or-later / GPL-2.0-or-later",
      url = "https://ffmpeg.org/",
    ),
    OpenSourceLibrary(
      name = "libplacebo",
      artifact = "libplacebo (via libmpv)",
      descriptionRes = R.string.oss_libplacebo_description,
      license = "LGPL-2.1-or-later",
      url = "https://code.videolan.org/videolan/libplacebo",
    ),
    OpenSourceLibrary(
      name = "QuickJS-NG",
      artifact = "app/src/main/cpp/third_party/quickjs",
      descriptionRes = R.string.oss_quickjs_ng_description,
      license = "MIT",
      url = "https://github.com/quickjs-ng/quickjs",
    ),
    OpenSourceLibrary(
      name = "Haze",
      artifact = "dev.chrisbanes.haze:haze-blur",
      descriptionRes = R.string.oss_haze_description,
      license = "Apache-2.0",
      url = "https://github.com/chrisbanes/haze",
    ),
    OpenSourceLibrary(
      name = "Backdrop",
      artifact = "io.github.kyant0:backdrop",
      descriptionRes = R.string.oss_backdrop_description,
      license = "Apache-2.0",
      url = "https://github.com/Kyant0/AndroidLiquidGlass",
    ),
    OpenSourceLibrary(
      name = "Telephoto",
      artifact = "me.saket.telephoto:zoomable",
      descriptionRes = R.string.oss_telephoto_description,
      license = "Apache-2.0",
      url = "https://github.com/saket/telephoto",
    ),
    OpenSourceLibrary(
      name = "AndroidX Lifecycle",
      artifact = "androidx.lifecycle:lifecycle-runtime-compose",
      descriptionRes = R.string.oss_androidx_lifecycle_description,
      license = "Apache-2.0",
      url = "https://developer.android.com/jetpack/androidx/releases/lifecycle",
    ),
    OpenSourceLibrary(
      name = "Python",
      artifact = "libpython / python313.zip",
      descriptionRes = R.string.oss_python_description,
      license = "PSF-2.0",
      url = "https://www.python.org/",
    ),
    OpenSourceLibrary(
      name = "yt-dlp",
      artifact = "yt-dlp",
      descriptionRes = R.string.oss_ytdlp_description,
      license = "Unlicense",
      url = "https://github.com/yt-dlp/yt-dlp",
    ),
    OpenSourceLibrary(
      name = "Anime4K",
      artifact = "Anime4K GLSL shaders",
      descriptionRes = R.string.oss_anime4k_description,
      license = "MIT",
      url = "https://github.com/bloc97/Anime4K",
    ),
    OpenSourceLibrary(
      name = "HDR Toys",
      artifact = "hdr-toys GLSL shaders",
      descriptionRes = R.string.oss_hdr_toys_description,
      license = "MIT",
      url = "https://github.com/natural-harmonia-gropius/hdr-toys",
    ),
  ).filter { library ->
    when (library.name) {
      "libtorrent4j" -> BuildConfig.ENABLE_TORRENT
      "Python", "yt-dlp" -> BuildConfig.ENABLE_YTDLP
      else -> true
    }
  }.sortedBy { library -> library.name.lowercase(Locale.ROOT) }
