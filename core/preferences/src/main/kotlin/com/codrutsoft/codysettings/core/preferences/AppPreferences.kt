package com.codrutsoft.codysettings.core.preferences

import com.codrutsoft.codysettings.core.logging.tr

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { System, Light, Dark }

/** What the Apps list shows under each app's name. */
enum class AppsDisplay { InfoPills, Permissions, LastUsed, None }

enum class AppsSort(val label: String, val defaultDescending: Boolean) {
    Name(tr("Name"), false),
    RecentlyUpdated(tr("Last updated"), true),
    RecentlyInstalled(tr("Installed"), true),
    Size(tr("Size"), true),
}

/** Cody Settings' own preferences (not Android settings). */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val dynamicColor: Boolean = true,
    val pureBlack: Boolean = false,
    val backgroundShapes: Boolean = true,
    val appsDisplay: AppsDisplay = AppsDisplay.InfoPills,
    val appsSort: AppsSort = AppsSort.Name,
    val appsSortDescending: Boolean = false,
    /** False until the first-launch setup is finished or skipped. */
    val setupDone: Boolean = false,
    /** Run commands through `su` when Shizuku isn't connected (rooted phones). */
    val useRoot: Boolean = false,
    /** Lets Uninstall remove system apps for this user (Canta's way); off by default. */
    val allowSystemRemoval: Boolean = false,
    /** Long-press on a setting offers its adb get/put command; off by default. */
    val adbCommands: Boolean = false,
    /** Pages pinned to Home, as routes (e.g. "settings/Internet/wifi"), in the order they were added. */
    val favorites: List<String> = emptyList(),
    /** Pages opened lately, as routes, newest first. */
    val recent: List<String> = emptyList(),
)

class AppPreferences private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("app_preferences", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun setThemeMode(mode: ThemeMode) = update { putString(KEY_THEME, mode.name) }
    fun setDynamicColor(enabled: Boolean) = update { putBoolean(KEY_DYNAMIC, enabled) }
    fun setPureBlack(enabled: Boolean) = update { putBoolean(KEY_PURE_BLACK, enabled) }
    fun setBackgroundShapes(enabled: Boolean) = update { putBoolean(KEY_SHAPES, enabled) }
    fun setAppsDisplay(display: AppsDisplay) = update { putString(KEY_APPS_DISPLAY, display.name) }
    /** Picking a sort also picks its usual direction (A→Z, newest first, largest first). */
    fun setAppsSort(sort: AppsSort) = update {
        putString(KEY_APPS_SORT, sort.name)
        putBoolean(KEY_APPS_SORT_DESC, sort.defaultDescending)
    }
    fun setAppsSortDescending(descending: Boolean) = update { putBoolean(KEY_APPS_SORT_DESC, descending) }
    fun setSetupDone(done: Boolean) = update { putBoolean(KEY_SETUP_DONE, done) }
    fun setUseRoot(enabled: Boolean) = update { putBoolean(KEY_USE_ROOT, enabled) }
    fun setAllowSystemRemoval(enabled: Boolean) = update { putBoolean(KEY_SYSTEM_REMOVAL, enabled) }
    fun setAdbCommands(enabled: Boolean) = update { putBoolean(KEY_ADB_COMMANDS, enabled) }
    fun setFavorite(route: String, favorite: Boolean) = update {
        val now = _settings.value.favorites
        val next = if (favorite) (now - route) + route else now - route
        putString(KEY_FAVORITES, next.joinToString("\n"))
    }

    /** Saves the favorites in a new order. */
    fun setFavorites(routes: List<String>) = update { putString(KEY_FAVORITES, routes.joinToString("\n")) }

    /** Puts [route] first in Recently used (once; the list keeps the last [MAX_RECENT]). */
    fun addRecent(route: String) {
        val now = _settings.value.recent
        if (now.firstOrNull() == route) return
        update { putString(KEY_RECENT, (listOf(route) + (now - route)).take(MAX_RECENT).joinToString("\n")) }
    }
    fun clearRecent() = update { remove(KEY_RECENT) }

    private fun update(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _settings.value = read()
    }

    private inline fun <reified E : Enum<E>> enumPref(key: String, default: E): E =
        prefs.getString(key, null)?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default

    private fun read() = AppSettings(
        themeMode = enumPref(KEY_THEME, ThemeMode.System),
        dynamicColor = prefs.getBoolean(KEY_DYNAMIC, true),
        pureBlack = prefs.getBoolean(KEY_PURE_BLACK, false),
        backgroundShapes = prefs.getBoolean(KEY_SHAPES, true),
        appsDisplay = enumPref(KEY_APPS_DISPLAY, AppsDisplay.InfoPills),
        appsSort = enumPref(KEY_APPS_SORT, AppsSort.Name),
        appsSortDescending = prefs.getBoolean(KEY_APPS_SORT_DESC, false),
        setupDone = prefs.getBoolean(KEY_SETUP_DONE, false),
        useRoot = prefs.getBoolean(KEY_USE_ROOT, false),
        allowSystemRemoval = prefs.getBoolean(KEY_SYSTEM_REMOVAL, false),
        adbCommands = prefs.getBoolean(KEY_ADB_COMMANDS, false),
        favorites = prefs.getString(KEY_FAVORITES, null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty(),
        recent = prefs.getString(KEY_RECENT, null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty(),
    )

    companion object {
        private const val KEY_THEME = "theme_mode"
        private const val KEY_DYNAMIC = "dynamic_color"
        private const val KEY_PURE_BLACK = "pure_black"
        private const val KEY_SHAPES = "background_shapes"
        private const val KEY_APPS_DISPLAY = "apps_display"
        private const val KEY_APPS_SORT = "apps_sort"
        private const val KEY_APPS_SORT_DESC = "apps_sort_descending"
        private const val KEY_SETUP_DONE = "setup_done"
        private const val KEY_USE_ROOT = "use_root"
        private const val KEY_SYSTEM_REMOVAL = "allow_system_removal"
        private const val KEY_ADB_COMMANDS = "adb_commands"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_RECENT = "recent"
        private const val MAX_RECENT = 12

        @Volatile private var instance: AppPreferences? = null

        fun get(context: Context): AppPreferences =
            instance ?: synchronized(this) {
                instance ?: AppPreferences(context).also { instance = it }
            }
    }
}
