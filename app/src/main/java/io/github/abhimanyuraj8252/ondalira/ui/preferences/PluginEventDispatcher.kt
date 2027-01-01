// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import android.os.SystemClock
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackPhase
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackSession
import `is`.xyz.mpv.MPVLib
import `is`.xyz.mpv.MPVNode
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Auto-dispatch of playback lifecycle events to `events.subscribe` bundles.
 *
 * Until now an `onEvent(ctx, event)` bundle only ran when the user tapped its
 * action button in the chapters sheet (PlayerSheets -> [BundleActions.execute]).
 * This file adds the missing host side: real playback transitions are turned
 * into events and fanned out to subscribed bundles without any tap.
 *
 * Subscription convention (no manifest schema change, no edit to existing
 * execution code): a bundle subscribes to an event by declaring a manifest
 * action whose id is the event's [PluginPlaybackEvent.actionId]
 * (e.g. `playback_started`) and shipping an `onEvent(ctx, event)` entry.
 * The underscore form is required by the existing runtime: [BundleActions]
 * passes the action id itself as the event name, and `TimeScript.runEvent`
 * only accepts `[A-Za-z][A-Za-z0-9_]{0,31}` — a dotted id such as
 * `playback.started` would throw inside execute() and count as a plugin
 * failure towards quarantine. The canonical dotted name is kept here for
 * documentation/logging; the string delivered to JS is the action id.
 *
 * Layers, top to bottom:
 *  - [PluginPlaybackEvent] / [PluginEventContext]: the event vocabulary.
 *    Only events the player can really produce are listed (see each entry).
 *  - [PluginEventGate] + [PluginEventDebouncer] + [PluginPlaybackTransitionTracker]:
 *    pure logic, no Android types, clock injected — unit-tested directly.
 *  - [PluginEventDispatcher]: coroutine shell. Takes a bundle-list provider
 *    and an execute lambda instead of hard-depending on [BundleActions], so
 *    gating/debounce/ordering stay testable and there is no package cycle.
 *  - [PluginPlaybackEventBridge]: the only Android/player-aware part. Wires
 *    [PlaybackSession] state/property flows and the raw mpv END_FILE observer
 *    into a dispatcher whose execute lambda is [BundleActions.execute].
 *
 * Error isolation / quarantine are deliberately NOT reimplemented here:
 * [BundleActions.execute] already converts plugin failures into a
 * `false to reason` result, increments the persisted failure count, disables
 * + denies the bundle at 3 failures, and records the failure in
 * [PluginInvocationBroker] (quarantine at the same threshold). The bridge
 * re-queries [BundleActions.available] for every dispatched event, and
 * available() already filters out disabled, denied, quarantined,
 * failureCount >= 3, dependency-broken and globally-paused bundles — so a
 * bundle quarantined by one event is simply absent from the next dispatch.
 * The dispatcher only adds per-bundle try/catch so one throwing execute
 * lambda can never block the remaining bundles or kill the dispatch loop.
 *
 * Executions are strictly serialized (one bundle at a time, events in offer
 * order): the JS sandbox gate in TimeScript is a single tryLock, so parallel
 * executions would fail with "Busy" and those failures would count towards
 * quarantine. Serial dispatch is a correctness requirement, not a style pick.
 */

/**
 * Playback events that can really be observed from [PlaybackSession] today.
 * Anything not derivable from session state, observed mpv properties, or the
 * forwarded mpv event stream is intentionally absent rather than faked.
 */
