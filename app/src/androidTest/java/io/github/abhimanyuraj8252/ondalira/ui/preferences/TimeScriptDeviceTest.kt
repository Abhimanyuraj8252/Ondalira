// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.runBlocking
import org.junit.Test

class TimeScriptDeviceTest {
  @Test fun sandboxAndRevocation() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val clock = PlayerAction(1, "clock", "Clock", "Elapsed", "javascript", TimeScript.SAMPLE)
    val prefs = QuickScene.prefs(context)
    val snapshot = prefs.getString("actions_v1", null)
    val original = ActionStore.all(context)
    check(original.isEmpty()) { "Requires a clean test install" }
    try {
      check(!ActionStore.claim(context, clock))
      ActionStore.save(context, listOf(InstalledAction(clock)))
      ActionStore.grantOnce(clock)
      check(ActionStore.claim(context, clock))
      check(!ActionStore.claim(context, clock))
      runBlocking {
        check(TimeScript.run(context, clock, 61234) == "Elapsed · 1 min 1 sec")
        val probe = clock.copy(source = "return [typeof fetch, typeof document, typeof XMLHttpRequest, typeof require].join(',')")
        check(TimeScript.run(context, probe, 0) == "Elapsed · undefined,undefined,undefined,undefined")
        val loop = clock.copy(source = "while (true) {}")
        ActionStore.save(context, listOf(InstalledAction(loop, enabled = true)))
        check(ActionStore.claim(context, loop))
        val failure = try {
          TimeScript.run(context, loop, 1)
          error("Loop returned")
        } catch (e: TimeoutException) { e }
        ActionStore.quarantine(context, loop, TimeScript.reason(failure))
        check(!ActionStore.claim(context, loop))
        check(ActionStore.all(context).single().failure == "Time limit exceeded")
        check(TimeScript.run(context, clock, 42000) == "Elapsed · 0 min 42 sec")
      }
    } finally {
      ActionStore.clearTemporary()
      // Instrumentation exits immediately. Wait for prior asynchronous writes, then restore disk state.
      check(prefs.edit().putString("actions_v1", snapshot).commit())
      check(ActionStore.all(context) == original)
    }
  }
}
