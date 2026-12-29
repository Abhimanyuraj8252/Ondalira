// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.gyrolet.mpvrx.ui.components.AppToast
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import app.gyrolet.mpvrx.utils.history.HiddenPath
import kotlinx.serialization.Serializable

private data class ReelItem(
  val uri: Uri,
  val title: String,
)

private fun isAllowedReelUri(context: Context, uri: Uri, name: String): Boolean {
  val raw = uri.toString()
  if (HiddenPath.hasDotComponent(name) || HiddenPath.hasDotComponent(raw)) return false
  if (HiddenPath.isSecureVaultPath(raw)) return false
  val profile = UserProfileStore.getActive(context)
  val allowedFolders = UserProfileStore.getKidsAllowedFolders(context)
  if (!UserProfileStore.isPathAllowedForProfile(profile, "$raw/$name", allowedFolders)) return false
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

@Serializable
object ShortVideoFeedScreen : ScrollableSettingsScreen {
  @OptIn(UnstableApi::class)
  @kotlin.OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val items = remember { mutableStateListOf<ReelItem>() }
    var muted by remember { mutableStateOf(false) }
    var looping by remember { mutableStateOf(true) }
    var speed by remember { mutableFloatStateOf(1f) }
    var paused by remember { mutableStateOf(false) }

    val picker =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        var skippedHidden = 0
        val accepted =
          uris.mapNotNull { uri ->
            val title = queryReelTitle(context, uri)
            if (isAllowedReelUri(context, uri, title)) {
              ReelItem(uri = uri, title = title)
            } else {
              skippedHidden++
              null
            }
          }
        if (accepted.isNotEmpty()) {
          items.clear()
          items.addAll(accepted)
          paused = false
        }
        if (skippedHidden > 0) {
          AppToast.makeText(context, "Skipped $skippedHidden hidden/private item(s)", AppToast.LENGTH_SHORT).show()
        }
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
      topBar = {
        SettingsTopAppBar(
          title = "Short-Video Feed",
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
            shape = RoundedCornerShape(24.dp),
            color = cs.surfaceContainer,
            border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.42f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(24.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Surface(shape = RoundedCornerShape(16.dp), color = cs.primaryContainer) {
                Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                  Icon(Icons.RoundedFilled.Slideshow, null, Modifier.size(30.dp), tint = cs.onPrimaryContainer)
                }
              }
              Text("Local Vertical Reels Feed", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
              Text(
                "Pick local clips to swipe vertically in a smooth single-player feed. Hidden dot-files and Secure Vault clips are automatically excluded.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
              )
              Button(
                onClick = { picker.launch(arrayOf("video/*")) },
                shape = RoundedCornerShape(50),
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
        val pagerState = rememberPagerState(pageCount = { items.size })
        LaunchedEffect(pagerState.settledPage, items.size) {
          val clip = items.getOrNull(pagerState.settledPage) ?: return@LaunchedEffect
          exoPlayer.setMediaItem(MediaItem.fromUri(clip.uri))
          exoPlayer.prepare()
          exoPlayer.playWhenReady = !paused
        }

        Box(modifier = Modifier.fillMaxSize().background(Color.Black).settingsScaffoldPadding(padding)) {
          VerticalPager(
            state = pagerState,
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
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0A0D14)))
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
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReelPill(if (muted) "Unmute" else "Mute") { muted = !muted }
                    ReelPill(if (looping) "Loop On" else "Loop Off") { looping = !looping }
                    ReelPill("${speed}×") {
                      val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
                      val next = speeds[(speeds.indexOf(speed) + 1) % speeds.size]
                      speed = next
                    }
                    ReelPill("Shuffle") {
                      if (items.size > 1) items.shuffle()
                    }
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                      onClick = { picker.launch(arrayOf("video/*")) },
                      shape = RoundedCornerShape(50),
                      border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                    ) { Text("Change Clips", color = Color.White) }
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
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
    )
  }
}
