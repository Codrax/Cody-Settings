package com.codrutsoft.codysettings.core.ui

import com.codrutsoft.codysettings.core.preferences.AppPreferences
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import kotlin.random.Random
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * How many pages deep the current tab is; the main screen hides the bottom navigation
 * while a page is open on top of a tab's first page.
 */
val LocalPageDepth = compositionLocalOf<MutableIntState?> { null }

private val Emphasized = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

private enum class Layer {
    /** Shown as is. */
    Top,
    /** Below the top page: hidden, or fading out while a page opens / showing during the back gesture. */
    Under,
    /** Opening: fades and slides in after the page below has faded out. */
    Entering,
    /** Coming back into view after the page above was closed with Back. */
    Returning,
    /** Closed with Back: fades and slides out before the page below fades in. */
    Exiting,
    /** Following the back gesture: a shrinking card over the page below. */
    Gesture,
    /** Back gesture committed: the card slides away. */
    GestureExiting,
}

/** Material shared-axis timing: the old page is gone by this point, then the new one fades in. */
private const val FADE_SPLIT = 0.35f

private fun fadeOut(t: Float) = 1f - (t / FADE_SPLIT).coerceIn(0f, 1f)
private fun fadeIn(t: Float) = ((t - FADE_SPLIT) / (1f - FADE_SPLIT)).coerceIn(0f, 1f)

/**
 * Shows the last page of [stack], with Material page animations:
 * new pages slide in, closed pages slide out, and the back gesture previews the page
 * underneath (the top page shrinks and follows your finger) before going back.
 * Each page keeps its saved state (scroll, search, filters) while it's under another page.
 *
 * [stack] holds string keys; [onBack] must remove the last one.
 */
@Composable
fun PageStack(
    stack: List<String>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** The tab's route prefix ("settings", "other"): pages that are [Destinations] go into Recently used. */
    tab: String? = null,
    content: @Composable (String) -> Unit,
) {
    if (tab != null) {
        val context = LocalContext.current
        val route = "$tab/${stack.last()}"
        LaunchedEffect(route) {
            if (Destinations[route] != null && route != "other/Menu") {
                AppPreferences.get(context).addRecent(route)
            }
        }
    }
    val holder = rememberSaveableStateHolder()
    val backgroundSeed = rememberSaveable { Random.nextInt() }
    val depth = LocalPageDepth.current
    SideEffect { depth?.intValue = stack.size }
    val scope = rememberCoroutineScope()
    val top = stack.last()
    val under = stack.getOrNull(stack.size - 2)

    // Both run 0 → 1 and are back at 0 whenever nothing is animating.
    val enter = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    // The stack as last fully shown. Comparing with it tells, on the very first frame of a change,
    // whether a page is coming in or going out, so no frame shows the wrong pages.
    var settledSize by remember { mutableIntStateOf(stack.size) }
    var settledTop by remember { mutableStateOf(top) }
    var gestureExiting by remember { mutableStateOf<String?>(null) }
    var gesture by remember { mutableFloatStateOf(0f) }
    var gestureActive by remember { mutableStateOf(false) }
    var edgeSign by remember { mutableIntStateOf(1) }

    val growing = stack.size >= settledSize && top != settledTop
    val shrinking = stack.size < settledSize
    val exiting = gestureExiting ?: if (shrinking) settledTop else null

    LaunchedEffect(stack.size, top) {
        val settle = {
            settledSize = stack.size
            settledTop = top
        }
        when {
            growing -> {
                enter.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
                settle()
                enter.snapTo(0f)
            }
            // Closed with a button (the gesture path animates its own exit).
            shrinking && gestureExiting == null -> {
                exit.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
                settle()
                exit.snapTo(0f)
            }
            else -> settle()
        }
    }

    PredictiveBackHandler(enabled = stack.size > 1 && exiting == null) { events ->
        var moved = false
        try {
            events.collect { e ->
                // The Back button / key also arrives here, but without any progress.
                if (e.progress > 0.01f) {
                    moved = true
                    gestureActive = true
                }
                gesture = e.progress
                edgeSign = if (e.swipeEdge == BackEventCompat.EDGE_LEFT) 1 else -1
            }
            if (!moved) {
                // No swipe happened: close like a button would (the normal fade-through).
                gestureActive = false
                gesture = 0f
                onBack()
                return@PredictiveBackHandler
            }
            // Committed: hand the page over to the exit animation, starting where the finger left it.
            val from = gesture
            exit.snapTo(from * 0.35f)
            gestureExiting = top
            gestureActive = false
            onBack()
            scope.launch {
                exit.animateTo(1f, tween(220, easing = Emphasized))
                gestureExiting = null
                gesture = 0f
                exit.snapTo(0f)
            }
        } catch (e: CancellationException) {
            gestureActive = false
            gesture = 0f
            throw e
        }
    }

    // The page below the top one stays composed (hidden) so going back never has to rebuild it.
    val layers: List<Pair<String, Layer>> = buildList {
        if (exiting != null) {
            add(top to if (gestureExiting != null) Layer.Top else Layer.Returning)
            add(exiting to if (gestureExiting != null) Layer.GestureExiting else Layer.Exiting)
        } else {
            if (under != null) add(under to Layer.Under)
            add(top to if (gestureActive) Layer.Gesture else if (growing) Layer.Entering else Layer.Top)
        }
    }
    val underVisible = gestureActive || growing

    Box(modifier.fillMaxSize()) {
        PageBackground(backgroundSeed)
        CompositionLocalProvider(LocalSharedBackground provides true) {
            layers.forEach { (page, layer) ->
                key(page) {
                    holder.SaveableStateProvider(page) {
                        val card = layer == Layer.Gesture || layer == Layer.GestureExiting
                        Box(
                            Modifier
                                .fillMaxSize()
                                .then(if (layer == Layer.Under && !underVisible) HiddenPage else Modifier)
                                .graphicsLayer {
                                    val shift = 30.dp.toPx()
                                    when (layer) {
                                        Layer.Top -> Unit
                                        Layer.Under -> if (growing) {
                                            val t = enter.value
                                            alpha = fadeOut(t)
                                            translationX = -t * shift
                                        }
                                        Layer.Entering -> {
                                            val t = enter.value
                                            alpha = fadeIn(t)
                                            translationX = (1 - t) * shift
                                        }
                                        Layer.Returning -> {
                                            val t = exit.value
                                            alpha = fadeIn(t)
                                            translationX = -(1 - t) * shift
                                        }
                                        Layer.Exiting -> {
                                            val t = exit.value
                                            alpha = fadeOut(t)
                                            translationX = t * shift
                                        }
                                        Layer.Gesture -> {
                                            val p = gesture
                                            scaleX = 1 - 0.1f * p
                                            scaleY = 1 - 0.1f * p
                                            translationX = edgeSign * p * 24.dp.toPx()
                                        }
                                        Layer.GestureExiting -> {
                                            val t = exit.value
                                            scaleX = 0.9f + 0.1f * (1 - t)
                                            scaleY = scaleX
                                            translationX = edgeSign * t * size.width * 0.3f
                                            alpha = 1 - t
                                        }
                                    }
                                }
                                .then(if (card) Modifier.clip(RoundedCornerShape(28.dp)) else Modifier),
                        ) {
                            // The gesture card needs its own (identical) background to hide the page below.
                            if (card) PageBackground(backgroundSeed)
                            content(page)
                        }
                    }
                }
            }
        }
    }
}

/** Keeps a page composed but neither measured, drawn nor touchable. */
private val HiddenPage = Modifier.layout { _, constraints ->
    layout(constraints.maxWidth, constraints.maxHeight) {}
}