internal enum class PluginPlaybackEvent(
  /** Canonical dotted name (docs/logging). Never sent to JS; see file header. */
  val canonicalName: String,
  /** Manifest action id a bundle declares to subscribe; also the JS event string. */
  val actionId: String,
  /** Minimum spacing between two dispatches of this type (storm protection). */
  val defaultMinIntervalMs: Long,
  /** True when the event may fire at most once per load generation. */
  val oncePerGeneration: Boolean,
) {
  /**
   * First PLAYBACK_RESTART of a load: `PlaybackSessionState.playbackStartedAtMs`
   * goes null -> non-null for the generation. Fires even if the file loaded
   * paused (position restore); the following unpause is [RESUMED].
   */
  STARTED("playback.started", "playback_started", 0L, true),

  /** `paused` false -> true after [STARTED], while READY/BACKGROUND. */
  PAUSED("playback.paused", "playback_paused", 750L, false),

  /** `paused` true -> false after [STARTED], while READY/BACKGROUND. */
  RESUMED("playback.resumed", "playback_resumed", 750L, false),

  /**
   * Natural end of file only: forwarded MPV_EVENT_END_FILE whose reason is EOF
   * (`PlaybackSession.isNaturalEndFile`). User stop/quit/error/redirect never
   * produce this. The raw observer is used instead of state transitions
   * because StateFlow conflation can skip the intermediate IDLE state when
   * the queue auto-advances to the next item.
   */
  COMPLETED("playback.completed", "playback_completed", 0L, true),

  /**
   * mpv `chapter` property index changes after the post-start baseline
   * (chapter passing during playback, or a seek into another chapter).
   * Files without chapters never produce it. The chapter index itself is
   * host-side only for now: the JS ctx built by [BundleActions.execute] has
   * no chapter field, so plugins see the new positionMs, not the index.
   */
  CHAPTER_CHANGED("chapter.changed", "chapter_changed", 1_000L, false),

  /**
   * Selected audio (`aid`) or subtitle (`sid`) track changes after the
   * post-start baseline. `vid` is deliberately excluded: the host suspends
   * and restores the video track on surface detach/attach, which would
   * otherwise emit false track changes on every background/foreground cycle.
   * Which track changed is host-side only (same ctx limitation as chapters).
   */
  TRACK_CHANGED("track.changed", "track_changed", 1_000L, false),
}

/** Host-side snapshot attached to an event at offer time. */
internal data class PluginEventContext(
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val mediaTitle: String = "",
  /** PlaybackSession load generation the event belongs to; 0 = unknown. */
  val sessionGeneration: Long = 0L,
  /** Host-side detail (e.g. "chapter=3", "aid=2 sid=no"); not sent to JS. */
  val detail: String = "",
)

/** One offered event travelling through the debouncer into dispatch. */
internal data class PluginEventEnvelope(
  val event: PluginPlaybackEvent,
  val context: PluginEventContext,
  val offeredAtMs: Long,
  val sequence: Long,
)

/**
 * Pure eligibility gate for auto-dispatch. A bundle receives an event only
 * when ALL of these hold:
 *  - enabled, with a granting scope, and `events.subscribe` declared+granted
 *    (via [PluginPermissionBroker], the same broker execute() re-checks);
 *  - it declares a manifest action with the event's action id (subscription);
 *  - failureCount < 3 (mirrors [BundleActions.available]; the persisted
 *    quarantine set itself is checked by available() in the bridge provider);
 *  - grant scope is not "Allow once": execute() claims and consumes an
 *    Allow-once grant (disables + denies the bundle), and an automatic event
 *    must never burn a grant the user gave for a manual tap.
 */
internal object PluginEventGate {
  fun isEligible(bundle: InstalledBundleV2, event: PluginPlaybackEvent): Boolean {
    if (!bundle.enabled) return false
    if (bundle.grantScope !in PluginPermissionBroker.grantingScopes) return false
    if (bundle.grantScope == "Allow once") return false
    if (PluginWatchdog.isQuarantined(bundle)) return false
    if (bundle.manifest.actions.none { it.id == event.actionId }) return false
    return PluginPermissionBroker.isAllowed(bundle, "events.subscribe")
  }

  fun eligible(bundles: List<InstalledBundleV2>, event: PluginPlaybackEvent): List<InstalledBundleV2> =
    bundles.filter { isEligible(it, event) }
}

internal enum class PluginEventOfferResult {
  /** Queued for dispatch. */
  ACCEPTED,

  /** Same type already pending: payload replaced with the latest, queue position kept. */
  COALESCED,

