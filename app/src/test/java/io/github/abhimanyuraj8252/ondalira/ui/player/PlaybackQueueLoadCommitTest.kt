/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.player

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Regression tests for the queue load-fail commit bug: a queue selection/replacement must
 * be committed only after its item's load succeeds; a failed load leaves the previously
 * playing queue untouched.
 */
class PlaybackQueueLoadCommitTest {
  private fun item(name: String) =
    PlaybackItem(stableId = "id-$name", originalUri = "file:///music/$name.mp3", title = name)

  private fun queueAt(index: Int): PlaybackQueueState =
    PlaybackQueueState(
      items = listOf(item("one"), item("two"), item("three")),
      currentIndex = index,
      isExplicitQueue = true,
    )

  @Test
  fun successfulLoadCommitsCandidateQueueAfterLoading() {
    val previous = queueAt(0)
    val candidate = PlaybackQueueReducer.next(previous)!!
    var committed: PlaybackQueueState = previous
    val order = mutableListOf<String>()

    val result =
      commitQueueChangeAfterLoad(
        load = {
          order += "load"
          42L
        },
        commit = {
          order += "commit"
          committed = candidate
        },
      )

    assertTrue(result)
    assertEquals(listOf("load", "commit"), order)
    assertEquals(1, committed.currentIndex)
    assertEquals("two", committed.currentItem?.title)
  }

  @Test
  fun failedLoadGenerationDoesNotCommitAndKeepsPreviousQueue() {
    val previous = queueAt(0)
    val candidate = PlaybackQueueReducer.next(previous)!!
    var committed: PlaybackQueueState = previous
    var failure: Throwable? = IllegalStateException("sentinel")
    var failureReported = false

    val result =
      commitQueueChangeAfterLoad(
        load = { -1L },
        commit = { committed = candidate },
        onLoadFailure = { error ->
          failureReported = true
          failure = error
        },
      )

    assertFalse(result)
    assertTrue(failureReported)
    assertNull(failure)
    assertSame(previous, committed)
    assertEquals(0, committed.currentIndex)
  }

  @Test
  fun throwingLoadDoesNotCommitAndReportsErrorInsteadOfCrashing() {
    val previous = queueAt(2)
    val candidate = PlaybackQueueReducer.select(previous, 0)!!
    var committed: PlaybackQueueState = previous
    val boom = IllegalStateException("core unavailable")
    var failure: Throwable? = null

    val result =
      commitQueueChangeAfterLoad(
        load = { throw boom },
        commit = { committed = candidate },
        onLoadFailure = { error -> failure = error },
      )

    assertFalse(result)
    assertSame(boom, failure)
    assertSame(previous, committed)
    assertEquals(2, committed.currentIndex)
  }

  @Test
  fun cancellationStillPropagatesAndDoesNotCommit() {
    var committed = false
    try {
      commitQueueChangeAfterLoad(
        load = { throw CancellationException("replaced") },
        commit = { committed = true },
      )
      fail("CancellationException must propagate")
    } catch (expected: CancellationException) {
      assertEquals("replaced", expected.message)
    }
    assertFalse(committed)
  }
}
