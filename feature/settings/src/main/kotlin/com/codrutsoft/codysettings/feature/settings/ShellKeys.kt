package com.codrutsoft.codysettings.feature.settings

import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import kotlinx.coroutines.launch

/** A Settings key read and written through the shell (most are hidden from apps). */
internal data class SKey(val table: String, val name: String)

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
            if (!r.ok) Toast.makeText(context, "Couldn't change it: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
            state.read()
        }
    }
    return state to write
}

/** Shown while a page's first shell read is running, instead of "Needs Shizuku". */
@Composable
internal fun ShellLoading() {
    androidx.compose.foundation.layout.Box(
        androidx.compose.ui.Modifier.fillMaxWidth().padding(vertical = 24.dp),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) { androidx.compose.material3.CircularProgressIndicator() }
}

/** The adb commands for [k], with its current value for "set". */
internal fun ShellKeys.adb(k: SKey) = com.codrutsoft.codysettings.core.ui.settingsAdb(k.table, k.name, values?.get(k))