  /** Queue at cap and this event may not evict another: dropped. */
  DROPPED_STORM,

  /** Once-per-generation event already pending/dispatched for this generation. */
  DROPPED_DUPLICATE,
}

/**
 * Pure debounce/coalesce/storm gate. All time is injected (`nowMs`, any
 * monotonic clock); no Android, no coroutines, fully deterministic in tests.
 *
 * Semantics:
 *  - Pending events coalesce per type: a second offer of a type that is
 *    still pending replaces its payload (latest chapter/track/position wins)
 *    but keeps the original queue position, so cross-type ordering is the
 *    order types were first offered. Pending size is therefore bounded by
 *    the number of event types even before [queueCap] applies.
 *  - Trailing-edge min interval: a type dispatches at most once per
 *    min-interval window; offers inside the window stay pending and dispatch
 *    when the window opens (the final state is never lost, unlike a
 *    leading-edge drop). Strict FIFO: only the queue head may dispatch, so
 *    a debounced head delays later events by at most its window (<= 1 s with
 *    the defaults) instead of letting them overtake it out of order.
 *  - [queueCap] bounds pending types; when full, a once-per-generation
 *    terminal event (started/completed) evicts the oldest pending event
 *    rather than being lost, anything else is [PluginEventOfferResult.DROPPED_STORM].
 *  - Once-per-generation events dedupe per (type, generation), pending or
 *    already dispatched. Generation 0 (unknown) never dedupes.
 *
 * Not thread-safe by itself; [PluginEventDispatcher] synchronizes on it.
 */
internal class PluginEventDebouncer(
  private val queueCap: Int = DEFAULT_QUEUE_CAP,
  private val minIntervalMs: (PluginPlaybackEvent) -> Long = { it.defaultMinIntervalMs },
) {
  private val pending = LinkedHashMap<PluginPlaybackEvent, PluginEventEnvelope>()
  private val lastDispatchedAtMs = HashMap<PluginPlaybackEvent, Long>()
  private val lastOnceGeneration = HashMap<PluginPlaybackEvent, Long>()
  private var nextSequence = 0L

  val pendingCount: Int get() = pending.size

  fun offer(
    event: PluginPlaybackEvent,
    context: PluginEventContext,
    nowMs: Long,
  ): PluginEventOfferResult {
    if (event.oncePerGeneration && context.sessionGeneration != 0L &&
      lastOnceGeneration[event] == context.sessionGeneration
    ) {
      return PluginEventOfferResult.DROPPED_DUPLICATE
    }
    val envelope = PluginEventEnvelope(event, context, nowMs, nextSequence++)
    val existing = pending[event]
    if (existing != null) {
      // Latest payload wins; original sequence/position keeps FIFO ordering.
      pending[event] = envelope.copy(sequence = existing.sequence, offeredAtMs = existing.offeredAtMs)
      if (event.oncePerGeneration && context.sessionGeneration != 0L) {
        lastOnceGeneration[event] = context.sessionGeneration
      }
      return PluginEventOfferResult.COALESCED
    }
    if (pending.size >= queueCap) {
      if (!event.oncePerGeneration || pending.isEmpty()) return PluginEventOfferResult.DROPPED_STORM
      // Terminal events evict the oldest pending event instead of being lost.
      pending.remove(pending.keys.first())
    }
    pending[event] = envelope
    if (event.oncePerGeneration && context.sessionGeneration != 0L) {
      lastOnceGeneration[event] = context.sessionGeneration
    }
    return PluginEventOfferResult.ACCEPTED
  }

  /**
   * Removes and returns every envelope dispatchable at [nowMs], in offer
   * order, stopping at the first head still inside its min-interval window.
   * Returned envelopes stamp their type's last-dispatch time as [nowMs].
   */
  fun drainReady(nowMs: Long): List<PluginEventEnvelope> {
    val ready = mutableListOf<PluginEventEnvelope>()
    while (true) {
      val head = pending.values.firstOrNull() ?: break
      val last = lastDispatchedAtMs[head.event]
      if (last != null && nowMs - last < minIntervalMs(head.event)) break
      pending.remove(head.event)
      lastDispatchedAtMs[head.event] = nowMs
      ready += head
    }
    return ready
  }

  /** When the pending head becomes dispatchable, or null when queue is empty. */
  fun nextReadyAtMs(nowMs: Long): Long? {
    val head = pending.values.firstOrNull() ?: return null
    val last = lastDispatchedAtMs[head.event] ?: return nowMs
    return maxOf(nowMs, last + minIntervalMs(head.event))
  }

  fun clear() {
    pending.clear()
  }

  companion object {
    const val DEFAULT_QUEUE_CAP = 16
  }
}

