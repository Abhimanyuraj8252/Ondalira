// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog as AlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppBulletList
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppKeyValue
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppNotice
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppSecondaryText
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTagFlow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraGlassSheen
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Developer Mode + tap-to-identify inspector.
 *
 * Everything developer-facing lives on the Developer Mode page
 * ([DeveloperModeScreen], from Settings or Plugins). When Developer Mode is
 * ON, a floating inspector button appears over the app: DRAG it anywhere
 * (its position is remembered), TAP it once to arm inspect mode — a banner
 * says what to do next and every tagged element is highlighted with its ID.
 * Inspect mode then STAYS on: every tap opens the tapped (or nearest)
 * element's extension-point ID right away, to copy or to create a plugin at
 * that point in the Studio, until the user turns it off (banner button or
 * tapping the inspector button again). Elements opt in with
 * [Modifier.extensionPoint]; every dynamic UI contribution host and the key
 * app surfaces are tagged, and the catalog page lists the same IDs from
 * [ExtensionPointRegistry].
 *
 * The button, banner and highlights follow the app's own design language
 * (reference boards): deep navy/teal solid surfaces with a hairline rim, or
 * the translucent Soft Optical Liquid Glass material with its optical sheen
 * when glass is on — the same [OndaliraSurface] tokens as every other card,
 * so the tool looks premium in light, dark, gray and glass alike while the
 * armed state (primary fill + status dot) stays unmistakable.
 */
internal object DeveloperMode {
  private const val PREFS = "ondalira_developer"
  private const val KEY = "developer_mode"
  private const val KEY_FAB_X = "inspector_fab_x"
  private const val KEY_FAB_Y = "inspector_fab_y"
  private const val KEY_INSPECTOR_ARMED = "inspector_armed"

  /** Process-wide observable so the overlay reacts without a restart. */
  var enabledState by mutableStateOf(false)
    private set

  /**
   * Inspector button position as a 0..1 fraction of the free space, or null
   * for the default (right edge, vertically centred). Observable so the
   * Developer Mode page's "reset position" moves the button live.
   */
  var fabFractionState by mutableStateOf<Offset?>(null)
    private set

  /**
   * Inspect mode itself, process-wide and persisted: turn it on once and it
   * stays on across screens AND activities (main UI <-> video/audio player)
   * until the user turns it off. It must never reset just because the user
   * navigated somewhere else or tapped another element.
   */
  var inspectorArmedState by mutableStateOf(false)
    private set

  private var loaded = false

  private fun load(context: Context) {
    if (loaded) return
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    enabledState = prefs.getBoolean(KEY, false)
    inspectorArmedState = enabledState && prefs.getBoolean(KEY_INSPECTOR_ARMED, false)
    fabFractionState =
      if (prefs.contains(KEY_FAB_X) && prefs.contains(KEY_FAB_Y)) {
        Offset(
          prefs.getFloat(KEY_FAB_X, 1f).coerceIn(0f, 1f),
          prefs.getFloat(KEY_FAB_Y, 0.5f).coerceIn(0f, 1f),
        )
      } else {
        null
      }
    loaded = true
  }

  fun isEnabled(context: Context): Boolean {
    load(context)
    return enabledState
  }

