// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import android.content.Intent
import android.graphics.Bitmap
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.test.platform.app.InstrumentationRegistry
import io.github.abhimanyuraj8252.ondalira.MainActivity
import io.github.abhimanyuraj8252.ondalira.presentation.Screen
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraTheme
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import java.io.File
import org.junit.Test

class PluginLayoutTest {
  @Test fun quickSceneControls() {
    val test = InstrumentationRegistry.getInstrumentation()
    val context = test.targetContext
    val automation = test.uiAutomation
    val prefs = QuickScene.prefs(context)
    check(ActionStore.all(context).isEmpty()) { "Sandbox test left actions installed" }
    val original = prefs.getInt(QuickScene.HASH, 0)
    prefs.edit().putInt(QuickScene.HASH, 2).commit()
    val host = test.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
    fun find(text: String, requireClickable: Boolean = false): AccessibilityNodeInfo {
      val seen = mutableSetOf<String>()
      fun hasClickableAncestor(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
          if (current.isClickable) return true
          current = current.parent
        }
        return false
      }
      fun visit(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        // Collect every match, not just the first: a heading can share its text
        // with the clickable row below it (About's "Legal" section header vs
        // its "Legal" row), and a click must land on the row, not the heading.
        val matches = mutableListOf<AccessibilityNodeInfo>()
        fun collect(node: AccessibilityNodeInfo) {
          val label = node.text?.toString().orEmpty()
          val description = node.contentDescription?.toString().orEmpty()
          if (label.isNotEmpty()) seen += label.take(48)
          if (label.contains(text, ignoreCase = true) || description.contains(text, ignoreCase = true)) matches += node
          for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            collect(child)
          }
        }
        collect(node)
        val candidates = if (requireClickable) matches.filter(::hasClickableAncestor) else matches
        // Prefer an exact label over a longer label that merely contains the text.
        return candidates.firstOrNull {
          it.text?.toString().equals(text, ignoreCase = true) ||
            it.contentDescription?.toString().equals(text, ignoreCase = true)
        } ?: candidates.firstOrNull()
      }
      fun scroll(node: AccessibilityNodeInfo, direction: Int): Boolean {
        if (node.isScrollable && node.performAction(direction)) return true
        for (i in 0 until node.childCount) {
          val child = node.getChild(i) ?: continue
          if (scroll(child, direction)) return true
        }
        return false
      }
      var direction = AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
      repeat(50) { attempt ->
        val node = automation.rootInActiveWindow?.let { visit(it) }
        if (node != null) {
          if (!node.isVisibleToUser) {
            node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.id)
            Thread.sleep(350)
          }
          return node
        }
        if (attempt >= 3 && attempt % 2 == 1) {
          val root = automation.rootInActiveWindow
          if (root != null && !scroll(root, direction)) {
            direction = if (direction == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
              AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
          }
        }
        Thread.sleep(250)
      }
      error("Missing ${if (requireClickable) "clickable " else ""}control: $text. Labels: " + seen.take(30).joinToString())
    }
    fun click(text: String) {
      var node = find(text, requireClickable = true)
      val bounds = android.graphics.Rect()
      node.getBoundsInScreen(bounds)
      check(!bounds.isEmpty)
      while (!node.isClickable) node = checkNotNull(node.parent) { "No clickable ancestor for: $text" }
      check(node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }
    fun capture(name: String) {
      test.waitForIdleSync()
      Thread.sleep(650)
      val bitmap = checkNotNull(automation.takeScreenshot())
      File(context.filesDir, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
      bitmap.recycle()
    }
    val sample = listOf(
      dev.vivvvek.seeker.Segment("Opening", 0f),
      dev.vivvvek.seeker.Segment("Mountain trail", 95f),
      dev.vivvvek.seeker.Segment("Sunset", 205f),
    )
    val chosen = java.util.concurrent.atomic.AtomicReference<dev.vivvvek.seeker.Segment>()
    val files = listOf("Ocean light", "Trail notes", "Evening sky").mapIndexed { i, name ->
      val path = "/Movies/$name.mp4"
      val video = io.github.abhimanyuraj8252.ondalira.domain.media.model.Video(
        id = i.toLong(), title = name, displayName = "$name.mp4", path = path, uri = android.net.Uri.fromFile(File(path)),
        duration = 600000L + i * 60000L, durationFormatted = "${10 + i}:00", size = 10485760L, sizeFormatted = "10 MB",
        dateModified = 0L, dateAdded = 0L, mimeType = "video/mp4", bucketId = "movies", bucketDisplayName = "Movies",
        width = 1920, height = 1080, fps = 30f, resolution = "1080p",
      )
      io.github.abhimanyuraj8252.ondalira.ui.browser.videolist.VideoWithPlaybackInfo(video, progressPercentage = (i + 1) * .2f)
    }
    val page = androidx.compose.runtime.mutableStateOf("plugins")
    val dark = androidx.compose.runtime.mutableStateOf(false)
    try {
      test.runOnMainSync {
        host.setContent {
          OndaliraTheme(loadDownloadedFonts = false) {
            @Suppress("UNCHECKED_CAST")
            val stack = rememberNavBackStack(PluginsScreen) as NavBackStack<Screen>
            val palette = if (dark.value) io.github.abhimanyuraj8252.ondalira.ui.theme.AppTheme.Coral.getAmoledColorScheme()
              else androidx.compose.material3.MaterialTheme.colorScheme
            CompositionLocalProvider(LocalBackStack provides stack) {
              androidx.compose.material3.MaterialTheme(colorScheme = palette) {
                when (page.value) {
                  "charts" -> androidx.compose.material3.Surface {
                    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 16.dp, vertical = 40.dp)) {
                      run {
                        val sessions = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                        val tracks = listOf(
                          io.github.abhimanyuraj8252.ondalira.repository.WatchMediaStats("Mountain trail", seconds = 3650, sessions = 2),
                          io.github.abhimanyuraj8252.ondalira.repository.WatchMediaStats("Evening sky", seconds = 810, sessions = 4, isAudio = true),
                        )
                        TopMediaLeaderboardBentoCard(if (sessions.value) tracks.reversed() else tracks, 0, {},
                          sessions.value, { sessions.value = it })
                      }
                    }
                  }
                  "tools" -> io.github.abhimanyuraj8252.ondalira.ui.browser.videolist.FolderTools(
                    files, setOf(files.first().video.path), {}, {}, {},
                  )
                  "filters" -> androidx.compose.material3.Surface {
                    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 16.dp, vertical = 44.dp)) {
                      io.github.abhimanyuraj8252.ondalira.ui.browser.dialogs.LibraryFilters()
                    }
                  }
                  "profile", "positions" -> androidx.compose.material3.Surface {
                    androidx.compose.foundation.layout.Column(
                      androidx.compose.ui.Modifier.padding(top = 36.dp, bottom = 28.dp),
                    ) {
                      if (page.value == "profile") {
                        io.github.abhimanyuraj8252.ondalira.ui.browser.profile.ProfileOverviewCard(
                          name = "Alex", recentCount = 6, playlistCount = 3, snapshotCount = 12,
                          onDownloads = {}, onPlugins = {}, onEditProfile = {},
                          onRecents = {}, onPlaylists = {}, onSnapshots = {}, onNetwork = {},
                        )
                      } else {
                        io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.sheets.PositionList(
                          sample, sample[1], { chosen.set(it) }, searching = true,
                        )
                      }
                    }
                  }
                  "downloads" -> io.github.abhimanyuraj8252.ondalira.ui.downloads.DownloadsScreen.Content()
                  "about" -> AboutScreen.Content()
                  "credits" -> HallOfFameScreen.Content()
                  "config" -> MpvConfOwnershipScreen.Content()
                  else -> PluginsScreen.Content()
                }
              }
            }
          }
        }
      }
      find("Quick Scene")
      capture("plugins")
      click("Quick Scene")
      find("Permission granted")
      find("Edit label")
      capture("quick-scene")
      test.runOnMainSync { dark.value = true }
      capture("quick-scene-dark")
      click("Edit label")
      find("Cancel")
      click("Cancel")
      find("Permission granted")
      test.runOnMainSync { page.value = "downloads" }
      find("Storage plan")
      capture("downloads")
      click("Download video")
      find("Display title")
      capture("video")
      click("Cancel")
      click("Add links")
      find("Review links")
      capture("add-links")
      click("Cancel")
      click("Storage plan")
      find("Save budget")
      capture("storage-plan")
      test.runOnMainSync { page.value = "credits" }
      find("Community credits")
      capture("credits")
      test.runOnMainSync { page.value = "config" }
      find("Deselect all")
      capture("config")
      click("Select all")
      val count = io.github.abhimanyuraj8252.ondalira.preferences.MpvConfigOverride.allOptionNames.size
      find("$count of $count selected")
      click("Deselect all")
      find("0 of ")
      test.runOnMainSync { page.value = "about" }
      find("Abhimanyu Raj")
      capture("about")
      // The subtitle is unique; "Legal" alone also matches the section heading.
      click("Trademark policy and source license")
      find("Ondalira Trademark Policy")
      capture("legal")
      test.runOnMainSync { page.value = "profile" }
      find("Alex")
      capture("profile")
      test.runOnMainSync { page.value = "positions" }
      find("Mountain trail")
      capture("positions")
      fun editor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable) return node
        for (index in 0 until node.childCount) {
          val child = node.getChild(index) ?: continue
          editor(child)?.let { return it }
        }
        return null
      }
      val field = checkNotNull(editor(automation.rootInActiveWindow))
      check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, android.os.Bundle().apply {
        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "SUNSET")
      }))
      find("1 of 3 positions")
      test.waitForIdleSync()
      click("#3: Sunset")
      test.waitForIdleSync()
      check(chosen.get() === sample.last())
      test.runOnMainSync { page.value = "charts" }
      find("Play time")
      capture("charts")
      test.runOnMainSync { page.value = "filters" }
      find(".nomedia off")
      // Library filters starts collapsed (owner order: every secondary section
      // closed on open), so expand it before reaching the switches inside.
      click("Library filters")
      click("Show .nomedia")
      find("Dot files off · .nomedia on")
      click("Show hidden folders and files")
      find("Dot files on · .nomedia on")
      capture("filters")
      click("Show .nomedia")
      find("Dot files on · .nomedia off")
      click("Show hidden folders and files")
      find("Dot files off · .nomedia off")
      test.runOnMainSync { page.value = "tools" }
      find("Ocean light")
      capture("folder-tools")
      click("Sort files")
      click("Longest first")
      find("3 of 3 files · Longest first")
      click("Continue")
      click("Pinned")
      find("1 of 3 files")
      find("Ocean light")
    } finally {
      test.runOnMainSync { host.finish() }
      prefs.edit().putInt(QuickScene.HASH, original).commit()
    }
  }
}