/** Minimal session snapshot the transition tracker needs; bridge builds it. */
internal data class PluginSessionSnapshot(
  val generation: Long,
  /** Phase READY or BACKGROUND (a loaded file is the active one). */
  val ready: Boolean,
  val paused: Boolean,
  /** playbackStartedAtMs != null for this generation. */
  val started: Boolean,
)

/**
 * Pure transition detector: session snapshots + chapter/track observations in,
 * events out. Keeps per-generation baselines so load-time property churn
 * (initial track selection, restore seeks, chapter 0) never emits events;
 * only changes after the started baseline do.
 */
internal class PluginPlaybackTransitionTracker {
  private var generation = 0L
  private var started = false
  private var lastPaused: Boolean? = null
  private var chapterBaseline: Int? = null
  private var trackBaseline: Pair<String, String>? = null
  private var lastCompletedGeneration = 0L

  /** Events implied by one session-state snapshot, in firing order. */
  fun onSession(snapshot: PluginSessionSnapshot): List<PluginPlaybackEvent> {
    if (snapshot.generation != generation) {
      generation = snapshot.generation
      started = false
      lastPaused = null
      chapterBaseline = null
      trackBaseline = null
    }
    if (!snapshot.ready || !snapshot.started) {
      // Loading/stopping/idle/error, or loaded but not yet restarted: no
      // pause/resume semantics yet. Baselines keep tracking silently via
      // onChapter/onTracks; started stays latched for this generation.
      if (!snapshot.ready) lastPaused = null
      return emptyList()
    }
    val events = mutableListOf<PluginPlaybackEvent>()
    if (!started) {
      started = true
      events += PluginPlaybackEvent.STARTED
      lastPaused = snapshot.paused
      return events
    }
    val previousPaused = lastPaused
    lastPaused = snapshot.paused
    if (previousPaused != null && previousPaused != snapshot.paused) {
      events += if (snapshot.paused) PluginPlaybackEvent.PAUSED else PluginPlaybackEvent.RESUMED
    }
    return events
  }

  /** Chapter index observation; null/negative means "no chapter" and is ignored. */
  fun onChapter(generation: Long, chapterIndex: Int?): PluginPlaybackEvent? {
    if (generation != this.generation || chapterIndex == null || chapterIndex < 0) return null
    val baseline = chapterBaseline
    chapterBaseline = chapterIndex
    if (!started || baseline == null || baseline == chapterIndex) return null
    return PluginPlaybackEvent.CHAPTER_CHANGED
  }

  /** Selected audio/subtitle track ids ("no" when none selected). */
  fun onTracks(generation: Long, audioTrackId: String, subtitleTrackId: String): PluginPlaybackEvent? {
    if (generation != this.generation) return null
    val current = audioTrackId to subtitleTrackId
    val baseline = trackBaseline
    trackBaseline = current
    if (!started || baseline == null || baseline == current) return null
    return PluginPlaybackEvent.TRACK_CHANGED
  }

  /** Natural EOF for [generation]; fires once per generation, even if the
   *  IDLE state snapshot was already processed (observer/state race). */
  fun onNaturalEnd(generation: Long): PluginPlaybackEvent? {
    if (generation == 0L || generation == lastCompletedGeneration) return null
    lastCompletedGeneration = generation
    return PluginPlaybackEvent.COMPLETED
  }
}