  fun setEnabled(context: Context, enabled: Boolean) {
    load(context)
    enabledState = enabled
    if (!enabled) inspectorArmedState = false
    context
      .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY, enabled)
      .apply { if (!enabled) putBoolean(KEY_INSPECTOR_ARMED, false) }
      .apply()
  }

  fun setInspectorArmed(context: Context, armed: Boolean) {
    load(context)
    inspectorArmedState = armed && enabledState
    context
      .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_INSPECTOR_ARMED, inspectorArmedState)
      .apply()
  }

  fun fabFraction(context: Context): Offset? {
    load(context)
    return fabFractionState
  }

  fun saveFabFraction(context: Context, fraction: Offset) {
    load(context)
    val clamped = Offset(fraction.x.coerceIn(0f, 1f), fraction.y.coerceIn(0f, 1f))
    fabFractionState = clamped
    context
      .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putFloat(KEY_FAB_X, clamped.x)
      .putFloat(KEY_FAB_Y, clamped.y)
      .apply()
  }

  fun resetFabFraction(context: Context) {
    load(context)
    fabFractionState = null
    context
      .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .remove(KEY_FAB_X)
      .remove(KEY_FAB_Y)
      .apply()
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

  /**
   * Tappable targets for the armed inspector, in window coordinates.
   *
   * Many slots render nothing until a plugin contributes (their host is a
   * zero-size box), so a raw rect is often 0×0 — invisible and untappable.
   * Every tagged element is therefore expanded to at least
   * [minWidth]×[minHeight] around its centre and clamped into [window];
   * elements whose real rect does not intersect the window at all (composed
   * off-screen in a lazy list) are skipped. One target per ID: the smallest.
   */
  fun targets(minWidth: Float, minHeight: Float, window: Rect): List<Pair<String, Rect>> {
    val byId = mutableMapOf<String, Rect>()
    for ((id, rect) in bounds.values) {
      if (rect == Rect.Zero) continue
      // A zero-size slot sits at a real position; keep it. A rect with real
      // size that lies fully outside the window is off-screen: skip it.
      val hasArea = rect.width > 0f && rect.height > 0f
      if (hasArea && !rect.overlaps(window)) continue
      if (!hasArea && !window.contains(rect.topLeft)) continue
      val width = max(rect.width, minWidth)
      val height = max(rect.height, minHeight)
      val left = (rect.center.x - width / 2f).coerceIn(window.left, max(window.left, window.right - width))
      val top = (rect.center.y - height / 2f).coerceIn(window.top, max(window.top, window.bottom - height))
      val expanded =
        Rect(left, top, min(left + width, window.right), min(top + height, window.bottom))
      if (expanded.width <= 0f || expanded.height <= 0f) continue
      val existing = byId[id]
      if (existing == null || expanded.width * expanded.height < existing.width * existing.height) {
        byId[id] = expanded
      }
    }
    return byId.entries.map { it.key to it.value }
  }

  /** Smallest tagged element containing [point] (window coordinates). */
  fun identify(point: Offset, minWidth: Float, minHeight: Float, window: Rect): String? =
    targets(minWidth, minHeight, window)
      .filter { (_, rect) -> rect.contains(point) }
      .minByOrNull { (_, rect) -> rect.width * rect.height }
      ?.first

  /**
   * ID for a tap ANYWHERE: the smallest tagged element containing [point],
   * otherwise the nearest tagged element to it — a tap never dead-ends with
   * "no ID here" while the screen has any tagged element. Null only when
   * nothing on screen is tagged at all.
   */
  fun identifyOrNearest(
    point: Offset,
    minWidth: Float,
    minHeight: Float,
    window: Rect,
  ): String? {
    val all = targets(minWidth, minHeight, window)
    val containing =
      all.filter { (_, rect) -> rect.contains(point) }
        .minByOrNull { (_, rect) -> rect.width * rect.height }
    if (containing != null) return containing.first
    return all.minByOrNull { (_, rect) ->
      val dx = max(max(rect.left - point.x, 0f), point.x - rect.right)
      val dy = max(max(rect.top - point.y, 0f), point.y - rect.bottom)
      dx * dx + dy * dy
    }?.first
  }
}

/** One element the inspector can identify: a plugin point or any UI element. */
internal data class InspectedElement(
  val id: String,
  val label: String,
  val role: String,
  val rect: Rect,
  /** Set when this element IS a plugin extension point. */
  val pointId: String? = null,
  val interactive: Boolean = false,
)

