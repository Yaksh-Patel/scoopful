package com.yaksh.thali.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yaksh.thali.ui.theme.Thali
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/*
 * Container transforms (chunk 24): a logged row grows into its item sheet and shrinks back into it.
 *
 * A ModalBottomSheet can't take part: it's a window of its own, out of a shared element's reach.
 * So ThaliApp hosts a SharedTransitionLayout with an [OverlayLayer] above everything (the tab bar
 * too, as a modal sheet would cover it), a screen puts its sheet there with [InOverlay], and the
 * sheet ([MorphSheet]) and its row ([MorphSource]) share bounds under one key.
 */

/** ThaliApp's shared-transition scope. Null outside it: rows and sheets then just appear. */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransition = staticCompositionLocalOf<SharedTransitionScope?> { null }

val LocalOverlay = staticCompositionLocalOf<OverlayLayer?> { null }

/**
 * Content drawn above the whole app. Each screen that puts something here gets a slot; the newest
 * one shows (two screens are alive at once only while one crossfades into the other).
 */
@Stable
class OverlayLayer {
    private class Slot<T>(val owner: Any, val value: State<T>, val content: @Composable (T) -> Unit) {
        @Composable
        fun Draw() = content(value.value)
    }

    private val slots = mutableStateListOf<Slot<*>>()

    internal fun <T> put(owner: Any, value: State<T>, content: @Composable (T) -> Unit) {
        slots.removeAll { it.owner === owner }
        slots += Slot(owner, value, content)
    }

    internal fun remove(owner: Any) = slots.removeAll { it.owner === owner }

    @Composable
    fun Show() {
        slots.lastOrNull()?.let { s -> key(s.owner) { s.Draw() } }
    }
}

/**
 * Draws [content] of [value] in ThaliApp's overlay for as long as this is composed; in place
 * without one. What changes travels in [value], not in what [content] captures: Compose keeps a
 * composable lambda as one object and swaps its body, so a lambda handed over in state never looks
 * changed and the overlay would keep drawing the first one (seen on the AVD: a sheet stuck loading).
 */
@Composable
fun <T> InOverlay(value: T, content: @Composable (T) -> Unit) {
    val overlay = LocalOverlay.current
    if (overlay == null) {
        content(value)
        return
    }
    val latest = rememberUpdatedState(value)
    val owner = remember { Any() }
    DisposableEffect(overlay) {
        overlay.put(owner, latest, content)
        onDispose { overlay.remove(owner) }
    }
}

/** Critically damped: a container growing should land, not overshoot (0.9 visibly did on the AVD). */
@OptIn(ExperimentalSharedTransitionApi::class)
private val MorphBounds = BoundsTransform { _, _ ->
    spring(dampingRatio = 1f, stiffness = 380f, visibilityThreshold = Rect.VisibilityThreshold)
}

/**
 * A row a [MorphSheet] grows out of. While its sheet is open ([hidden]) it keeps its place in the
 * list but draws nothing, so the list doesn't close up under the sheet. [content] puts the given
 * modifier on the surface that should grow (inside the row's padding, outside its clip).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MorphSource(key: Any, hidden: Boolean, shape: Shape, modifier: Modifier = Modifier, content: @Composable (Modifier) -> Unit) {
    val shared = LocalSharedTransition.current
    if (shared == null) {
        Box(modifier) { content(Modifier) }
        return
    }
    var height by remember { mutableIntStateOf(0) }
    val held = with(LocalDensity.current) { height.toDp() }
    Box(modifier.heightIn(min = if (hidden) held else 0.dp)) {
        AnimatedVisibility(
            !hidden,
            enter = MorphIn,
            exit = MorphOut,
            modifier = Modifier.onSizeChanged { if (!hidden) height = it.height },
        ) {
            val grows = with(shared) {
                Modifier.sharedBounds(
                    rememberSharedContentState(key),
                    this@AnimatedVisibility,
                    enter = MorphIn,
                    exit = MorphOut,
                    boundsTransform = MorphBounds,
                    clipInOverlayDuringTransition = OverlayClip(shape),
                )
            }
            content(grows)
        }
    }
}

/*
 * Row and sheet crossfade inside the moving bounds. The side arriving comes in fast, so the
 * container never looks see-through (with both at the default fade, the list showed through it
 * mid-way; seen in dark). Opening, the row goes slowly, over the whole move; closing, the sheet's
 * contents go quickly, or they trail outside the shrinking bounds for a moment (seen on the AVD).
 */
private val MorphIn = fadeIn(tween(120))
private val MorphOut = fadeOut(tween(380))
private val SheetOut = fadeOut(tween(160))

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/**
 * A bottom sheet in the app's own window, grown out of the [MorphSource] with the same [key]. With
 * no such row on screen (it was just deleted) it fades instead. Closes on back, a tap on the scrim
 * or a drag down on its handle. The caller keeps [content] composable after [open] turns false, so
 * there's something to shrink back.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MorphSheet(open: Boolean, key: Any, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shared = LocalSharedTransition.current
    BackHandler(open, onClose)
    // Starts hidden even when first composed open (the overlay only takes the sheet once there is
    // one), so the first opening grows too.
    val shown = remember { MutableTransitionState(false) }
    shown.targetState = open
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(shown, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
                    .pointerInput(onClose) { detectTapGestures { onClose() } }
                    .semantics { contentDescription = "Close"; onClick { onClose(); true } },
            )
        }
        AnimatedVisibility(
            shown,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = MorphIn,
            exit = SheetOut,
        ) {
            val drag = remember { Animatable(0f) }
            val scope = rememberCoroutineScope()
            val dismissAt = with(LocalDensity.current) { 120.dp.toPx() }
            val grows = if (shared == null) Modifier else with(shared) {
                Modifier.sharedBounds(
                    rememberSharedContentState(key),
                    this@AnimatedVisibility,
                    enter = MorphIn,
                    exit = SheetOut,
                    boundsTransform = MorphBounds,
                    clipInOverlayDuringTransition = OverlayClip(SheetShape),
                )
            }
            Surface(
                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 48.dp)
                    .offset { IntOffset(0, drag.value.roundToInt()) }
                    .then(grows)
                    .fillMaxWidth(),
                shape = SheetShape,
                color = Thali.surfaceRaised,
                contentColor = Thali.textPrimary,
            ) {
                Column(Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))) {
                    // The handle: drag the sheet down to close it. Only here, so the lists inside still scroll.
                    Box(
                        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)
                            .draggable(
                                rememberDraggableState { d -> scope.launch { drag.snapTo((drag.value + d).coerceAtLeast(0f)) } },
                                Orientation.Vertical,
                                onDragStopped = { v ->
                                    if (drag.value > dismissAt || v > 1800f) onClose() else drag.animateTo(0f, Motion.soft())
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(width = 32.dp, height = 4.dp).background(Thali.textSecondary.copy(alpha = 0.4f), RoundedCornerShape(50)))
                    }
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
                        content()
                    }
                }
            }
        }
    }
}
