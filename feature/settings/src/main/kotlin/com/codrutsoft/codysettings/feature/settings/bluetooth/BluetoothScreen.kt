package com.codrutsoft.codysettings.feature.settings.bluetooth

import com.codrutsoft.codysettings.core.ui.PageColumn
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.ui.loadFailed
import com.codrutsoft.codysettings.core.ui.ListLoading
import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.material.icons.rounded.Share
import com.codrutsoft.codysettings.core.ui.RefreshBox
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.codrutsoft.codysettings.core.ui.BarAction
import com.codrutsoft.codysettings.core.ui.FloatingActionBar
import com.codrutsoft.codysettings.core.ui.GroupedItem
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.feature.settings.ListSort
import com.codrutsoft.codysettings.feature.settings.QuickToggle
import com.codrutsoft.codysettings.feature.settings.SortButton
import com.codrutsoft.codysettings.feature.settings.ToggleRow
import com.codrutsoft.codysettings.feature.settings.openSystemPage
import com.codrutsoft.codysettings.feature.settings.rememberListPrefs
import com.codrutsoft.codysettings.feature.settings.rememberToggleStates
import com.codrutsoft.codysettings.feature.settings.wifi.GroupHeader
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val REFRESH_MS = 5_000L
private const val DISCOVERY_EVERY_MS = 15_000L

/** One row of the list: a paired device, one only seen nearby, or both. */
private data class BtRow(val address: String, val paired: BtDevice?, val seen: NearbyDevice?) {
    val label get() = paired?.label ?: seen?.label ?: address
    val connected get() = paired?.connected == true
    val kind get() = DeviceKind.of(paired?.cls?.takeIf { it != 0 } ?: seen?.cls ?: 0)
}

/**
 * Bluetooth: on/off, connected devices on top, then nearby and paired devices (collapsible; a
 * device can be in both). Tap one to open its page; paired ones can be selected to forget them.
 */