/** Stable readable ID for any element, e.g. ui.button.check-for-updates-now. */
internal fun inspectorElementId(
  label: String,
  role: String,
  testTag: String?,
  occurrence: Int,
): String {
  val slug =
    (testTag?.takeIf { it.isNotBlank() } ?: label)
      .lowercase()
      .replace(Regex("[^a-z0-9]+"), "-")
      .trim('-')
      .take(48)
      .trim('-')
      .ifBlank { "element" }
  val roleSlug =
    role.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "element" }
  val base = if (testTag.isNullOrBlank()) "ui.$roleSlug.$slug" else "ui.$slug"
  return if (occurrence > 1) "$base.$occurrence" else base
}

/**
 * Every identifiable element on the current screen, read from the Compose
 * semantics tree: every button, switch, tab, row, heading and labelled
 * section on every page (main UI, video player, audio player) gets an ID,
 * not only the plugin points. The inspector's own button/banner are
 * excluded. Plugin points keep their registry ID.
 */
internal fun scanInspectedElements(root: SemanticsNode, window: Rect): List<InspectedElement> {
  val found = mutableListOf<InspectedElement>()
  val seen = mutableMapOf<String, Int>()

  fun visit(node: SemanticsNode) {
    val config = node.config
    val descriptions = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    val pointId =
      descriptions.firstOrNull { it.startsWith("extension-point:") }
        ?.removePrefix("extension-point:")
    val isInspectorChrome =
      descriptions.any { it.startsWith("Inspector") || it.startsWith("Inspector is on") }
    val rect = node.boundsInWindow
    val text =
      config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }?.trim().orEmpty()
    val label =
      when {
        pointId != null -> ExtensionPointRegistry.byId(pointId)?.title ?: pointId
        text.isNotBlank() -> text
        else -> descriptions.firstOrNull { !it.startsWith("extension-point:") }.orEmpty()
      }
    val role = config.getOrNull(SemanticsProperties.Role)?.toString().orEmpty()
    val testTag = config.getOrNull(SemanticsProperties.TestTag)
    val interactive =
      config.getOrNull(SemanticsActions.OnClick) != null ||
        config.getOrNull(SemanticsProperties.ToggleableState) != null ||
        role.isNotBlank()
    val hasArea = rect.width > 0f && rect.height > 0f
    val coversWindow =
      window.width > 0f && window.height > 0f &&
        rect.width >= window.width * 0.98f && rect.height >= window.height * 0.98f
    if (!isInspectorChrome && hasArea && rect.overlaps(window) && !coversWindow &&
      (pointId != null || label.isNotBlank() || interactive || !testTag.isNullOrBlank())
    ) {
      val baseId =
        pointId ?: inspectorElementId(label, role.ifBlank { if (interactive) "button" else "section" }, testTag, 1)
      val occurrence = (seen[baseId] ?: 0) + 1
      seen[baseId] = occurrence
      found +=
        InspectedElement(
          id =
            pointId
              ?: inspectorElementId(
                label,
                role.ifBlank { if (interactive) "button" else "section" },
                testTag,
                occurrence,
              ),
          label = label.ifBlank { role.ifBlank { "Element" } },
          role = role.ifBlank { if (interactive) "Button" else "Section" },
          rect = rect,
          pointId = pointId,
          interactive = interactive,
        )
    }
    node.children.forEach(::visit)
  }
  visit(root)
  return found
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

// Inspector geometry — see the file doc. Colours come from the theme and
// OndaliraSurface tokens (solid or Liquid Glass), never fixed brights.
private val InspectorButtonShape = RoundedCornerShape(20.dp)
private val InspectorButtonWidth = 88.dp
private val InspectorButtonHeight = 52.dp
private val InspectorBannerShape = RoundedCornerShape(28.dp)

/**
 * Inspector overlay host: place once, LAST (topmost), at the root of an
 * Activity's content — if any app content is composed after it, that content
 * covers the button and swallows the identify taps.
 * [onCreatePluginAt] receives the identified point ID (open the Studio
 * prefilled with it); pass null where navigation to the Studio is not
 * available (the ID can still be copied).
 */
