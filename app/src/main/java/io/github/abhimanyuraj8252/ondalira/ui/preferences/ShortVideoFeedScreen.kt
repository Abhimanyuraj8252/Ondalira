// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import io.github.abhimanyuraj8252.ondalira.utils.history.HiddenHistory
import kotlinx.serialization.Serializable

private const val FEED_PREFS = "ondalira_short_feed"
private const val KEY_LAST_URI = "last_uri"
private const val KEY_LAST_POS_MS = "last_pos_ms"
private const val KEY_SHUFFLE_ORDER = "shuffle_order"
private const val KEY_TREE_URI = "last_tree_uri"
private const val MAX_FOLDER_CLIPS = 500

private data class ReelItem(
  val uri: Uri,
  val title: String,
)

/**
 * Pure preload/index window helper used for bounded adjacent-item buffering and 200-swipe tests.
 */
internal object ShortVideoFeedWindow {
  fun preloadIndices(currentIndex: Int, itemCount: Int, radius: Int = 1): IntRange {
    if (itemCount <= 0) return IntRange.EMPTY
    val clamped = currentIndex.coerceIn(0, itemCount - 1)
    val start = (clamped - radius).coerceAtLeast(0)
    val end = (clamped + radius).coerceAtMost(itemCount - 1)
    return start..end
  }
}

private fun isAllowedReelUri(
  context: Context,
  uri: Uri,
  name: String,
  profile: AppUserProfile,
  allowedFolders: Set<String>,
  markers: MutableMap<String, Boolean>,
): Boolean {
  val raw = uri.toString()
  val pathCandidate = if (raw.startsWith("file://")) raw.removePrefix("file://") else "$raw/$name"
  if (HiddenHistory.privateItem(pathCandidate, name, markers)) return false
  if (ShortVideoPolicy.filterAllowedClips(listOf(pathCandidate), profile, allowedFolders).isEmpty()) return false
  val mime = context.contentResolver.getType(uri).orEmpty()
  return mime.isBlank() || mime.startsWith("video/")
}

private fun queryReelTitle(context: Context, uri: Uri): String {
  var title = uri.lastPathSegment ?: "Clip"
  val _ =
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) title = c.getString(0) ?: title
      }
    }
  return title
}

private fun enumerateFolderVideos(
  context: Context,
  treeUri: Uri,
  profile: AppUserProfile,
  allowedFolders: Set<String>,
): Pair<List<ReelItem>, Int> {
  val root = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList<ReelItem>() to 0
  val queue = ArrayDeque<DocumentFile>()
  queue.add(root)
  val accepted = mutableListOf<ReelItem>()
  var skipped = 0
  val markers = hashMapOf<String, Boolean>()
  while (queue.isNotEmpty() && accepted.size < MAX_FOLDER_CLIPS) {
    val dir = queue.removeFirst()
    val children = dir.listFiles()
    // Skip any directory carrying a .nomedia marker.
    if (children.any { it.isFile && it.name.equals(".nomedia", ignoreCase = true) }) {
      skipped += children.count { it.isFile }
      continue
    }
    for (doc in children) {
      if (accepted.size >= MAX_FOLDER_CLIPS) break
      val name = doc.name.orEmpty()
      if (name.startsWith(".")) {
        skipped++
        continue
      }
      if (doc.isDirectory) {
        queue.add(doc)
      } else if (doc.isFile && (doc.type.orEmpty().startsWith("video/") || name.substringAfterLast('.', "").lowercase() in setOf("mp4", "mkv", "webm", "mov"))) {
        if (isAllowedReelUri(context, doc.uri, name, profile, allowedFolders, markers)) {
          accepted += ReelItem(uri = doc.uri, title = name)
        } else {
          skipped++
        }
      }
    }
  }
  return accepted to skipped
}

@Serializable
object ShortVideoFeedScreen : ScrollableSettingsScreen {
  @OptIn(UnstableApi::class)
  @kotlin.OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val profileVersion by UserProfileStore.changes.collectAsState()
    val activeProfile = remember(profileVersion) { UserProfileStore.getActive(context) }
    val kidsFolders = remember(profileVersion) { UserProfileStore.getKidsAllowedFolders(context) }
    val prefs = remember { context.getSharedPreferences(FEED_PREFS, Context.MODE_PRIVATE) }

    val items = remember { mutableStateListOf<ReelItem>() }
    var muted by remember { mutableStateOf(false) }
    var looping by remember { mutableStateOf(true) }
    var speed by remember { mutableFloatStateOf(1f) }
    var paused by remember { mutableStateOf(false) }
    var restoreIndex by remember { mutableIntStateOf(0) }
    var restorePosMs by remember { mutableStateOf(0L) }

