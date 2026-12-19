package com.codrutsoft.codysettings.feature.settings.bluetooth

import com.codrutsoft.codysettings.core.ui.helperAdb
import com.codrutsoft.codysettings.core.ui.propAdb

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.feature.settings.reloadKey
import com.codrutsoft.codysettings.feature.settings.shizukuReady
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShellResult
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.GroupedItem
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.feature.settings.ChoiceRow
import com.codrutsoft.codysettings.feature.settings.openSystemPage
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.launch
import org.json.JSONObject

// BluetoothCodecConfig sample rate / bits / channel bits (public API constants).
private val SAMPLE_RATES = listOf(1 to tr("44.1 kHz"), 2 to tr("48 kHz"), 4 to tr("88.2 kHz"), 8 to tr("96 kHz"), 16 to tr("176.4 kHz"), 32 to tr("192 kHz"))
private val BITS = listOf(1 to "16 bit", 2 to "24 bit", 4 to "32 bit")
private val CHANNELS = listOf(1 to tr("Mono"), 2 to tr("Stereo"))

/**
 * Bluetooth preferences: this phone's name, turning on automatically, who turned Bluetooth on or
 * off, restart; then the developer options (logs, protocol versions, offload, audio codec).
 */
@Composable
internal fun BluetoothSettingsScreen(onBack: () -> Unit, onOpenHistory: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by BluetoothRepository.snapshot.collectAsState()
    var props by remember { mutableStateOf<Map<String, String>?>(null) }
    var restarting by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    LaunchedEffect(reloadKey()) {
        if (snapshot == null) BluetoothRepository.refresh(context)
        props = BtProperty.read()
    }

    fun change(label: String, note: String? = null, action: suspend (Context) -> ShellResult) {
        scope.launch {
            val r = action(context)
            Toast.makeText(
                context,
                if (r.ok) note ?: "$label changed" else "$label: ${r.message.ifBlank { "couldn't change it" }}",
                if (r.ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
            ).show()
            BluetoothRepository.refresh(context)
            props = BtProperty.read()
        }
    }

    ScreenScaffold(title = tr("Bluetooth settings"), onBack = onBack) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
        ) {
            item(key = "general") {
                val snap = snapshot
                SettingsGroup {
                    NavigationRow(
                        title = tr("Phone name"),
                        summary = snap?.name ?: "…",
                        icon = Icons.Rounded.Edit,
                        showChevron = false,
                        enabled = snap?.name != null,
                        onClick = { renaming = true },
                    )
                    snap?.autoOn?.let { on ->
                        SwitchRow(
                            title = tr("Turn on automatically"),
                            summary = tr("Bluetooth turns back on the next day after you turn it off"),
                            icon = Icons.Rounded.PowerSettingsNew,
                            checked = on,
                            onCheckedChange = { v -> change(tr("Turn on automatically")) { BluetoothRepository.setAutoOn(it, v) } }, adb = helperAdb(com.codrutsoft.codysettings.feature.settings.shell.BluetoothMain::class.java, null, "autoon ${if (on) "on" else "off"}"),
                        )
                    }
                    NavigationRow(
                        title = tr("Bluetooth control history"),
                        summary = tr("Which apps turned Bluetooth on or off"),
                        icon = Icons.Rounded.History,
                        onClick = onOpenHistory,
                    )
                    NavigationRow(
                        title = if (restarting) tr("Restarting Bluetooth…") else tr("Restart Bluetooth"),
                        summary = tr("Turns it off and on again; devices reconnect after"),
                        icon = Icons.Rounded.RestartAlt,
                        showChevron = false,
                        enabled = !restarting,
                        trailing = if (restarting) { { CircularProgressIndicator(Modifier.padding(4.dp), strokeWidth = 2.dp) } } else null,
                        onClick = {
                            scope.launch {
                                restarting = true
                                val r = BluetoothRepository.restart()
                                restarting = false
                                Toast.makeText(context, if (r.ok) tr("Bluetooth restarted") else tr("Couldn't restart: %1\$s", r.message), Toast.LENGTH_SHORT).show()
                                BluetoothRepository.refresh(context)
                            }
                        },
                    )
                }
            }

            item(key = "advancedHeader") { SectionHeader(tr("Advanced"), loading = props == null) }
            val values = props
            if (values != null) {
                item(key = "advanced") {
                    // persist.bluetooth.* can only be written by root (or Settings); say so up front.
                    val rootNote = if (ShizukuShell.usesSu) "" else tr(" · needs root")
                    SettingsGroup {
                        val snap = snapshot
                        if (snap?.snoop != null && snap.snoopModes.isNotEmpty()) {
                            val labels = mapOf("DISABLED" to tr("Disabled"), "FILTERED" to tr("Enabled, filtered"), "FULL" to tr("Enabled"))
                            ChoiceRow(
                                title = tr("Bluetooth HCI snoop log"),
                                summary = tr("Records Bluetooth traffic into bug reports; restart Bluetooth to apply"),
                                icon = Icons.Rounded.BugReport,
                                options = snap.snoopModes.entries.sortedBy { it.value }.map { it.value to (labels[it.key] ?: it.key) },
                                selected = snap.snoop,
                                onSelect = { m -> change(tr("HCI snoop log"), tr("Restart Bluetooth to apply")) { BluetoothRepository.setSnoop(it, m) } }, adb = helperAdb(com.codrutsoft.codysettings.feature.settings.shell.BluetoothMain::class.java, null, "snoop ${snap.snoop}"),
                            )
                        }
                        BtProperty.entries.forEach { p ->
                            if (p.onlyIf != null && values[p.onlyIf] != "true") return@forEach
                            val current = values[p.key].orEmpty()
                            // Plain shell can set the log level but not persist.bluetooth.*.
                            val writable = p == BtProperty.StackLog || ShizukuShell.usesSu
                            val note = if (writable) "" else rootNote
                            val choices = p.choices
                            if (choices == null) {
                                SwitchRow(
                                    title = p.title,
                                    summary = p.summary + note,
                                    icon = propIcon(p),
                                    checked = current == "true",
                                    enabled = writable,
                                    onCheckedChange = { on -> change(p.title, tr("Restart Bluetooth to apply")) { BtProperty.write(p, on.toString()) } }, adb = propAdb(p.key, current),
                                )
                            } else {
                                ChoiceRow(
                                    title = p.title,
                                    summary = p.summary + note,
                                    icon = propIcon(p),
                                    options = choices,
                                    selected = current,
                                    enabled = writable,
                                    onSelect = { v -> change(p.title, tr("Restart Bluetooth to apply")) { BtProperty.write(p, v) } }, adb = propAdb(p.key, current),
                                )
                            }
                        }
                        NavigationRow(
                            title = tr("Developer options"),
                            summary = tr("Android's own page for these settings"),
                            icon = Icons.Rounded.DeveloperMode,
                            trailing = { androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                            onClick = { openSystemPage(context, listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), "Developer options") },
                        )
                    }
                }
            }

            snapshot?.codec?.let { codec -> item(key = "codec") { CodecGroup(codec) { j -> change(tr("Audio codec")) { BluetoothRepository.setCodec(it, j) } } } }
        }
    }

    if (renaming) {
        var name by remember { mutableStateOf(snapshot?.name.orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(tr("Phone name")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, singleLine = true)
                    Text(tr("Other devices see this name when they look for Bluetooth devices."), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    renaming = false
                    change(tr("Phone name")) { BluetoothRepository.setPhoneName(it, name.trim()) }
                }) { Text(tr("Rename")) }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text(tr("Cancel")) } },
        )
    }
}

