// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Plugin event auto-dispatch: pure gate/debouncer/tracker logic (injected
 * clock, no Android) plus the coroutine shell with a fake execute lambda.
 */
class PluginEventDispatcherTest {

  private fun bundle(
    id: String = "dev.test.events",
    enabled: Boolean = true,
    grantScope: String = "While enabled",
    failureCount: Int = 0,
    permissions: List<String> = listOf("player.read", "ui.action", "events.subscribe"),
    actionIds: List<String> = listOf("playback_started", "playback_paused"),
  ) = InstalledBundleV2(
    manifest = PluginManifestV2(
      id = id,
      name = "Events $id",
      runtime = "js-module",
      entry = "main.mjs",
      permissions = permissions,
      actions = actionIds.map { PluginActionSpec(it, "player.more", it) },
    ),
    sha256 = "0".repeat(64),
    sizeBytes = 1,
    files = listOf("manifest.json", "main.mjs"),
    entryPreview = "",
    enabled = enabled,
    grantScope = grantScope,
    failureCount = failureCount,
  )

  private fun ctx(generation: Long = 1L, positionMs: Long = 0L) =
    PluginEventContext(positionMs = positionMs, sessionGeneration = generation)

  // ---- PluginEventGate -----------------------------------------------------

  @Test fun gateAdmitsEnabledGrantedSubscriber() {
    assertTrue(PluginEventGate.isEligible(bundle(), PluginPlaybackEvent.STARTED))
    assertTrue(
      PluginEventGate.isEligible(
        bundle(grantScope = "Always"),
        PluginPlaybackEvent.PAUSED,
      ),
    )
  }

  @Test fun gateRejectsDisabledDeniedAndAllowOnce() {
    assertFalse(PluginEventGate.isEligible(bundle(enabled = false), PluginPlaybackEvent.STARTED))
    assertFalse(PluginEventGate.isEligible(bundle(grantScope = "Deny"), PluginPlaybackEvent.STARTED))
    // Auto-dispatch must never burn an Allow-once grant meant for a tap.
    assertFalse(
      PluginEventGate.isEligible(bundle(grantScope = "Allow once"), PluginPlaybackEvent.STARTED),
    )
  }

  @Test fun gateRequiresEventsSubscribePermission() {
    val noPermission = bundle(permissions = listOf("player.read", "ui.action"))
    assertFalse(PluginEventGate.isEligible(noPermission, PluginPlaybackEvent.STARTED))
  }

  @Test fun gateRequiresDeclaredActionForThatEvent() {
    // Subscribed to started/paused only: completed must not reach it.
    assertFalse(PluginEventGate.isEligible(bundle(), PluginPlaybackEvent.COMPLETED))
    assertFalse(PluginEventGate.isEligible(bundle(actionIds = listOf("act")), PluginPlaybackEvent.STARTED))
  }

  @Test fun gateRejectsQuarantineThresholdFailures() {
    assertFalse(PluginEventGate.isEligible(bundle(failureCount = 3), PluginPlaybackEvent.STARTED))
    assertTrue(PluginEventGate.isEligible(bundle(failureCount = 2), PluginPlaybackEvent.STARTED))
  }

  @Test fun gateFiltersListPreservingOrder() {
    val a = bundle(id = "dev.test.a")
    val b = bundle(id = "dev.test.b", enabled = false)
    val c = bundle(id = "dev.test.c")
    assertEquals(
      listOf(a, c),
      PluginEventGate.eligible(listOf(a, b, c), PluginPlaybackEvent.STARTED),
    )
  }

  @Test fun eventActionIdsAreRunEventSafe() {
    // TimeScript.runEvent only accepts [A-Za-z][A-Za-z0-9_]{0,31}; a dotted
    // action id would throw inside execute() and count as a plugin failure.
    val safe = Regex("[A-Za-z][A-Za-z0-9_]{0,31}")
    for (event in PluginPlaybackEvent.entries) {
      assertTrue(event.actionId, safe.matches(event.actionId))
      assertTrue(event.canonicalName.contains('.'))
    }
  }

  // ---- PluginEventDebouncer ------------------------------------------------

