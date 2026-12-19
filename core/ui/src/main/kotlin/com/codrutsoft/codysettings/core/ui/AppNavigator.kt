package com.codrutsoft.codysettings.core.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A request to jump somewhere in another tab, e.g. from a search result. */
sealed interface NavRequest {
    data class OpenApp(val packageName: String) : NavRequest
    data class AppsWithPermission(val permission: String) : NavRequest
    data object SettingsTab : NavRequest
    /** A page by route, e.g. "settings/Internet/wifi" or "other/Files" (favorites, shortcuts). */
    data class Open(val route: String) : NavRequest
}

/**
 * Lets one tab send the user to another. The main screen switches tabs;
 * the target screen reads the request and calls [consume].
 */
object AppNavigator {
    private val _request = MutableStateFlow<NavRequest?>(null)
    val request: StateFlow<NavRequest?> = _request.asStateFlow()

    fun go(request: NavRequest) {
        _request.value = request
    }

    fun consume() {
        _request.value = null
    }

    /** The tab that sent the current request, set by the main screen when it switches tabs. */
    @Volatile var origin: String? = null

    /** A page one tab opened in another: backing out of it returns to [from] and puts [tab] back as it was. */
    private data class Jump(val tab: String, val from: String, val previous: List<String>, val depth: Int)
    private val jumps = mutableMapOf<String, Jump>()

    private val _returnTo = MutableStateFlow<String?>(null)
    /** A tab to switch back to; the main screen switches and calls [returned]. */
    val returnTo: StateFlow<String?> = _returnTo.asStateFlow()
    fun returned() { _returnTo.value = null }

    /**
     * Call when [tab] opens a page because of a request: [previous] is its stack before, [now] after.
     * Only remembered when the request came from another tab.
     */
    fun opened(tab: String, previous: List<String>, now: List<String>) {
        val from = origin
        origin = null
        if (from == null || from == tab) jumps.remove(tab)
        else jumps[tab] = Jump(tab, from, previous, now.size)
    }

    /** The stack after going back once in [tab]: back to the tab that opened the page, when that's where it came from. */
    fun back(tab: String, stack: List<String>): List<String> {
        val jump = jumps[tab]
        if (jump != null && stack.size == jump.depth) {
            jumps.remove(tab)
            _returnTo.value = jump.from
            return jump.previous
        }
        if (jump != null && stack.size < jump.depth) jumps.remove(tab)
        return stack.dropLast(1)
    }
}