/** Codec, sample rate, bits per sample and channel mode of the device playing audio now. */
@Composable
private fun CodecGroup(codec: CodecState, onChange: (JSONObject) -> Unit) {
    val cur = codec.current
    val caps = codec.selectable.firstOrNull { it.type == cur.type }
    fun bits(mask: Int?, all: List<Pair<Int, String>>) = all.filter { mask == null || (mask and it.first) != 0 || it.first == 0 }
    SectionHeader(tr("Audio codec · experimental"))
    SettingsGroup {
        ChoiceRow(
            title = tr("Codec"),
            summary = tr("For %1\$s", codec.device),
            icon = Icons.Rounded.Audiotrack,
            options = codec.selectable.map { it.type to it.name }.ifEmpty { listOf(cur.type to cur.name) },
            selected = cur.type,
            onSelect = { onChange(JSONObject().put("type", it)) }, adb = codecAdb(JSONObject().put("type", cur.type)),
        )
        ChoiceRow(
            title = tr("Sample rate"), icon = Icons.Rounded.GraphicEq,
            options = bits(caps?.sampleRate, SAMPLE_RATES), selected = cur.sampleRate,
            onSelect = { onChange(JSONObject().put("sampleRate", it)) }, adb = codecAdb(JSONObject().put("sampleRate", cur.sampleRate)),
        )
        ChoiceRow(
            title = tr("Bits per sample"), icon = Icons.Rounded.Tune,
            options = bits(caps?.bitsPerSample, BITS), selected = cur.bitsPerSample,
            onSelect = { onChange(JSONObject().put("bitsPerSample", it)) }, adb = codecAdb(JSONObject().put("bitsPerSample", cur.bitsPerSample)),
        )
        ChoiceRow(
            title = tr("Channel mode"), icon = Icons.Rounded.Lan,
            options = bits(caps?.channelMode, CHANNELS), selected = cur.channelMode,
            onSelect = { onChange(JSONObject().put("channelMode", it)) }, adb = codecAdb(JSONObject().put("channelMode", cur.channelMode)),
        )
    }
}