  @Test fun debouncerDrainsImmediatelyWhenWindowOpen() {
    val debouncer = PluginEventDebouncer()
    assertEquals(
      PluginEventOfferResult.ACCEPTED,
      debouncer.offer(PluginPlaybackEvent.PAUSED, ctx(), nowMs = 0L),
    )
    val drained = debouncer.drainReady(nowMs = 0L)
    assertEquals(listOf(PluginPlaybackEvent.PAUSED), drained.map { it.event })
    assertEquals(0, debouncer.pendingCount)
    assertNull(debouncer.nextReadyAtMs(nowMs = 0L))
  }

  @Test fun debouncerTrailingEdgeCoalescesInsideWindow() {
    val debouncer = PluginEventDebouncer()
    debouncer.offer(PluginPlaybackEvent.CHAPTER_CHANGED, ctx(positionMs = 1_000L), nowMs = 0L)
    debouncer.drainReady(nowMs = 0L) // dispatched; 1s window starts

    // Two chapter changes inside the window coalesce to the latest payload.
    assertEquals(
      PluginEventOfferResult.ACCEPTED,
      debouncer.offer(PluginPlaybackEvent.CHAPTER_CHANGED, ctx(positionMs = 2_000L), nowMs = 100L),
    )
    assertEquals(
      PluginEventOfferResult.COALESCED,
      debouncer.offer(PluginPlaybackEvent.CHAPTER_CHANGED, ctx(positionMs = 3_000L), nowMs = 200L),
    )
    assertTrue(debouncer.drainReady(nowMs = 500L).isEmpty())
    assertEquals(1_000L, debouncer.nextReadyAtMs(nowMs = 500L))

    val drained = debouncer.drainReady(nowMs = 1_000L)
    assertEquals(1, drained.size)
    assertEquals(3_000L, drained.single().context.positionMs)
  }

  @Test fun debouncerCoalesceKeepsQueuePositionAndOrder() {
    val debouncer = PluginEventDebouncer()
    debouncer.offer(PluginPlaybackEvent.CHAPTER_CHANGED, ctx(positionMs = 1L), nowMs = 0L)
    debouncer.offer(PluginPlaybackEvent.PAUSED, ctx(), nowMs = 0L)
    debouncer.offer(PluginPlaybackEvent.CHAPTER_CHANGED, ctx(positionMs = 2L), nowMs = 0L)
    val drained = debouncer.drainReady(nowMs = 0L)
    assertEquals(
      listOf(PluginPlaybackEvent.CHAPTER_CHANGED, PluginPlaybackEvent.PAUSED),
      drained.map { it.event },
    )
    assertEquals(2L, drained.first().context.positionMs)
  }

  @Test fun debouncerHeadBlocksLaterEventsUntilWindowOpens() {
    val debouncer = PluginEventDebouncer()
    debouncer.offer(PluginPlaybackEvent.PAUSED, ctx(), nowMs = 0L)
    debouncer.drainReady(nowMs = 0L)

    // Paused again inside its 750ms window; chapter behind it is ready on
    // its own but must not overtake (strict FIFO ordering).
    debouncer.offer(PluginPlaybackEvent.PAUSED, ctx(), nowMs = 100L)
    debouncer.offer(PluginPlaybackEvent.CHAPTER_CHANGED, ctx(), nowMs = 100L)
    assertTrue(debouncer.drainReady(nowMs = 200L).isEmpty())
    assertEquals(750L, debouncer.nextReadyAtMs(nowMs = 200L))

    val drained = debouncer.drainReady(nowMs = 750L)
    assertEquals(
      listOf(PluginPlaybackEvent.PAUSED, PluginPlaybackEvent.CHAPTER_CHANGED),
      drained.map { it.event },
    )
  }

  @Test fun debouncerStormCapDropsAndTerminalEvicts() {
    val debouncer = PluginEventDebouncer(queueCap = 2)
    assertEquals(
      PluginEventOfferResult.ACCEPTED,
      debouncer.offer(PluginPlaybackEvent.PAUSED, ctx(), nowMs = 0L),
    )
    assertEquals(
      PluginEventOfferResult.ACCEPTED,
      debouncer.offer(PluginPlaybackEvent.RESUMED, ctx(), nowMs = 0L),
    )
    assertEquals(
      PluginEventOfferResult.DROPPED_STORM,
      debouncer.offer(PluginPlaybackEvent.CHAPTER_CHANGED, ctx(), nowMs = 0L),
    )
    // Completed is terminal: it evicts the oldest pending event, never lost.
    assertEquals(
      PluginEventOfferResult.ACCEPTED,
      debouncer.offer(PluginPlaybackEvent.COMPLETED, ctx(generation = 7L), nowMs = 0L),
    )
    assertEquals(
      listOf(PluginPlaybackEvent.RESUMED, PluginPlaybackEvent.COMPLETED),
      debouncer.drainReady(nowMs = 0L).map { it.event },
    )
  }

