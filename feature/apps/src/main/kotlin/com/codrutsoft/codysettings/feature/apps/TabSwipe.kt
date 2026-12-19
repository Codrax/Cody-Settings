package com.codrutsoft.codysettings.feature.apps

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Swiping left or right switches to the next or previous tab: the tab's content follows the
 * finger, and past a threshold the next tab slides in from that side.
 */
internal class TabSwipe(val offset: Animatable<Float, *>) {
    /** For the tab content's rows. */
    val contentModifier: Modifier = Modifier.graphicsLayer {
        translationX = offset.value
        alpha = 1f - (abs(offset.value) / size.width.coerceAtLeast(1f)).coerceIn(0f, 0.6f)
    }
}

@Composable
internal fun rememberTabSwipe(): TabSwipe = remember { TabSwipe(Animatable(0f)) }

/** Detects the swipe on the list; [onSwitch] gets +1 (next tab) or -1 and says whether there was one. */
@Composable
internal fun Modifier.tabSwipe(swipe: TabSwipe, onSwitch: (Int) -> Boolean): Modifier {
    val scope = rememberCoroutineScope()
    val threshold = with(LocalDensity.current) { 96.dp.toPx() }
    return pointerInput(swipe) {
        detectHorizontalDragGestures(
            onDragEnd = {
                val o = swipe.offset.value
                scope.launch {
                    val dir = if (o < 0) 1 else -1
                    if (abs(o) > threshold && onSwitch(dir)) {
                        // The new tab comes in from the side the finger came from.
                        swipe.offset.snapTo(dir * size.width * 0.35f)
                    }
                    swipe.offset.animateTo(0f, tween(220))
                }
            },
            onDragCancel = { scope.launch { swipe.offset.animateTo(0f) } },
        ) { change, dx ->
            change.consume()
            scope.launch { swipe.offset.snapTo(swipe.offset.value + dx * 0.6f) }
        }
    }
}

/** Puts [modifier] around every row added through this scope (the tab's content). */
@OptIn(ExperimentalFoundationApi::class)
internal class ModifiedLazyListScope(private val base: LazyListScope, private val modifier: Modifier) : LazyListScope by base {
    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) =
        base.item(key, contentType) { Box(this@ModifiedLazyListScope.modifier) { content() } }

    override fun items(
        count: Int,
        key: ((index: Int) -> Any)?,
        contentType: (index: Int) -> Any?,
        itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
    ) = base.items(count, key, contentType) { i -> Box(this@ModifiedLazyListScope.modifier) { itemContent(i) } }
}