/** Counters for diagnostics/tests; a plain snapshot, not live state. */
internal data class PluginEventDispatcherStats(
  val offered: Long = 0L,
  val coalesced: Long = 0L,
  val droppedStorm: Long = 0L,
  val droppedDuplicate: Long = 0L,
  val dispatchedEvents: Long = 0L,
  val executedBundles: Long = 0L,
  val deniedBundles: Long = 0L,
  val failedBundles: Long = 0L,
)

/**
 * Coroutine shell around [PluginEventDebouncer] + [PluginEventGate].
 *
 * [bundlesProvider] is re-queried for every dispatched event (fresh
 * enabled/quarantine/grant state; the bridge passes
 * `{ BundleActions.available(context) }`). [execute] runs one bundle for one
 * event and returns execute()'s `success to message` pair; throwing is
 * isolated per bundle. Dispatch runs on [ioDispatcher] inside [scope];
 * [onEvent] itself is non-blocking and safe from any thread (mpv observer
 * thread, main thread, collectors).
 */
internal class PluginEventDispatcher(
  private val scope: CoroutineScope,
  private val bundlesProvider: () -> List<InstalledBundleV2>,
  private val execute: suspend (
    bundle: InstalledBundleV2,
    event: PluginPlaybackEvent,
    context: PluginEventContext,
  ) -> Pair<Boolean, String>,
  private val clockMs: () -> Long = { System.currentTimeMillis() },
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
  private val debouncer: PluginEventDebouncer = PluginEventDebouncer(),
) {
  private val wakeups = Channel<Unit>(Channel.CONFLATED)
  private var job: Job? = null

  @Volatile
  private var stats = PluginEventDispatcherStats()

  fun stats(): PluginEventDispatcherStats = stats

  /** Idempotent. The loop lives in [scope]; cancelling the scope stops it. */
  fun start() {
    if (job?.isActive == true) return
    job = scope.launch(ioDispatcher) { runLoop() }
  }

  fun stop() {
    job?.cancel()
    job = null
    synchronized(debouncer) { debouncer.clear() }
  }

  /** Offer one event. Returns the debouncer verdict; never blocks. */
  fun onEvent(
    event: PluginPlaybackEvent,
    context: PluginEventContext = PluginEventContext(),
  ): PluginEventOfferResult {
    val result = synchronized(debouncer) { debouncer.offer(event, context, clockMs()) }
    stats = when (result) {
      PluginEventOfferResult.ACCEPTED -> stats.copy(offered = stats.offered + 1)
      PluginEventOfferResult.COALESCED ->
        stats.copy(offered = stats.offered + 1, coalesced = stats.coalesced + 1)
      PluginEventOfferResult.DROPPED_STORM ->
        stats.copy(offered = stats.offered + 1, droppedStorm = stats.droppedStorm + 1)
      PluginEventOfferResult.DROPPED_DUPLICATE ->
        stats.copy(offered = stats.offered + 1, droppedDuplicate = stats.droppedDuplicate + 1)
    }
    wakeups.trySend(Unit)
    return result
  }

  private suspend fun runLoop() {
    while (scope.isActive) {
      val now = clockMs()
      val ready = synchronized(debouncer) { debouncer.drainReady(now) }
      for (envelope in ready) dispatch(envelope)
      val nextReadyAt = synchronized(debouncer) { debouncer.nextReadyAtMs(clockMs()) }
      val waitMs = when {
        nextReadyAt == null -> null // queue empty: sleep until next offer
        else -> (nextReadyAt - clockMs()).coerceAtLeast(1L)
      }
      if (waitMs == null) {
        wakeups.receive()
      } else {
        // Trailing-edge timer, cut short by any new offer.
        withTimeoutOrNull(waitMs) { wakeups.receive() }
        delay(1L) // let the injected clock pass the window edge before draining
      }
    }
  }

  private suspend fun dispatch(envelope: PluginEventEnvelope) {
    stats = stats.copy(dispatchedEvents = stats.dispatchedEvents + 1)
    val bundles = try {
      bundlesProvider()
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      // A broken provider (e.g. store read failure) drops this event only;
      // the loop and later events are unaffected.
      stats = stats.copy(failedBundles = stats.failedBundles + 1)
      return
    }
    // Sequential on purpose: the JS sandbox gate is a single tryLock, so
    // parallel bundle executions would fail as "Busy" and count towards
    // quarantine (see file header).
    for (bundle in PluginEventGate.eligible(bundles, envelope.event)) {
      try {
        val (success, _) = execute(bundle, envelope.event, envelope.context)
        stats = if (success) {
          stats.copy(executedBundles = stats.executedBundles + 1)
        } else {
          // Denied or plugin error: execute() already logged it and applied
          // failure/quarantine bookkeeping; nothing more to do here.
          stats.copy(deniedBundles = stats.deniedBundles + 1)
        }
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        // Error isolation: one bundle never blocks the rest of the fan-out.
        stats = stats.copy(failedBundles = stats.failedBundles + 1)
      }
    }
  }
}

