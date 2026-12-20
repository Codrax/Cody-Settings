package com.codrutsoft.codysettings.feature.settings.wifi

import java.util.Date
import java.text.DateFormat
import androidx.compose.ui.graphics.vector.ImageVector
import com.codrutsoft.codysettings.core.ui.PageColumn
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.NetworkWifi
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.ui.BarAction
import com.codrutsoft.codysettings.core.ui.FloatingActionBar
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.core.ui.TonalIcon
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal val IPV4 = Regex("^((25[0-5]|2[0-4]\\d|1?\\d?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1?\\d?\\d)$")
internal fun isIp(s: String) = IPV4.matches(s.trim())

private val METERED = listOf(0 to tr("Automatic"), 1 to tr("Metered"), 2 to tr("Not metered"))

/**
 * One network: what it is, its password, and (when saved) its settings. Changes are kept on the page
 * until Save; Cancel leaves without saving, Forget removes the network.
 */
@Composable
internal fun WifiNetworkScreen(key: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by WifiRepository.snapshot.collectAsState()
    val net = snapshot?.find(key)
    if (net == null) {
        ScreenScaffold(title = tr("Network"), onBack = onBack, compactTitle = true) { padding ->
            Text(
                if (snapshot == null) tr("Loading…") else tr("This network isn't around any more."),
                modifier = Modifier.padding(padding).padding(32.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val saved = net.saved
    val conn = snapshot?.connection?.takeIf { net.connected }
    val sid = saved?.id

    // What the page starts from. With DHCP the fields show what the network handed out.
    val ip0 = saved?.ip?.takeIf { it.static } ?: IpSettings(
        static = false,
        address = conn?.ip.orEmpty(),
        prefix = conn?.prefix?.toString().orEmpty(),
        gateway = conn?.gateway.orEmpty(),
        dns1 = conn?.dns?.getOrNull(0).orEmpty(),
        dns2 = conn?.dns?.getOrNull(1).orEmpty(),
    )
    val proxy0 = saved?.proxy ?: ProxySettings(ProxyMode.None, "", "", "", "")

    var autojoin by rememberSaveable(sid) { mutableStateOf(saved?.autojoin ?: true) }
    var metered by rememberSaveable(sid) { mutableStateOf(saved?.metered ?: 0) }
    var randomMac by rememberSaveable(sid) { mutableStateOf((saved?.macRandom ?: 1) != 0) }
    var sendName by rememberSaveable(sid) { mutableStateOf(saved?.sendHostname ?: true) }
    var ipStatic by rememberSaveable(sid) { mutableStateOf(saved?.ip?.static == true) }
    var address by rememberSaveable(sid) { mutableStateOf(ip0.address) }
    var prefix by rememberSaveable(sid) { mutableStateOf(ip0.prefix.ifEmpty { "24" }) }
    var gateway by rememberSaveable(sid) { mutableStateOf(ip0.gateway) }
    var dns1 by rememberSaveable(sid) { mutableStateOf(ip0.dns1) }
    var dns2 by rememberSaveable(sid) { mutableStateOf(ip0.dns2) }
    var proxyMode by rememberSaveable(sid) { mutableStateOf(proxy0.mode) }
    var host by rememberSaveable(sid) { mutableStateOf(proxy0.host) }
    var port by rememberSaveable(sid) { mutableStateOf(proxy0.port) }
    var exclusion by rememberSaveable(sid) { mutableStateOf(proxy0.exclusion) }
    var pac by rememberSaveable(sid) { mutableStateOf(proxy0.pac) }
    var newPassword by rememberSaveable(key) { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var confirmForget by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val ipChanged = saved != null && (ipStatic != saved.ip.static ||
        ipStatic && (address != saved.ip.address || prefix != saved.ip.prefix || gateway != saved.ip.gateway || dns1 != saved.ip.dns1 || dns2 != saved.ip.dns2))
    val proxyChanged = saved != null && (proxyMode != saved.proxy.mode ||
        proxyMode == ProxyMode.Manual && (host != saved.proxy.host || port != saved.proxy.port || exclusion != saved.proxy.exclusion) ||
        proxyMode == ProxyMode.Pac && pac != saved.proxy.pac)
    val changed = saved != null && (autojoin != saved.autojoin || metered != saved.metered ||
        randomMac != (saved.macRandom != 0) || (saved.sendHostname != null && sendName != saved.sendHostname) || ipChanged || proxyChanged)

    val ipValid = !ipStatic || (isIp(address) && prefix.toIntOrNull() in 0..32 &&
        (gateway.isBlank() || isIp(gateway)) && (dns1.isBlank() || isIp(dns1)) && (dns2.isBlank() || isIp(dns2)))
    val proxyValid = when (proxyMode) {
        ProxyMode.None -> true
        ProxyMode.Manual -> host.isNotBlank() && port.toIntOrNull() in 1..65535
        ProxyMode.Pac -> pac.isNotBlank()
    }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    fun act(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                block()
            } finally {
                busy = false
            }
        }
    }

    fun save() = act {
        val s = saved ?: return@act
        val changes = JSONObject().put("id", s.id)
        if (autojoin != s.autojoin) changes.put("autojoin", autojoin)
        if (metered != s.metered) changes.put("metered", metered)
        if (randomMac != (s.macRandom != 0)) changes.put("macRandom", if (randomMac) (s.macRandom.takeIf { it != 0 } ?: 1) else 0)
        if (s.sendHostname != null && sendName != s.sendHostname) changes.put("sendHostname", sendName)
        if (ipChanged) {
            val ip = JSONObject().put("mode", if (ipStatic) "STATIC" else "DHCP")
            if (ipStatic) {
                ip.put("address", "${address.trim()}/${prefix.trim()}").put("gateway", gateway.trim())
                ip.put("dns", JSONArray(listOf(dns1, dns2).map { it.trim() }.filter { it.isNotEmpty() }))
            }
            changes.put("ip", ip)
        }
        if (proxyChanged) {
            changes.put(
                "proxy",
                JSONObject().put("mode", proxyMode.wire).put("host", host.trim()).put("port", port.toIntOrNull() ?: 0)
                    .put("exclusion", exclusion).put("pac", pac.trim()),
            )
        }
        val r = WifiRepository.save(context, changes)
        WifiRepository.refresh(context)
        if (r.ok) {
            toast(tr("Saved"))
            onBack()
        } else {
            toast(tr("Couldn't save: %1\$s", r.message))
        }
    }

    fun connect() = act {
        val r = if (saved != null) {
            WifiRepository.connect(context, saved.id)
        } else {
            val wire = when (net.security) {
                WifiSecurity.Open -> "open"
                WifiSecurity.Owe -> "owe"
                WifiSecurity.Wep -> "wep"
                WifiSecurity.Wpa3 -> "wpa3"
                WifiSecurity.Wpa, WifiSecurity.Wpa2, WifiSecurity.Wpa2Wpa3 -> "wpa2"
                else -> null
            }
            if (wire == null) {
                toast(tr("Use Android's Wi-Fi settings for this kind of network"))
                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return@act
            }
            val json = JSONObject().put("ssid", net.ssid).put("security", wire).put("connect", true)
            if (net.security.needsPassword) json.put("password", newPassword)
            WifiRepository.add(context, json)
        }
        toast(if (r.ok) tr("Connecting…") else tr("Couldn't connect: %1\$s", r.message))
        WifiRepository.refresh(context)
    }

    val passwordReady = !net.security.needsPassword || newPassword.length >= (if (net.security == WifiSecurity.Wep) 5 else 8)
    val actions = buildList {
        add(BarAction(tr("Cancel"), Icons.Rounded.Close) { onBack() })
        if (saved != null) {
            add(BarAction(tr("Save"), Icons.Rounded.Save, enabled = changed && ipValid && proxyValid && !busy) { save() })
            if (!net.connected && net.nearby) add(BarAction(tr("Connect"), Icons.Rounded.Wifi, enabled = !busy) { connect() })
            add(BarAction(tr("Forget"), Icons.Rounded.Delete, enabled = !busy) { confirmForget = true })
        } else {
            add(BarAction(tr("Connect"), Icons.Rounded.Wifi, enabled = passwordReady && !busy) { connect() })
        }
    }

    ScreenScaffold(
        title = net.ssid,
        onBack = onBack,
        compactTitle = true,
        bottomBar = { FloatingActionBar(actions) },
    ) { padding ->
        PageColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 120.dp),
        ) {
            item { Header(net, conn) }

            // Hotels, airports…: the network wants a web sign-in before it gives internet.
            conn?.takeIf { it.captive }?.netId?.let { id ->
                item {
                    SettingsGroup {
                        NavigationRow(
                            title = tr("Sign in to network"),
                            summary = tr("This network needs you to sign in on its web page"),
                            icon = Icons.Rounded.Link,
                            onClick = {
                                scope.launch {
                                    val r = WifiRepository.signIn(context, id)
                                    if (!r.ok) toast(tr("Couldn't open the sign-in page: %1\$s", r.message))
                                }
                            },
                        )
                    }
                }
            }

            item {
                SettingsGroup {
                    if (net.security.needsPassword) {
                        if (saved == null) {
                            Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                OutlinedTextField(
                                    newPassword, { newPassword = it },
                                    label = { Text(tr("Password")) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                                    trailingIcon = { EyeButton(showPassword) { showPassword = !showPassword } },
                                )
                            }
                        } else {
                            val pw = saved.password
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                leadingContent = { TonalIcon(Icons.Rounded.Key) },
                                headlineContent = { Text(tr("Password")) },
                                supportingContent = {
                                    Text(
                                        when {
                                            pw == null -> tr("This phone doesn't share saved passwords; see it in Android's settings")
                                            showPassword -> pw
                                            else -> "•".repeat(pw.length.coerceIn(8, 16))
                                        },
                                        fontFamily = if (pw != null && showPassword) FontFamily.Monospace else null,
                                    )
                                },
                                trailingContent = {
                                    if (pw != null) {
                                        EyeButton(showPassword) { showPassword = !showPassword }
                                    } else {
                                        IconButton(onClick = {
                                            context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                        }) { Icon(Icons.Rounded.Settings, tr("Open Android's Wi-Fi settings")) }
                                    }
                                },
                                modifier = if (pw != null && showPassword) Modifier.clickable {
                                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Wi-Fi password", pw))
                                    toast(tr("Password copied"))
                                } else Modifier,
                            )
                        }
                    }
                    if (saved != null) {
                        if (saved.hasAutojoin) SwitchRow(
                            title = tr("Auto reconnect"),
                            summary = tr("Join this network by itself when it's in range"),
                            icon = Icons.Rounded.Sync,
                            checked = autojoin,
                            onCheckedChange = { autojoin = it },
                        )
                    }
                    conn?.routerPage?.let { url ->
                        NavigationRow(
                            title = tr("Manage router"),
                            summary = url,
                            icon = Icons.Rounded.Router,
                            trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                            onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    .onFailure { toast(tr("No browser to open %1\$s", url)) }
                            },
                        )
                    }
                    (conn?.bssid ?: net.ap?.bssid)?.takeIf { it.isNotBlank() }?.let { bssid ->
                        NavigationRow(
                            title = tr("Router MAC address"),
                            summary = bssid,
                            icon = Icons.Rounded.Link,
                            showChevron = false,
                            onClick = {
                                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Router MAC", bssid))
                                toast(tr("Copied"))
                            },
                        )
                    }
                }
            }

            // Band, channel and link details: the live connection, or the strongest access point nearby.
            val freq = conn?.frequency ?: net.ap?.frequency
            if (freq != null) {
                item {
                    SectionHeader(tr("Connection"))
                    SettingsGroup {
                        val names = snapshot?.standards.orEmpty()
                        Detail(tr("Band"), listOfNotNull(bandLabel(freq), channelOf(freq)?.let { "channel $it" }, tr("%1\$s MHz", freq)).joinToString(" · "), Icons.Rounded.SettingsInputAntenna)
                        net.ap?.width?.let(::widthLabel)?.let { Detail(tr("Channel width"), it, Icons.Rounded.SettingsEthernet) }
                        standardLabel(conn?.standard ?: net.ap?.standard ?: 0, names)?.let { Detail(tr("Wi-Fi standard"), it, Icons.Rounded.Wifi) }
                        (conn?.rssi ?: net.ap?.rssi)?.let { Detail(tr("Signal"), tr("%1\$s dBm", it), Icons.Rounded.NetworkWifi) }
                        if (conn != null) {
                            val speeds = listOfNotNull(conn.txMbps?.let { tr("send %1\$s Mbps", it) }, conn.rxMbps?.let { tr("receive %1\$s Mbps", it) }).joinToString(" · ")
                            if (speeds.isNotEmpty()) Detail(tr("Link speed"), speeds, Icons.Rounded.Speed)
                            if (conn.maxTxMbps != null || conn.maxRxMbps != null) {
                                Detail(tr("Maximum link speed"), "send ${conn.maxTxMbps ?: "?"} Mbps · receive ${conn.maxRxMbps ?: "?"} Mbps", Icons.Rounded.Speed)
                            }
                            conn.validated?.let { Detail(tr("Internet"), if (conn.captive) tr("Sign in required") else if (it) tr("Working") else tr("No internet"), Icons.Rounded.Public) }
                            conn.score?.let { Detail(tr("Connection score"), tr("%1\$s / 100 (Android's own rating)", it), Icons.Rounded.Insights) }
                        }
                    }
                }
            }

            // When it was used and who set it up, where this phone keeps that.
            if (saved != null) {
                val lines = buildList {
                    saved.lastConnected?.let { add(Triple(tr("Last connected"), formatTime(it), Icons.Rounded.History)) }
                    saved.lastDisconnected?.let { add(Triple(tr("Last disconnected"), formatTime(it), Icons.Rounded.History)) }
                    saved.timesConnected?.let { add(Triple(tr("Times connected"), "$it", Icons.Rounded.Numbers)) }
                    saved.everInternet?.let { add(Triple(tr("Had internet before"), if (it) tr("Yes") else tr("Never"), Icons.Rounded.Public)) }
                    if (saved.portalSeen == true) add(Triple(tr("Sign-in page"), tr("This network has asked for a sign-in before"), Icons.Rounded.Link))
                    saved.disabledReason?.let { add(Triple(tr("Not connecting because"), it.lowercase().replace('_', ' ').replaceFirstChar { c -> c.uppercase() }, Icons.Rounded.Block)) }
                    saved.addedBy?.let { add(Triple(tr("Added by"), it, Icons.Rounded.Apps)) }
                    saved.changedBy?.let { add(Triple(tr("Last changed by"), it + (saved.lastUpdated?.let { t -> " · ${formatTime(t)}" } ?: ""), Icons.Rounded.Edit)) }
                }
                if (lines.isNotEmpty()) item {
                    SectionHeader(tr("History"))
                    SettingsGroup { lines.forEach { (t, v, i) -> Detail(t, v, i) } }
                }
            }

            if (saved != null) {
                item {
                    SectionHeader(tr("IP settings"))
                    SettingsGroup {
                        Choice(listOf("DHCP", tr("Static")), if (ipStatic) 1 else 0) { ipStatic = it == 1 }
                        FieldColumn {
                            Field(tr("IP address"), address, ipStatic, KeyboardType.Decimal, error = ipStatic && !isIp(address)) { address = it }
                            Field(tr("Prefix length"), prefix, ipStatic, KeyboardType.Number, error = ipStatic && prefix.toIntOrNull() !in 0..32) { prefix = it }
                            Field(tr("Gateway"), gateway, ipStatic, KeyboardType.Decimal, error = ipStatic && gateway.isNotBlank() && !isIp(gateway)) { gateway = it }
                            Field(tr("DNS 1"), dns1, ipStatic, KeyboardType.Decimal, error = ipStatic && dns1.isNotBlank() && !isIp(dns1)) { dns1 = it }
                            Field(tr("DNS 2"), dns2, ipStatic, KeyboardType.Decimal, error = ipStatic && dns2.isNotBlank() && !isIp(dns2)) { dns2 = it }
                        }
                    }
                }
                item {
                    SectionHeader(tr("Proxy"))
                    SettingsGroup {
                        Choice(ProxyMode.entries.map { it.label }, proxyMode.ordinal) { proxyMode = ProxyMode.entries[it] }
                        FieldColumn {
                            val manual = proxyMode == ProxyMode.Manual
                            Field(tr("Host"), host, manual, KeyboardType.Uri, error = manual && host.isBlank()) { host = it }
                            Field(tr("Port"), port, manual, KeyboardType.Number, error = manual && port.toIntOrNull() !in 1..65535) { port = it }
                            Field(tr("Bypass for (comma separated)"), exclusion, manual, KeyboardType.Uri) { exclusion = it }
                            Field(tr("PAC URL"), pac, proxyMode == ProxyMode.Pac, KeyboardType.Uri, error = proxyMode == ProxyMode.Pac && pac.isBlank()) { pac = it }
                        }
                    }
                }
                item {
                    SectionHeader(tr("Privacy and data"))
                    SettingsGroup {
                        MeteredRow(metered) { metered = it }
                        if (saved.hasMacRandom) SwitchRow(
                            title = tr("Randomized MAC"),
                            summary = if (randomMac) tr("This network sees a made-up MAC address") else tr("This network sees the phone's own MAC address"),
                            icon = Icons.Rounded.Shuffle,
                            checked = randomMac,
                            onCheckedChange = { randomMac = it },
                        )
                        if (saved.sendHostname != null) {
                            SwitchRow(
                                title = tr("Send device name"),
                                summary = tr("Tell the network this phone's name when connecting"),
                                icon = Icons.Rounded.Smartphone,
                                checked = sendName,
                                onCheckedChange = { sendName = it },
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmForget && saved != null) {
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            title = { Text(tr("Forget %1\$s?", net.ssid)) },
            text = { Text(tr("Its password and settings are removed from this phone.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmForget = false
                    act {
                        val r = WifiRepository.forget(context, saved.id)
                        WifiRepository.refresh(context)
                        if (r.ok) {
                            toast(tr("Forgotten"))
                            onBack()
                        } else {
                            toast(tr("Couldn't forget it: %1\$s", r.message))
                        }
                    }
                }) { Text(tr("Forget"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmForget = false }) { Text(tr("Cancel")) } },
        )
    }
}

/** Big icon, name, Connected, security and band, then IP • MAC. */
@Composable
private fun Header(net: WifiNetwork, conn: Connection?) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.size(96.dp).background(if (net.connected) scheme.primaryContainer else scheme.surfaceContainerHigh, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            WifiIcon(
                level = net.ap?.let { signalLevel(it.rssi) },
                saved = net.saved != null,
                color = if (net.connected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                size = 52.dp,
                background = if (net.connected) scheme.primaryContainer else scheme.surfaceContainerHigh,
            )
        }
        Spacer(Modifier.size(8.dp))
        Text(net.ssid, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        if (net.connected) Text(tr("Connected"), color = scheme.primary, style = MaterialTheme.typography.titleSmall)
        Text(
            listOfNotNull(net.security.label, net.ap?.let { bandLabel(it.frequency) }, if (net.ap == null) tr("Not in range") else null).joinToString(" · "),
            color = scheme.onSurfaceVariant,
        )
        val ipMac = listOfNotNull(conn?.ip, conn?.mac)
        if (ipMac.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ipMac.forEachIndexed { i, s ->
                    if (i > 0) Box(Modifier.size(5.dp).background(scheme.onSurfaceVariant, CircleShape))
                    Text(s, color = scheme.onSurfaceVariant, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun EyeButton(shown: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (shown) tr("Hide password") else tr("Show password"))
    }
}

@Composable
internal fun Choice(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        options.forEachIndexed { i, label ->
            SegmentedButton(
                selected = i == selected,
                onClick = { onSelect(i) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
            ) { Text(label) }
        }
    }
}

@Composable
internal fun FieldColumn(content: @Composable () -> Unit) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

/** Disabled fields stay readable, just grayed out, so the current values are still visible. */
@Composable
internal fun Field(label: String, value: String, enabled: Boolean, type: KeyboardType, error: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        enabled = enabled,
        isError = error && value.isNotEmpty(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = type, autoCorrectEnabled = false),
    )
}

@Composable
private fun MeteredRow(value: Int, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { TonalIcon(Icons.Rounded.DataUsage) },
        headlineContent = { Text(tr("Metered network")) },
        supportingContent = { Text(tr("Metered networks limit background data")) },
        trailingContent = {
            Box {
                TextButton(onClick = { open = true }) {
                    Text(METERED.first { it.first == value }.second)
                    Icon(Icons.Rounded.ArrowDropDown, null)
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    METERED.forEach { (v, label) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = {
                            onChange(v)
                            open = false
                        })
                    }
                }
            }
        },
    )
}

/** A read-only line; tap to copy. */
@Composable
private fun Detail(title: String, value: String, icon: ImageVector) {
    val context = LocalContext.current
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

private fun formatTime(ms: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))