@Composable
internal fun BluetoothScreen(onBack: () -> Unit, onOpenDevice: (String) -> Unit, onOpenSettings: () -> Unit, onOpenTethering: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by BluetoothRepository.snapshot.collectAsState()
    val error by BluetoothRepository.error.collectAsState()
    val nearbyMap by BluetoothRepository.nearby.collectAsState()
    val discovering by BluetoothRepository.discovering.collectAsState()
    val toggles by rememberToggleStates()
    val on = toggles[QuickToggle.Bluetooth] == true
    val prefs = rememberListPrefs("bluetooth")
    var sort by remember { mutableStateOf(prefs.sort) }
    var nearbyOpen by rememberSaveable { mutableStateOf(true) }
    var pairedOpen by rememberSaveable { mutableStateOf(true) }
    var selected by rememberSaveable { mutableStateOf(emptySet<String>()) }
    val selecting = selected.isNotEmpty()
    var confirmForget by remember { mutableStateOf(false) }
    var pulled by remember { mutableStateOf(false) }
    BackHandler(enabled = selecting) { selected = emptySet() }
    fun toggle(a: String) {
        selected = if (a in selected) selected - a else selected + a
    }

    // Paired devices and their state every few seconds; a new scan for nearby ones now and then.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(on) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            launch {
                while (true) {
                    BluetoothRepository.refresh(context)
                    delay(REFRESH_MS)
                }
            }
            if (on) {
                while (true) {
                    BluetoothRepository.startDiscovery(context)
                    delay(DISCOVERY_EVERY_MS)
                }
            } else {
                BluetoothRepository.clearNearby()
            }
        }
    }
    DisposableEffect(Unit) { onDispose { BluetoothRepository.stopDiscovery(context) } }

    val snap = snapshot
    val paired = snap?.bonded.orEmpty()
    val pairedBy = paired.associateBy { it.address }
    fun order(rows: List<BtRow>) = when (sort) {
        ListSort.Name -> rows.sortedBy { it.label.lowercase() }
        ListSort.Signal -> rows.sortedWith(compareByDescending<BtRow> { it.seen?.rssi ?: Int.MIN_VALUE }.thenBy { it.label.lowercase() })
    }
    val connectedRows = paired.filter { it.connected }.map { BtRow(it.address, it, nearbyMap[it.address]) }
    val nearbyRows = order(nearbyMap.values.map { BtRow(it.address, pairedBy[it.address], it) })
    val pairedRows = order(paired.map { BtRow(it.address, it, nearbyMap[it.address]) })

    ScreenScaffold(
        title = if (selecting) tr("%1\$s selected", selected.size) else tr("Bluetooth"),
        onBack = { if (selecting) selected = emptySet() else onBack() },
        actions = {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (discovering) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else IconButton(onClick = { scope.launch { BluetoothRepository.startDiscovery(context) } }, enabled = on) {
                    Icon(Icons.Rounded.Refresh, tr("Scan"))
                }
            }
            SortButton(sort, onSort = { sort = it; prefs.sort = it })
            IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, tr("Bluetooth settings")) }
        },
        bottomBar = {
            if (selecting) {
                FloatingActionBar(
                    listOf(
                        BarAction(tr("Forget"), Icons.Rounded.Delete) { confirmForget = true },
                        BarAction(tr("Disconnect"), Icons.Rounded.LinkOff, enabled = selected.any { pairedBy[it]?.connected == true }) {
                            val list = selected.filter { pairedBy[it]?.connected == true }
                            selected = emptySet()
                            scope.launch {
                                list.forEach { BluetoothRepository.disconnect(context, it) }
                                BluetoothRepository.refresh(context)
                            }
                        },
                        BarAction(tr("Select all"), Icons.Rounded.SelectAll) { selected = paired.map { it.address }.toSet() },
                        BarAction(tr("Cancel"), Icons.Rounded.Close) { selected = emptySet() },
                    ),
                )
            }
        },
    ) { padding ->
        RefreshBox(
            refreshing = pulled,
            onRefresh = {
                scope.launch {
                    pulled = true
                    BluetoothRepository.refresh(context)
                    if (on) BluetoothRepository.startDiscovery(context)
                    pulled = false
                }
            },
            topPadding = padding.calculateTopPadding(),
        ) {
        PageColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 120.dp),
        ) {
            item(key = "switch") { SettingsGroup { ToggleRow(QuickToggle.Bluetooth, on, tr("Enabled")) } }
            error?.let { loadFailed(it) }
            val loading = snap == null && error == null
            if (connectedRows.isNotEmpty()) {
                item(key = "connected") {
                    SectionHeader(tr("Connected"))
                    SettingsGroup {
                        connectedRows.forEach { row -> DeviceRow(row, onClick = { onOpenDevice(row.address) }) }
                    }
                }
            }
            item(key = "nearbyHeader") { GroupHeader(tr("Nearby"), nearbyRows.size, nearbyOpen) { nearbyOpen = !nearbyOpen } }
            if (nearbyOpen) {
                if (!on) item(key = "off") { Hint(tr("Turn on Bluetooth to see devices nearby")) }
                else if (loading || (nearbyRows.isEmpty() && discovering)) item(key = "nearbyLoading") { ListLoading(if (loading) tr("Loading…") else tr("Looking for devices…")) }
                else if (nearbyRows.isEmpty()) item(key = "none") { Hint(tr("No devices found yet")) }
                itemsIndexed(nearbyRows, key = { _, r -> "n:" + r.address }) { i, row ->
                    GroupedItem(i, nearbyRows.size) { DeviceRow(row, onClick = { onOpenDevice(row.address) }) }
                }
            }
            item(key = "pairedHeader") { GroupHeader(tr("Paired"), pairedRows.size, pairedOpen) { pairedOpen = !pairedOpen } }
            if (pairedOpen) {
                if (loading) item(key = "pairedLoading") { ListLoading() }
                else if (snap != null && pairedRows.isEmpty()) item(key = "noPaired") { Hint(if (on || snap.on) tr("No paired devices") else tr("Turn on Bluetooth to see paired devices")) }
                itemsIndexed(pairedRows, key = { _, r -> "p:" + r.address }) { i, row ->
                    val isSelected = row.address in selected
                    GroupedItem(
                        i, pairedRows.size,
                        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        DeviceRow(
                            row,
                            onClick = { if (selecting) toggle(row.address) else onOpenDevice(row.address) },
                            selected = isSelected,
                            onSelect = { toggle(row.address) },
                        )
                    }
                }
            }
            item(key = "system") {
                Spacer(Modifier.size(12.dp))
                SettingsGroup {
                    NavigationRow(
                        title = tr("Bluetooth tethering"),
                        summary = tr("Share this phone's internet over Bluetooth"),
                        icon = Icons.Rounded.Share,
                        onClick = onOpenTethering,
                    )
                }
                Spacer(Modifier.size(12.dp))
                SettingsGroup {
                    NavigationRow(
                        title = tr("Android's Bluetooth settings"),
                        summary = tr("The phone's own Bluetooth page"),
                        icon = Icons.Rounded.Bluetooth,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                        onClick = { openSystemPage(context, listOf(Settings.ACTION_BLUETOOTH_SETTINGS), "Bluetooth") },
                    )
                }
            }
        }
        }
    }

    if (confirmForget) {
        val n = selected.size
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            title = { Text("Forget $n ${if (n == 1) "device" else "devices"}?") },
            text = { Text(tr("They are unpaired and have to be paired again to connect.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmForget = false
                    val list = selected.toList()
                    selected = emptySet()
                    scope.launch {
                        val failed = list.count { !BluetoothRepository.unpair(context, it).ok }
                        Toast.makeText(context, if (failed == 0) tr("Forgotten") else tr("%1\$s couldn't be forgotten", failed), Toast.LENGTH_SHORT).show()
                        BluetoothRepository.refresh(context)
                    }
                }) { Text(tr("Forget"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmForget = false }) { Text(tr("Cancel")) } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DeviceRow(row: BtRow, onClick: () -> Unit, selected: Boolean = false, onSelect: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    val accent = if (row.connected) scheme.primary else scheme.onSurface
    val details = buildList {
        add(row.kind.label)
        row.paired?.battery?.let { add("Battery $it%") }
        row.seen?.rssi?.let { add(tr("%1\$s dBm", it)) }
        if (row.paired != null && row.seen == null && !row.connected) add(tr("Not in range"))
    }.joinToString(" · ")
    ListItem(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onSelect),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .then(if (onSelect != null) Modifier.clickable(onClickLabel = tr("Select"), onClick = onSelect) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Icon(Icons.Rounded.CheckCircle, tr("Selected"), tint = scheme.primary, modifier = Modifier.size(28.dp))
                else Icon(row.kind.icon, null, tint = if (row.connected) scheme.primary else scheme.onSurfaceVariant, modifier = Modifier.size(26.dp))
            }
        },
        headlineContent = { Text(row.label, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Column {
                when {
                    row.connected -> Text(tr("Connected"), color = scheme.primary)
                    row.paired != null -> Text(tr("Paired"))
                }
                Text(details)
            }
        },
    )
}

internal val DeviceKind.icon: ImageVector
    get() = when (this) {
        DeviceKind.Headphones -> Icons.Rounded.Headphones
        DeviceKind.Headset -> Icons.Rounded.HeadsetMic
        DeviceKind.Speaker, DeviceKind.Audio -> Icons.Rounded.Speaker
        DeviceKind.Car -> Icons.Rounded.DirectionsCar
        DeviceKind.Phone -> Icons.Rounded.Smartphone
        DeviceKind.Computer -> Icons.Rounded.Computer
        DeviceKind.Watch -> Icons.Rounded.Watch
        DeviceKind.Keyboard -> Icons.Rounded.Keyboard
        DeviceKind.Mouse -> Icons.Rounded.Mouse
        DeviceKind.Gamepad -> Icons.Rounded.SportsEsports
        DeviceKind.Health -> Icons.Rounded.MonitorHeart
        DeviceKind.Imaging -> Icons.Rounded.Print
        DeviceKind.Other -> Icons.Rounded.Bluetooth
    }

/** The device's icon in a tinted circle (device page header). */
@Composable
internal fun BigDeviceIcon(kind: DeviceKind, connected: Boolean, size: Dp = 96.dp) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.size(size).clip(CircleShape).background(if (connected) scheme.primaryContainer else scheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            kind.icon,
            null,
            tint = if (connected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}
