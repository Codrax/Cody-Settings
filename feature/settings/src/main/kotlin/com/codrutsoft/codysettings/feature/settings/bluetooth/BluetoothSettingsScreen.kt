package com.codrutsoft.codysettings.feature.settings.bluetooth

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
private val SAMPLE_RATES = listOf(1 to "44.1 kHz", 2 to "48 kHz", 4 to "88.2 kHz", 8 to "96 kHz", 16 to "176.4 kHz", 32 to "192 kHz")
private val BITS = listOf(1 to "16 bit", 2 to "24 bit", 4 to "32 bit")
private val CHANNELS = listOf(1 to "Mono", 2 to "Stereo")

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

    ScreenScaffold(title = "Bluetooth settings", onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
        ) {
            item(key = "general") {
                val snap = snapshot
                SettingsGroup {
                    NavigationRow(
                        title = "Phone name",
                        summary = snap?.name ?: "…",
                        icon = Icons.Rounded.Edit,
                        showChevron = false,
                        enabled = snap?.name != null,
                        onClick = { renaming = true },
                    )
                    snap?.autoOn?.let { on ->
                        SwitchRow(
                            title = "Turn on automatically",
                            summary = "Bluetooth turns back on the next day after you turn it off",
                            icon = Icons.Rounded.PowerSettingsNew,
                            checked = on,
                            onCheckedChange = { v -> change("Turn on automatically") { BluetoothRepository.setAutoOn(it, v) } },
                        )
                    }
                    NavigationRow(
                        title = "Bluetooth control history",
                        summary = "Which apps turned Bluetooth on or off",
                        icon = Icons.Rounded.History,
                        onClick = onOpenHistory,
                    )
                    NavigationRow(
                        title = if (restarting) "Restarting Bluetooth…" else "Restart Bluetooth",
                        summary = "Turns it off and on again; devices reconnect after",
                        icon = Icons.Rounded.RestartAlt,
                        showChevron = false,
                        enabled = !restarting,
                        trailing = if (restarting) { { CircularProgressIndicator(Modifier.padding(4.dp), strokeWidth = 2.dp) } } else null,
                        onClick = {
                            scope.launch {
                                restarting = true
                                val r = BluetoothRepository.restart()
                                restarting = false
                                Toast.makeText(context, if (r.ok) "Bluetooth restarted" else "Couldn't restart: ${r.message}", Toast.LENGTH_SHORT).show()
                                BluetoothRepository.refresh(context)
                            }
                        },
                    )
                }
            }

            item(key = "advancedHeader") { SectionHeader("Advanced", loading = props == null) }
            val values = props
            if (values != null) {
                item(key = "advanced") {
                    // persist.bluetooth.* can only be written by root (or Settings); say so up front.
                    val rootNote = if (ShizukuShell.usesSu) "" else " · needs root"
                    SettingsGroup {
                        val snap = snapshot
                        if (snap?.snoop != null && snap.snoopModes.isNotEmpty()) {
                            val labels = mapOf("DISABLED" to "Disabled", "FILTERED" to "Enabled, filtered", "FULL" to "Enabled")
                            ChoiceRow(
                                title = "Bluetooth HCI snoop log",
                                summary = "Records Bluetooth traffic into bug reports; restart Bluetooth to apply",
                                icon = Icons.Rounded.BugReport,
                                options = snap.snoopModes.entries.sortedBy { it.value }.map { it.value to (labels[it.key] ?: it.key) },
                                selected = snap.snoop,
                                onSelect = { m -> change("HCI snoop log", "Restart Bluetooth to apply") { BluetoothRepository.setSnoop(it, m) } },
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
                                    onCheckedChange = { on -> change(p.title, "Restart Bluetooth to apply") { BtProperty.write(p, on.toString()) } },
                                )
                            } else {
                                ChoiceRow(
                                    title = p.title,
                                    summary = p.summary + note,
                                    icon = propIcon(p),
                                    options = choices,
                                    selected = current,
                                    enabled = writable,
                                    onSelect = { v -> change(p.title, "Restart Bluetooth to apply") { BtProperty.write(p, v) } },
                                )
                            }
                        }
                        NavigationRow(
                            title = "Developer options",
                            summary = "Android's own page for these settings",
                            icon = Icons.Rounded.DeveloperMode,
                            trailing = { androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                            onClick = { openSystemPage(context, listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), "Developer options") },
                        )
                    }
                }
            }

            snapshot?.codec?.let { codec -> item(key = "codec") { CodecGroup(codec) { j -> change("Audio codec") { BluetoothRepository.setCodec(it, j) } } } }
        }
    }

    if (renaming) {
        var name by remember { mutableStateOf(snapshot?.name.orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Phone name") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, singleLine = true)
                    Text("Other devices see this name when they look for Bluetooth devices.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    renaming = false
                    change("Phone name") { BluetoothRepository.setPhoneName(it, name.trim()) }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }
}

/** Codec, sample rate, bits per sample and channel mode of the device playing audio now. */
@Composable
private fun CodecGroup(codec: CodecState, onChange: (JSONObject) -> Unit) {
    val cur = codec.current
    val caps = codec.selectable.firstOrNull { it.type == cur.type }
    fun bits(mask: Int?, all: List<Pair<Int, String>>) = all.filter { mask == null || (mask and it.first) != 0 || it.first == 0 }
    SectionHeader("Audio codec · experimental")
    SettingsGroup {
        ChoiceRow(
            title = "Codec",
            summary = "For ${codec.device}",
            icon = Icons.Rounded.Audiotrack,
            options = codec.selectable.map { it.type to it.name }.ifEmpty { listOf(cur.type to cur.name) },
            selected = cur.type,
            onSelect = { onChange(JSONObject().put("type", it)) },
        )
        ChoiceRow(
            title = "Sample rate", icon = Icons.Rounded.GraphicEq,
            options = bits(caps?.sampleRate, SAMPLE_RATES), selected = cur.sampleRate,
            onSelect = { onChange(JSONObject().put("sampleRate", it)) },
        )
        ChoiceRow(
            title = "Bits per sample", icon = Icons.Rounded.Tune,
            options = bits(caps?.bitsPerSample, BITS), selected = cur.bitsPerSample,
            onSelect = { onChange(JSONObject().put("bitsPerSample", it)) },
        )
        ChoiceRow(
            title = "Channel mode", icon = Icons.Rounded.Lan,
            options = bits(caps?.channelMode, CHANNELS), selected = cur.channelMode,
            onSelect = { onChange(JSONObject().put("channelMode", it)) },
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
    ScreenScaffold(title = "Bluetooth control history", onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
        ) {
            val list = entries
            when {
                failed -> item { Hint("Couldn't read the history (needs Shizuku or root)") }
                list == null -> item { Hint("Loading…") }
                list.isEmpty() -> item { Hint("No history yet") }
                else -> itemsIndexed(list) { i, e ->
                    GroupedItem(i, list.size) {
                        val turnedOn = e.action.startsWith("Enable", ignoreCase = true)
                        NavigationRow(
                            title = if (turnedOn) "Turned on" else if (e.action.startsWith("Disable", true)) "Turned off" else e.action,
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
