package com.codrutsoft.codysettings.feature.settings

import android.os.Build
import com.codrutsoft.codysettings.core.ui.settingsAdb
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.widget.Toast
import com.codrutsoft.codysettings.core.logging.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import kotlinx.coroutines.launch

/** A Settings key read and written through the shell (most are hidden from apps). */
internal data class SKey(
    val table: String, val name: String,
    /** The first Android version (API level) with this setting. */
    val since: Int = 28,
) {
    val exists get() = Build.VERSION.SDK_INT >= since
}

/** Values of [keys] (null = unset); null map = no shell. Re-read when the app returns and after each write. */
internal class ShellKeys(private val keys: List<SKey>) {
    var values by mutableStateOf<Map<SKey, String?>?>(null)
    var loaded by mutableStateOf(false)
    fun on(k: SKey, default: Boolean) = values?.get(k)?.let { it != "0" } ?: default
    fun int(k: SKey) = values?.get(k)?.toIntOrNull()
    suspend fun read() {
        val r = ShizukuShell.run(keys.joinToString("; ") { "echo \"${it.name}=$(settings get ${it.table} ${it.name})\"" })
        values = if (!r.ok) null else {
            val m = r.output.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
            keys.associateWith { k -> m[k.name]?.takeIf { it != "null" && it.isNotEmpty() } }
        }
        loaded = true
    }
}

@Composable
internal fun rememberShellKeys(keys: List<SKey>): Pair<ShellKeys, (SKey, String) -> Unit> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { ShellKeys(keys) }
    LaunchedEffect(reloadKey()) { state.read() }
    val write: (SKey, String) -> Unit = { k, v ->
        scope.launch {
            val r = ShizukuShell.run("settings put ${k.table} ${k.name} '$v'")
            if (!r.ok) Toast.makeText(context, tr("Couldn't change this setting"), Toast.LENGTH_LONG).show()
            state.read()
        }
    }
    return state to write
}

/** The adb commands for [k], with its current value for "set". */
internal fun ShellKeys.adb(k: SKey) = settingsAdb(k.table, k.name, values?.get(k))
