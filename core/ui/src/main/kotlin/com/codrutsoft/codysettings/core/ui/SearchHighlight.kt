package com.codrutsoft.codysettings.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
    fun set(title: String) { setAt = System.currentTimeMillis(); _title.value = title }
    fun clear() { _title.value = null }
    /** Only right after the search: a row scrolled to much later doesn't flash. */
    internal val fresh get() = System.currentTimeMillis() - setAt < 4_000
}

/** Flashes this row twice and scrolls it into view when it's the setting picked in search. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.searchHighlight(title: String): Modifier = composed {
    val alpha = remember { Animatable(0f) }
    val requester = remember { BringIntoViewRequester() }
    // One effect for the row's lifetime: clearing the request doesn't cancel the flash that's playing.
    LaunchedEffect(title) {
        SearchHighlight.title.collect { wanted ->
            if (wanted == null || !wanted.equals(title, ignoreCase = true)) return@collect
            val fresh = SearchHighlight.fresh
            SearchHighlight.clear()
            if (!fresh) return@collect
            launch { delay(150); requester.bringIntoView() }
            repeat(2) {
                alpha.animateTo(0.28f, tween(250))
                alpha.animateTo(0f, tween(550))
            }
        }
    }
    if (alpha.value == 0f) bringIntoViewRequester(requester)
    else bringIntoViewRequester(requester).background(MaterialTheme.colorScheme.primary.copy(alpha = alpha.value))
}