    fun applyAcceptedClips(accepted: List<ReelItem>, skippedHidden: Int) {
      if (accepted.isNotEmpty()) {
        val ordered =
          if (!activeProfile.historyFree) {
            val savedOrder = prefs.getString(KEY_SHUFFLE_ORDER, null)?.split('\n').orEmpty()
            if (savedOrder.isNotEmpty()) {
              val byUri = accepted.associateBy { it.uri.toString() }
              val restored = savedOrder.mapNotNull { byUri[it] }
              val remainder = accepted.filterNot { it.uri.toString() in savedOrder }
              restored + remainder
            } else accepted
          } else accepted
        items.clear()
        items.addAll(ordered)
        val savedUri = if (!activeProfile.historyFree) prefs.getString(KEY_LAST_URI, null) else null
        val savedPos = if (!activeProfile.historyFree) prefs.getLong(KEY_LAST_POS_MS, 0L) else 0L
        val idx = savedUri?.let { target -> ordered.indexOfFirst { it.uri.toString() == target } } ?: -1
        restoreIndex = if (idx >= 0) idx else 0
        restorePosMs = if (idx >= 0) savedPos.coerceAtLeast(0L) else 0L
        paused = false
      }
      if (skippedHidden > 0) {
        AppToast.makeText(context, "Skipped $skippedHidden hidden/private item(s)", AppToast.LENGTH_SHORT).show()
      }
    }

    // Re-filter active feed immediately if profile or allow-list changes.
    LaunchedEffect(activeProfile, kidsFolders) {
      if (items.isEmpty()) return@LaunchedEffect
      val markers = hashMapOf<String, Boolean>()
      val filtered = items.filter { isAllowedReelUri(context, it.uri, it.title, activeProfile, kidsFolders, markers) }
      if (filtered.size != items.size) {
        items.clear()
        items.addAll(filtered)
      }
    }

