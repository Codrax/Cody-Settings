package com.codrutsoft.codysettings.feature.settings.bluetooth

import com.codrutsoft.codysettings.core.ui.helperAdb

import com.codrutsoft.codysettings.core.logging.tr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Battery5Bar
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NetworkCell
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.codrutsoft.codysettings.core.shizuku.ShellResult
import com.codrutsoft.codysettings.core.ui.BarAction
import com.codrutsoft.codysettings.core.ui.FloatingActionBar
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.feature.settings.ChoiceRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Audio device types in the order Android's Settings lists them; labels for AudioManager's names. */
private val CATEGORY_LABELS = listOf(
    "HEADPHONES" to tr("Headphones"),
    "SPEAKER" to tr("Speaker"),
    "CARKIT" to tr("Car kit"),
    "HEARING_AID" to tr("Hearing aid"),
    "WATCH" to tr("Watch"),
    "RECEIVER" to tr("Receiver"),
    "OTHER" to tr("Other"),
)

/**
 * One device: what it is, its details, a switch per profile (calls, media audio…), contacts and
 * messages access, the audio device type; Connect / Disconnect, Rename, Forget, or Pair.
 */
@Composable
internal fun BluetoothDeviceScreen(address: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by BluetoothRepository.snapshot.collectAsState()
    val nearby by BluetoothRepository.nearby.collectAsState()
    val seen = nearby[address]
    var details by remember { mutableStateOf<BtDevice?>(null) }
    val device = snapshot?.bonded?.firstOrNull { it.address == address } ?: details
    var busy by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmForget by remember { mutableStateOf(false) }

    // A paired device comes with the list's refresh; any other is read on its own.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(address) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                BluetoothRepository.refresh(context)
                if (BluetoothRepository.snapshot.value?.bonded?.none { it.address == address } != false) {
                    details = BluetoothRepository.details(context, address)
                }
                delay(4_000)
            }
        }
    }

    fun act(label: String, refresh: Boolean = true, action: suspend (Context) -> ShellResult) {
        scope.launch {
            busy = true
            val r = action(context)
            if (!r.ok) Toast.makeText(context, "$label: ${r.message.ifBlank { "didn't work" }}", Toast.LENGTH_LONG).show()
            if (refresh) {
                BluetoothRepository.refresh(context)
                details = BluetoothRepository.details(context, address)
            }
            busy = false
        }
    }

    val label = device?.label ?: seen?.label ?: address
    val kind = DeviceKind.of(device?.cls?.takeIf { it != 0 } ?: seen?.cls ?: 0)
    val paired = device?.bonded == true
    val connected = device?.connected == true

    ScreenScaffold(
        title = label,
        onBack = onBack,
        compactTitle = true,
        bottomBar = {
            FloatingActionBar(
                if (paired) listOf(
                    if (connected) BarAction(tr("Disconnect"), Icons.Rounded.LinkOff, enabled = !busy) {
                        act(tr("Disconnect")) { BluetoothRepository.disconnect(it, address) }
                    } else BarAction(tr("Connect"), Icons.Rounded.Link, enabled = !busy) {
                        act(tr("Connect")) { BluetoothRepository.connect(it, address) }
                    },
                    BarAction(tr("Rename"), Icons.Rounded.Edit) { renaming = true },
                    BarAction(tr("Forget"), Icons.Rounded.Delete) { confirmForget = true },
                ) else listOf(
                    BarAction(if (device?.bond == 11) tr("Pairing…") else tr("Pair"), Icons.Rounded.Link, enabled = !busy && device?.bond != 11) {
                        act(tr("Pair")) { BluetoothRepository.pair(it, address) }
                    },
                ),
            )
        },
    ) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 120.dp),
        ) {
            item(key = "header") {
                Column(
                    Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BigDeviceIcon(kind, connected)
                    Text(label, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    Text(
                        when {
                            connected -> tr("Connected")
                            paired -> tr("Paired")
                            device?.bond == 11 -> tr("Pairing…")
                            else -> tr("Not paired")
                        },
                        color = if (connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        listOfNotNull(kind.label, device?.type?.let(::typeLabel), device?.battery?.let { "Battery $it%" }).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val profiles = device?.profiles.orEmpty().filter { it.policy >= 0 }
            if (paired && (profiles.isNotEmpty() || device.pbap != 0 || device.map != 0 || device.sim != 0)) {
                item(key = "profiles") {
                    SectionHeader(tr("Use for"))
                    SettingsGroup {
                        profiles.forEach { p ->
                            SwitchRow(
                                title = p.label,
                                summary = if (p.connected) tr("Connected") else null,
                                icon = profileIcon(p.name),
                                checked = p.allowed,
                                onCheckedChange = { on -> act(p.label) { BluetoothRepository.setPolicy(it, address, p.id, on) } }, adb = helperAdb(com.codrutsoft.codysettings.feature.settings.shell.BluetoothMain::class.java, null, "policy $address ${p.id} ${if (p.allowed) "on" else "off"}"),
                            )
                        }
                        // 0 = the device never asked for it, so there's nothing to switch.
                        if (device.pbap != 0) SwitchRow(
                            title = tr("Contacts and call history"), summary = tr("Let the device read them (e.g. a car kit)"), icon = Icons.Rounded.Contacts,
                            checked = device.pbap == 1, onCheckedChange = { on -> act(tr("Contacts")) { BluetoothRepository.setAccess(it, address, "pbap", on) } }, adb = helperAdb(com.codrutsoft.codysettings.feature.settings.shell.BluetoothMain::class.java, null, "access $address pbap ${if (device.pbap == 1) "on" else "off"}"),
                        )
                        if (device.map != 0) SwitchRow(
                            title = tr("Text messages access"), summary = tr("Let the device read and send messages"), icon = Icons.AutoMirrored.Rounded.Message,
                            checked = device.map == 1, onCheckedChange = { on -> act(tr("Messages")) { BluetoothRepository.setAccess(it, address, "map", on) } }, adb = helperAdb(com.codrutsoft.codysettings.feature.settings.shell.BluetoothMain::class.java, null, "access $address map ${if (device.map == 1) "on" else "off"}"),
                        )
                        if (device.sim != 0) SwitchRow(
                            title = tr("SIM access"), summary = tr("Let the device use this phone's SIM"), icon = Icons.Rounded.SimCard,
                            checked = device.sim == 1, onCheckedChange = { on -> act(tr("SIM access")) { BluetoothRepository.setAccess(it, address, "sim", on) } }, adb = helperAdb(com.codrutsoft.codysettings.feature.settings.shell.BluetoothMain::class.java, null, "access $address sim ${if (device.sim == 1) "on" else "off"}"),
                        )
                    }
                }
            }

            val categories = snapshot?.categories.orEmpty()
            if (paired && device.isAudio && device.category != null && !device.categoryFixed && categories.isNotEmpty()) {
                item(key = "type") {
                    SectionHeader(tr("Audio"))
                    SettingsGroup {
                        val options = listOf(categories["UNKNOWN"] to tr("Not set")) +
                            CATEGORY_LABELS.mapNotNull { (name, text) -> categories[name]?.let { it to text } }
                        ChoiceRow(
                            title = tr("Audio device type"),
                            summary = tr("Helps Android pick sound settings (e.g. spatial audio)"),
                            icon = Icons.Rounded.Speaker,
                            options = options.filter { it.first != null }.map { it.first!! to it.second },
                            selected = device.category,
                            onSelect = { c -> act(tr("Audio device type")) { BluetoothRepository.setCategory(it, address, c) } }, adb = helperAdb(com.codrutsoft.codysettings.feature.settings.shell.BluetoothMain::class.java, null, "category $address ${device.category}"),
                        )
                    }
                }
            }

            item(key = "info") {
                SectionHeader(tr("Details"))
                SettingsGroup {
                    InfoRow(tr("Address"), address, Icons.Rounded.Fingerprint, context)
                    device?.name?.takeIf { it != device.label }?.let { InfoRow(tr("Name it reports"), it, Icons.Rounded.Bluetooth, context) }
                    device?.type?.let { InfoRow(tr("Bluetooth type"), typeLabel(it), Icons.Rounded.SettingsInputAntenna, context) }
                    val cls = device?.cls?.takeIf { it != 0 } ?: seen?.cls?.takeIf { it != 0 }
                    cls?.let { InfoRow(tr("Device class"), "${kind.label} (0x%06X)".format(it), Icons.Rounded.Category, context) }
                    device?.battery?.let { InfoRow(tr("Battery"), "$it%", Icons.Rounded.Battery5Bar, context) }
                    seen?.rssi?.let { InfoRow(tr("Signal"), tr("%1\$s dBm", it), Icons.Rounded.NetworkCell, context) }
                    device?.metadata.orEmpty().forEach { (key, value) ->
                        InfoRow(metadataLabel(key), value, Icons.Rounded.Info, context)
                    }
                    device?.bondingApp?.let { InfoRow(tr("Paired by"), it, Icons.Rounded.Apps, context) }
                    val uuids = device?.uuids.orEmpty()
                    if (uuids.isNotEmpty()) {
                        InfoRow(tr("Services (%1\$s)", uuids.size), uuids.joinToString("\n") { serviceName(it) }, Icons.Rounded.Memory, context)
                    }
                }
            }
        }
    }

    if (renaming) {
        var name by remember { mutableStateOf(device?.label.orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(tr("Rename")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text(tr("Name")) }, singleLine = true)
                    Text(tr("Only on this phone; the device keeps its own name."), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    renaming = false
                    act(tr("Rename")) { BluetoothRepository.rename(it, address, name.trim()) }
                }) { Text(tr("Rename")) }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text(tr("Cancel")) } },
        )
    }

    if (confirmForget) {
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            title = { Text(tr("Forget %1\$s?", label)) },
            text = { Text(tr("It's unpaired and has to be paired again to connect.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmForget = false
                    scope.launch {
                        val r = BluetoothRepository.unpair(context, address)
                        Toast.makeText(context, if (r.ok) tr("Forgotten") else tr("Couldn't forget it: %1\$s", r.message), Toast.LENGTH_SHORT).show()
                        BluetoothRepository.refresh(context)
                        if (r.ok) onBack()
                    }
                }) { Text(tr("Forget"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmForget = false }) { Text(tr("Cancel")) } },
        )
    }
}

