/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:Suppress("DEPRECATION")

package io.github.abhimanyuraj8252.ondalira.ui.browser.states

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import io.github.abhimanyuraj8252.ondalira.BuildConfig
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.download.DownloadLocations
import io.github.abhimanyuraj8252.ondalira.preferences.AdvancedPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.BrowserPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.FoldersPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.SettingsManager
import io.github.abhimanyuraj8252.ondalira.preferences.SubtitlesPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.rememberTvInitialFocusRequester
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusHighlight
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvInitialFocus
import io.github.abhimanyuraj8252.ondalira.ui.player.visualizer.MpvPcmCapture
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.theme.expressiveDisplayFontForText
import io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraGlassSheen
import io.github.abhimanyuraj8252.ondalira.utils.device.DeviceFormFactor
import io.github.abhimanyuraj8252.ondalira.utils.media.findChildIgnoreCase
import io.github.abhimanyuraj8252.ondalira.utils.permission.PermissionRecovery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog as AlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton as TextButton
import io.github.abhimanyuraj8252.ondalira.ui.utils.NavigationBackHandler as BackHandler

private fun checkFilePermission(context: Context): Boolean = PermissionRecovery.isStorageGranted(context)

private fun checkNotificationPermission(context: Context): Boolean = PermissionRecovery.isNotificationGranted(context)

private fun checkAudioPermission(context: Context): Boolean = PermissionRecovery.isAudioGranted(context)

private fun openStoragePermissionSettings(context: Context): Boolean =
  PermissionRecovery.openAllFilesAccessSettings(context)

private fun openAppDetailsSettings(context: Context) {
  val intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
      data = Uri.parse("package:${context.packageName}")
    }
  val _ = runCatching { context.startActivity(intent) }
}

private fun openNotificationSettings(context: Context) {
  val intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
      putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
  if (runCatching { context.startActivity(intent) }.isFailure) openAppDetailsSettings(context)
}

/** Status shown as a pill on each onboarding card. */
private enum class OnboardingStatus { REQUIRED, OPTIONAL, GRANTED, NOT_GRANTED, NOT_SET_UP }

private enum class OnboardingStep { STORAGE, CONFIGURATION, NOTIFICATIONS, AUDIO, FINISH }

