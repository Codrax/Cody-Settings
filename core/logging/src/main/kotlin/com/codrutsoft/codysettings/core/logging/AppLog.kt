package com.codrutsoft.codysettings.core.logging

import com.codrutsoft.codysettings.core.logging.tr

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogLevel { Debug, Info, Warn, Error }

data class LogEntry(
    val time: Long,
    val level: LogLevel,
    val tag: String,
    val message: String,
    /** True for entries carried over from the previous run (e.g. a crash). */
    val previousSession: Boolean = false,
) {
    fun format(): String =
        "${TIME_FORMAT.get()!!.format(Date(time))} ${level.name.first()}/$tag: $message"

    private companion object {
        val TIME_FORMAT = object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue() = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
        }
    }
}

/**
 * In-app log shown on the Logs page. Keeps the last [MAX_ENTRIES] entries in memory,
 * mirrors them to logcat, and saves crashes so they can be read after the next launch.
 */
object AppLog {
    private const val MAX_ENTRIES = 1000
    private const val CRASH_FILE = "last_crash.txt"

    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    private var crashFile: File? = null

    /** Call once from Application.onCreate. */
    fun init(context: Context) {
        val file = File(context.filesDir, CRASH_FILE).also { crashFile = it }
        if (file.exists()) {
            val text = runCatching { file.readText() }.getOrNull()
            file.delete()
            if (!text.isNullOrBlank()) {
                add(LogLevel.Error, "Crash", "Previous session crashed:\n$text", previousSession = true)
            }
        }

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { file.writeText(Log.getStackTraceString(error)) }
            previous?.uncaughtException(thread, error)
        }
    }

    fun d(tag: String, message: String) = add(LogLevel.Debug, tag, message)
    fun i(tag: String, message: String) = add(LogLevel.Info, tag, message)
    fun w(tag: String, message: String) = add(LogLevel.Warn, tag, message)
    fun e(tag: String, message: String, error: Throwable? = null) =
        add(LogLevel.Error, tag, if (error == null) message else "$message\n${Log.getStackTraceString(error)}")

    fun clear() = _entries.update { emptyList() }

    /** All entries as plain text, for sharing. */
    fun export(): String = _entries.value.joinToString("\n") { it.format() }

    private fun add(level: LogLevel, tag: String, message: String, previousSession: Boolean = false) {
        when (level) {
            LogLevel.Debug -> Log.d(tag, message)
            LogLevel.Info -> Log.i(tag, message)
            LogLevel.Warn -> Log.w(tag, message)
            LogLevel.Error -> Log.e(tag, message)
        }
        val entry = LogEntry(System.currentTimeMillis(), level, tag, message, previousSession)
        _entries.update { (it + entry).takeLast(MAX_ENTRIES) }
    }
}