@Composable
internal fun DeveloperInspectorHost(onCreatePluginAt: ((String) -> Unit)? = null) {
  val context = LocalContext.current
  if (!DeveloperMode.isEnabled(context)) return
  val cs = MaterialTheme.colorScheme
  val glass = LocalSoftGlassActive.current
  val density = LocalDensity.current
  // Armed lives in DeveloperMode (process-wide + persisted), NOT in this
  // composition: navigating to another page or into the video/audio player
  // must never turn Inspector off and force an off/on cycle.
  val armed = DeveloperMode.inspectorArmedState
  var missed by remember { mutableStateOf(false) }
  var identified by remember { mutableStateOf<InspectedElement?>(null) }
  val hostView = LocalView.current
  val semanticsOwner =
    remember(hostView) {
      var view: android.view.View? = hostView
      var owner: androidx.compose.ui.semantics.SemanticsOwner? = null
      while (view != null && owner == null) {
        // AndroidComposeView is internal to Compose; its public
        // getSemanticsOwner() is reached reflectively, guarded so any
        // Compose change degrades to plugin-point-only inspection.
        owner =
          runCatching {
            view.javaClass.getMethod("getSemanticsOwner").invoke(view)
              as? androidx.compose.ui.semantics.SemanticsOwner
          }.getOrNull()
        view = view.parent as? android.view.View
      }
      owner
    }
  var hostSize by remember { mutableStateOf(IntSize.Zero) }
  var hostOrigin by remember { mutableStateOf(Offset.Zero) }
  // Banner position as a 0..1 fraction of its free space. It always starts
  // dead centre when inspect mode turns on (never parked over the head bar),
  // then the user drags it anywhere so it never blocks the tap they want.
  var bannerFraction by remember { mutableStateOf(Offset(0.5f, 0.5f)) }
  var bannerSize by remember { mutableStateOf(IntSize.Zero) }

  // Button position: 0..1 fraction of the free space, persisted across
  // restarts and shared with the Developer Mode page (reset).
  val savedFraction = DeveloperMode.fabFractionState
  var fabFraction by remember { mutableStateOf(savedFraction ?: Offset(1f, 0.5f)) }
  LaunchedEffect(savedFraction) {
    // Live reset from the Developer Mode page (null = default spot). Saving
    // after a drag writes the same value back, so this never fights a drag.
    fabFraction = savedFraction ?: Offset(1f, 0.5f)
  }

  val fabWidthPx = with(density) { InspectorButtonWidth.toPx() }
  val fabHeightPx = with(density) { InspectorButtonHeight.toPx() }
  val freeSpace =
    Size(
      max(0f, hostSize.width - fabWidthPx),
      max(0f, hostSize.height - fabHeightPx),
    )

  Box(
    Modifier
      .fillMaxSize()
      .onSizeChanged { hostSize = it }
      .onGloballyPositioned { hostOrigin = it.positionInWindow() },
  ) {
    if (armed && hostSize != IntSize.Zero) {
      val window =
        Rect(
          hostOrigin,
          Size(hostSize.width.toFloat(), hostSize.height.toFloat()),
        )
      val minTargetW = with(density) { 150.dp.toPx() }
      val minTargetH = with(density) { 52.dp.toPx() }
      val targets = ExtensionPointBounds.targets(minTargetW, minTargetH, window)
      // Every button/section on this screen, from the semantics tree.
      val elements =
        remember(semanticsOwner, window, targets) {
          runCatching { semanticsOwner?.let { scanInspectedElements(it.rootSemanticsNode, window) } ?: emptyList() }
            .getOrDefault(emptyList())
        }

      // Full-screen tap catcher: while inspect mode is on, EVERY tap
      // identifies the exact element under the finger (smallest matching
      // button/section) and inspect mode STAYS on — only Turn off / tapping
      // the ID button again ends it. A tap on empty space says so clearly
      // instead of opening a wrong nearest ID.
      Box(
        Modifier
          .fillMaxSize()
          .background(Color.Black.copy(alpha = 0.08f))
          .pointerInput(elements, targets, hostOrigin) {
            detectTapGestures { offset ->
              val point = offset + hostOrigin
              val exact =
                elements
                  .filter { it.rect.contains(point) }
                  .minByOrNull { it.rect.width * it.rect.height }
              val pointTarget =
                targets.firstOrNull { (_, rect) -> rect.contains(point) }
              when {
                exact != null -> {
                  identified = exact
                  missed = false
                }
                pointTarget != null -> {
                  identified =
                    InspectedElement(
                      id = pointTarget.first,
                      label =
                        ExtensionPointRegistry.byId(pointTarget.first)?.title
                          ?: pointTarget.first,
                      role = "Plugin point",
                      rect = pointTarget.second,
                      pointId = pointTarget.first,
                    )
                  missed = false
                }
                else -> missed = true
              }
            }
          },
      )
      // Outline every interactive element so it is obvious everything has
      // an ID. No pointer input; taps fall through to the catcher above.
      elements
        .filter { it.interactive && it.pointId == null }
        .take(120)
        .forEach { element ->
          val local = element.rect.translate(-hostOrigin.x, -hostOrigin.y)
          Box(
            Modifier
              .offset { IntOffset(local.left.roundToInt(), local.top.roundToInt()) }
              .size(
                width = with(density) { local.width.toDp() },
                height = with(density) { local.height.toDp() },
              )
              .clip(RoundedCornerShape(10.dp))
              .border(1.dp, cs.primary.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
          )
        }
      // Highlight      // Highlight every tagged element with its ID so it is obvious what
      // can be tapped. These boxes take no pointer input; taps fall through
      // to the catcher above.
      targets.forEach { (id, rect) ->
        val local = rect.translate(-hostOrigin.x, -hostOrigin.y)
        Box(
          Modifier
            .offset { IntOffset(local.left.roundToInt(), local.top.roundToInt()) }
            .size(
              width = with(density) { local.width.toDp() },
              height = with(density) { local.height.toDp() },
            )
            .clip(RoundedCornerShape(14.dp))
            .background(cs.primary.copy(alpha = 0.10f))
            .border(1.5.dp, cs.primary.copy(alpha = 0.85f), RoundedCornerShape(14.dp))
            .padding(6.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(9.dp),
            color = cs.primary,
            shadowElevation = 4.dp,
            modifier = Modifier.widthIn(max = with(density) { local.width.toDp() }),
          ) {
            Text(
              id,
              fontSize = 11.sp,
              lineHeight = 14.sp,
              letterSpacing = 0.4.sp,
              fontWeight = FontWeight.Bold,
              fontFamily = FontFamily.Monospace,
              color = cs.onPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }
      // Instruction banner: what just turned on and what to do next.
      // Reference-style card: emblem + title/ON chip + Turn off on one
      // header row, the instruction full-width underneath — no cramped
      // text column squeezed beside the button. DRAGGABLE: it opens dead
      // centre (not over the head bar) and the user can pull it anywhere;
      // a plain tap on it still falls through to the identify catcher, so
      // it never eats the tap it happens to cover.
      val bannerMarginPx = with(density) { 14.dp.toPx() }
      val bannerFreeSpace =
        Size(
          max(0f, hostSize.width - bannerSize.width - bannerMarginPx * 2f),
          max(0f, hostSize.height - bannerSize.height - bannerMarginPx * 2f),
        )
      val onBannerDragBy by rememberUpdatedState { delta: Offset ->
        bannerFraction =
          Offset(
            if (bannerFreeSpace.width > 0f) {
              (bannerFraction.x + delta.x / bannerFreeSpace.width).coerceIn(0f, 1f)
            } else {
              bannerFraction.x
            },
            if (bannerFreeSpace.height > 0f) {
              (bannerFraction.y + delta.y / bannerFreeSpace.height).coerceIn(0f, 1f)
            } else {
              bannerFraction.y
            },
          )
      }
      Surface(
        shape = InspectorBannerShape,
        color = OndaliraSurface.cardColor(elevated = true, glass = glass),
        border = OndaliraSurface.cardBorder(selected = true, glass = glass),
        shadowElevation = if (glass) 6.dp else 14.dp,
        modifier =
          Modifier
            .offset {
              IntOffset(
                (bannerMarginPx + bannerFraction.x * bannerFreeSpace.width).roundToInt(),
                (bannerMarginPx + bannerFraction.y * bannerFreeSpace.height).roundToInt(),
              )
            }
            .widthIn(min = 300.dp, max = 440.dp)
            .fillMaxWidth(0.92f)
            // Hidden for the one frame before it is measured, so it never
            // flashes at a corner before settling dead centre.
            .alpha(if (bannerSize == IntSize.Zero) 0f else 1f)
            .onSizeChanged { bannerSize = it }
            .pointerInput(Unit) {
              detectDragGestures { change, dragAmount ->
                change.consume()
                onBannerDragBy(dragAmount)
              }
            }
            .semantics {
              contentDescription =
                "Inspector is on. Drag this card anywhere to move it out of the way."
            }
            .ondaliraGlassSheen(InspectorBannerShape, glass),
      ) {
        Column(
          Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          // Drag handle: the premium grab pill, centred like a sheet handle.
          Box(
            Modifier
              .align(Alignment.CenterHorizontally)
              .size(width = 46.dp, height = 5.dp)
              .clip(CircleShape)
              .background(cs.primary.copy(alpha = 0.45f)),
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(OndaliraSurface.softAccentPillColor(glass = glass))
                .border(
                  1.dp,
                  cs.primary.copy(alpha = if (glass) 0.45f else 0.30f),
                  RoundedCornerShape(15.dp),
                ),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                Icons.RoundedFilled.Code,
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(23.dp),
              )
            }
            Row(
              Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                "Inspector",
                fontSize = 17.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                color = cs.onSurface,
                maxLines = 1,
              )
              Surface(
                shape = CircleShape,
                color = OndaliraSurface.softAccentPillColor(glass = glass),
              ) {
                Row(
                  Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                  Box(
                    Modifier
                      .size(6.dp)
                      .clip(CircleShape)
                      .background(cs.primary),
                  )
                  Text(
                    "ON",
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = cs.primary,
                    maxLines = 1,
                  )
                }
              }
            }
            Button(
              onClick = {
                DeveloperMode.setInspectorArmed(context, false)
                missed = false
              },
              shape = CircleShape,
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = cs.primary,
                  contentColor = cs.onPrimary,
                ),
              modifier = Modifier.height(42.dp),
            ) {
              Text(
                "Turn off",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
              )
            }
          }
          Text(
            if (missed) {
              "No ID at this spot — this is empty space, not a button or " +
                "section. Tap any highlighted button, row or heading and " +
                "its ID will open. Inspector is still ON."
            } else {
              "Tap any button, row or section — its ID opens right away. " +
                "Inspector stays ON on every page and in the player until " +
                "you turn it off. Drag this card out of the way."
            },
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.Medium,
            color = cs.onSurfaceVariant,
          )
        }
      }
    }

    // Draggable inspector button: drag anywhere (position remembered), tap
    // to arm/disarm inspect mode.
    val onTap by rememberUpdatedState {
      DeveloperMode.setInspectorArmed(context, !armed)
      missed = false
      // Every fresh turn-on starts with the banner dead centre again.
      if (!armed) bannerFraction = Offset(0.5f, 0.5f)
    }
    val onDragBy by rememberUpdatedState { delta: Offset ->
      if (freeSpace.width > 0f || freeSpace.height > 0f) {
        fabFraction =
          Offset(
            if (freeSpace.width > 0f) {
              (fabFraction.x + delta.x / freeSpace.width).coerceIn(0f, 1f)
            } else {
              fabFraction.x
            },
            if (freeSpace.height > 0f) {
              (fabFraction.y + delta.y / freeSpace.height).coerceIn(0f, 1f)
            } else {
              fabFraction.y
            },
          )
      }
    }
    val onDragEnd by rememberUpdatedState {
      DeveloperMode.saveFabFraction(context, fabFraction)
    }
    // Premium squircle pill (reference chrome), not a flat disc: layered
    // gradient fill, hairline rim with a bright top edge, inner inset ring
    // and a status dot. Solid = deep theme surface; glass = translucent
    // OndaliraSurface fill + optical sheen. Armed = primary fill.
    val buttonContent = if (armed) cs.onPrimary else cs.onSurface
    Box(
      Modifier
        .offset {
          IntOffset(
            (fabFraction.x * freeSpace.width).roundToInt(),
            (fabFraction.y * freeSpace.height).roundToInt(),
          )
        }
        .size(width = InspectorButtonWidth, height = InspectorButtonHeight)
        .shadow(
          elevation = if (glass) 8.dp else 14.dp,
          shape = InspectorButtonShape,
          ambientColor = cs.primary.copy(alpha = 0.35f),
          spotColor = cs.primary.copy(alpha = 0.35f),
        )
        .clip(InspectorButtonShape)
        .background(
          brush =
            Brush.linearGradient(
              colors =
                when {
                  armed && glass ->
                    listOf(
                      cs.primary.copy(alpha = 0.92f),
                      lerp(cs.primary, Color.Black, 0.20f).copy(alpha = 0.92f),
                    )
                  armed ->
                    listOf(cs.primary, lerp(cs.primary, Color.Black, 0.22f))
                  glass -> {
                    val fill = OndaliraSurface.cardColor(elevated = true, glass = true)
                    listOf(
                      lerp(fill, Color.White, 0.10f),
                      fill,
                    )
                  }
                  else ->
                    listOf(
                      lerp(cs.surfaceContainerHigh, cs.primary, 0.10f),
                      cs.surfaceContainerHigh,
                    )
                },
            ),
        )
        .ondaliraGlassSheen(InspectorButtonShape, glass)
        .border(
          BorderStroke(
            width = 1.dp,
            brush =
              Brush.verticalGradient(
                colors =
                  listOf(
                    Color.White.copy(alpha = if (glass) 0.55f else 0.28f),
                    cs.primary.copy(alpha = if (armed) 0.65f else 0.40f),
                    cs.primary.copy(alpha = 0.18f),
                  ),
              ),
          ),
          InspectorButtonShape,
        )
        .pointerInput(Unit) {
          awaitPointerEventScope {
            while (true) {
              val down = awaitFirstDown(requireUnconsumed = false)
              var last = down.position
              var dragged = false
              var finished = false
              while (!finished) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed) {
                  finished = true
                  if (dragged) onDragEnd() else onTap()
                } else {
                  val delta = change.position - last
                  last = change.position
                  if (
                    !dragged &&
                      (change.position - down.position).getDistance() >
                        viewConfiguration.touchSlop
                  ) {
                    dragged = true
                  }
                  if (dragged) {
                    onDragBy(delta)
                    change.consume()
                  }
                }
              }
            }
          }
        }
        .semantics {
          contentDescription =
            "Inspector. Tap to turn identify mode on or off, drag to move."
        },
      contentAlignment = Alignment.Center,
    ) {
      // Inner inset ring: the machined second edge from the reference boards.
      Box(
        Modifier
          .fillMaxSize()
          .padding(3.dp)
          .border(
            1.dp,
            buttonContent.copy(alpha = if (armed) 0.28f else 0.14f),
            RoundedCornerShape(17.dp),
          ),
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
      ) {
        Icon(
          Icons.RoundedFilled.Code,
          contentDescription = null,
          tint = buttonContent,
          modifier = Modifier.size(22.dp),
        )
        Text(
          "ID",
          fontSize = 13.sp,
          lineHeight = 16.sp,
          letterSpacing = 1.6.sp,
          fontWeight = FontWeight.ExtraBold,
          color = buttonContent,
          maxLines = 1,
        )
        Box(
          Modifier
            .size(7.dp)
            .clip(CircleShape)
            .background(if (armed) cs.onPrimary else cs.primary)
            .border(
              1.dp,
              buttonContent.copy(alpha = 0.35f),
              CircleShape,
            ),
        )
      }
    }
  }

  identified?.let { element ->
    val id = element.id
    val point = element.pointId?.let { ExtensionPointRegistry.byId(it) }
    AlertDialog(
      onDismissRequest = { identified = null },
      title = {
        Text(
          point?.title ?: element.label,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      },
      text = {
        Column(
          Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
          ) {
            SelectionContainer {
              Text(
                id,
                style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.codeText,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
              )
            }
          }
          AppKeyValue("Type", element.role)
          if (point == null) {
            AppNotice(
              "This is this element's own ID. To add your own UI on this " +
                "screen, create a plugin at the screen's plugin point " +
                "(the labelled box on this page).",
            )
          }
          if (point != null) {
            AppKeyValue("Where", point.location)
            AppBulletList("What it does" to point.capability)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                "USE IT",
                style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.insetColor(),
                border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(),
                modifier = Modifier.fillMaxWidth(),
              ) {
                SelectionContainer {
                  Text(
                    point.usage,
                    style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.codeText,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  )
                }
              }
            }
            if (point.requiredPermissions.isNotEmpty()) {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  "REQUIRED PERMISSIONS",
                  style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AppTagFlow(point.requiredPermissions)
              }
            }
          }
          AppNotice("Inspector stays ON after Close — tap the next element right away.")
          Spacer(Modifier.height(2.dp))
          OutlinedButton(
            onClick = {
              val clipboard =
                context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              clipboard.setPrimaryClip(ClipData.newPlainText("extension-point", id))
              Toast.makeText(context, "Copied $id", Toast.LENGTH_SHORT).show()
            },
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(50.dp),
          ) {
            Icon(Icons.RoundedFilled.ContentCopy, contentDescription = null, Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text("Copy ID", fontWeight = FontWeight.Bold, maxLines = 1)
          }
          if (element.pointId != null && ExtensionPointRegistry.isUiPoint(element.pointId)) {
            if (onCreatePluginAt != null) {
              Button(
                onClick = {
                  // Leaving to build in the Studio ends inspect mode so it
                  // does not block the Studio; every other path (Close,
                  // Copy) keeps it on for the next tap.
                  identified = null
                  DeveloperMode.setInspectorArmed(context, false)
                  missed = false
                  onCreatePluginAt(element.pointId)
                },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(52.dp),
              ) {
                Text(
                  "Create plugin here",
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            } else {
              AppSecondaryText(
                "To create a plugin here, open Plugins → Developer Mode → " +
                  "Plugin Studio in the main app and pick this ID.",
              )
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { identified = null }) {
          Text("Close", fontWeight = FontWeight.Bold)
        }
      },
    )
  }

  if (missed && armed) {
    AlertDialog(
      onDismissRequest = { missed = false },
      title = { Text("No ID at this spot", fontWeight = FontWeight.ExtraBold) },
      text = {
        Text(
          "You tapped empty space, not a button or section, so there is " +
            "no ID here. Tap any highlighted button, row or heading — " +
            "every one of them has an ID. Inspector is still ON.",
        )
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { missed = false }) {
          Text("Keep inspecting", fontWeight = FontWeight.Bold)
        }
      },
    )
  }
}
