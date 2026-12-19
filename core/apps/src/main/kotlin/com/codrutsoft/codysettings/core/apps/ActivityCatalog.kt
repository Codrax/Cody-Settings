package com.codrutsoft.codysettings.core.apps

import com.codrutsoft.codysettings.core.logging.tr

import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.shizuku.ShellResult
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One activity of one installed app. Private = not exported: other apps aren't allowed to open it. */
data class ActivityEntry(
    val packageName: String,
    val appLabel: String,
    val className: String,
    /** The activity's own label, or null when it just reuses the app's name. */
    val label: String?,
    val exported: Boolean,
    val enabled: Boolean,
    /** Permission the caller must hold to open it, if any. */
    val permission: String?,
) {
    val shortName: String get() = className.substringAfterLast('.')
    val title: String get() = label ?: shortName
    val flatName: String get() = "$packageName/$className"
}

/** An extra for "Run with parameters"; the type is guessed from the value. */
data class IntentExtra(val key: String, val value: String)

object ActivityCatalog {
    private const val TAG = "Activities"
    private val _activities = MutableStateFlow<List<ActivityEntry>?>(null)
    val activities: StateFlow<List<ActivityEntry>?> = _activities.asStateFlow()
    private val mutex = Mutex()

    suspend fun ensureLoaded(context: Context) {
        if (_activities.value == null) load(context)
    }

    suspend fun load(context: Context) = mutex.withLock {
        AppRepository.ensureLoaded()
        val apps = AppRepository.apps.filterNotNull().first()
        val start = SystemClock.elapsedRealtime()
        val list = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val flags = PackageManager.GET_ACTIVITIES or PackageManager.MATCH_DISABLED_COMPONENTS
            apps.filter { !it.isUninstalled }.flatMap { app ->
                // One app at a time: a single call for every app can exceed the binder limit.
                val info = runCatching { pm.getPackageInfo(app.packageName, flags) }.getOrNull()
                info?.activities.orEmpty().map { ai ->
                    val label = if (ai.labelRes != 0 || ai.nonLocalizedLabel != null) {
                        runCatching { ai.loadLabel(pm).toString() }.getOrNull()?.takeIf { it.isNotBlank() && it != app.label }
                    } else null
                    ActivityEntry(
                        packageName = app.packageName,
                        appLabel = app.label,
                        className = ai.name,
                        label = label,
                        exported = ai.exported,
                        enabled = ai.enabled && app.isEnabled,
                        permission = ai.permission,
                    )
                }
            }.sortedWith(compareBy({ it.appLabel.lowercase() }, { it.title.lowercase() }))
        }
        AppLog.i(TAG, "Loaded ${list.size} activities in ${SystemClock.elapsedRealtime() - start} ms")
        _activities.value = list
    }

    /** `am start` command for [entry], optionally with an action, data URI and extras. */
    fun command(entry: ActivityEntry, action: String? = null, data: String? = null, extras: List<IntentExtra> = emptyList()): String =
        buildString {
            append("am start --user ").append(Shell.userId).append(" -n ").append(Shell.quote(entry.flatName))
            if (!action.isNullOrBlank()) append(" -a ").append(Shell.quote(action.trim()))
            if (!data.isNullOrBlank()) append(" -d ").append(Shell.quote(data.trim()))
            extras.forEach { e ->
                val v = e.value.trim()
                val type = when {
                    v.equals("true", true) || v.equals("false", true) -> "--ez"
                    v.toIntOrNull() != null -> "--ei"
                    v.toLongOrNull() != null -> "--el"
                    else -> "--es"
                }
                append(' ').append(type).append(' ').append(Shell.quote(e.key.trim())).append(' ').append(Shell.quote(v))
            }
        }

    /**
     * Starts the activity through Shizuku. Private activities that `am start` may not open (Shizuku via ADB)
     * fall back to [launchAsAssistant]; that route can't pass an action, data or extras.
     */
    suspend fun runWithShizuku(entry: ActivityEntry, action: String? = null, data: String? = null, extras: List<IntentExtra> = emptyList()): ShellResult {
        val r = amStart(entry, action, data, extras)
        if (r.ok || entry.exported || "Permission Denial" !in r.message) return r
        AppLog.i(TAG, "am start denied for private ${entry.flatName}, using the assistant route")
        return launchAsAssistant(entry)
    }

    private suspend fun amStart(entry: ActivityEntry, action: String?, data: String?, extras: List<IntentExtra>): ShellResult {
        val r = ShizukuShell.run(command(entry, action, data, extras))
        val text = r.output + "\n" + r.error
        val failed = !r.ok || text.contains("Error:") || text.contains("Exception")
        if (!failed) return r
        // `am` prints a generic "Exception occurred while executing 'start':" first; the real reason follows.
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("at ") }
        val reason = lines.firstOrNull { "Permission Denial" in it }
            ?: lines.firstOrNull { it.startsWith("Error") }
            ?: lines.firstOrNull { "Exception" in it && !it.startsWith("Exception occurred while executing") }
            ?: lines.lastOrNull()
        return ShellResult(if (r.exitCode == 0) 1 else r.exitCode, r.output, reason ?: r.message)
    }

    private val assistMutex = Mutex()

    /**
     * Opens a private activity without root (same idea as sdex/ActivityManager): the activity is set
     * briefly as the system assistant, then the Assist key is sent, so Android itself starts it.
     * The original `assistant` / `voice_interaction_service` values are put back afterwards; a value that
     * didn't exist is deleted rather than written as "null". Verified on Android 17 (API 37) through ADB.
     */
    suspend fun launchAsAssistant(entry: ActivityEntry): ShellResult = assistMutex.withLock {
        val target = Shell.quote(entry.flatName)
        val script = """
            A0=${'$'}(settings get secure assistant); V0=${'$'}(settings get secure voice_interaction_service)
            restore() {
              if [ "${'$'}A0" = null ]; then settings delete secure assistant >/dev/null; else settings put secure assistant "${'$'}A0"; fi
              if [ "${'$'}V0" = null ]; then settings delete secure voice_interaction_service >/dev/null; else settings put secure voice_interaction_service "${'$'}V0"; fi
            }
            trap restore EXIT
            settings put secure assistant $target && settings put secure voice_interaction_service "" && input keyevent 219
            rc=${'$'}?
            sleep 2
            exit ${'$'}rc
        """.trimIndent()
        ShizukuShell.run(script)
    }
}