/**
 * Android/player wiring: [PlaybackSession] -> [PluginEventDispatcher] ->
 * [BundleActions.execute]. This is the only part a coordinator hooks up:
 *
 * ```
 * // MediaPlaybackService.startPlaybackObservers(), after the guard:
 * pluginEventBridge.start(serviceScope)
 * // MediaPlaybackService.onDestroy():
 * pluginEventBridge.stop()
 * ```
 *
 * [start] is restartable with a fresh scope (the service replaces its scope
 * on rearm); calling it again cancels the previous collectors/observer.
 * Events keep flowing while playback is backgrounded because the service —
 * not an Activity — owns this bridge.
 */
internal class PluginPlaybackEventBridge(context: Context) {
  // runCatching, not `?:`: on a not-yet-attached ContextWrapper (e.g. a
  // Service still in its constructor) getApplicationContext() itself throws
  // NPE instead of returning null. Falling back to the wrapper is safe: it
  // delegates to the base context once attach happens. Callers should still
  // construct this after attach (MediaPlaybackService does, via lazy).
  private val appContext = runCatching { context.applicationContext }.getOrNull() ?: context
  private val tracker = PluginPlaybackTransitionTracker()
  private var dispatcher: PluginEventDispatcher? = null
  private var jobs: List<Job> = emptyList()
  private var observerRegistered = false

  // Last known item snapshot, so COMPLETED still carries title/duration
  // after the session has already cleared the finished item.
  @Volatile
  private var lastGeneration = 0L

  @Volatile
  private var lastTitle = ""

  @Volatile
  private var lastDurationMs = 0L

  private val mpvObserver = object : MPVLib.EventObserver {
    override fun eventProperty(property: String) {}
    override fun eventProperty(property: String, value: Long) {}
    override fun eventProperty(property: String, value: Boolean) {}
    override fun eventProperty(property: String, value: String) {}
    override fun eventProperty(property: String, value: Double) {}
    override fun eventProperty(property: String, value: MPVNode) {}

    override fun event(eventId: Int, data: MPVNode) {
      if (eventId != MPVLib.MpvEvent.MPV_EVENT_END_FILE) return
      if (!PlaybackSession.isNaturalEndFile(data)) return
      val generation = lastGeneration
      val event = synchronized(tracker) { tracker.onNaturalEnd(generation) } ?: return
      dispatcher?.onEvent(
        event,
        PluginEventContext(
          positionMs = lastDurationMs,
          durationMs = lastDurationMs,
          mediaTitle = lastTitle,
          sessionGeneration = generation,
          detail = "eof",
        ),
      )
    }
  }

