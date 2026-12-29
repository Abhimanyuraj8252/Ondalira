// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import androidx.javascriptengine.IsolateStartupParameters
import androidx.javascriptengine.JavaScriptSandbox
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex

/** One fresh AndroidX sandbox per tap. No bridge, network, file handles or playback controls. */
internal object TimeScript {
  const val SAMPLE = "return Math.floor(positionMs / 60000) + ' min ' + Math.floor(positionMs / 1000 % 60) + ' sec'"
  private val gate = Mutex()

  fun validateResult(text: String): String {
    require(text.isNotBlank() && text.length <= 80 && text.none {
      it.isISOControl() || it.category == CharCategory.FORMAT || it == '\u2028' || it == '\u2029'
    })
    return text
  }

  suspend fun run(context: Context, action: PlayerAction, ms: Long): String = withContext(Dispatchers.IO) {
    require(action.script && ms >= 0)
    check(gate.tryLock()) { "Busy" }
    try {
      check(JavaScriptSandbox.isSupported()) { "Unsupported" }
      val connection = JavaScriptSandbox.createConnectedInstanceAsync(context.applicationContext)
      val sandbox = try {
        connection.get(4, TimeUnit.SECONDS)
      } catch (timeout: TimeoutException) {
        if (!connection.cancel(true)) {
          try {
            connection.get().close()
          } catch (_: Exception) {
          }
        }
        throw timeout
      }
      sandbox.use { engine ->
        check(engine.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_ISOLATE_TERMINATION) &&
          engine.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_ISOLATE_MAX_HEAP_SIZE) &&
          engine.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_EVALUATE_WITHOUT_TRANSACTION_LIMIT)) { "Unsupported" }
        val limits = IsolateStartupParameters().apply {
          setMaxHeapSizeBytes(32L * 1024 * 1024)
          setMaxEvaluationReturnSizeBytes(512)
        }
        engine.createIsolate(limits).use { isolate ->
          val code = "(function(positionMs){'use strict';\n" + action.source + "\n})(" + ms + ")"
          val value = isolate.evaluateJavaScriptAsync(code).get(750, TimeUnit.MILLISECONDS)
          action.label + " · " + validateResult(value)
        }
      }
    } finally {
      gate.unlock()
    }
  }

  fun reason(e: Exception): String = when {
    e is TimeoutException -> "Time limit exceeded"
    e is IllegalStateException && e.message == "Unsupported" -> "Required isolation unavailable. Update Android System WebView."
    e is IllegalStateException && e.message == "Busy" -> "Another script is running"
    else -> "Execution failed. Check the script and return a short line of text."
  }
}