  @Test fun debouncerOncePerGenerationDedupes() {
    val debouncer = PluginEventDebouncer()
    assertEquals(
      PluginEventOfferResult.ACCEPTED,
      debouncer.offer(PluginPlaybackEvent.STARTED, ctx(generation = 5L), nowMs = 0L),
    )
    debouncer.drainReady(nowMs = 0L)
    assertEquals(
      PluginEventOfferResult.DROPPED_DUPLICATE,
      debouncer.offer(PluginPlaybackEvent.STARTED, ctx(generation = 5L), nowMs = 10L),
    )
    assertEquals(
      PluginEventOfferResult.ACCEPTED,
      debouncer.offer(PluginPlaybackEvent.STARTED, ctx(generation = 6L), nowMs = 10L),
    )
    // Unknown generation (0) never dedupes.
    val unknown = PluginEventDebouncer()
    unknown.offer(PluginPlaybackEvent.COMPLETED, ctx(generation = 0L), nowMs = 0L)
    unknown.drainReady(nowMs = 0L)
    assertEquals(
      PluginEventOfferResult.ACCEPTED,
      unknown.offer(PluginPlaybackEvent.COMPLETED, ctx(generation = 0L), nowMs = 0L),
    )
  }

  // ---- PluginPlaybackTransitionTracker -------------------------------------

  private fun snapshot(
    generation: Long = 1L,
    ready: Boolean = true,
    paused: Boolean = false,
    started: Boolean = true,
  ) = PluginSessionSnapshot(generation, ready, paused, started)

  @Test fun trackerStartedOnceThenPauseResume() {
    val tracker = PluginPlaybackTransitionTracker()
    assertEquals(listOf(PluginPlaybackEvent.STARTED), tracker.onSession(snapshot()))
    assertEquals(emptyList<PluginPlaybackEvent>(), tracker.onSession(snapshot()))
    assertEquals(listOf(PluginPlaybackEvent.PAUSED), tracker.onSession(snapshot(paused = true)))
    assertEquals(emptyList<PluginPlaybackEvent>(), tracker.onSession(snapshot(paused = true)))
    assertEquals(listOf(PluginPlaybackEvent.RESUMED), tracker.onSession(snapshot(paused = false)))
  }

  @Test fun trackerLoadedPausedStartsThenResumes() {
    val tracker = PluginPlaybackTransitionTracker()
    assertEquals(
      listOf(PluginPlaybackEvent.STARTED),
      tracker.onSession(snapshot(paused = true)),
    )
    assertEquals(listOf(PluginPlaybackEvent.RESUMED), tracker.onSession(snapshot(paused = false)))
  }

  @Test fun trackerSilentWhileLoadingAndResetsPerGeneration() {
    val tracker = PluginPlaybackTransitionTracker()
    assertEquals(
      emptyList<PluginPlaybackEvent>(),
      tracker.onSession(snapshot(ready = false, started = false)),
    )
    assertEquals(
      emptyList<PluginPlaybackEvent>(),
      tracker.onSession(snapshot(ready = true, started = false)),
    )
    assertEquals(listOf(PluginPlaybackEvent.STARTED), tracker.onSession(snapshot()))
    // Next load: started fires again for the new generation.
    assertEquals(
      listOf(PluginPlaybackEvent.STARTED),
      tracker.onSession(snapshot(generation = 2L)),
    )
  }