/** Tap to copy. */
@Composable
private fun InfoRow(title: String, value: String, icon: ImageVector, context: Context) {
    NavigationRow(
        title = title,
        summary = value,
        icon = icon,
        showChevron = false,
        onClick = {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(title, value))
            Toast.makeText(context, tr("Copied"), Toast.LENGTH_SHORT).show()
        },
    )
}

private fun typeLabel(type: Int) = when (type) {
    1 -> tr("Classic")
    2 -> tr("Low Energy")
    3 -> tr("Classic + Low Energy")
    else -> tr("Unknown")
}

private fun profileIcon(name: String): ImageVector = when (name) {
    "HEADSET" -> Icons.Rounded.Call
    "A2DP", "LE_AUDIO" -> Icons.Rounded.MusicNote
    "HEARING_AID" -> Icons.Rounded.Hearing
    "HID_HOST" -> Icons.Rounded.Keyboard
    "PAN" -> Icons.Rounded.Lan
    "MAP" -> Icons.AutoMirrored.Rounded.Message
    else -> Icons.Rounded.Bluetooth
}

/** "MANUFACTURER_NAME" → "Manufacturer name". */
private fun metadataLabel(key: String) = key.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

/** Common services by their standard 16-bit numbers (Bluetooth SIG assigned numbers). */
private val SERVICES = mapOf(
    "1101" to tr("Serial port"), "1105" to tr("Object push"), "1108" to tr("Headset"), "110a" to tr("Audio source"), "110b" to tr("Audio sink"),
    "110c" to tr("Remote control target"), "110e" to tr("Remote control"), "110f" to tr("Remote control controller"), "1112" to tr("Headset audio gateway"),
    "1115" to tr("Network access (PANU)"), "1116" to tr("Network access point"), "111e" to tr("Hands-free"), "111f" to tr("Hands-free audio gateway"),
    "1124" to tr("Input device (HID)"), "112d" to tr("SIM access"), "112f" to tr("Phonebook access"), "1132" to tr("Message access"),
    "1200" to tr("Device ID"), "1800" to tr("Generic access"), "1801" to tr("Generic attribute"), "180a" to tr("Device information"),
    "180f" to tr("Battery"), "1812" to tr("Input device (HID over GATT)"), "184e" to tr("Audio stream control"), "184f" to tr("Broadcast audio scan"),
    "1850" to tr("Published audio capabilities"), "1854" to tr("Hearing access"),
)

private fun serviceName(uuid: String): String {
    val short = uuid.lowercase().takeIf { it.endsWith("-0000-1000-8000-00805f9b34fb") }?.substring(4, 8)
    return SERVICES[short]?.let { "$it ($short)" } ?: uuid
}
