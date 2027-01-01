// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandHubSearchThreadingTest {
  @Test
  fun inputParsingAndSearchRunOnBackgroundDispatcherNotCallerThread() = runBlocking {
    val callerThread = Thread.currentThread().name
    val executor = Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "command-hub-bg") }
    val dispatcher = executor.asCoroutineDispatcher()
    try {
      val threads = mutableListOf<String>()
      val note = SceneNoteEntry("1", "Ep01", 10_000L, "caption", "note", "Study")
      val settingHit = CommandHit(path = "", label = "Audio Settings", kind = CommandHitKind.SETTING)
      val expected = listOf(CommandHit(path = "/media/ep01.mkv", label = "ep01.mkv"))

      val result =
        commandHubSearchOffMain(
          dispatcher = dispatcher,
          loadKidsAllowedFolders = {
            threads += Thread.currentThread().name
            setOf("/media/kids")
          },
          // Stands in for SceneNotebookStore.loadNotes' JSON parse.
          loadSceneNotes = {
            threads += Thread.currentThread().name
            listOf(note)
          },
          loadSettingHits = {
            threads += Thread.currentThread().name
            listOf(settingHit)
          },
        ) { kidsFolders, notes, settingHits ->
          threads += Thread.currentThread().name
          assertEquals(setOf("/media/kids"), kidsFolders)
          assertEquals(listOf(note), notes)
          assertEquals(listOf(settingHit), settingHits)
          expected
        }

      assertEquals(expected, result)
      assertEquals(4, threads.size)
      // Coroutine debug mode appends " @coroutine#N" to the thread name.
      assertTrue(
        "expected all work on background thread, was $threads",
        threads.all { it.substringBefore(" @") == "command-hub-bg" },
      )
      assertTrue(threads.none { it.substringBefore(" @") == callerThread.substringBefore(" @") })
    } finally {
      dispatcher.close()
    }
  }

  @Test
  fun cancellingCallerDuringSearchDeliversNoResult() = runBlocking {
    val searchStarted = CountDownLatch(1)
    val deferred =
      async(Dispatchers.Default) {
        commandHubSearchOffMain(
          dispatcher = Dispatchers.Default,
          loadKidsAllowedFolders = { emptySet() },
          loadSceneNotes = { emptyList() },
          loadSettingHits = { emptyList() },
        ) { _, _, _ ->
          searchStarted.countDown()
          delay(10_000)
          listOf(CommandHit(path = "/media/ep01.mkv", label = "ep01.mkv"))
        }
      }

    assertTrue(searchStarted.await(5, TimeUnit.SECONDS))
    deferred.cancel()
    deferred.join()
    assertTrue(deferred.isCancelled)
  }
}
