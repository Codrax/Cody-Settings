package com.codrutsoft.codysettings.feature.settings

import com.codrutsoft.codysettings.core.ui.helperAdb

import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Add
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.feature.settings.shell.SimMain
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.launch
import org.json.JSONObject

private data class Sim(
    val id: Int, val slot: Int, val name: String, val carrier: String,
    val embedded: Boolean, val active: Boolean, val on: Boolean, val roaming: Boolean,
    /** Null when this Android can't tell. */
    val autoData: Boolean?, val backupCall: Boolean?, val pinLock: Boolean?,
)
private fun JSONObject.optBool(k: String): Boolean? = if (has(k) && !isNull(k)) optBoolean(k) else null

/** Starts a phone screen through the shell, which may open ones apps can't (eSIM setup needs MODIFY_PHONE_STATE). */
private suspend fun startAsShell(vararg intents: String): Boolean =
    intents.any { ShizukuShell.run("am start $it").let { r -> r.ok && "Error" !in r.output + r.error } }

private data class SimState(val data: Int, val voice: Int, val sms: Int, val sims: List<Sim>)

private fun parseSims(json: String): SimState {
    val o = JSONObject(json)
    val a = o.getJSONArray("sims")
    val sims = (0 until a.length()).map { i ->
        a.getJSONObject(i).let {
            Sim(it.getInt("id"), it.getInt("slot"), it.getString("name"), it.getString("carrier"),
                it.getBoolean("embedded"), it.getBoolean("active"), it.getBoolean("on"), it.getBoolean("roaming"),
                it.optBool("autoData"), it.optBool("backupCall"), it.optBool("pinLock"))
        }
    }
    return SimState(o.optInt("data", -1), o.optInt("voice", -1), o.optInt("sms", -1), sims)
}

