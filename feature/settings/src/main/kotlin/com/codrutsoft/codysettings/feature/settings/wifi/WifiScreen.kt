package com.codrutsoft.codysettings.feature.settings.wifi

import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.material3.CircularProgressIndicator
import com.codrutsoft.codysettings.core.ui.RefreshBox
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.FilledTonalIconButton
import com.codrutsoft.codysettings.feature.settings.rememberListPrefs
import com.codrutsoft.codysettings.feature.settings.SortButton
import com.codrutsoft.codysettings.feature.settings.ListSort
import com.codrutsoft.codysettings.feature.settings.openSystemPage
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.foundation.layout.Spacer
import android.provider.Settings
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import com.codrutsoft.codysettings.core.ui.FloatingActionBar
import com.codrutsoft.codysettings.core.ui.BarAction
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.activity.compose.BackHandler
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.codrutsoft.codysettings.core.ui.GroupedItem
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.feature.settings.QuickToggle
import com.codrutsoft.codysettings.feature.settings.ToggleRow
import com.codrutsoft.codysettings.feature.settings.rememberToggleStates
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/** How often the list is re-read while open; every [SCAN_EVERY]th time a new scan is asked for too. */
private const val REFRESH_MS = 5_000L
private const val SCAN_EVERY = 6

/**
 * Wi-Fi: on/off, add a network, the connected one on top, then nearby and saved networks
 * (collapsible; a network can be in more than one list). Tap one to open its page.
 */
