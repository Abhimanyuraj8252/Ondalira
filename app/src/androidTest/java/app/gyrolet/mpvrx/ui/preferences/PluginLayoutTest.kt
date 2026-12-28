// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Intent
import android.graphics.Bitmap
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.test.platform.app.InstrumentationRegistry
import app.gyrolet.mpvrx.MainActivity
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.theme.MpvrxTheme
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import java.io.File
import org.junit.Test

class PluginLayoutTest {
  @Test fun quickSceneControls() {
    val test = InstrumentationRegistry.getInstrumentation()
    val context = test.targetContext
    val automation = test.uiAutomation
    val prefs = QuickScene.prefs(context)
    val original = prefs.getInt(QuickScene.HASH, 0)
    prefs.edit().putInt(QuickScene.HASH, 2).commit()
    val host = test.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
    fun find(text: String): AccessibilityNodeInfo {
      repeat(60) {
        val node = automation.rootInActiveWindow?.findAccessibilityNodeInfosByText(text)?.firstOrNull { it.isVisibleToUser }
        if (node != null) return node
        Thread.sleep(200)
      }
      error("Missing visible control: $text")
    }
    fun click(text: String) {
      var node = find(text)
      while (!node.isClickable) node = checkNotNull(node.parent)
      check(node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }
    fun capture(name: String) {
      test.waitForIdleSync()
      Thread.sleep(650)
      val bitmap = checkNotNull(automation.takeScreenshot())
      File(context.filesDir, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
      bitmap.recycle()
    }
    try {
      test.runOnMainSync {
        host.setContent {
          MpvrxTheme(loadDownloadedFonts = false) {
            @Suppress("UNCHECKED_CAST")
            val stack = rememberNavBackStack(PluginsScreen) as NavBackStack<Screen>
            CompositionLocalProvider(LocalBackStack provides stack) { PluginsScreen.Content() }
          }
        }
      }
      find("Quick Scene")
      capture("plugins")
      click("Quick Scene")
      find("Permission granted")
      find("Edit label")
      capture("quick-scene")
      click("Edit label")
      find("Cancel")
      click("Cancel")
      find("Permission granted")
    } finally {
      test.runOnMainSync { host.finish() }
      prefs.edit().putInt(QuickScene.HASH, original).commit()
    }
  }
}
