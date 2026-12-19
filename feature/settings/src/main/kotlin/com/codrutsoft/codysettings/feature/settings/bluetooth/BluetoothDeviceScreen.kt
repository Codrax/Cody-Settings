package com.codrutsoft.codysettings.feature.settings.bluetooth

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
    "HEADPHONES" to "Headphones",
    "SPEAKER" to "Speaker",
    "CARKIT" to "Car kit",
    "HEARING_AID" to "Hearing aid",
    "WATCH" to "Watch",
    "RECEIVER" to "Receiver",
    "OTHER" to "Other",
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
                    if (connected) BarAction("Disconnect", Icons.Rounded.LinkOff, enabled = !busy) {
                        act("Disconnect") { BluetoothRepository.disconnect(it, address) }
                    } else BarAction("Connect", Icons.Rounded.Link, enabled = !busy) {
                        act("Connect") { BluetoothRepository.connect(it, address) }
                    },
                    BarAction("Rename", Icons.Rounded.Edit) { renaming = true },
                    BarAction("Forget", Icons.Rounded.Delete) { confirmForget = true },
                ) else listOf(
                    BarAction(if (device?.bond == 11) "Pairing…" else "Pair", Icons.Rounded.Link, enabled = !busy && device?.bond != 11) {
                        act("Pair") { BluetoothRepository.pair(it, address) }
                    },
                ),
            )
        },
    ) { padding ->
        LazyColumn(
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
                            connected -> "Connected"
                            paired -> "Paired"
                            device?.bond == 11 -> "Pairing…"
                            else -> "Not paired"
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
                    SectionHeader("Use for")
                    SettingsGroup {
                        profiles.forEach { p ->
                            SwitchRow(
                                title = p.label,
                                summary = if (p.connected) "Connected" else null,
                                icon = profileIcon(p.name),
                                checked = p.allowed,
                                onCheckedChange = { on -> act(p.label) { BluetoothRepository.setPolicy(it, address, p.id, on) } },
                            )
                        }
                        // 0 = the device never asked for it, so there's nothing to switch.
                        if (device.pbap != 0) SwitchRow(
                            title = "Contacts and call history", summary = "Let the device read them (e.g. a car kit)", icon = Icons.Rounded.Contacts,
                            checked = device.pbap == 1, onCheckedChange = { on -> act("Contacts") { BluetoothRepository.setAccess(it, address, "pbap", on) } },
                        )
                        if (device.map != 0) SwitchRow(
                            title = "Text messages access", summary = "Let the device read and send messages", icon = Icons.AutoMirrored.Rounded.Message,
                            checked = device.map == 1, onCheckedChange = { on -> act("Messages") { BluetoothRepository.setAccess(it, address, "map", on) } },
                        )
                        if (device.sim != 0) SwitchRow(
                            title = "SIM access", summary = "Let the device use this phone's SIM", icon = Icons.Rounded.SimCard,
                            checked = device.sim == 1, onCheckedChange = { on -> act("SIM access") { BluetoothRepository.setAccess(it, address, "sim", on) } },
                        )
                    }
                }
            }

            val categories = snapshot?.categories.orEmpty()
            if (paired && device.isAudio && device.category != null && !device.categoryFixed && categories.isNotEmpty()) {
                item(key = "type") {
                    SectionHeader("Audio")
                    SettingsGroup {
                        val options = listOf(categories["UNKNOWN"] to "Not set") +
                            CATEGORY_LABELS.mapNotNull { (name, text) -> categories[name]?.let { it to text } }
                        ChoiceRow(
                            title = "Audio device type",
                            summary = "Helps Android pick sound settings (e.g. spatial audio)",
                            icon = Icons.Rounded.Speaker,
                            options = options.filter { it.first != null }.map { it.first!! to it.second },
                            selected = device.category,
                            onSelect = { c -> act("Audio device type") { BluetoothRepository.setCategory(it, address, c) } },
                        )
                    }
                }
            }

            item(key = "info") {
                SectionHeader("Details")
                SettingsGroup {
                    InfoRow("Address", address, Icons.Rounded.Fingerprint, context)
                    device?.name?.takeIf { it != device.label }?.let { InfoRow("Name it reports", it, Icons.Rounded.Bluetooth, context) }
                    device?.type?.let { InfoRow("Bluetooth type", typeLabel(it), Icons.Rounded.SettingsInputAntenna, context) }
                    val cls = device?.cls?.takeIf { it != 0 } ?: seen?.cls?.takeIf { it != 0 }
                    cls?.let { InfoRow("Device class", "${kind.label} (0x%06X)".format(it), Icons.Rounded.Category, context) }
                    device?.battery?.let { InfoRow("Battery", "$it%", Icons.Rounded.Battery5Bar, context) }
                    seen?.rssi?.let { InfoRow("Signal", "$it dBm", Icons.Rounded.NetworkCell, context) }
                    device?.metadata.orEmpty().forEach { (key, value) ->
                        InfoRow(metadataLabel(key), value, Icons.Rounded.Info, context)
                    }
                    device?.bondingApp?.let { InfoRow("Paired by", it, Icons.Rounded.Apps, context) }
                    val uuids = device?.uuids.orEmpty()
                    if (uuids.isNotEmpty()) {
                        InfoRow("Services (${uuids.size})", uuids.joinToString("\n") { serviceName(it) }, Icons.Rounded.Memory, context)
                    }
                }
            }
        }
    }

    if (renaming) {
        var name by remember { mutableStateOf(device?.label.orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    Text("Only on this phone; the device keeps its own name.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    renaming = false
                    act("Rename") { BluetoothRepository.rename(it, address, name.trim()) }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }

    if (confirmForget) {
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            title = { Text("Forget $label?") },
            text = { Text("It's unpaired and has to be paired again to connect.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmForget = false
                    scope.launch {
                        val r = BluetoothRepository.unpair(context, address)
                        Toast.makeText(context, if (r.ok) "Forgotten" else "Couldn't forget it: ${r.message}", Toast.LENGTH_SHORT).show()
                        BluetoothRepository.refresh(context)
                        if (r.ok) onBack()
                    }
                }) { Text("Forget", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmForget = false }) { Text("Cancel") } },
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
            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
        },
    )
}

private fun typeLabel(type: Int) = when (type) {
    1 -> "Classic"
    2 -> "Low Energy"
    3 -> "Classic + Low Energy"
    else -> "Unknown"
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
    "1101" to "Serial port", "1105" to "Object push", "1108" to "Headset", "110a" to "Audio source", "110b" to "Audio sink",
    "110c" to "Remote control target", "110e" to "Remote control", "110f" to "Remote control controller", "1112" to "Headset audio gateway",
    "1115" to "Network access (PANU)", "1116" to "Network access point", "111e" to "Hands-free", "111f" to "Hands-free audio gateway",
    "1124" to "Input device (HID)", "112d" to "SIM access", "112f" to "Phonebook access", "1132" to "Message access",
    "1200" to "Device ID", "1800" to "Generic access", "1801" to "Generic attribute", "180a" to "Device information",
    "180f" to "Battery", "1812" to "Input device (HID over GATT)", "184e" to "Audio stream control", "184f" to "Broadcast audio scan",
    "1850" to "Published audio capabilities", "1854" to "Hearing access",
)

private fun serviceName(uuid: String): String {
    val short = uuid.lowercase().takeIf { it.endsWith("-0000-1000-8000-00805f9b34fb") }?.substring(4, 8)
    return SERVICES[short]?.let { "$it ($short)" } ?: uuid
}