@Composable
internal fun WifiScreen(onBack: () -> Unit, onOpenNetwork: (String) -> Unit, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val snapshot by WifiRepository.snapshot.collectAsState()
    val error by WifiRepository.error.collectAsState()
    val toggles by rememberToggleStates()
    val wifiOn = toggles[QuickToggle.Wifi] == true
    val scope = rememberCoroutineScope()
    val scanning by WifiRepository.scanning.collectAsState()
    var pulled by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val prefs = rememberListPrefs("wifi")
    var sort by remember { mutableStateOf(prefs.sort) }
    var filter by remember { mutableStateOf(prefs.filter) }
    var nearbyOpen by rememberSaveable { mutableStateOf(true) }
    var savedOpen by rememberSaveable { mutableStateOf(true) }
    // Saved networks picked for forgetting (long-press, or tap the icon).
    var selected by rememberSaveable { mutableStateOf(emptySet<Int>()) }
    val selecting = selected.isNotEmpty()
    var confirmForget by remember { mutableStateOf(false) }
    BackHandler(enabled = selecting) { selected = emptySet() }
    fun toggle(id: Int) {
        selected = if (id in selected) selected - id else selected + id
    }

    // Keep the lists current while the page is on screen; turning Wi-Fi on or off re-reads at once.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(wifiOn) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var round = 0
            while (true) {
                if (wifiOn && round % SCAN_EVERY == 0) WifiRepository.scan(context) else WifiRepository.refresh(context)
                round++
                delay(REFRESH_MS)
            }
        }
    }

    ScreenScaffold(
        title = if (selecting) "${selected.size} selected" else tr("Wi-Fi"),
        onBack = { if (selecting) selected = emptySet() else onBack() },
        actions = {
            // A spinner in place of the button while networks are being scanned.
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (scanning) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else IconButton(onClick = { scope.launch { WifiRepository.scan(context) } }, enabled = wifiOn) {
                    Icon(Icons.Rounded.Refresh, tr("Scan"))
                }
            }
            SortButton(sort, onSort = { sort = it; prefs.sort = it }, filter = filter, onFilter = { filter = it; prefs.filter = it })
            IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, tr("Wi-Fi settings")) }
        },
        bottomBar = {
            if (selecting) {
                FloatingActionBar(
                    listOf(
                        BarAction(tr("Forget"), Icons.Rounded.Delete) { confirmForget = true },
                        BarAction(tr("Select all"), Icons.Rounded.SelectAll) {
                            selected = snapshot?.saved.orEmpty().mapNotNull { it.saved?.id }.toSet()
                        },
                        BarAction(tr("Cancel"), Icons.Rounded.Close) { selected = emptySet() },
                    ),
                )
            }
        },
    ) { padding ->
        val snap = snapshot?.let { raw ->
            // The connected network stays first; the rest follow the chosen order. Weak ones can be hidden.
            fun order(list: List<WifiNetwork>) = when (sort) {
                ListSort.Signal -> list.sortedWith(compareByDescending<WifiNetwork> { it.connected }.thenByDescending { it.ap?.rssi ?: Int.MIN_VALUE }.thenBy { it.ssid.lowercase() })
                ListSort.Name -> list.sortedWith(compareByDescending<WifiNetwork> { it.connected }.thenBy { it.ssid.lowercase() })
            }
            raw.copy(
                nearby = order(raw.nearby.filter { it.connected || (it.ap?.rssi ?: Int.MIN_VALUE) >= filter.minRssi }),
                saved = order(raw.saved),
            )
        }
        val hidden = (snapshot?.nearby?.size ?: 0) - (snap?.nearby?.size ?: 0)
        RefreshBox(
            refreshing = pulled,
            onRefresh = {
                scope.launch {
                    pulled = true
                    if (wifiOn) WifiRepository.scan(context) else WifiRepository.refresh(context)
                    pulled = false
                }
            },
            topPadding = padding.calculateTopPadding(),
        ) {
        com.codrutsoft.codysettings.core.ui.PageColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 120.dp),
        ) {
            item(key = "switch") {
                SettingsGroup {
                    ToggleRow(QuickToggle.Wifi, wifiOn, tr("Enabled"))
                }
            }
            item(key = "add") {
                SettingsGroup {
                    NavigationRow(title = tr("Add network"), icon = Icons.Rounded.Add, showChevron = false, onClick = { adding = true })
                }
            }
            error?.let { message ->
                item(key = "error") {
                    Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 32.dp, vertical = 12.dp))
                }
            }
            if (snap == null && error == null) {
                item(key = "loading") {
                    Text(tr("Loading…"), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(32.dp))
                }
            }
            if (snap != null) {
                snap.connected?.let { net ->
                    item(key = "connected") {
                        SectionHeader(tr("Connected"))
                        SettingsGroup {
                            NetworkRow(
                                net, snap.connection, top = true, onClick = { onOpenNetwork(net.key) },
                                onSignIn = snap.connection?.takeIf { it.captive }?.netId?.let { id ->
                                    {
                                        scope.launch {
                                            val r = WifiRepository.signIn(context, id)
                                            if (!r.ok) Toast.makeText(context, tr("Couldn't open the sign-in page: %1\$s", r.message), Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
                item(key = "nearbyHeader") {
                    GroupHeader(tr("Nearby"), snap.nearby.size, nearbyOpen) { nearbyOpen = !nearbyOpen }
                }
                if (nearbyOpen) {
                    if (!wifiOn) item(key = "off") { Hint(tr("Turn on Wi-Fi to see networks nearby")) }
                    else if (snap.nearby.isEmpty()) item(key = "none") { Hint(if (hidden > 0) tr("No networks with a %1\$s signal", filter.label.lowercase()) else tr("No networks found yet")) }
                    itemsIndexed(snap.nearby, key = { _, n -> "n:" + n.key }) { i, net ->
                        GroupedItem(i, snap.nearby.size) { NetworkRow(net, snap.connection, onClick = { onOpenNetwork(net.key) }) }
                    }
                }
                item(key = "savedHeader") {
                    GroupHeader(tr("Saved"), snap.saved.size, savedOpen) { savedOpen = !savedOpen }
                }
                if (nearbyOpen && hidden > 0) item(key = "hidden") { Hint("$hidden weaker ${if (hidden == 1) "network" else "networks"} hidden (sort menu)") }
                if (savedOpen) {
                    if (snap.saved.isEmpty()) item(key = "noSaved") { Hint(tr("No saved networks")) }
                    itemsIndexed(snap.saved, key = { _, n -> "s:" + n.key + n.saved?.id }) { i, net ->
                        val id = net.saved!!.id
                        val isSelected = id in selected
                        GroupedItem(
                            i, snap.saved.size,
                            color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            NetworkRow(
                                net, snap.connection,
                                onClick = { if (selecting) toggle(id) else onOpenNetwork(net.key) },
                                selected = isSelected,
                                onSelect = { toggle(id) },
                            )
                        }
                    }
                }
            }
            item(key = "system") {
                Spacer(Modifier.size(12.dp))
                SettingsGroup {
                    NavigationRow(
                        title = tr("Android's Wi-Fi settings"),
                        summary = tr("The phone's own Wi-Fi page"),
                        icon = Icons.Rounded.Wifi,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                        onClick = { openSystemPage(context, listOf(Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS), "Wi-Fi") },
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
            title = { Text("Forget $n ${if (n == 1) "network" else "networks"}?") },
            text = { Text(tr("Their passwords and settings are removed from this phone.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmForget = false
                    val ids = selected.toList()
                    selected = emptySet()
                    scope.launch {
                        val failed = ids.count { !WifiRepository.forget(context, it).ok }
                        Toast.makeText(context, if (failed == 0) tr("Forgotten") else tr("%1\$s couldn't be forgotten", failed), Toast.LENGTH_SHORT).show()
                        WifiRepository.refresh(context)
                    }
                }) { Text(tr("Forget"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmForget = false }) { Text(tr("Cancel")) } },
        )
    }

    if (adding) {
        AddNetworkDialog(onDismiss = { adding = false }) { json, connect ->
            adding = false
            scope.launch {
                val r = WifiRepository.add(context, json.put("connect", connect))
                Toast.makeText(
                    context,
                    if (r.ok) (if (connect) tr("Connecting…") else tr("Saved")) else tr("Couldn't add it: %1\$s", r.message),
                    Toast.LENGTH_SHORT,
                ).show()
                WifiRepository.refresh(context)
            }
        }
    }
}

/**
 * One network. [top] is the Connected card: it shows the IP address.
 * With [onSelect] (saved networks), long-pressing the row or tapping the icon selects it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NetworkRow(
    net: WifiNetwork,
    connection: Connection?,
    onClick: () -> Unit,
    top: Boolean = false,
    selected: Boolean = false,
    onSelect: (() -> Unit)? = null,
    /** Shown when the network wants a web sign-in first. */
    onSignIn: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = if (net.connected) scheme.primary else scheme.onSurface
    val details = buildList {
        net.ap?.let { add(bandLabel(it.frequency)) }
        net.ap?.let { add(tr("%1\$s (%2\$s dBm)", signalLabel(it.rssi), it.rssi)) }
        add(net.security.label)
        if (net.ap == null) add(tr("Not in range"))
        if (net.saved?.autojoin == false) add(tr("Auto connect: off"))
    }.joinToString(" · ")
    ListItem(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onSelect),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            val icon = @Composable {
                if (selected) {
                    Icon(Icons.Rounded.CheckCircle, tr("Selected"), tint = scheme.primary, modifier = Modifier.size(28.dp))
                } else {
                    WifiIcon(
                        level = net.ap?.let { signalLevel(it.rssi) },
                        saved = net.saved != null,
                        locked = net.saved == null && net.security.group in 1..3,
                        color = if (net.connected) scheme.primary else scheme.onSurfaceVariant,
                        background = if (selected) scheme.secondaryContainer else scheme.surfaceContainerLow,
                    )
                }
            }
            // Same slot on every row, so icons line up whether or not they can be tapped.
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .then(if (onSelect != null) Modifier.clickable(onClickLabel = tr("Select"), onClick = onSelect) else Modifier),
                contentAlignment = Alignment.Center,
            ) { icon() }
        },
        trailingContent = onSignIn?.let { signIn ->
            {
                FilledTonalIconButton(onClick = signIn) { Icon(Icons.Rounded.Link, tr("Sign in")) }
            }
        },
        headlineContent = {
            Text(net.ssid, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis, style = if (top) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
        },
        supportingContent = {
            Column {
                if (net.connected) {
                    val ip = connection?.ip
                    Text(if (top && ip != null) tr("Connected · %1\$s", ip) else tr("Connected"), color = scheme.primary)
                    if (connection?.captive == true) Text(tr("Sign in required"), color = scheme.tertiary)
                }
                Text(details)
            }
        },
    )
}

@Composable
internal fun GroupHeader(title: String, count: Int, expanded: Boolean, onToggle: () -> Unit) {
    val angle by animateFloatAsState(if (expanded) 0f else -90f, label = "chevron")
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(start = 32.dp, end = 24.dp, top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$title · $count", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        Icon(Icons.Rounded.ExpandMore, contentDescription = if (expanded) tr("Collapse") else tr("Expand"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.rotate(angle))
    }
}

@Composable
internal fun Hint(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp))
}

private enum class AddSecurity(val label: String, val wire: String, val password: Boolean) {
    Wpa2("WPA2", "wpa2", true),
    Wpa3("WPA3", "wpa3", true),
    Open(tr("Open"), "open", false),
    Owe(tr("Enhanced open"), "owe", false),
    Wep("WEP", "wep", true),
}

/** Name, security, password, hidden; then Save or Connect. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddNetworkDialog(onDismiss: () -> Unit, onDone: (JSONObject, Boolean) -> Unit) {
    var ssid by rememberSaveable { mutableStateOf("") }
    var security by rememberSaveable { mutableStateOf(AddSecurity.Wpa2) }
    var password by rememberSaveable { mutableStateOf("") }
    var show by rememberSaveable { mutableStateOf(false) }
    var hidden by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val passwordOk = !security.password || password.length >= (if (security == AddSecurity.Wep) 5 else 8)
    val valid = ssid.isNotBlank() && ssid.toByteArray().size <= 32 && passwordOk
    fun json() = JSONObject().put("ssid", ssid).put("security", security.wire).put("hidden", hidden).apply {
        if (security.password) put("password", password)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Wifi, null) },
        title = { Text(tr("Add network")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(ssid, { ssid = it }, label = { Text(tr("Network name")) }, singleLine = true)
                ExposedDropdownMenuBox(expanded = menu, onExpandedChange = { menu = it }) {
                    OutlinedTextField(
                        value = security.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(tr("Security")) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(menu) },
                        modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        AddSecurity.entries.forEach {
                            DropdownMenuItem(text = { Text(it.label) }, onClick = {
                                security = it
                                menu = false
                            })
                        }
                    }
                }
                if (security.password) {
                    OutlinedTextField(
                        password, { password = it },
                        label = { Text(tr("Password")) },
                        singleLine = true,
                        isError = password.isNotEmpty() && !passwordOk,
                        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                        trailingIcon = {
                            IconButton(onClick = { show = !show }) {
                                Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (show) tr("Hide password") else tr("Show password"))
                            }
                        },
                    )
                }
                Row(Modifier.clickable { hidden = !hidden }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(hidden, onCheckedChange = { hidden = it })
                    Text(tr("Hidden network"))
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(enabled = valid, onClick = { onDone(json(), false) }) { Text(tr("Save")) }
                TextButton(enabled = valid, onClick = { onDone(json(), true) }) { Text(tr("Connect")) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