  @Test fun trackerChapterBaselineThenChangesOnly() {
    val tracker = PluginPlaybackTransitionTracker()
    // Before started: baseline tracks silently.
    assertNull(tracker.onChapter(generation = 1L, chapterIndex = 0))
    tracker.onSession(snapshot(generation = 1L))
    assertNull(tracker.onChapter(generation = 1L, chapterIndex = 0))
    assertEquals(
      PluginPlaybackEvent.CHAPTER_CHANGED,
      tracker.onChapter(generation = 1L, chapterIndex = 1),
    )
    assertNull(tracker.onChapter(generation = 1L, chapterIndex = 1))
    // No-chapter values and stale generations never emit.
    assertNull(tracker.onChapter(generation = 1L, chapterIndex = -1))
    assertNull(tracker.onChapter(generation = 1L, chapterIndex = null))
    assertNull(tracker.onChapter(generation = 99L, chapterIndex = 5))
  }

  @Test fun trackerTrackBaselineThenChangesOnly() {
    val tracker = PluginPlaybackTransitionTracker()
    assertNull(tracker.onTracks(generation = 1L, audioTrackId = "1", subtitleTrackId = "no"))
    tracker.onSession(snapshot(generation = 1L))
    assertNull(tracker.onTracks(generation = 1L, audioTrackId = "1", subtitleTrackId = "no"))
    assertEquals(
      PluginPlaybackEvent.TRACK_CHANGED,
      tracker.onTracks(generation = 1L, audioTrackId = "2", subtitleTrackId = "no"),
    )
    assertEquals(
      PluginPlaybackEvent.TRACK_CHANGED,
      tracker.onTracks(generation = 1L, audioTrackId = "2", subtitleTrackId = "3"),
    )
    assertNull(tracker.onTracks(generation = 99L, audioTrackId = "9", subtitleTrackId = "9"))
  }

  @Test fun trackerNaturalEndOncePerGeneration() {
    val tracker = PluginPlaybackTransitionTracker()
    tracker.onSession(snapshot(generation = 3L))
    // IDLE snapshot processed before the EOF observer callback: still fires.
    tracker.onSession(snapshot(generation = 3L, ready = false, paused = true, started = false))
    assertEquals(PluginPlaybackEvent.COMPLETED, tracker.onNaturalEnd(generation = 3L))
    assertNull(tracker.onNaturalEnd(generation = 3L))
    assertNull(tracker.onNaturalEnd(generation = 0L))
    assertEquals(PluginPlaybackEvent.COMPLETED, tracker.onNaturalEnd(generation = 4L))
  }

  // ---- PluginEventDispatcher shell -----------------------------------------

  private suspend fun awaitCondition(description: String, condition: () -> Boolean) {
    withTimeout(5_000L) {
      while (!condition()) delay(5L)
    }
    assertTrue(description, condition())
  }

  @Test fun dispatcherFansOutOnlyToEligibleInOrder() = runBlocking {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    try {
      val executed = mutableListOf<Pair<String, PluginPlaybackEvent>>()
      val eligible = bundle(id = "dev.test.eligible")
      val disabled = bundle(id = "dev.test.disabled", enabled = false)
      val dispatcher = PluginEventDispatcher(
        scope = scope,
        bundlesProvider = { listOf(disabled, eligible) },
        execute = { bundle, event, _ ->
          synchronized(executed) { executed += bundle.manifest.id to event }
          true to "ok"
        },
        debouncer = PluginEventDebouncer(minIntervalMs = { 0L }),
      )
      dispatcher.start()
      dispatcher.onEvent(PluginPlaybackEvent.STARTED, ctx(generation = 1L))
      dispatcher.onEvent(PluginPlaybackEvent.PAUSED, ctx(generation = 1L))
      // Not subscribed by the eligible bundle: dispatched, executed nowhere.
      dispatcher.onEvent(PluginPlaybackEvent.COMPLETED, ctx(generation = 1L))

      awaitCondition("two executions") {
        synchronized(executed) { executed.size } == 2 &&
          dispatcher.stats().dispatchedEvents == 3L
      }
      assertEquals(
        listOf(
          "dev.test.eligible" to PluginPlaybackEvent.STARTED,
          "dev.test.eligible" to PluginPlaybackEvent.PAUSED,
        ),
        synchronized(executed) { executed.toList() },
      )
      assertEquals(2L, dispatcher.stats().executedBundles)
      dispatcher.stop()
    } finally {
      scope.cancel()
    }
  }