@SuppressLint("UseKtx")
@Composable
fun PermissionDeniedState(
  onRequestPermission: () -> Unit,
  modifier: Modifier = Modifier,
  onNext: (() -> Unit)? = null,
) {
  val context = LocalContext.current
  val resources = androidx.compose.ui.platform.LocalResources.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val isTelevision = DeviceFormFactor.isTelevision(context)
  val scope = androidx.compose.runtime.rememberCoroutineScope()
  var showExplanationDialog by remember { mutableStateOf(false) }

  val isPlayStoreBuild = remember { BuildConfig.SCOPED_STORAGE_ONLY }

  // Only the visualizers record audio, and FongMi builds hand them mpv's decoded audio instead.
  val asksForAudio = remember { !BuildConfig.IS_PLAY_STORE_BUILD && !MpvPcmCapture.isBuildSupported }

  var isFileGranted by remember { mutableStateOf(checkFilePermission(context)) }
  var isNotificationGranted by remember { mutableStateOf(checkNotificationPermission(context)) }
  var isAudioGranted by remember { mutableStateOf(checkAudioPermission(context)) }

  // Denied attempts drive the explicit Retry / Open Settings actions. A deny with no
  // rationale left means Android will not show the dialog again (permanent deny), so
  // Open Settings becomes the primary action instead of auto-opening Settings.
  var storageAttempts by rememberSaveable { mutableIntStateOf(0) }
  var notificationAttempts by rememberSaveable { mutableIntStateOf(0) }
  var notificationPermanentlyDenied by rememberSaveable { mutableStateOf(false) }
  var audioAttempts by rememberSaveable { mutableIntStateOf(0) }
  var audioPermanentlyDenied by rememberSaveable { mutableStateOf(false) }

  // Initial check on composition
  LaunchedEffect(Unit) {
    isFileGranted = checkFilePermission(context)
    isNotificationGranted = checkNotificationPermission(context)
    isAudioGranted = checkAudioPermission(context)
  }

  // Re-check permissions whenever activity resumes from system settings or permission dialogs
  DisposableEffect(lifecycleOwner) {
    val observer =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
          isFileGranted = checkFilePermission(context)
          isNotificationGranted = checkNotificationPermission(context)
          isAudioGranted = checkAudioPermission(context)
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  // Launcher for notification permission prompt
  val notificationLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
      isNotificationGranted = granted || checkNotificationPermission(context)
      if (isNotificationGranted) {
        notificationPermanentlyDenied = false
      } else {
        notificationAttempts++
        val activity = context as? Activity
        notificationPermanentlyDenied =
          activity != null &&
            !activity.shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)
      }
    }

  // Launcher for audio permission prompt
  val audioLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
      isAudioGranted = granted || checkAudioPermission(context)
      if (isAudioGranted) {
        audioPermanentlyDenied = false
      } else {
        audioAttempts++
        val activity = context as? Activity
        audioPermanentlyDenied =
          activity != null &&
            !activity.shouldShowRequestPermissionRationale(android.Manifest.permission.RECORD_AUDIO)
      }
    }

  val browserPreferences = koinInject<BrowserPreferences>()
  val appearancePreferences = koinInject<io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences>()
  val currentDarkMode by appearancePreferences.darkMode.collectAsState()
  val advancedPreferences = koinInject<AdvancedPreferences>()
  val foldersPreferences = koinInject<FoldersPreferences>()
  val subtitlesPreferences = koinInject<SubtitlesPreferences>()
  val settingsManager = koinInject<SettingsManager>()
  val downloadLocations = koinInject<DownloadLocations>()
  var configurationFolderUri by rememberSaveable { mutableStateOf(advancedPreferences.mpvConfStorageUri.get()) }
  var configurationMessage by rememberSaveable { mutableStateOf<String?>(null) }
  var restoredSettings by rememberSaveable { mutableStateOf(false) }
  var configuringFolder by remember { mutableStateOf(false) }
  val configurationFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri == null) return@rememberLauncherForActivityResult
      val _ =
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
          )
        }
      configuringFolder = true
      configurationMessage = resources.getString(R.string.onboarding_configuration_restoring)
      scope.launch {
        val uriString = uri.toString()
        try {
          withContext(Dispatchers.IO) {
            val root = DocumentFile.fromTreeUri(context, uri) ?: error("Configuration folder is unavailable")
            listOf("Backup", "Downloads", "fonts", "Subtitles", "scripts", "script-opts", "shaders").forEach { name ->
              val existing = root.findChildIgnoreCase(name)
              if (existing ==
                null
              ) {
                root.createDirectory(name)
              } else {
                require(existing.isDirectory) { "$name is not a folder" }
              }
            }
            check(downloadLocations.prepareLocationUnderTree(uri, "Downloads") != null) {
              "Downloads folder is not accessible"
            }
          }
          val restored = settingsManager.restoreNewestFromConfiguration(uriString)
          val previousBaseStorageFolder = foldersPreferences.baseStorageFolder.get()
          if (subtitlesPreferences.fontsFolder.get() == previousBaseStorageFolder) {
            subtitlesPreferences.fontsFolder.set("")
          }
          foldersPreferences.baseStorageFolder.set(uriString)
          advancedPreferences.mpvConfStorageUri.set(uriString)
          subtitlesPreferences.subtitleSaveFolder.set(uriString)
          check(downloadLocations.setLocationUnderTree(uri, "Downloads") != null) {
            "Downloads folder is not accessible"
          }
          configurationFolderUri = uriString
          configurationMessage =
            restored.fold(
              onSuccess = { result ->
                if (result == null) {
                  resources.getString(R.string.onboarding_configuration_no_backup)
                } else {
                  restoredSettings = true
                  val skipped = result.importStats.failed
                  if (skipped > 0) {
                    resources.getQuantityString(
                      R.plurals.onboarding_configuration_restored_partial,
                      skipped,
                      result.fileName,
                      skipped,
                    )
                  } else {
                    resources.getString(R.string.onboarding_configuration_restored, result.fileName)
                  }
                }
              },
              // Never surface the raw exception: parser/storage errors dump technical
              // detail (XML positions, paths) that overflows the card and means nothing
              // to the user. The folder itself is ready either way; only restore failed.
              onFailure = {
                resources.getString(
                  R.string.onboarding_configuration_restore_failed,
                  resources.getString(R.string.onboarding_configuration_restore_failed_detail),
                )
              },
            )
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (_: Exception) {
          configurationMessage =
            resources.getString(R.string.onboarding_configuration_setup_failed)
        } finally {
          configuringFolder = false
        }
      }
    }
  val steps =
    remember {
      buildList {
        add(OnboardingStep.STORAGE)
        add(OnboardingStep.CONFIGURATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(OnboardingStep.NOTIFICATIONS)
        if (asksForAudio) add(OnboardingStep.AUDIO)
        add(OnboardingStep.FINISH)
      }
    }
  var stepIndex by rememberSaveable { mutableIntStateOf(0) }
  val currentStep = steps[stepIndex.coerceIn(0, steps.lastIndex)]
  val currentStepGranted =
    when (currentStep) {
      OnboardingStep.STORAGE -> isFileGranted
      OnboardingStep.CONFIGURATION -> configurationFolderUri.isNotBlank() && !configuringFolder
      OnboardingStep.NOTIFICATIONS -> isNotificationGranted
      OnboardingStep.AUDIO -> isAudioGranted
      OnboardingStep.FINISH -> true
    }
  // Per-step grant state for the progress indicator's done-checks.
  val grantedByStep =
    steps.map { step ->
      when (step) {
        OnboardingStep.STORAGE -> isFileGranted
        OnboardingStep.CONFIGURATION -> configurationFolderUri.isNotBlank() && !configuringFolder
        OnboardingStep.NOTIFICATIONS -> isNotificationGranted
        OnboardingStep.AUDIO -> isAudioGranted
        OnboardingStep.FINISH -> false
      }
    }
  val requestStorage: () -> Unit = {
    if (!isFileGranted) {
      storageAttempts++
      if (isPlayStoreBuild) {
        onRequestPermission()
      } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        if (!openStoragePermissionSettings(context)) onRequestPermission()
      } else {
        onRequestPermission()
      }
    }
  }
  val openStorageSettings: () -> Unit = {
    if (!isPlayStoreBuild && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      if (!openStoragePermissionSettings(context)) openAppDetailsSettings(context)
    } else {
      openAppDetailsSettings(context)
    }
  }
  val requestNotifications: () -> Unit = {
    if (!isNotificationGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
  }
  val requestAudio: () -> Unit = {
    if (!isAudioGranted) audioLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
  }
  val pickConfigurationFolder: () -> Unit = {
    if (!configuringFolder) configurationFolderLauncher.launch(null)
  }
  val reduceMotion = AppMotion.shouldReduceMotion()
  val stepFocusRequester =
    rememberTvInitialFocusRequester(requestKey = currentStep to currentStepGranted)
  val explanationFocusRequester =
    rememberTvInitialFocusRequester(
      enabled = showExplanationDialog,
      requestKey = showExplanationDialog,
    )
  val goNext: () -> Unit = { if (stepIndex < steps.lastIndex) stepIndex++ }
  val finishSetup: () -> Unit = {
    browserPreferences.onboardingCompleted.set(true)
    onNext?.invoke()
    if (restoredSettings) {
      (context as? Activity)?.recreate()
    } else if (onNext == null) {
      onRequestPermission()
    }
  }

  // Phone and TV alike: Back returns to the previous step instead of leaving setup.
  BackHandler(enabled = stepIndex > 0 && !showExplanationDialog) {
    stepIndex--
  }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .padding(
          top = if (isTelevision) 32.dp else 4.dp,
          bottom = if (isTelevision) 32.dp else 12.dp,
        ),
  ) {
    Surface(
      modifier = Modifier.fillMaxSize(),
      color = io.github.abhimanyuraj8252.ondalira.ui.theme.wallpaperAwareBackgroundColor(),
    ) {
      Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          modifier =
            Modifier
              .widthIn(max = if (isTelevision) 760.dp else 560.dp)
              .fillMaxWidth()
              .fillMaxHeight()
              .padding(
                horizontal = if (isTelevision) 48.dp else 20.dp,
                vertical = if (isTelevision) 16.dp else 8.dp,
              ),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          // Persistent brand hero on every step. Surfaces use the shared OndaliraSurface
          // tokens, so setup is premium solid by default and glass only when enabled.
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            // Shared logo directly on the page background — no card/box
            // behind it, same as every other header.
            io.github.abhimanyuraj8252.ondalira.presentation.components.OndaliraLogo(
              size = 56.dp,
              contentDescription = stringResource(R.string.app_name),
            )
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Text(
                text = stringResource(R.string.app_name),
                style =
                  MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = expressiveDisplayFontForText(stringResource(R.string.app_name)),
                    fontWeight = FontWeight.ExtraBold,
                  ),
                color = MaterialTheme.colorScheme.onSurface,
                softWrap = true,
              )
              Text(
                text = stringResource(R.string.onboarding_welcome_line),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                softWrap = true,
              )
            }
          }

          // Progress outside the scrolling form: done steps get a check, the current step
          // is an elongated pill, skipped steps turn tertiary, upcoming steps stay muted.
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
          ) {
            if (stepIndex > 0) {
              Surface(
                onClick = { stepIndex-- },
                modifier =
                  Modifier
                    .size(40.dp)
                    .tvFocusHighlight(AppShapeScale.full, focusedScale = 1.04f),
                shape = AppShapeScale.full,
                color = OndaliraSurface.cardColor(),
                border = OndaliraSurface.cardBorder(),
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                  Icon(
                    imageVector = Icons.RoundedFilled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
            Text(
              text = stringResource(R.string.onboarding_step_of, stepIndex + 1, steps.size),
              modifier = Modifier.weight(1f),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              steps.forEachIndexed { index, _ ->
                val isCurrent = index == stepIndex
                val isDone = grantedByStep[index] && !isCurrent
                val indicatorWidth by
                  animateDpAsState(
                    targetValue =
                      when {
                        isDone -> 20.dp
                        isCurrent -> 40.dp
                        else -> 16.dp
                      },
                    animationSpec = if (reduceMotion) AppMotion.ReducedDp else AppMotion.Spatial.SnappyDp,
                    label = "onboarding progress width",
                  )
                val indicatorColor by
                  animateColorAsState(
                    targetValue =
                      when {
                        isCurrent -> MaterialTheme.colorScheme.primary
                        index < stepIndex -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                      },
                    animationSpec = if (reduceMotion) snap() else AppMotion.Effect.Color,
                    label = "onboarding progress color",
                  )
                Box(
                  modifier =
                    Modifier
                      .height(20.dp)
                      .width(indicatorWidth),
                  contentAlignment = Alignment.Center,
                ) {
                  if (isDone) {
                    Surface(
                      shape = AppShapeScale.full,
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(20.dp),
                    ) {
                      Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                          imageVector = Icons.RoundedFilled.Check,
                          contentDescription = stringResource(R.string.ui_permission_granted),
                          modifier = Modifier.size(13.dp),
                          tint = MaterialTheme.colorScheme.onPrimary,
                        )
                      }
                    }
                  } else {
                    Surface(
                      shape = AppShapeScale.full,
                      color = indicatorColor,
                      modifier =
                        Modifier
                          .height(6.dp)
                          .fillMaxWidth()
                          .then(
                            if (!isCurrent && index > stepIndex) {
                              Modifier.border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                AppShapeScale.full,
                              )
                            } else {
                              Modifier
                            },
                          ),
                    ) {}
                  }
                }
              }
            }
          }

          // One step per page so nothing ever overflows the display
          Column(
            modifier =
              Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            AnimatedContent(
              targetState = currentStep,
              transitionSpec = {
                if (reduceMotion) {
                  fadeIn(animationSpec = tween(120)) togetherWith fadeOut(animationSpec = tween(90))
                } else {
                  val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                  (
                    slideInHorizontally(
                      animationSpec = tween(360, easing = FastOutSlowInEasing),
                      initialOffsetX = { width -> direction * width / 4 },
                    ) +
                      fadeIn(animationSpec = tween(240, delayMillis = 60)) +
                      scaleIn(initialScale = 0.97f, animationSpec = tween(360, easing = FastOutSlowInEasing))
                  ) togetherWith
                    (
                      slideOutHorizontally(
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                        targetOffsetX = { width -> -direction * width / 5 },
                      ) +
                        fadeOut(animationSpec = tween(150)) +
                        scaleOut(targetScale = 0.99f, animationSpec = tween(180))
                    )
                }
              },
              label = "onboarding_step",
            ) { step ->
              Column(
                horizontalAlignment = if (isTelevision) Alignment.CenterHorizontally else Alignment.Start,
                modifier = Modifier.fillMaxWidth(),
              ) {
                val stepIcon =
                  when (step) {
                    OnboardingStep.STORAGE -> Icons.RoundedFilled.Folder
                    OnboardingStep.CONFIGURATION -> Icons.RoundedFilled.Settings
                    OnboardingStep.NOTIFICATIONS -> Icons.RoundedFilled.Notifications
                    OnboardingStep.AUDIO -> Icons.RoundedFilled.Mic
                    OnboardingStep.FINISH -> Icons.RoundedFilled.CheckCircle
                  }

                val pageTitle =
                  when (step) {
                    OnboardingStep.STORAGE -> stringResource(R.string.onboarding_storage_title)
                    OnboardingStep.CONFIGURATION -> stringResource(R.string.onboarding_configuration_title)
                    OnboardingStep.NOTIFICATIONS -> stringResource(R.string.onboarding_notifications_title)
                    OnboardingStep.AUDIO -> stringResource(R.string.onboarding_audio_title)
                    OnboardingStep.FINISH -> stringResource(R.string.onboarding_all_set_title)
                  }
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Surface(
                    modifier = Modifier.size(52.dp),
                    shape = AppShapeScale.large,
                    color = OndaliraSurface.softAccentPillColor(MaterialTheme.colorScheme.primary),
                    border = OndaliraSurface.cardBorder(),
                  ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                      Icon(
                        imageVector = stepIcon,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                        tint = MaterialTheme.colorScheme.primary,
                      )
                    }
                  }
                  Text(
                    text = pageTitle,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineSmall.copy(
                      fontFamily = expressiveDisplayFontForText(pageTitle),
                      fontWeight = FontWeight.ExtraBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    softWrap = true,
                  )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                  text =
                    when (step) {
                      OnboardingStep.STORAGE -> stringResource(R.string.onboarding_storage_subtitle)
                      OnboardingStep.CONFIGURATION -> stringResource(R.string.onboarding_configuration_desc)
                      OnboardingStep.NOTIFICATIONS -> stringResource(R.string.onboarding_notifications_subtitle)
                      OnboardingStep.AUDIO -> stringResource(R.string.onboarding_audio_subtitle)
                      OnboardingStep.FINISH -> stringResource(R.string.onboarding_all_set_desc)
                    },
                  modifier = Modifier.fillMaxWidth(),
                  style = MaterialTheme.typography.bodyLarge,
                  textAlign = if (isTelevision) TextAlign.Center else TextAlign.Start,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  softWrap = true,
                )

                Spacer(modifier = Modifier.height(14.dp))

                when (step) {
                  OnboardingStep.STORAGE ->
                    PermissionSectionCard(
                      title = stringResource(R.string.ui_file_permission_title),
                      description =
                        if (isPlayStoreBuild) {
                          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            stringResource(R.string.ui_file_permission_desc_playstore_tiramisu)
                          } else {
                            stringResource(R.string.ui_file_permission_desc_playstore)
                          }
                        } else {
                          stringResource(R.string.ui_file_permission_desc_all_files)
                        },
                      isGranted = isFileGranted,
                      icon = Icons.RoundedFilled.Folder,
                      modifier =
                        if (!isFileGranted) {
                          Modifier.tvInitialFocus(stepFocusRequester)
                        } else {
                          Modifier
                        },
                      onClick = requestStorage,
                      status =
                        when {
                          isFileGranted -> OnboardingStatus.GRANTED
                          storageAttempts > 0 -> OnboardingStatus.NOT_GRANTED
                          else -> OnboardingStatus.REQUIRED
                        },
                      benefits =
                        listOf(
                          stringResource(R.string.onboarding_storage_benefit_1),
                          stringResource(R.string.onboarding_storage_benefit_2),
                          stringResource(R.string.onboarding_storage_benefit_3),
                        ),
                      deniedMessage =
                        if (!isFileGranted && storageAttempts > 0) {
                          stringResource(R.string.onboarding_storage_denied)
                        } else {
                          null
                        },
                      primaryActionLabel =
                        when {
                          isFileGranted -> null
                          storageAttempts > 0 -> stringResource(R.string.onboarding_retry)
                          else -> stringResource(R.string.storage_permission_grant)
                        },
                      onPrimaryAction = requestStorage,
                      secondaryActionLabel =
                        if (!isFileGranted && storageAttempts > 0) {
                          stringResource(R.string.onboarding_open_settings)
                        } else {
                          null
                        },
                      onSecondaryAction = openStorageSettings,
                    )

                  OnboardingStep.CONFIGURATION ->
                    PermissionSectionCard(
                      title = stringResource(R.string.onboarding_configuration_card_title),
                      description =
                        configurationMessage
                          ?: stringResource(R.string.onboarding_configuration_card_desc),
                      isGranted = configurationFolderUri.isNotBlank() && !configuringFolder,
                      icon = Icons.RoundedFilled.Folder,
                      modifier =
                        if (configurationFolderUri.isBlank() && !configuringFolder) {
                          Modifier.tvInitialFocus(stepFocusRequester)
                        } else {
                          Modifier
                        },
                      onClick = pickConfigurationFolder,
                      status =
                        when {
                          configurationFolderUri.isNotBlank() && !configuringFolder ->
                            OnboardingStatus.GRANTED
                          configurationMessage != null && !configuringFolder ->
                            OnboardingStatus.NOT_SET_UP
                          else -> OnboardingStatus.OPTIONAL
                        },
                      benefits =
                        listOf(
                          stringResource(R.string.onboarding_configuration_benefit_1),
                          stringResource(R.string.onboarding_configuration_benefit_2),
                          stringResource(R.string.onboarding_configuration_benefit_3),
                        ),
                      hint =
                        if (configurationFolderUri.isNotBlank() && !configuringFolder) {
                          stringResource(R.string.onboarding_configuration_change_hint)
                        } else {
                          null
                        },
                      clickable = !configuringFolder,
                      primaryActionLabel =
                        when {
                          configuringFolder -> null
                          configurationFolderUri.isNotBlank() ->
                            stringResource(R.string.onboarding_change_folder)
                          configurationMessage != null -> stringResource(R.string.onboarding_retry)
                          else -> stringResource(R.string.onboarding_choose_folder)
                        },
                      onPrimaryAction = pickConfigurationFolder,
                      primaryActionTonal = configurationFolderUri.isNotBlank(),
                    )

                  OnboardingStep.NOTIFICATIONS ->
                    PermissionSectionCard(
                      title = stringResource(R.string.ui_notification_permission_title),
                      description = stringResource(R.string.ui_notification_permission_desc),
                      isGranted = isNotificationGranted,
                      icon = Icons.RoundedFilled.Notifications,
                      modifier =
                        if (!isNotificationGranted) {
                          Modifier.tvInitialFocus(stepFocusRequester)
                        } else {
                          Modifier
                        },
                      onClick = requestNotifications,
                      status =
                        when {
                          isNotificationGranted -> OnboardingStatus.GRANTED
                          notificationAttempts > 0 -> OnboardingStatus.NOT_GRANTED
                          else -> OnboardingStatus.OPTIONAL
                        },
                      benefits =
                        listOf(
                          stringResource(R.string.onboarding_notifications_benefit_1),
                          stringResource(R.string.onboarding_notifications_benefit_2),
                          stringResource(R.string.onboarding_notifications_benefit_3),
                        ),
                      deniedMessage =
                        when {
                          isNotificationGranted || notificationAttempts == 0 -> null
                          notificationPermanentlyDenied ->
                            stringResource(R.string.onboarding_denied_permanent)
                          else -> stringResource(R.string.onboarding_denied_soft)
                        },
                      primaryActionLabel =
                        when {
                          isNotificationGranted -> null
                          notificationPermanentlyDenied ->
                            stringResource(R.string.onboarding_open_settings)
                          notificationAttempts > 0 -> stringResource(R.string.onboarding_retry)
                          else -> stringResource(R.string.storage_permission_grant)
                        },
                      onPrimaryAction =
                        if (notificationPermanentlyDenied) {
                          { openNotificationSettings(context) }
                        } else {
                          requestNotifications
                        },
                      secondaryActionLabel =
                        if (!isNotificationGranted &&
                          notificationAttempts > 0 &&
                          !notificationPermanentlyDenied
                        ) {
                          stringResource(R.string.onboarding_open_settings)
                        } else {
                          null
                        },
                      onSecondaryAction = { openNotificationSettings(context) },
                    )

                  OnboardingStep.AUDIO ->
                    PermissionSectionCard(
                      title = stringResource(R.string.ui_audio_record_permission_title),
                      description = stringResource(R.string.ui_audio_record_permission_desc),
                      isGranted = isAudioGranted,
                      icon = Icons.RoundedFilled.Mic,
                      modifier =
                        if (!isAudioGranted) {
                          Modifier.tvInitialFocus(stepFocusRequester)
                        } else {
                          Modifier
                        },
                      onClick = requestAudio,
                      status =
                        when {
                          isAudioGranted -> OnboardingStatus.GRANTED
                          audioAttempts > 0 -> OnboardingStatus.NOT_GRANTED
                          else -> OnboardingStatus.OPTIONAL
                        },
                      benefits =
                        listOf(
                          stringResource(R.string.onboarding_audio_benefit_1),
                          stringResource(R.string.onboarding_audio_benefit_2),
                          stringResource(R.string.onboarding_audio_benefit_3),
                        ),
                      deniedMessage =
                        when {
                          isAudioGranted || audioAttempts == 0 -> null
                          audioPermanentlyDenied ->
                            stringResource(R.string.onboarding_denied_permanent)
                          else -> stringResource(R.string.onboarding_denied_soft)
                        },
                      primaryActionLabel =
                        when {
                          isAudioGranted -> null
                          audioPermanentlyDenied -> stringResource(R.string.onboarding_open_settings)
                          audioAttempts > 0 -> stringResource(R.string.onboarding_retry)
                          else -> stringResource(R.string.storage_permission_grant)
                        },
                      onPrimaryAction =
                        if (audioPermanentlyDenied) {
                          { openAppDetailsSettings(context) }
                        } else {
                          requestAudio
                        },
                      secondaryActionLabel =
                        if (!isAudioGranted && audioAttempts > 0 && !audioPermanentlyDenied) {
                          stringResource(R.string.onboarding_open_settings)
                        } else {
                          null
                        },
                      onSecondaryAction = { openAppDetailsSettings(context) },
                    )

                  OnboardingStep.FINISH -> {
                    val missingPermissions =
                      buildList {
                        if (!isFileGranted) add(stringResource(R.string.ui_file_permission_title))
                        if (!isNotificationGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                          add(stringResource(R.string.ui_notification_permission_title))
                        }
                        if (asksForAudio && !isAudioGranted) {
                          add(stringResource(R.string.ui_audio_record_permission_title))
                        }
                      }
                    Column(
                      modifier = Modifier.fillMaxWidth(),
                      verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                      Surface(
                        shape = AppShapeScale.largeIncreased,
                        color = OndaliraSurface.cardColor(),
                        border = OndaliraSurface.cardBorder(),
                        modifier =
                          Modifier
                            .fillMaxWidth()
                            .ondaliraGlassSheen(AppShapeScale.largeIncreased),
                      ) {
                        Column(
                          modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                          verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                          Text(
                            text = stringResource(R.string.pref_appearance_category_theme),
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            softWrap = true,
                          )
                          Row(
                            modifier =
                              Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                          ) {
                            io.github.abhimanyuraj8252.ondalira.ui.theme.DarkMode.entries.forEach { mode ->
                              val selected = currentDarkMode == mode
                              Surface(
                                onClick = { appearancePreferences.darkMode.set(mode) },
                                modifier =
                                  Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .heightIn(min = 52.dp)
                                    .tvFocusHighlight(AppShapeScale.large, focusedScale = 1.04f),
                                shape = AppShapeScale.large,
                                color = OndaliraSurface.pillColor(selected = selected),
                                border = if (selected) null else OndaliraSurface.cardBorder(),
                                contentColor =
                                  if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                  } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                  },
                              ) {
                                Box(
                                  modifier =
                                    Modifier
                                      .fillMaxWidth()
                                      .padding(horizontal = 6.dp, vertical = 10.dp),
                                  contentAlignment = Alignment.Center,
                                ) {
                                  Text(
                                    text = stringResource(mode.titleRes),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    softWrap = true,
                                  )
                                }
                              }
                            }
                          }
                        }
                      }
                      if (missingPermissions.isNotEmpty()) {
                      Surface(
                        shape = AppShapeScale.largeIncreased,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                      ) {
                        Row(
                          verticalAlignment = Alignment.Top,
                          modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                        ) {
                          Icon(
                            imageVector = Icons.RoundedFilled.Warning,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                          )
                          Spacer(modifier = Modifier.width(12.dp))
                          Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                          ) {
                            Text(
                              text = stringResource(R.string.onboarding_missing_permissions_title),
                              style = MaterialTheme.typography.titleMedium,
                              fontWeight = FontWeight.Bold,
                              color = MaterialTheme.colorScheme.onTertiaryContainer,
                              softWrap = true,
                            )
                            missingPermissions.forEach { permission ->
                              Text(
                                text = "\u2022  $permission",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                softWrap = true,
                              )
                            }
                            Text(
                              text = stringResource(R.string.onboarding_missing_permissions_desc),
                              style = MaterialTheme.typography.bodyMedium,
                              color = MaterialTheme.colorScheme.onTertiaryContainer,
                              softWrap = true,
                            )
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

          // Bottom controls: Skip moves to the next step (never jumps straight to the end),
          // Next unlocks once granted, and Finish setup now is the explicit way out.
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
          ) {
            val nextEnabled = currentStepGranted
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .height(IntrinsicSize.Max),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (currentStep != OnboardingStep.FINISH) {
                TextButton(
                  onClick = goNext,
                  modifier =
                    Modifier
                      .weight(0.35f)
                      .fillMaxHeight()
                      .tvFocusHighlight(AppShapeScale.large, focusedScale = 1.04f)
                      .heightIn(min = 56.dp),
                  shape = AppShapeScale.large,
                ) {
                  Text(
                    text = stringResource(R.string.onboarding_skip),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = true,
                  )
                }
              }

              Button(
                onClick = {
                  if (!nextEnabled) return@Button
                  if (currentStep == OnboardingStep.FINISH) finishSetup() else goNext()
                },
                enabled = nextEnabled,
                modifier =
                  Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(
                      if (nextEnabled) {
                        Modifier.tvInitialFocus(stepFocusRequester)
                      } else {
                        Modifier
                      },
                    ).tvFocusHighlight(AppShapeScale.large, enabled = nextEnabled, focusedScale = 1.04f)
                    .heightIn(min = 56.dp),
                shape = AppShapeScale.large,
                border =
                  if (nextEnabled) {
                    null
                  } else {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                  },
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                  ),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center,
                ) {
                  Text(
                    text =
                      if (currentStep == OnboardingStep.FINISH) {
                        stringResource(R.string.onboarding_get_started)
                      } else {
                        stringResource(R.string.ui_next)
                      },
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = true,
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Icon(
                    imageVector = Icons.RoundedFilled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }

            if (currentStep != OnboardingStep.FINISH) {
              Spacer(modifier = Modifier.height(4.dp))
              TextButton(
                onClick = finishSetup,
                modifier =
                  Modifier
                    .heightIn(min = 48.dp)
                    .tvFocusHighlight(AppShapeScale.medium, focusedScale = 1.04f),
              ) {
                Text(
                  text = stringResource(R.string.onboarding_finish_now),
                  style = MaterialTheme.typography.bodyLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                  softWrap = true,
                )
              }
            }

            if (currentStep == OnboardingStep.STORAGE) {
              Spacer(modifier = Modifier.height(4.dp))

              // "Why do I see this?" link
              TextButton(
                onClick = { showExplanationDialog = true },
                modifier =
                  Modifier
                    .heightIn(min = 48.dp)
                    .tvFocusHighlight(AppShapeScale.medium, focusedScale = 1.04f),
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.Info,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = stringResource(R.string.ui_why_do_i_see_this),
                  style = MaterialTheme.typography.bodyLarge,
                  fontWeight = FontWeight.SemiBold,
                  textAlign = TextAlign.Center,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                  softWrap = true,
                )
              }
            }
          }
        }
      }
    }
  }

  // Explanation Dialog
  if (showExplanationDialog) {
    val uriHandler = LocalUriHandler.current
    val githubUrl = "https://github.com/Abhimanyuraj8252/Ondalira"

    AlertDialog(
      onDismissRequest = { showExplanationDialog = false },
      icon = {
        Icon(
          imageVector = Icons.RoundedFilled.Info,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
      },
      title = {
        Text(
          text = stringResource(R.string.ui_why_this_permission_is_needed),
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Column(
          modifier =
            Modifier
              .heightIn(max = 400.dp)
              .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (isPlayStoreBuild) {
            Text(
              text = stringResource(R.string.ui_ondalira_needs_access_to_your_video_files_to_provide_its_core_funct),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text =
                stringResource(
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    R.string.permission_video_access_summary
                  } else {
                    R.string.permission_media_access_summary
                  },
                ),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = stringResource(R.string.ui_the_permission_is_used_exclusively_for),
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = FontWeight.Bold,
              softWrap = true,
            )
            Text(
              text = stringResource(R.string.ui_discovering_and_displaying_your_video_files_n_playing_media_cont),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            Text(
              text = stringResource(R.string.ui_ondalira_has_always_required_storage_access_permission_as_it_s_esse),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = stringResource(R.string.ui_however_due_to_a_change_in_security_policy_apps_built_for_androi),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = stringResource(R.string.ui_please_know_that_this_permission_is_only_used_for_the_auto_disco),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Text(
            text = stringResource(R.string.ui_ondalira_is_an_open_source_project_you_can_review_the_source_code_a),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          val annotatedString =
            buildAnnotatedString {
              pushStringAnnotation(
                tag = "URL",
                annotation = githubUrl,
              )
              withStyle(
                style =
                  SpanStyle(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    textDecoration = TextDecoration.Underline,
                  ),
              ) {
                // Zero-width breaks after slashes: the long URL wraps inside the
                // dialog instead of running past its edge.
                append(githubUrl.replace("/", "/\u200B"))
              }
              pop()
            }

          ClickableText(
            text = annotatedString,
            style = MaterialTheme.typography.labelLarge,
            onClick = { offset ->
              annotatedString
                .getStringAnnotations(tag = "URL", start = offset, end = offset)
                .firstOrNull()
                ?.let { uriHandler.openUri(it.item) }
            },
          )

          Text(
            text = stringResource(R.string.ui_be_rest_assured_your_privacy_is_our_utmost_priority_and_we_neith),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            softWrap = true,
          )
        }
      },
      confirmButton = {
        FilledTonalButton(
          onClick = { showExplanationDialog = false },
          shape = AppShapeScale.medium,
          modifier =
            Modifier
              .tvInitialFocus(explanationFocusRequester)
              .tvFocusHighlight(AppShapeScale.medium, focusedScale = 1.04f),
        ) {
          Text(
            text = stringResource(R.string.got_it),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            softWrap = true,
          )
        }
      },
      shape = AppShapeScale.extraLarge,
    )
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PermissionSectionCard(
  title: String,
  description: String,
  isGranted: Boolean,
  icon: io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  status: OnboardingStatus? = null,
  benefits: List<String> = emptyList(),
  deniedMessage: String? = null,
  hint: String? = null,
  clickable: Boolean = !isGranted,
  primaryActionLabel: String? = null,
  onPrimaryAction: (() -> Unit)? = null,
  secondaryActionLabel: String? = null,
  onSecondaryAction: (() -> Unit)? = null,
  primaryActionTonal: Boolean = false,
) {
  val isTelevision = DeviceFormFactor.isTelevision(LocalContext.current)
  // Shared surface tokens: premium solid by default, Liquid Glass only when the
  // user has turned it on — setup never looks plainer than the rest of the app.
  val cardBgColor by animateColorAsState(
    targetValue = OndaliraSurface.cardColor(selected = isGranted),
    animationSpec = if (AppMotion.shouldReduceMotion()) snap() else AppMotion.Effect.Color,
    label = "card_bg",
  )

  Card(
    modifier =
      modifier
        .fillMaxWidth()
        .tvFocusHighlight(
          AppShapeScale.largeIncreased,
          enabled = clickable,
          focusedScale = 1.025f,
        ).clip(AppShapeScale.largeIncreased)
        .ondaliraGlassSheen(AppShapeScale.largeIncreased)
        .clickable(enabled = clickable, onClick = onClick),
    border = OndaliraSurface.cardBorder(selected = isGranted),
    colors = CardDefaults.cardColors(containerColor = cardBgColor),
    shape = AppShapeScale.largeIncreased,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(
            horizontal = if (isTelevision) 22.dp else 18.dp,
            vertical = if (isTelevision) 18.dp else 16.dp,
          ),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        // Left Icon Container
        Surface(
          modifier = Modifier.size(48.dp),
          shape = AppShapeScale.large,
          color =
            if (isGranted) {
              OndaliraSurface.wellColor()
            } else {
              OndaliraSurface.softAccentPillColor(MaterialTheme.colorScheme.primary)
            },
          border = OndaliraSurface.cardBorder(),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize(),
          ) {
            Icon(
              imageVector = icon,
              contentDescription = null,
              modifier = Modifier.size(24.dp),
              tint =
                if (isGranted) {
                  MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                  MaterialTheme.colorScheme.primary
                },
            )
          }
        }

        Spacer(modifier = Modifier.width(14.dp))

        // Title gets the full remaining width; the status pill sits under it.
        // Side-by-side, a long title plus "Not granted" squeezed both into
        // cramped wrapped columns on narrow phones and at large font sizes.
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = title,
            modifier = Modifier.fillMaxWidth(),
            style =
              if (isTelevision) {
                MaterialTheme.typography.titleLargeEmphasized
              } else {
                MaterialTheme.typography.titleLarge
              },
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            softWrap = true,
          )
          if (status != null) {
            PillBadge(status = status)
          }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Right Status Indicator: check when done, chevron when the card still does something
        if (isGranted && !clickable) {
          Icon(
            imageVector = Icons.RoundedFilled.CheckCircle,
            contentDescription = null,
            modifier = Modifier.size(26.dp),
            tint = MaterialTheme.colorScheme.primary,
          )
        } else {
          Icon(
            imageVector = Icons.RoundedFilled.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(26.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Description spans the whole card: a long status message grows the card
      // downwards, never runs past its edge.
      Text(
        text = description,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        softWrap = true,
      )

      if (hint != null) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = hint,
          modifier = Modifier.fillMaxWidth(),
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
          softWrap = true,
        )
      }

      if (benefits.isNotEmpty()) {
        Spacer(modifier = Modifier.height(14.dp))
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(1.dp)
              .background(OndaliraSurface.dividerColor()),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          benefits.forEach { benefit ->
            Row(verticalAlignment = Alignment.Top) {
              Surface(
                modifier = Modifier.size(22.dp),
                shape = AppShapeScale.full,
                color = OndaliraSurface.softAccentPillColor(MaterialTheme.colorScheme.primary),
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                  Icon(
                    imageVector = Icons.RoundedFilled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = benefit,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                softWrap = true,
              )
            }
          }
        }
      }

      if (deniedMessage != null) {
        Spacer(modifier = Modifier.height(14.dp))
        Surface(
          shape = AppShapeScale.large,
          color = MaterialTheme.colorScheme.errorContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Warning,
              contentDescription = null,
              modifier = Modifier.size(20.dp),
              tint = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = deniedMessage,
              modifier = Modifier.weight(1f),
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onErrorContainer,
              softWrap = true,
            )
          }
        }
      }

      if (primaryActionLabel != null && onPrimaryAction != null) {
        Spacer(modifier = Modifier.height(16.dp))
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(IntrinsicSize.Max),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Min-height, not fixed: labels wrap to two lines at large font sizes
          // or in long translations instead of clipping inside the button.
          val primaryModifier =
            Modifier
              .weight(1f)
              .fillMaxHeight()
              .tvFocusHighlight(AppShapeScale.large, focusedScale = 1.04f)
              .heightIn(min = 52.dp)
          if (primaryActionTonal) {
            FilledTonalButton(
              onClick = onPrimaryAction,
              modifier = primaryModifier,
              shape = AppShapeScale.large,
            ) {
              OnboardingActionLabel(primaryActionLabel)
            }
          } else {
            Button(
              onClick = onPrimaryAction,
              modifier = primaryModifier,
              shape = AppShapeScale.large,
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
              OnboardingActionLabel(primaryActionLabel)
            }
          }
          if (secondaryActionLabel != null && onSecondaryAction != null) {
            FilledTonalButton(
              onClick = onSecondaryAction,
              modifier =
                Modifier
                  .weight(1f)
                  .fillMaxHeight()
                  .tvFocusHighlight(AppShapeScale.large, focusedScale = 1.04f)
                  .heightIn(min = 52.dp),
              shape = AppShapeScale.large,
            ) {
              OnboardingActionLabel(secondaryActionLabel)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun OnboardingActionLabel(label: String) {
  Text(
    text = label,
    style = MaterialTheme.typography.titleSmall,
    fontWeight = FontWeight.Bold,
    textAlign = TextAlign.Center,
    maxLines = 2,
    overflow = TextOverflow.Ellipsis,
    softWrap = true,
  )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PillBadge(status: OnboardingStatus) {
  val label =
    when (status) {
      OnboardingStatus.REQUIRED -> stringResource(R.string.onboarding_status_required)
      OnboardingStatus.OPTIONAL -> stringResource(R.string.onboarding_status_optional)
      OnboardingStatus.GRANTED -> stringResource(R.string.ui_permission_granted)
      OnboardingStatus.NOT_GRANTED -> stringResource(R.string.onboarding_status_not_granted)
      OnboardingStatus.NOT_SET_UP -> stringResource(R.string.onboarding_status_not_set_up)
    }
  val containerColor =
    when (status) {
      OnboardingStatus.GRANTED -> MaterialTheme.colorScheme.primaryContainer
      OnboardingStatus.REQUIRED -> MaterialTheme.colorScheme.tertiaryContainer
      OnboardingStatus.OPTIONAL -> OndaliraSurface.wellColor()
      OnboardingStatus.NOT_GRANTED, OnboardingStatus.NOT_SET_UP ->
        MaterialTheme.colorScheme.errorContainer
    }
  val contentColor =
    when (status) {
      OnboardingStatus.GRANTED -> MaterialTheme.colorScheme.onPrimaryContainer
      OnboardingStatus.REQUIRED -> MaterialTheme.colorScheme.onTertiaryContainer
      OnboardingStatus.OPTIONAL -> MaterialTheme.colorScheme.onSurfaceVariant
      OnboardingStatus.NOT_GRANTED, OnboardingStatus.NOT_SET_UP ->
        MaterialTheme.colorScheme.onErrorContainer
    }
  Box(
    modifier =
      Modifier
        .background(color = containerColor, shape = AppShapeScale.full)
        .padding(horizontal = 10.dp, vertical = 4.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMediumEmphasized,
      color = contentColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      softWrap = false,
    )
  }
}

/** Compact in-place prompt for screens that need storage access after onboarding was skipped. */
@Composable
fun StoragePermissionPrompt(
  onRequestPermission: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val resources = androidx.compose.ui.platform.LocalResources.current
  val isPlayStoreBuild = remember { BuildConfig.SCOPED_STORAGE_ONLY }
  var isFileGranted by remember { mutableStateOf(checkFilePermission(context)) }
  val lifecycleOwner = LocalLifecycleOwner.current
  val isTelevision = DeviceFormFactor.isTelevision(context)
  val grantFocusRequester =
    rememberTvInitialFocusRequester(
      enabled = !isFileGranted,
      requestKey = isFileGranted,
    )

  DisposableEffect(lifecycleOwner) {
    val observer =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) isFileGranted = checkFilePermission(context)
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(vertical = 16.dp),
    contentAlignment = Alignment.Center,
  ) {
    // Same premium card language as the setup pages: shared surface tokens,
    // bold headline, readable secondary copy, full-width wrapping action.
    Surface(
      shape = AppShapeScale.largeIncreased,
      color = OndaliraSurface.cardColor(),
      border = OndaliraSurface.cardBorder(),
      modifier =
        Modifier
          .widthIn(max = if (isTelevision) 560.dp else 440.dp)
          .fillMaxWidth()
          .padding(horizontal = if (isTelevision) 48.dp else 20.dp)
          .ondaliraGlassSheen(AppShapeScale.largeIncreased),
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 24.dp),
      ) {
        Surface(
          modifier = Modifier.size(72.dp),
          shape = AppShapeScale.extraLarge,
          color = OndaliraSurface.softAccentPillColor(MaterialTheme.colorScheme.primary),
          border = OndaliraSurface.cardBorder(),
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
              imageVector = Icons.RoundedFilled.FolderOff,
              contentDescription = null,
              modifier = Modifier.size(34.dp),
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
        val promptTitle = stringResource(R.string.storage_permission_needed_title)
        Text(
          text = promptTitle,
          modifier = Modifier.fillMaxWidth(),
          style =
            MaterialTheme.typography.headlineSmall.copy(
              fontFamily = expressiveDisplayFontForText(promptTitle),
              fontWeight = FontWeight.ExtraBold,
            ),
          textAlign = TextAlign.Center,
          color = MaterialTheme.colorScheme.onSurface,
          softWrap = true,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = stringResource(R.string.storage_permission_needed_desc),
          modifier = Modifier.fillMaxWidth(),
          style = MaterialTheme.typography.bodyLarge,
          textAlign = TextAlign.Center,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          softWrap = true,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
          onClick = {
            if (isFileGranted) return@Button
            if (!isPlayStoreBuild && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
              if (!openStoragePermissionSettings(context)) onRequestPermission()
            } else {
              onRequestPermission()
            }
          },
          shape = AppShapeScale.large,
          modifier =
            Modifier
              .fillMaxWidth()
              .tvInitialFocus(grantFocusRequester)
              .tvFocusHighlight(AppShapeScale.large, enabled = !isFileGranted, focusedScale = 1.04f)
              .heightIn(min = 56.dp),
        ) {
          Text(
            text = stringResource(R.string.storage_permission_grant),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            softWrap = true,
          )
        }
      }
    }
  }
}