  fun start(scope: CoroutineScope) {
    stop()
    val created = PluginEventDispatcher(
      scope = scope,
      bundlesProvider = { BundleActions.available(appContext) },
      execute = { bundle, event, eventContext ->
        BundleActions.execute(
          context = appContext,
          bundle = bundle,
          position = eventContext.positionMs.coerceAtLeast(0L),
          invocationId = UUID.randomUUID().toString(),
          actionId = event.actionId,
          snapshotSessionId = eventContext.sessionGeneration.toString(),
          // COMPLETED belongs to the finished generation; the queue may
          // already have advanced, and that must not stale-reject it. Every
          // other event is rejected by execute() if its generation is no
          // longer the active one (denied result, no failure counted).
          activeSessionId = if (event == PluginPlaybackEvent.COMPLETED) {
            eventContext.sessionGeneration.toString()
          } else {
            PlaybackSession.state.value.generation.toString()
          },
          durationMs = eventContext.durationMs,
          mediaTitle = eventContext.mediaTitle,
        )
      },
      clockMs = { SystemClock.elapsedRealtime() },
    )
    dispatcher = created
    created.start()
    jobs = listOf(
      scope.launch { collectSessionState(created) },
      scope.launch { collectChapter(created) },
      scope.launch { collectTracks(created) },
    )
  }

  fun stop() {
    jobs.forEach { it.cancel() }
    jobs = emptyList()
    dispatcher?.stop()
    dispatcher = null
    if (observerRegistered) {
      PlaybackSession.removeObserver(mpvObserver)
      observerRegistered = false
    }
  }

  private fun contextFor(generation: Long, detail: String = ""): PluginEventContext {
    val positionSeconds = PlaybackSession.getCachedPropertyDouble("time-pos")
      ?.takeIf { it.isFinite() && it >= 0.0 }
    return PluginEventContext(
      positionMs = ((positionSeconds ?: 0.0) * 1000.0).toLong(),
      durationMs = lastDurationMs,
      mediaTitle = lastTitle,
      sessionGeneration = generation,
      detail = detail,
    )
  }

  private suspend fun collectSessionState(dispatcher: PluginEventDispatcher) {
    PlaybackSession.state.collect { session ->
      // A core shutdown clears PlaybackSession's observers; re-register for
      // the restarted core (same pattern as the service's ensureMpvObserver).
      if (session.phase == PlaybackPhase.UNINITIALIZED ||
        session.phase == PlaybackPhase.INITIALIZING
      ) {
        observerRegistered = false
      } else if (!observerRegistered) {
        PlaybackSession.addObserver(mpvObserver)
        observerRegistered = true
      }
      val item = session.currentItem
      if (session.generation != 0L && item != null) {
        lastGeneration = session.generation
        lastTitle = item.title.orEmpty()
        lastDurationMs = (item.durationSeconds ?: 0).toLong() * 1000L
      }
      val snapshot = PluginSessionSnapshot(
        generation = session.generation,
        ready = session.phase == PlaybackPhase.READY ||
          session.phase == PlaybackPhase.BACKGROUND,
        paused = session.paused,
        started = session.playbackStartedAtMs != null,
      )
      val events = synchronized(tracker) { tracker.onSession(snapshot) }
      for (event in events) {
        dispatcher.onEvent(event, contextFor(session.generation))
      }
    }
  }

  private suspend fun collectChapter(dispatcher: PluginEventDispatcher) {
    // Touching the property flow registers mpv observation for "chapter".
    PlaybackSession.propInt["chapter"].collect { chapter ->
      val generation = PlaybackSession.state.value.generation
      val event = synchronized(tracker) { tracker.onChapter(generation, chapter) }
        ?: return@collect
      dispatcher.onEvent(event, contextFor(generation, detail = "chapter=$chapter"))
    }
  }

  private suspend fun collectTracks(dispatcher: PluginEventDispatcher) {
    // Touching the property flows registers mpv observation for aid/sid.
    combine(
      PlaybackSession.propString["aid"],
      PlaybackSession.propString["sid"],
    ) { audio, subtitle -> (audio ?: "no") to (subtitle ?: "no") }
      .collect { (audio, subtitle) ->
        val generation = PlaybackSession.state.value.generation
        val event = synchronized(tracker) { tracker.onTracks(generation, audio, subtitle) }
          ?: return@collect
        dispatcher.onEvent(
          event,
          contextFor(generation, detail = "aid=$audio sid=$subtitle"),
        )
      }
  }
}