  @Test fun dispatcherIsolatesThrowingBundleAndDeniedResult() = runBlocking {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    try {
      val executed = mutableListOf<String>()
      val throwing = bundle(id = "dev.test.throwing")
      val denied = bundle(id = "dev.test.denied")
      val healthy = bundle(id = "dev.test.healthy")
      val dispatcher = PluginEventDispatcher(
        scope = scope,
        bundlesProvider = { listOf(throwing, denied, healthy) },
        execute = { bundle, _, _ ->
          when (bundle.manifest.id) {
            "dev.test.throwing" -> error("boom")
            "dev.test.denied" -> false to "denied"
            else -> {
              synchronized(executed) { executed += bundle.manifest.id }
              true to "ok"
            }
          }
        },
        debouncer = PluginEventDebouncer(minIntervalMs = { 0L }),
      )
      dispatcher.start()
      dispatcher.onEvent(PluginPlaybackEvent.STARTED, ctx(generation = 1L))
      // Loop survives: a second event still dispatches to the healthy bundle.
      dispatcher.onEvent(PluginPlaybackEvent.PAUSED, ctx(generation = 1L))

      awaitCondition("healthy bundle ran twice") {
        synchronized(executed) { executed.size } == 2
      }
      val stats = dispatcher.stats()
      assertEquals(2L, stats.failedBundles)
      assertEquals(2L, stats.deniedBundles)
      assertEquals(2L, stats.executedBundles)
      dispatcher.stop()
    } finally {
      scope.cancel()
    }
  }

  @Test fun dispatcherRequeriesBundlesPerEventForQuarantine() = runBlocking {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    try {
      var providerCalls = 0
      val executed = mutableListOf<PluginPlaybackEvent>()
      val dispatcher = PluginEventDispatcher(
        scope = scope,
        bundlesProvider = {
          providerCalls++
          // First event: bundle present. Afterwards it is gone, exactly as
          // BundleActions.available() drops a quarantined bundle.
          if (providerCalls == 1) listOf(bundle()) else emptyList()
        },
        execute = { _, event, _ ->
          synchronized(executed) { executed += event }
          true to "ok"
        },
        debouncer = PluginEventDebouncer(minIntervalMs = { 0L }),
      )
      dispatcher.start()
      dispatcher.onEvent(PluginPlaybackEvent.STARTED, ctx(generation = 1L))
      awaitCondition("first event executed") {
        synchronized(executed) { executed.size } == 1
      }
      dispatcher.onEvent(PluginPlaybackEvent.PAUSED, ctx(generation = 1L))
      awaitCondition("second event dispatched to nobody") {
        dispatcher.stats().dispatchedEvents == 2L
      }
      assertEquals(listOf(PluginPlaybackEvent.STARTED), synchronized(executed) { executed.toList() })
      dispatcher.stop()
    } finally {
      scope.cancel()
    }
  }

  @Test fun dispatcherDebouncesStormWithTrailingEdge() = runBlocking {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    try {
      val executed = mutableListOf<Pair<PluginPlaybackEvent, Long>>()
      val chapterBundle = bundle(actionIds = listOf("chapter_changed"))
      val dispatcher = PluginEventDispatcher(
        scope = scope,
        bundlesProvider = { listOf(chapterBundle) },
        execute = { _, event, context ->
          synchronized(executed) { executed += event to context.positionMs }
          true to "ok"
        },
        debouncer = PluginEventDebouncer(minIntervalMs = { 60L }),
      )
      dispatcher.start()
      dispatcher.onEvent(PluginPlaybackEvent.CHAPTER_CHANGED, ctx(positionMs = 1L))
      awaitCondition("first chapter dispatched") {
        synchronized(executed) { executed.size } == 1
      }
      // Storm inside the window: coalesced to one trailing dispatch carrying
      // the latest position.
      repeat(20) { i ->
        dispatcher.onEvent(
          PluginPlaybackEvent.CHAPTER_CHANGED,
          ctx(positionMs = 100L + i),
        )
      }
      awaitCondition("trailing chapter dispatched") {
        synchronized(executed) { executed.size } == 2
      }
      assertEquals(
        listOf(
          PluginPlaybackEvent.CHAPTER_CHANGED to 1L,
          PluginPlaybackEvent.CHAPTER_CHANGED to 119L,
        ),
        synchronized(executed) { executed.toList() },
      )
      assertTrue(dispatcher.stats().coalesced >= 19L)
      dispatcher.stop()
    } finally {
      scope.cancel()
    }
  }
}
