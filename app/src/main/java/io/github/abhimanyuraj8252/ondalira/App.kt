/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.StrictMode
import android.os.SystemClock
import androidx.compose.ui.AndroidComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import io.github.abhimanyuraj8252.ondalira.database.repository.VideoMetadataCacheRepository
import io.github.abhimanyuraj8252.ondalira.di.DatabaseModule
import io.github.abhimanyuraj8252.ondalira.di.FileManagerModule
import io.github.abhimanyuraj8252.ondalira.di.PreferencesModule
import io.github.abhimanyuraj8252.ondalira.domain.network.NetworkImageRepository
import io.github.abhimanyuraj8252.ondalira.preferences.AdvancedPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.DecoderPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.PlayerPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.SettingsRestoreGuard
import io.github.abhimanyuraj8252.ondalira.presentation.crash.AppLogBuffer
import io.github.abhimanyuraj8252.ondalira.presentation.crash.AppLogFile
import io.github.abhimanyuraj8252.ondalira.presentation.crash.AppLogging
import io.github.abhimanyuraj8252.ondalira.presentation.crash.CrashMonitor
import io.github.abhimanyuraj8252.ondalira.presentation.crash.LogcatTap
import io.github.abhimanyuraj8252.ondalira.presentation.crash.UiDiagnostics
import io.github.abhimanyuraj8252.ondalira.remote.TvInputDispatcher
import io.github.abhimanyuraj8252.ondalira.remote.TvRemoteServer
import io.github.abhimanyuraj8252.ondalira.repository.NetworkRepository
import io.github.abhimanyuraj8252.ondalira.ui.player.MediaPlayerWidget
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackActivityOwner
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackPerformanceTrace
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackPhase
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackSession
import io.github.abhimanyuraj8252.ondalira.ui.player.PlayerActivity
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppTheme
import io.github.abhimanyuraj8252.ondalira.ui.theme.DarkMode
import io.github.abhimanyuraj8252.ondalira.utils.logging.Log
import io.github.abhimanyuraj8252.ondalira.utils.memory.BitmapMemoryCaches
import `is`.xyz.mpv.FastThumbnails
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.koin.androidContext
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(KoinExperimentalAPI::class)
class App :
  Application(),
  androidx.work.Configuration.Provider,
  Application.ActivityLifecycleCallbacks {
  override val workManagerConfiguration: androidx.work.Configuration
    get() =
      androidx.work.Configuration
        .Builder()
        .setMinimumLoggingLevel(Log.WARN)
        .build()
  private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val networkAutoConnectStarted = AtomicBoolean(false)
  private val metadataMaintenanceStarted = AtomicBoolean(false)
  private val fastThumbnailsStarted = AtomicBoolean(false)
  private val imageCacheCleanupStarted = AtomicBoolean(false)
  private val settingsAutoBackupRunning = AtomicBoolean(false)
  private var startedActivityCount = 0
  private val mediaStoreLiveMonitor by lazy {
    io.github.abhimanyuraj8252.ondalira.utils.media
      .MediaStoreLiveMonitor(this, applicationScope)
  }

  private data class WidgetAppearanceState(
    val darkMode: DarkMode,
    val appTheme: AppTheme,
    val customTheme: String,
    val selectedCustomThemeName: String,
    val amoledMode: Boolean,
  )

  private data class WatchTrackingState(
    val item: io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackItem?,
    val generation: Long,
    val phase: PlaybackPhase,
    val paused: Boolean,
    val stalled: Boolean,
    val resetVersion: Long,
  )

  companion object {
    private val _foregroundState = MutableStateFlow(false)
    val foregroundState = _foregroundState.asStateFlow()

    @Volatile var isInForeground: Boolean = false
      private set(value) {
        field = value
        _foregroundState.value = value
      }
    private const val TAG = "App"
    private const val POST_START_MAINTENANCE_DELAY_MS = 10_000L
    private const val THUMBNAIL_WARMUP_DELAY_MS = 1_500L

    // Was 3 minutes, shorter than a normal folder browse-through. Every open inside that window
    // paid a full core rebuild: initOptions() plus MPVLib.init() (mpv.conf + Lua scripts).
    private const val IDLE_MPV_CORE_GRACE_MS = 20L * 60L * 1000L
    private const val WATCH_STATS_INTERVAL_MS = 15_000L
  }

  override fun attachBaseContext(base: android.content.Context) {
    super.attachBaseContext(base)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && Process.isIsolated()) return
    AppLogging.ensureInstalled()
    // Before content providers and onCreate run, so no startup crash escapes the handler. The
    // crash screen's own process keeps the platform handler, so a failing recovery cannot loop.
    if (CrashMonitor.currentProcessName() != "$packageName:crash") CrashMonitor.install(this)
  }

  @OptIn(ExperimentalComposeUiApi::class)
  override fun onCreate() {
    super.onCreate()
    // Sandboxed child processes cannot open the app's credential-protected preferences.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && Process.isIsolated()) return
    io.github.abhimanyuraj8252.ondalira.utils.device.DevicePerformance
      .init(this)

    // Material3 alpha29 brings Compose UI 1.13.0-alpha01, which re-enables out-of-frame
    // IME dispatch. Batch StopInput/StartInput on the next frame so focus transfers don't
    // briefly hide/reopen the keyboard (AndroidX b/530704636). Applies to every form/sheet.
    AndroidComposeUiFlags.isOutOfFrameSchedulerForTextInputEventsEnabled = false

    val processName =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Application.getProcessName()
      } else {
        getSystemService(ActivityManager::class.java)
          .runningAppProcesses
          ?.firstOrNull { it.pid == Process.myPid() }
          ?.processName
      }
    if (processName == "$packageName:crash") {
      AppLogFile.disable()
      startKoin {
        androidContext(this@App)
        modules(PreferencesModule)
      }
      return
    }

    // Before anything reads the previous session's log (CrashMonitor.recordPreviousExits).
    AppLogFile.start(this)
    configureDebugStrictMode()

    // Imports no longer revert later; drop any rollback an older version left behind.
    applicationScope.launch(Dispatchers.IO) {
      val _ = runCatching { SettingsRestoreGuard.discardLegacyRollback(this@App) }
    }

    // Initialize Koin
    startKoin {
      androidContext(this@App)
      modules(
        PreferencesModule,
        DatabaseModule,
        FileManagerModule,
        io.github.abhimanyuraj8252.ondalira.di.domainModule,
        io.github.abhimanyuraj8252.ondalira.di.DownloadModule,
      )
    }
    if (!BuildConfig.MPV_SUPPORTS_VULKAN) {
      getKoin().get<DecoderPreferences>().useVulkan.set(false)
    }
    val advancedPreferences = getKoin().get<AdvancedPreferences>()
    applicationScope.launch {
      advancedPreferences.debugLogSizeMb
        .changes()
        .distinctUntilChanged()
        .collect { AppLogBuffer.setCapacityMb(it) }
    }
    // Verbose logging is for debugging, where decoder, GPU driver and library lines matter too.
    applicationScope.launch {
      advancedPreferences.verboseLogging
        .changes()
        .distinctUntilChanged()
        .collect { LogcatTap.setEnabled(it) }
    }
    UiDiagnostics.init(this, applicationScope, advancedPreferences)
    // Hydrate profile store, attach persistent plugin broker, and wire live profile invalidation.
    io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginInvocationBroker.attach(this)
    io.github.abhimanyuraj8252.ondalira.ui.preferences.UserProfileStore.getActive(this)
    io.github.abhimanyuraj8252.ondalira.ui.preferences.UserProfileStore.registerSwitchListener { prev, next ->
      // Clear in-memory bitmap caches and stop active playback when entering restricted profiles.
      @Suppress("DEPRECATION")
      BitmapMemoryCaches.trimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
      if (next.kidSafeDefault || (prev == io.github.abhimanyuraj8252.ondalira.ui.preferences.AppUserProfile.GUEST && next != prev)) {
        val _ = runCatching { PlaybackSession.setPropertyBoolean("pause", true) }
      }
      if (next == io.github.abhimanyuraj8252.ondalira.ui.preferences.AppUserProfile.KIDS) {
        val current = PlaybackSession.state.value.currentItem
        if (current != null && !io.github.abhimanyuraj8252.ondalira.ui.preferences.ProfileIntentGuard.isExternalPathAllowed(this, current.originalUri)) {
          val _ = runCatching { PlaybackSession.command("stop") }
        }
      }
    }
    io.github.abhimanyuraj8252.ondalira.ui.preferences.UserProfileStore.registerGuestCleanupListener {
      applicationScope.launch(Dispatchers.IO) {
        val db = getKoin().get<io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase>()
        runCatching {
          db.videoDataDao().clearAllPlaybackStates("guest")
          db.recentlyPlayedDao().clearAll("guest")
          db.playlistDao().deleteAllPlaylistsForProfile("guest")
          db.playbackBookmarkDao().deleteAllPlainForProfile("guest")
          db.downloadItemDao().deleteAllForProfile("guest")
        }.onFailure { Log.w(TAG, "Guest session DB cleanup failed", it) }
      }
    }
    registerActivityLifecycleCallbacks(this)
    if (BuildConfig.ENABLE_UPDATE_FEATURE) {
      applicationScope.launch(Dispatchers.IO) {
        delay(1_500L)
        runCatching {
          io.github.abhimanyuraj8252.ondalira.domain.update.UpdateWork
            .monitor(this@App)
        }.onFailure { Log.w(TAG, "Update work monitoring stopped", it) }
      }
    }
    PlaybackSession.addObserver(PlaybackPerformanceTrace)
    startPlaybackPerformanceTracing()
    // A library initialized during startup may have replaced the handler; keep ours on top.
    CrashMonitor.ensureInstalled(this)
    CrashMonitor.recordPreviousExits(this)
    startIdleMpvCoreReaper()
    startWidgetUpdates()
    startWatchStatsTracking()
    applicationScope.launch(Dispatchers.IO) {
      delay(2_000L)
      runCatching {
        getKoin().get<io.github.abhimanyuraj8252.ondalira.domain.jellyfin.JellyfinOfflineSyncManager>().ensureStarted()
      }.onFailure { Log.w(TAG, "Failed to start Jellyfin offline sync manager", it) }
    }

    applicationScope.launch {
      runCatching {
        val preferences: PlayerPreferences = getKoin().get()
        val enableMediaInfo = preferences.enableMediaInfoIntent.get()
        val componentName = ComponentName(this@App, "io.github.abhimanyuraj8252.ondalira.ui.mediainfo.MediaInfoActivityAlias")
        val newState =
          if (enableMediaInfo) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
          } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
          }
        if (packageManager.getComponentEnabledSetting(componentName) != newState) {
          packageManager.setComponentEnabledSetting(
            componentName,
            newState,
            PackageManager.DONT_KILL_APP,
          )
        }
      }.onFailure { error ->
        Log.e(TAG, "Failed to initialize MediaInfoActivityAlias setting on launch", error)
      }
      runCatching {
        val preferences: PlayerPreferences = getKoin().get()
        val enableWebLinks = preferences.enableWebStreamLinkIntents.get()
        if (!BuildConfig.ENABLE_YTDLP) return@runCatching
        val componentName = ComponentName(this@App, "io.github.abhimanyuraj8252.ondalira.ui.player.WebStreamLinksActivityAlias")
        val newState =
          if (enableWebLinks) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
          } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
          }
        if (packageManager.getComponentEnabledSetting(componentName) != newState) {
          packageManager.setComponentEnabledSetting(
            componentName,
            newState,
            PackageManager.DONT_KILL_APP,
          )
        }
      }.onFailure { error ->
        Log.e(TAG, "Failed to initialize WebStreamLinksActivityAlias setting on launch", error)
      }
    }

    // TextMate grammar/theme assets for the script editor are initialized lazily on first use.
    // Metadata cache maintenance and native thumbnail startup are intentionally kept out of the
    // Application cold-start path so they cannot compete with first composition / first frame.

    // MediaStore is Android's source of truth for the normal library. Do not trigger a recursive
    // scan of the entire external-storage root from process startup: on large libraries that can
    // wake storage for minutes and duplicate work the platform already performs when media changes.
    // Explicit library refreshes and normal MediaStore notifications still invalidate app caches.
  }

  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    BitmapMemoryCaches.trimMemory(level)
  }

  @Suppress("DEPRECATION")
  override fun onLowMemory() {
    super.onLowMemory()
    BitmapMemoryCaches.trimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
  }

  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    PlaybackSession.updateStatisticsLanguage(this)
    MediaPlayerWidget.requestUpdate(this)
  }

  private fun startWidgetUpdates() {
    val appearancePreferences: AppearancePreferences = getKoin().get()
    applicationScope.launch {
      combine(
        appearancePreferences.darkMode.changes(),
        appearancePreferences.appTheme.changes(),
        appearancePreferences.customTheme.changes(),
        appearancePreferences.selectedCustomThemeName.changes(),
        appearancePreferences.amoledMode.changes(),
      ) { darkMode, appTheme, customTheme, selectedCustomThemeName, amoledMode ->
        WidgetAppearanceState(darkMode, appTheme, customTheme, selectedCustomThemeName, amoledMode)
      }.distinctUntilChanged().collect {
        MediaPlayerWidget.requestUpdate(this@App)
      }
    }
    applicationScope.launch {
      combine(PlaybackSession.state, PlaybackSession.queue) { state, queue -> state to queue }
        .distinctUntilChanged()
        .collect { MediaPlayerWidget.requestUpdate(this@App) }
    }
  }

  private fun startWatchStatsTracking() {
    applicationScope.launch {
      val repository = getKoin().get<io.github.abhimanyuraj8252.ondalira.repository.WatchStatsRepository>()
      var lastSessionKey: Triple<Long, Long, String>? = null
      combine(
        PlaybackSession.state,
        PlaybackSession.propBoolean["core-idle"],
        PlaybackSession.propBoolean["paused-for-cache"],
        repository.resetVersion,
      ) { state, coreIdle, pausedForCache, resetVersion ->
        WatchTrackingState(
          item = state.currentItem,
          generation = state.generation,
          phase = state.phase,
          paused = state.paused,
          stalled = coreIdle == true || pausedForCache == true,
          resetVersion = resetVersion,
        )
      }.distinctUntilChanged()
        .collectLatest { (item, generation, phase, paused, stalled, resetVersion) ->
          if (item == null || paused || stalled || phase !in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND)) {
            return@collectLatest
          }
          val sessionKey = Triple(resetVersion, generation, item.stableId)
          if (lastSessionKey != sessionKey) {
            repository.recordSession(item)
            lastSessionKey = sessionKey
          }
          var recordedAt = SystemClock.elapsedRealtime()
          try {
            while (true) {
              delay(WATCH_STATS_INTERVAL_MS)
              val now = SystemClock.elapsedRealtime()
              val elapsedSeconds = (now - recordedAt) / 1_000L
              recordedAt = now
              repository.recordPlayback(item, elapsedSeconds)
            }
          } finally {
            val remainder = (SystemClock.elapsedRealtime() - recordedAt) / 1_000L
            if (remainder > 0) {
              withContext(NonCancellable) { repository.recordPlayback(item, remainder) }
            }
          }
        }
    }
  }

  override fun onActivityStarted(activity: Activity) {
    UiDiagnostics.onActivityStarted(activity.javaClass.simpleName ?: activity.javaClass.name)
    isInForeground = true
    if (activity is PlayerActivity) PlaybackPerformanceTrace.mark("PLAYER_ACTIVITY_STARTED")
    if (startedActivityCount++ == 0) {
      mediaStoreLiveMonitor.start()
      getKoin().get<io.github.abhimanyuraj8252.ondalira.domain.syncplay.SyncplayManager>().onAppForegrounded()
      TvRemoteServer.onAppForeground(this)
      getKoin().get<io.github.abhimanyuraj8252.ondalira.sync.DeviceSyncManager>().onAppForeground()
      scheduleFastThumbnailWarmupOnce()
      scheduleMetadataMaintenanceOnce()
      scheduleImageCacheCleanupOnce()
    }
  }

  override fun onActivityStopped(activity: Activity) {
    UiDiagnostics.onActivityStopped(activity.javaClass.simpleName ?: activity.javaClass.name)
    if (activity is PlayerActivity) PlaybackPerformanceTrace.mark("PLAYER_ACTIVITY_STOPPED")
    startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
    if (startedActivityCount == 0 && !activity.isChangingConfigurations) {
      isInForeground = false
      mediaStoreLiveMonitor.stop()
      TvRemoteServer.onAppBackground(this)
      getKoin().get<io.github.abhimanyuraj8252.ondalira.sync.DeviceSyncManager>().onAppBackground()
      pauseVideoWhenBackgroundPlaybackDisabled(activity)
      getKoin().get<io.github.abhimanyuraj8252.ondalira.domain.syncplay.SyncplayManager>().onAppBackgrounded()
      scheduleSettingsAutoBackup()
    }
  }

  private fun scheduleSettingsAutoBackup() {
    val preferences = getKoin().get<AdvancedPreferences>()
    val folderUri = preferences.mpvConfStorageUri.get().takeIf(String::isNotBlank) ?: return
    if (!preferences.autoBackupEnabled.get() || !settingsAutoBackupRunning.compareAndSet(false, true)) return
    applicationScope.launch(Dispatchers.IO) {
      try {
        getKoin()
          .get<io.github.abhimanyuraj8252.ondalira.preferences.SettingsManager>()
          .autoBackupIfChanged(folderUri)
          .onFailure { error -> Log.e(TAG, "Automatic settings backup failed", error) }
      } finally {
        settingsAutoBackupRunning.set(false)
      }
    }
  }

  private fun pauseVideoWhenBackgroundPlaybackDisabled(activity: Activity) {
    val playerActivity = activity as? PlayerActivity ?: return
    if (playerActivity.isCurrentMediaKnownAudio()) return

    val isInPictureInPicture =
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && playerActivity.isInPictureInPictureMode
    if (isInPictureInPicture) return

    // The service already took the video over: the background switch is on, or a one-time request.
    if (playerActivity.continuesPlaybackInBackground()) return

    val state = PlaybackSession.state.value
    if (state.currentItem == null ||
      state.phase == PlaybackPhase.IDLE ||
      state.phase == PlaybackPhase.UNINITIALIZED
    ) {
      return
    }

    PlaybackSession.setPropertyBoolean("pause", true)
    playerActivity.abandonAudioFocus()
    Log.d(TAG, "Paused video because video background playback is disabled")
  }

  override fun onActivityPreCreated(
    activity: Activity,
    savedInstanceState: Bundle?,
  ) {
    if (activity is PlayerActivity) PlaybackPerformanceTrace.mark("PLAYER_ACTIVITY_CREATE_START")
  }

  override fun onActivityCreated(
    activity: Activity,
    savedInstanceState: Bundle?,
  ) {
    if (activity is PlayerActivity) PlaybackPerformanceTrace.mark("PLAYER_ACTIVITY_CREATE_END")
  }

  override fun onActivityResumed(activity: Activity) {
    UiDiagnostics.onActivityResumed(activity.javaClass.simpleName ?: activity.javaClass.name)
    TvInputDispatcher.onActivityResumed(activity)
    if (BuildConfig.ENABLE_UPDATE_FEATURE) {
      applicationScope.launch(Dispatchers.IO) {
        runCatching {
          io.github.abhimanyuraj8252.ondalira.domain.update.UpdateInstaller
            .onForeground(this@App)
        }.onFailure { Log.w(TAG, "Could not resume update installation", it) }
      }
    }
    when (activity) {
      is PlayerActivity -> {
        PlaybackPerformanceTrace.mark("PLAYER_ACTIVITY_RESUMED")
        activity.window.decorView.postOnAnimation {
          PlaybackPerformanceTrace.mark("PLAYER_FIRST_FRAME")
        }
      }
      is MainActivity -> {
        PlaybackPerformanceTrace.mark("MAIN_ACTIVITY_RESUMED")
        activity.window.decorView.postOnAnimation {
          PlaybackPerformanceTrace.mark("BROWSER_FIRST_FRAME")
        }
        // A crash the user never saw (background crash, native crash, ANR) is shown here once.
        CrashMonitor.presentPendingReport(activity)
      }
    }
  }

  override fun onActivityPrePaused(activity: Activity) {
    if (activity is PlayerActivity) PlaybackPerformanceTrace.begin("ON_PAUSE")
  }

  override fun onActivityPaused(activity: Activity) {
    UiDiagnostics.onActivityPaused(activity.javaClass.simpleName ?: activity.javaClass.name)
    TvInputDispatcher.onActivityPaused(activity)
  }

  override fun onActivityPostPaused(activity: Activity) {
    if (activity is PlayerActivity) PlaybackPerformanceTrace.end("ON_PAUSE")
  }

  override fun onActivityPreStopped(activity: Activity) {
    if (activity is PlayerActivity) PlaybackPerformanceTrace.begin("ON_STOP")
  }

  override fun onActivityPostStopped(activity: Activity) {
    if (activity is PlayerActivity) PlaybackPerformanceTrace.end("ON_STOP")
  }

  override fun onActivitySaveInstanceState(
    activity: Activity,
    outState: Bundle,
  ) = Unit

  override fun onActivityPreDestroyed(activity: Activity) {
    if (activity is PlayerActivity) PlaybackPerformanceTrace.begin("ON_DESTROY")
  }

  override fun onActivityDestroyed(activity: Activity) = Unit

  override fun onActivityPostDestroyed(activity: Activity) {
    if (activity is PlayerActivity) PlaybackPerformanceTrace.end("ON_DESTROY")
  }

  private fun startIdleMpvCoreReaper() {
    applicationScope.launch {
      combine(PlaybackSession.state, PlaybackActivityOwner.hasOwner) { state, hasOwner ->
        !hasOwner &&
          state.phase == PlaybackPhase.IDLE &&
          state.currentItem == null &&
          !state.surfaceAttached &&
          PlaybackSession.isInitialized
      }.distinctUntilChanged().collectLatest { isFullyIdle ->
        if (!isFullyIdle) return@collectLatest

        delay(IDLE_MPV_CORE_GRACE_MS)

        if (PlaybackSession.destroyIfIdle()) {
          Log.d(TAG, "Destroying libmpv after idle grace period")
        }
      }
    }
  }

  private fun startPlaybackPerformanceTracing() {
    applicationScope.launch {
      var previousPhase: PlaybackPhase? = null
      var previousSurfaceAttached: Boolean? = null
      var previousGeneration = -1L
      PlaybackSession.state.collect { state ->
        if (state.phase != previousPhase) {
          PlaybackPerformanceTrace.mark("SESSION_PHASE", state.phase.name)
          previousPhase = state.phase
        }
        if (state.surfaceAttached != previousSurfaceAttached) {
          PlaybackPerformanceTrace.mark(
            if (state.surfaceAttached) "SURFACE_BOUND" else "SURFACE_UNBOUND",
            "generation=${state.generation}",
          )
          previousSurfaceAttached = state.surfaceAttached
        }
        if (state.generation != previousGeneration) {
          PlaybackPerformanceTrace.mark("SESSION_GENERATION", state.generation.toString())
          previousGeneration = state.generation
        }
      }
    }
  }

  private fun configureDebugStrictMode() {
    if (!BuildConfig.DEBUG) return

    StrictMode.setThreadPolicy(
      StrictMode.ThreadPolicy
        .Builder()
        .detectAll()
        .penaltyLog()
        .build(),
    )
    StrictMode.setVmPolicy(
      StrictMode.VmPolicy
        .Builder()
        .detectAll()
        .penaltyLog()
        .build(),
    )
  }

  private fun scheduleFastThumbnailWarmupOnce() {
    if (!fastThumbnailsStarted.compareAndSet(false, true)) return
    applicationScope.launch(Dispatchers.Default) {
      try {
        delay(THUMBNAIL_WARMUP_DELAY_MS)
        FastThumbnails.initialize(this@App)
      } catch (cancellation: CancellationException) {
        fastThumbnailsStarted.set(false)
        throw cancellation
      } catch (error: Exception) {
        fastThumbnailsStarted.set(false)
        Log.w(TAG, "Deferred FastThumbnails initialization failed", error)
      }
    }
  }

  private fun scheduleMetadataMaintenanceOnce() {
    if (!metadataMaintenanceStarted.compareAndSet(false, true)) return
    applicationScope.launch(Dispatchers.IO) {
      try {
        delay(POST_START_MAINTENANCE_DELAY_MS)
        val metadataCache: VideoMetadataCacheRepository = getKoin().get()
        metadataCache.performMaintenance()
      } catch (cancellation: CancellationException) {
        metadataMaintenanceStarted.set(false)
        throw cancellation
      } catch (error: Exception) {
        metadataMaintenanceStarted.set(false)
        Log.w(TAG, "Deferred metadata maintenance failed", error)
      }
    }
  }

  private fun scheduleImageCacheCleanupOnce() {
    if (!imageCacheCleanupStarted.compareAndSet(false, true)) return
    applicationScope.launch(Dispatchers.IO) {
      try {
        delay(POST_START_MAINTENANCE_DELAY_MS)
        io.github.abhimanyuraj8252.ondalira.domain.archive.ZipArchiveMedia.clearLegacyCache(
          this@App,
          PlaybackSession.state.value.currentItem
            ?.originalUri,
        )
        val imageRepository: NetworkImageRepository = getKoin().get()
        imageRepository.evictStaleImageCaches()
        io.github.abhimanyuraj8252.ondalira.presentation.components.RemoteImageLoader
          .trimDiskCache(this@App)
        Log.d(TAG, "Network image cache cleanup completed")
      } catch (cancellation: CancellationException) {
        imageCacheCleanupStarted.set(false)
        throw cancellation
      } catch (error: Exception) {
        imageCacheCleanupStarted.set(false)
        Log.w(TAG, "Network image cache cleanup failed", error)
      }
    }
  }

  /** Starts saved-share auto-connect in process scope so Activity recreation cannot cancel it. */
  internal fun autoConnectNetworksOnce() {
    if (!networkAutoConnectStarted.compareAndSet(false, true)) return

    applicationScope.launch {
      try {
        delay(500)
        val repository = getKoin().get<NetworkRepository>()
        repository.getAutoConnectConnections().forEach { connection ->
          Log.d(TAG, "Auto-connecting to network share: ${connection.name}")
          repository
            .connect(connection)
            .onFailure { error ->
              Log.e(TAG, "Auto-connect failed for ${connection.name}: ${error.message}")
            }
        }
      } catch (cancellation: CancellationException) {
        networkAutoConnectStarted.set(false)
        throw cancellation
      } catch (error: Exception) {
        networkAutoConnectStarted.set(false)
        Log.e(TAG, "Failed to auto-connect saved network shares", error)
      }
    }
  }

  /**
   * Resolves [org.koin.core.Koin] from the global context. Safe to call only
   * after [startKoin] has completed (which it has, synchronously, at the top
   * of [onCreate]).
   */
  private fun getKoin() = GlobalContext.get()
}