private fun propIcon(p: BtProperty) = when (p) {
    BtProperty.StackLog -> Icons.Rounded.BugReport
    BtProperty.SnoopSocket -> Icons.Rounded.Lan
    BtProperty.ShowNoName -> Icons.Rounded.Bluetooth
    BtProperty.DisableAbsVol -> Icons.Rounded.GraphicEq
    BtProperty.Avrcp, BtProperty.Map -> Icons.Rounded.Tune
    BtProperty.MaxAudio -> Icons.Rounded.Audiotrack
    BtProperty.A2dpOffload, BtProperty.LeAudioOffload -> Icons.Rounded.BluetoothDisabled
    BtProperty.LeAudioAllowList, BtProperty.DualMode -> Icons.Rounded.Audiotrack
}

/** Who turned Bluetooth on or off and why, newest first. */
@Composable
internal fun BluetoothHistoryScreen(onBack: () -> Unit) {
    var entries by remember { mutableStateOf<List<BtHistoryEntry>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(reloadKey()) {
        val h = BluetoothRepository.history()
        if (h == null) failed = true else entries = h
    }
    ScreenScaffold(title = tr("Bluetooth control history"), onBack = onBack) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
        ) {
            val list = entries
            when {
                failed -> item { Hint(tr("Couldn't read the history (needs Shizuku or root)")) }
                list == null -> item { Hint(tr("Loading…")) }
                list.isEmpty() -> item { Hint(tr("No history yet")) }
                else -> itemsIndexed(list) { i, e ->
                    GroupedItem(i, list.size) {
                        val turnedOn = e.action.startsWith("Enable", ignoreCase = true)
                        NavigationRow(
                            title = if (turnedOn) tr("Turned on") else if (e.action.startsWith("Disable", true)) "Turned off" else e.action,
                            summary = listOf(e.time, e.reason.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }, e.app)
                                .filter { it.isNotBlank() }.joinToString(" · "),
                            icon = if (turnedOn) Icons.Rounded.Bluetooth else Icons.Rounded.BluetoothDisabled,
                            showChevron = false,
                        )
                    }
                }
            }
        }
    }
}

/** A codec setting through the Bluetooth helper (Base64 JSON). */
private fun codecAdb(change: JSONObject) = helperAdb(com.codrutsoft.codysettings.feature.settings.shell.BluetoothMain::class.java, null,
    "codec " + android.util.Base64.encodeToString(change.toString().toByteArray(), android.util.Base64.NO_WRAP))