    val picker =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        var skippedHidden = 0
        val markers = hashMapOf<String, Boolean>()
        val accepted =
          uris.mapNotNull { uri ->
            val title = queryReelTitle(context, uri)
            if (isAllowedReelUri(context, uri, title, activeProfile, kidsFolders, markers)) {
              ReelItem(uri = uri, title = title)
            } else {
              skippedHidden++
              null
            }
          }
        applyAcceptedClips(accepted, skippedHidden)
      }

    val folderPicker =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri == null) return@rememberLauncherForActivityResult
        val _ = runCatching {
          context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (!activeProfile.historyFree) {
          prefs.edit().putString(KEY_TREE_URI, treeUri.toString()).apply()
        }
        val (accepted, skipped) = enumerateFolderVideos(context, treeUri, activeProfile, kidsFolders)
        applyAcceptedClips(accepted, skipped)
      }

    // Single reusable ExoPlayer ensures only the visible clip ever plays (zero duplicate audio).
    val exoPlayer =
      remember {
        ExoPlayer.Builder(context).build().apply {
          repeatMode = Player.REPEAT_MODE_ONE
          playWhenReady = true
        }
      }

    DisposableEffect(lifecycleOwner, exoPlayer) {
      val observer =
        LifecycleEventObserver { _, event ->
          if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
            exoPlayer.pause()
            if (!activeProfile.historyFree) {
              val currentUri = exoPlayer.currentMediaItem?.localConfiguration?.uri?.toString()
              if (!currentUri.isNullOrBlank()) {
                prefs.edit()
                  .putString(KEY_LAST_URI, currentUri)
                  .putLong(KEY_LAST_POS_MS, exoPlayer.currentPosition.coerceAtLeast(0L))
                  .apply()
              }
            }
          }
        }
      lifecycleOwner.lifecycle.addObserver(observer)
      onDispose {
        lifecycleOwner.lifecycle.removeObserver(observer)
        exoPlayer.release()
      }
    }

    LaunchedEffect(muted) { exoPlayer.volume = if (muted) 0f else 1f }
    LaunchedEffect(looping) { exoPlayer.repeatMode = if (looping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }
    LaunchedEffect(speed) { exoPlayer.setPlaybackSpeed(speed) }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_title_short_video_feed),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      val cs = MaterialTheme.colorScheme
      if (items.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxSize().settingsScaffoldPadding(padding).padding(20.dp),
          contentAlignment = Alignment.Center,
        ) {
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = OndaliraSurface.cardColor(),
            border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.42f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              ToolEmblem(icon = Icons.RoundedFilled.Slideshow, accentKey = "reels video", size = 64.dp)
              ToolInfoChip(text = "Media · Vertical feed", accentKey = "reels")
              Text(
                "Local Vertical Reels Feed",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
              )
              Text(
                "Pick individual clips or an entire folder to swipe vertically in a single-player feed. Dot-files, .nomedia folders, excluded folders, Secure Vault clips, and items outside the Kids allow-list are automatically excluded.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
              )
              Button(
                onClick = { folderPicker.launch(null) },
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Icon(Icons.RoundedFilled.Folder, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Select Folder")
              }
              OutlinedButton(
                onClick = { picker.launch(arrayOf("video/*")) },
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Icon(Icons.RoundedFilled.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Select Videos")
              }
            }
          }
        }
      } else {
        val pagerState = rememberPagerState(initialPage = restoreIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)), pageCount = { items.size })
        // Bounded adjacent-item preload using ExoPlayer's media queue window (current + next).
        LaunchedEffect(pagerState.settledPage, items.size) {
          val settled = pagerState.settledPage
          val clip = items.getOrNull(settled) ?: return@LaunchedEffect
          val windowRange = ShortVideoFeedWindow.preloadIndices(settled, items.size, radius = 1)
          val windowItems = windowRange.map { idx -> MediaItem.fromUri(items[idx].uri) }
          val targetIdx = settled - windowRange.first
          val startPos = if (settled == restoreIndex && restorePosMs > 0L) restorePosMs else 0L
          restorePosMs = 0L
          exoPlayer.setMediaItems(windowItems, targetIdx, startPos)
          exoPlayer.prepare()
          exoPlayer.playWhenReady = !paused
          if (!activeProfile.historyFree) {
            prefs.edit().putString(KEY_LAST_URI, clip.uri.toString()).apply()
          }
        }

        Box(modifier = Modifier.fillMaxSize().background(Color.Black).settingsScaffoldPadding(padding)) {
          VerticalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize(),
          ) { page ->
            val clip = items[page]
            Box(
              modifier =
                Modifier.fillMaxSize().clickable {
                  paused = !paused
                  if (paused) exoPlayer.pause() else exoPlayer.play()
                },
            ) {
              if (page == pagerState.settledPage) {
                AndroidView(
                  factory = { ctx ->
                    PlayerView(ctx).apply {
                      useController = false
                      resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                      layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                      player = exoPlayer
                    }
                  },
                  update = { view ->
                    if (view.player != exoPlayer) view.player = exoPlayer
                  },
                  modifier = Modifier.fillMaxSize(),
                )
              } else {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black))
              }

              // Bottom scrim + metadata
              Box(
                modifier =
                  Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                    .padding(horizontal = 16.dp, vertical = 20.dp),
              ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text(
                    "${page + 1} / ${items.size}  ·  ${if (paused) "Paused" else "Playing"}  ·  ${speed}×",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    clip.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReelPill(if (muted) "Unmute" else "Mute") { muted = !muted }
                    ReelPill(if (looping) "Loop On" else "Loop Off") { looping = !looping }
                    ReelPill("${speed}×") {
                      val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
                      val next = speeds[(speeds.indexOf(speed) + 1) % speeds.size]
                      speed = next
                    }
                    ReelPill("Shuffle") {
                      if (items.size > 1) {
                        items.shuffle()
                        if (!activeProfile.historyFree) {
                          prefs.edit().putString(KEY_SHUFFLE_ORDER, items.joinToString("\n") { it.uri.toString() }).apply()
                        }
                      }
                    }
                  }
                  Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                      onClick = { folderPicker.launch(null) },
                      shape = RoundedCornerShape(50),
                      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                      border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                    ) { Text("Folder", color = Color.White) }
                    OutlinedButton(
                      onClick = { picker.launch(arrayOf("video/*")) },
                      shape = RoundedCornerShape(50),
                      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                      border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                    ) { Text("Clips", color = Color.White) }
                    Button(
                      onClick = {
                        exoPlayer.pause()
                        val _ =
                          runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, clip.uri).apply {
                              setPackage(context.packageName)
                              addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(intent)
                          }
                      },
                      shape = RoundedCornerShape(50),
                      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    ) { Text("Full Player") }
                  }
                }
              }

              if (paused) {
                Surface(
                  shape = CircleShape,
                  color = Color.Black.copy(alpha = 0.65f),
                  modifier = Modifier.align(Alignment.Center).size(68.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.RoundedFilled.PlayArrow, "Paused", Modifier.size(36.dp), tint = Color.White)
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

@Composable
private fun ReelPill(label: String, onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(50),
    color = Color.White.copy(alpha = 0.16f),
    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.35f)),
  ) {
    Text(
      label,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = Color.White,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      softWrap = false,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
    )
  }
}