/** SIM cards in the app: preferred SIM for data, calls and SMS; rename; SIM on/off; roaming. Writes are experimental. */
@Composable
internal fun SimScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val helper = helperCommand(context, SimMain::class.java)
    var state by remember { mutableStateOf<SimState?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Sim?>(null) }
    var turningOff by remember { mutableStateOf<Sim?>(null) }
    suspend fun read() {
        val r = ShizukuShell.run("$helper list")
        state = r.output.lines().lastOrNull { it.startsWith("{") }?.let { runCatching { parseSims(it) }.getOrNull() }
        error = when {
            state != null -> null
            !ShizukuShell.isAvailable -> tr("Needs Shizuku (or root) to manage SIMs here")
            (r.output + r.error).let { it.contains("ClassNotFoundException") || it.trim().endsWith("Aborted") } ->
                tr("Couldn't start the SIM helper. Reinstall the app fully (not with Apply Changes), then try again.")
            else -> tr("Couldn't read the SIMs: ") + r.message.removePrefix("error: ")
        }
        loaded = true
    }
    LaunchedEffect(reloadKey()) { read() }
    fun q(v: String) = "'" + v.replace("'", "'\\''") + "'"
    fun run(args: String, done: String) = scope.launch {
        val r = ShizukuShell.run("$helper $args")
        Toast.makeText(context, if (r.ok) done else "Couldn't: ${r.message.removePrefix("error: ")}", if (r.ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
        read()
    }
    fun openSystem() = openSystemPage(context, listOf(Settings.ACTION_MANAGE_ALL_SIM_PROFILES_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS), "SIM")

    PageListPublic("SIM", onBack) {
        val s = state
        if (!loaded) item { ShellLoading() }
        if (loaded && s == null) item { Hint(error.orEmpty()) }
        if (s != null) {
            val active = s.sims.filter { it.active }.sortedBy { it.slot }
            fun label(sim: Sim) = sim.name.ifBlank { sim.carrier.ifBlank { tr("SIM %1\$s", sim.slot + 1) } }
            if (active.size > 1) item {
                SectionHeader(tr("Preferred SIM"))
                SettingsGroup {
                    val options = active.map { it.id to label(it) }
                    ChoiceRow(tr("Mobile data"), options, s.data, { run("data $it", tr("Mobile data uses %1\$s", label(active.first { a -> a.id == it }))) },
                        icon = Icons.Rounded.SwapVert, summary = "experimental", adb = helperAdb(SimMain::class.java, "list", "data ${s.data}"))
                    ChoiceRow(tr("Calls"), options, s.voice, { run("voice $it", tr("Calls use %1\$s", label(active.first { a -> a.id == it }))) },
                        icon = Icons.Rounded.Call, summary = "experimental", adb = helperAdb(SimMain::class.java, "list", "voice ${s.voice}"))
                    ChoiceRow("SMS", options, s.sms, { run("sms $it", tr("SMS uses %1\$s", label(active.first { a -> a.id == it }))) },
                        icon = Icons.Rounded.Sms, adb = helperAdb(SimMain::class.java, "list", "sms ${s.sms}"))
                    // Android keeps this on the SIM that isn't used for data: it may take over when it's better.
                    val others = active.filter { it.id != s.data && it.autoData != null }
                    if (others.isNotEmpty()) SwitchRow(
                        tr("Data switching"), others.any { it.autoData == true },
                        { on -> scope.launch { others.forEach { o -> ShizukuShell.run("$helper autodata ${o.id} ${if (on) 1 else 0}") }; read() } },
                        summary = tr("Use the other SIM's mobile data when it's better · experimental"), icon = Icons.Rounded.SwapVert, adb = helperAdb(SimMain::class.java, "list", "autodata ${others.first().id} ${if (others.any { it.autoData == true }) 1 else 0}"),
                    )
                }
            }
            active.forEach { sim ->
                item(key = "sim:${sim.id}") {
                    SectionHeader(tr("SIM %1\$s", sim.slot + 1) + if (sim.embedded) tr(" · eSIM") else "")
                    SettingsGroup {
                        NavigationRow(label(sim), summary = sim.carrier.ifBlank { null }?.let { "$it · tap to rename" } ?: tr("Tap to rename"),
                            icon = Icons.Rounded.SimCard, showChevron = false, trailing = { Icon(Icons.Rounded.Edit, null) },
                            onClick = { renaming = sim })
                        SwitchRow(tr("Use this SIM"), sim.on, { on -> if (on) run("power ${sim.id} 1", "${label(sim)} on") else turningOff = sim },
                            summary = tr("Turns the SIM's calls, messages and data on or off · experimental"), icon = Icons.Rounded.SimCard, optimistic = false, adb = helperAdb(SimMain::class.java, "list", "power ${sim.id} ${if (sim.on) 1 else 0}"))
                        SwitchRow(tr("Roaming"), sim.roaming, { on -> run("roaming ${sim.id} ${if (on) 1 else 0}", "Roaming ${if (on) "on" else "off"}") },
                            summary = tr("Mobile data abroad · experimental"), icon = Icons.Rounded.Public, adb = helperAdb(SimMain::class.java, "list", "roaming ${sim.id} ${if (sim.roaming) 1 else 0}"))
                        if (sim.backupCall != null && active.size > 1) SwitchRow(
                            tr("Backup calling"), sim.backupCall,
                            { on -> run("backupcall ${sim.id} ${if (on) 1 else 0}", "Backup calling ${if (on) "on" else "off"}") },
                            summary = tr("Calls and messages over the other SIM's mobile data when this one has no signal · experimental"),
                            icon = Icons.Rounded.Call, adb = helperAdb(SimMain::class.java, "list", "backupcall ${sim.id} ${if (sim.backupCall == true) 1 else 0}"),
                        )
                        // Changing the lock needs the SIM PIN: Android's own page asks for it.
                        NavigationRow(
                            tr("SIM card lock"),
                            summary = when (sim.pinLock) { true -> tr("On · PIN asked when the phone starts"); false -> tr("Off"); null -> tr("PIN for this SIM") },
                            icon = Icons.Rounded.Lock,
                            trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent().setClassName("com.android.settings", "com.android.settings.Settings\$IccLockSettingsActivity")
                                            .putExtra("android.provider.extra.SUB_ID", sim.id)
                                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }.onFailure { openSystem() }
                            },
                        )
                    }
                }
            }
            val saved = s.sims.filter { !it.active }
            if (saved.isNotEmpty()) item {
                SectionHeader(tr("Not in the phone"))
                SettingsGroup {
                    saved.forEach { NavigationRow(label(it), summary = (if (it.embedded) "eSIM" else "SIM") + " used before", icon = Icons.Rounded.SimCard, showChevron = false) }
                }
            }
        }
        item {
            Spacer(Modifier.size(12.dp))
            SettingsGroup {
                NavigationRow(tr("Add eSIM"), summary = tr("Scan a QR code or download from your carrier"),
                    icon = Icons.Rounded.Add, trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                    onClick = {
                        scope.launch {
                            val ok = startAsShell(
                                "-a com.samsung.euicc.action.ACTION_START_EUICC_ACTIVATION",
                                "-a android.telephony.euicc.action.PROVISION_EMBEDDED_SUBSCRIPTION",
                            )
                            if (!ok) openSystem()
                        }
                    })
                NavigationRow(tr("Android's SIM manager"), summary = tr("eSIMs, adding and removing SIMs"),
                    icon = Icons.Rounded.SimCard, trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }, onClick = { openSystem() })
            }
        }
    }

    renaming?.let { sim ->
        var text by remember(sim.id) { mutableStateOf(sim.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(tr("SIM name")) },
            text = { OutlinedTextField(text, { text = it.take(30) }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = text.isNotBlank(), onClick = { renaming = null; run("name ${sim.id} ${q(text.trim())}", tr("Renamed")) }) { Text(tr("Save")) }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text(tr("Cancel")) } },
        )
    }
    turningOff?.let { sim ->
        AlertDialog(
            onDismissRequest = { turningOff = null },
            title = { Text("Turn off ${sim.name.ifBlank { "this SIM" }}?") },
            text = { Text(tr("No calls, messages or mobile data on this SIM until you turn it back on.")) },
            confirmButton = { TextButton(onClick = { turningOff = null; run("power ${sim.id} 0", tr("SIM off")) }) { Text(tr("Turn off")) } },
            dismissButton = { TextButton(onClick = { turningOff = null }) { Text(tr("Cancel")) } },
        )
    }
}
