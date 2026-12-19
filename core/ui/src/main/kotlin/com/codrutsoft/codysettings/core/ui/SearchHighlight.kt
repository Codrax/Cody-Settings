package com.codrutsoft.codysettings.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The setting picked in search: its row flashes briefly when its page shows it. */
object SearchHighlight {
    private val _title = MutableStateFlow<String?>(null)
    val title = _title.asStateFlow()
    private var setAt = 0L
    fun set(title: String) { setAt = System.currentTimeMillis(); found = false; _title.value = title }
    /** A row showing the setting has been laid out, so the page can stop scrolling to it. */
    @Volatile internal var found = false
    fun clear() { _title.value = null }
    /** Only for a few seconds after the search: a row scrolled to much later doesn't flash. */
    internal val fresh get() = System.currentTimeMillis() - setAt < 6_000
}

/** Flashes this row twice and scrolls it into view when it's the setting picked in search. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.searchHighlight(title: String): Modifier = composed {
    val alpha = remember { Animatable(0f) }
    val requester = remember { BringIntoViewRequester() }
    // Lazy lists build the next row before it scrolls into view: only claim the flash once the row is laid out.
    var placed by remember { mutableStateOf(false) }
    // One effect for the row's lifetime: clearing the request doesn't cancel the flash that's playing.
    LaunchedEffect(title, placed) {
        if (!placed) return@LaunchedEffect
        SearchHighlight.title.collect { wanted ->
            if (wanted == null || !wanted.equals(title, ignoreCase = true)) return@collect
            // Not cleared here: a page can be built twice while it slides in, and the copy that stays must flash too.
            if (!SearchHighlight.fresh) return@collect
            SearchHighlight.found = true
            launch { delay(150); requester.bringIntoView() }
            delay(450) // let the page finish sliding in, or the flash plays unseen
            repeat(2) {
                alpha.animateTo(0.28f, tween(250))
                alpha.animateTo(0f, tween(550))
            }
        }
    }
    val base = onGloballyPositioned { if (!placed && it.isAttached) placed = true }.bringIntoViewRequester(requester)
    if (alpha.value == 0f) base
    else base.background(MaterialTheme.colorScheme.primary.copy(alpha = alpha.value))
}

/**
 * A page's list. When a setting picked in search is further down than the screen shows, its row doesn't exist
 * yet (lazy lists only build what's visible), so this scrolls down until the row appears and flashes.
 */
@Composable
fun PageColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: LazyListScope.() -> Unit,
) {
    val wanted by SearchHighlight.title.collectAsState()
    LaunchedEffect(wanted) {
        if (wanted == null) return@LaunchedEffect
        delay(400) // the rows on screen get the first chance
        while (SearchHighlight.title.value == wanted && SearchHighlight.fresh && !SearchHighlight.found) {
            // Nothing more to scroll yet: the page may still be loading its settings.
            if (!state.canScrollForward) { delay(150); continue }
            val step = state.layoutInfo.viewportSize.height * 0.7f
            state.animateScrollBy(step, tween(220))
            delay(60)
        }
    }
    LazyColumn(modifier, state, contentPadding, verticalArrangement = verticalArrangement, content = content)
}
