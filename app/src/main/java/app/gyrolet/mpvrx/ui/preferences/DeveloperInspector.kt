// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * Developer Mode + tap-to-identify inspector.
 *
 * When Developer Mode is ON (Settings → Developer Mode, or Plugins →
 * Developer), a floating inspector tool appears at the side of the screen.
 * Tap it to arm inspect mode, then tap anywhere: the smallest tagged
 * element under the tap is identified by its extension-point ID, which can
 * be copied or used directly to create a plugin at that point in the
 * Studio. Elements opt in with [Modifier.extensionPoint]; every dynamic UI
 * contribution host and the key app surfaces are tagged, and the catalog
 * page lists the same IDs from [ExtensionPointRegistry].
 */
internal object DeveloperMode {
  private const val PREFS = "ondalira_developer"
  private const val KEY = "developer_mode"

  /** Process-wide observable so the overlay reacts without a restart. */
  var enabledState by mutableStateOf(false)
    private set

  private var loaded = false

  fun isEnabled(context: Context): Boolean {
    if (!loaded) {
      enabledState =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
      loaded = true
    }
    return enabledState
  }

  fun setEnabled(context: Context, enabled: Boolean) {
    loaded = true
    enabledState = enabled
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, enabled).apply()
  }
}

/** Live bounds of tagged elements, keyed by a per-instance token. */
internal object ExtensionPointBounds {
  private val nextToken = AtomicLong(0)
  val bounds = mutableStateMapOf<Long, Pair<String, Rect>>()

  fun register(id: String): Long {
    val token = nextToken.incrementAndGet()
    bounds[token] = id to Rect.Zero
    return token
  }

  fun update(token: Long, id: String, rect: Rect) {
    if (bounds[token]?.second != rect) bounds[token] = id to rect
  }

  fun unregister(token: Long) {
    bounds.remove(token)
  }

  /** Smallest tagged element containing [point] (window coordinates). */
  fun identify(point: Offset): String? =
    bounds.values
      .filter { (_, rect) -> rect.width > 0f && rect.height > 0f && rect.contains(point) }
      .minByOrNull { (_, rect) -> rect.width * rect.height }
      ?.first

  fun rectFor(id: String): Rect? =
    bounds.values.filter { it.first == id }.minByOrNull { it.second.width * it.second.height }?.second
}

/**
 * Tags this element with an extension-point [id] for the inspector. Zero
 * visual effect; bounds are only tracked while the element is composed.
 */
internal fun Modifier.extensionPoint(id: String): Modifier =
  this
    .semantics { contentDescription = "extension-point:$id" }
    .composed {
      val token = remember(id) { ExtensionPointBounds.register(id) }
      DisposableEffect(token) { onDispose { ExtensionPointBounds.unregister(token) } }
      Modifier.onGloballyPositioned { coordinates ->
        ExtensionPointBounds.update(token, id, coordinates.boundsInWindow())
      }
    }

/**
 * Inspector overlay host: place once at the root of an Activity's content.
 * [onCreatePluginAt] receives the identified point ID (open the Studio
 * prefilled with it); pass null where navigation to the Studio is not
 * available (the ID can still be copied).
 */
@Composable
internal fun DeveloperInspectorHost(onCreatePluginAt: ((String) -> Unit)? = null) {
  val context = LocalContext.current
  if (!DeveloperMode.isEnabled(context)) return
  var armed by remember { mutableStateOf(false) }
  var identified by remember { mutableStateOf<String?>(null) }
  val density = LocalDensity.current

  Box(Modifier.fillMaxSize()) {
    if (armed) {
      // Full-screen tap catcher: the next tap identifies, it does not
      // activate whatever is underneath.
      Box(
        Modifier
          .fillMaxSize()
          .background(Color.Black.copy(alpha = 0.08f))
          .pointerInput(Unit) {
            detectTapGestures { offset ->
              identified = ExtensionPointBounds.identify(offset)
              armed = false
              if (identified == null) {
                Toast.makeText(
                    context,
                    "No extension point here. Tap a tagged area (see Catalog).",
                    Toast.LENGTH_SHORT,
                  )
                  .show()
              }
            }
          },
      )
      // Highlight every tagged element so the user sees what can be tapped.
      ExtensionPointBounds.bounds.values.forEach { (id, rect) ->
        if (rect.width > 0f && rect.height > 0f) {
          Box(
            Modifier
              .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
              .size(
                width = with(density) { rect.width.toDp() },
                height = with(density) { rect.height.toDp() },
              )
              .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp))
              .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
          ) {
            Text(
              id,
              style = MaterialTheme.typography.labelSmall,
              fontFamily = FontFamily.Monospace,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(2.dp),
            )
          }
        }
      }
    }

    // Side tool button.
    Surface(
      shape = CircleShape,
      color = if (armed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
      shadowElevation = 6.dp,
      modifier =
        Modifier
          .align(Alignment.CenterEnd)
          .padding(end = 10.dp)
          .size(48.dp)
          .clip(CircleShape)
          .clickable { armed = !armed }
          .semantics { contentDescription = "Developer inspector" },
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          Icons.RoundedFilled.Code,
          contentDescription = null,
          tint =
            if (armed) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface,
        )
      }
    }
    if (armed) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        modifier = Modifier.align(Alignment.TopCenter).padding(top = 48.dp),
      ) {
        Text(
          "Tap any highlighted element to get its extension-point ID",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.inverseOnSurface,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
      }
    }
  }

  identified?.let { id ->
    val point = ExtensionPointRegistry.byId(id)
    AlertDialog(
      onDismissRequest = { identified = null },
      title = { Text(point?.title ?: "Extension point") },
      text = {
        Column(
          Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          SelectionContainer {
            Text(
              id,
              style = MaterialTheme.typography.titleMedium,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          if (point != null) {
            Text("Where: ${point.location}", style = MaterialTheme.typography.bodyMedium)
            Text(point.capability, style = MaterialTheme.typography.bodyMedium)
            Text(
              "Use it: ${point.usage}",
              style = MaterialTheme.typography.bodySmall,
              fontFamily = FontFamily.Monospace,
            )
            if (point.requiredPermissions.isNotEmpty()) {
              Text(
                "Permissions: ${point.requiredPermissions.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }
        }
      },
      confirmButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TextButton(
            onClick = {
              val clipboard =
                context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              clipboard.setPrimaryClip(ClipData.newPlainText("extension-point", id))
              Toast.makeText(context, "Copied $id", Toast.LENGTH_SHORT).show()
            },
          ) { Text("Copy ID") }
          if (onCreatePluginAt != null && ExtensionPointRegistry.isUiPoint(id)) {
            Button(
              onClick = {
                identified = null
                onCreatePluginAt(id)
              },
            ) { Text("Create plugin here") }
          }
        }
      },
      dismissButton = { TextButton(onClick = { identified = null }) { Text("Close") } },
    )
  }
}
