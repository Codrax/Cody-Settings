package com.codrutsoft.codysettings.feature.settings

import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.AppIcon
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.feature.settings.shell.WifiMain
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** "Android's … settings" at the bottom of a page. */
@Composable
private fun SystemLink(title: String, summary: String, icon: ImageVector, actions: List<String>) {
    val context = LocalContext.current
    Spacer(Modifier.size(12.dp))
    SettingsGroup {
        NavigationRow(
            title = title, summary = summary, icon = icon,
            trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
            onClick = { openSystemPage(context, actions, title) },
        )
    }
}

private fun shellNeeded() = "Needs Shizuku (or root)"

// ---------------------------------------------------------------- Cable

private data class EthernetPort(val name: String, val up: Boolean, val mac: String, val speed: Int?, val ip: String)
private data class CableState(val ports: List<EthernetPort>, val usbTether: Boolean, val ethTether: Boolean, val usbConnected: Boolean)

private suspend fun readCable(): CableState? {
    val r = ShizukuShell.run(
        "for i in /sys/class/net/eth*; do [ -e \"\$i\" ] || continue; n=\${i##*/}; " +
            "echo \"eth=\$n|\$(ip -o link show \$n | sed -n 's/.*state \\([A-Z]*\\).*/\\1/p' | tr A-Z a-z)|\$(ip -o link show \$n | sed -n 's/.*link\\/ether \\([0-9a-f:]*\\).*/\\1/p')|\$(cat \$i/speed 2>/dev/null)|\$(ip -4 -o addr show \$n | sed -n 's/.*inet \\([0-9./]*\\).*/\\1/p')\"; done; " +
            "dumpsys tethering | sed -n '/Tether state/,/Upstream wanted/p'; dumpsys tethering | grep 'USB bcast' | tail -1",
    )
    if (!r.ok) return null
    val lines = r.output.lines()
    val ports = lines.filter { it.startsWith("eth=") }.map {
        val p = it.removePrefix("eth=").split('|')
        EthernetPort(p[0], p.getOrNull(1) == "up" || (p.getOrNull(1).orEmpty() in listOf("", "unknown") && !p.getOrNull(4).isNullOrBlank()), p.getOrNull(2).orEmpty(), p.getOrNull(3)?.toIntOrNull()?.takeIf { s -> s > 0 }, p.getOrNull(4).orEmpty())
    }
    val tethered = lines.filter { "TetheredState" in it }.map { it.trim().substringBefore(' ') }
    return CableState(
        ports,
        usbTether = tethered.any { Regex("(usb|rndis|ncm)\\d+").matches(it) },
        ethTether = tethered.any { it.startsWith("eth") },
        usbConnected = lines.lastOrNull { "USB bcast" in it }?.contains("connected:true") == true,
    )
}

@Composable
internal fun CableScreen(onBack: () -> Unit, onOpenPort: (String) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<CableState?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(reloadKey()) {
        while (true) { state = readCable(); loaded = true; delay(5_000) }
    }
    fun tether(type: Int, on: Boolean, label: String) {
        scope.launch {
            val r = ShizukuShell.run(tetherCommand(context) + (if (on) " start " else " stop ") + type)
            if (!r.ok) Toast.makeText(context, "$label: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
            delay(1_000)
            state = readCable()
        }
    }

    ScreenScaffold(title = "Cable", onBack = onBack) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp)) {
            val s = state
            if (!loaded) item { ShellLoading() }
            if (loaded && s == null) item { Hint(shellNeeded()) }
            if (s != null) {
                item {
                    SectionHeader("Ethernet")
                    if (s.ports.isEmpty()) Hint("No Ethernet adapter connected. Plug in a USB-C Ethernet adapter to use a wired network.")
                    else SettingsGroup {
                        s.ports.forEach { p ->
                            NavigationRow(
                                title = p.name,
                                summary = listOfNotNull(
                                    if (p.up) "Connected" else "No cable",
                                    p.ip.ifBlank { null },
                                    p.speed?.let { if (it >= 1000) "${it / 1000} Gbps" else "$it Mbps" },
                                    p.mac.ifBlank { null },
                                ).joinToString(" · "),
                                icon = Icons.Rounded.SettingsEthernet,
                                onClick = { onOpenPort(p.name) },
                            )
                        }
                    }
                }
                item {
                    SectionHeader("Share this phone's internet")
                    SettingsGroup {
                        SwitchRow(
                            title = "USB tethering",
                            summary = (if (s.usbConnected) "Share over the USB cable" else "Connect a USB cable to a computer first") +
                                ". Restarts ADB: start Shizuku again if it stops.",
                            icon = Icons.Rounded.Usb,
                            checked = s.usbTether,
                            onCheckedChange = { on -> tether(1, on, "USB tethering") },
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) SwitchRow(
                            title = "Ethernet tethering",
                            summary = "Share through a USB Ethernet adapter",
                            icon = Icons.Rounded.Lan,
                            checked = s.ethTether,
                            onCheckedChange = { on -> tether(5, on, "Ethernet tethering") },
                        )
                    }
                }
            }
            item { SystemLink("Android's tethering settings", "Hotspot and tethering page", Icons.Rounded.Usb, listOf("android.settings.TETHER_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS)) }
        }
    }
}

// ---------------------------------------------------------------- VPN

@Composable
internal fun VpnScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pm = context.packageManager
    val apps = remember {
        pm.queryIntentServices(Intent(VpnService.SERVICE_INTERFACE), 0).map { it.serviceInfo.packageName }.distinct()
            .map { it to runCatching { pm.getApplicationLabel(pm.getApplicationInfo(it, 0)).toString() }.getOrDefault(it) }
            .sortedBy { it.second.lowercase() }
    }
    var always by remember { mutableStateOf<String?>(null) }
    var lockdown by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(false) }
    suspend fun read() {
        val r = ShizukuShell.run("echo \"app=$(settings get secure always_on_vpn_app)\"; echo \"lock=$(settings get secure always_on_vpn_lockdown)\"")
        val m = r.output.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
        always = m["app"]?.takeIf { it.isNotBlank() && it != "null" }
        lockdown = m["lock"] == "1"
        val cm = context.getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        connected = runCatching { cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true } }.getOrDefault(false)
        loaded = true
    }
    LaunchedEffect(reloadKey()) { read() }
    val canSet = ShizukuShell.usesSu // Android only lets root (or Settings) change always-on VPN
    fun setAlways(pkg: String?, lock: Boolean) {
        scope.launch {
            val user = android.os.Process.myUid() / 100_000
            val r = ShizukuShell.run(helperCommand(context, WifiMain::class.java) + " vpnalways $user ${pkg ?: "none"} ${if (lock) "on" else "off"}")
            if (!r.ok) Toast.makeText(context, "Always-on VPN: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
            read()
        }
    }

    ScreenScaffold(title = "VPN", onBack = onBack) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp)) {
            item {
                SettingsGroup {
                    NavigationRow(
                        title = if (connected) "Connected to a VPN" else "No VPN connected",
                        icon = if (connected) Icons.Rounded.VpnLock else Icons.Rounded.VpnKey,
                        showChevron = false,
                    )
                }
            }
            item {
                SectionHeader("VPN apps")
                if (apps.isEmpty()) Hint("No VPN apps installed")
                else SettingsGroup {
                    apps.forEach { (pkg, label) ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { AppIcon(pkg, 40.dp) },
                            headlineContent = { Text(label) },
                            supportingContent = { Text(if (pkg == always) "Always-on" + if (lockdown) " · blocks connections without VPN" else "" else pkg) },
                        )
                    }
                }
            }
            if (loaded) item {
                SectionHeader("Always-on VPN")
                SettingsGroup {
                    ChoiceRow(
                        title = "Always-on VPN",
                        options = listOf<Pair<String?, String>>(null to "Off") + apps.map { it.first to it.second },
                        selected = always,
                        icon = Icons.Rounded.VpnLock,
                        enabled = canSet,
                        summary = "Stay connected to this VPN at all times" + if (canSet) "" else " · needs root",
                        onSelect = { setAlways(it, lockdown && it != null) },
                    )
                    SwitchRow(
                        title = "Block connections without VPN",
                        summary = "No internet unless the always-on VPN is connected" + if (canSet) "" else " · needs root",
                        icon = Icons.Rounded.Block,
                        checked = lockdown,
                        enabled = canSet && always != null,
                        onCheckedChange = { setAlways(always, it) },
                    )
                }
                if (!canSet) Hint("Without root, set these in Android's VPN settings: tap the gear next to the VPN.")
            }
            item { BuiltInVpns() }
            item { SystemLink("Android's VPN settings", "Add and manage VPNs", Icons.Rounded.VpnKey, listOf(Settings.ACTION_VPN_SETTINGS)) }
        }
    }
}

// ---------------------------------------------------------------- Private DNS

/** Settings.Global private_dns_mode values (AOSP ConnectivitySettingsManager). */
private val DNS_MODES = listOf("off" to "Off", "opportunistic" to "Automatic", "hostname" to "Private DNS provider")
private val DNS_PRESETS = listOf("Google" to "dns.google", "Cloudflare" to "one.one.one.one", "Quad9" to "dns.quad9.net", "AdGuard" to "dns.adguard-dns.com")

@Composable
internal fun PrivateDnsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf<String?>(null) }
    var host by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    suspend fun read() {
        val r = ShizukuShell.run("echo \"mode=$(settings get global private_dns_mode)\"; echo \"host=$(settings get global private_dns_specifier)\"")
        if (r.ok) {
            val m = r.output.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
            // Not set yet = Android's default, Automatic.
            mode = m["mode"]?.takeIf { it.isNotBlank() && it != "null" } ?: "opportunistic"
            host = m["host"]?.takeIf { it != "null" }.orEmpty()
        }
        loaded = true
    }
    LaunchedEffect(reloadKey()) { read() }
    fun save(newMode: String, newHost: String = host) {
        scope.launch {
            val q = "'" + newHost.replace("'", "") + "'"
            val r = ShizukuShell.run("settings put global private_dns_specifier $q; settings put global private_dns_mode $newMode")
            if (!r.ok) Toast.makeText(context, "Private DNS: ${r.message}", Toast.LENGTH_LONG).show()
            read()
        }
    }

    ScreenScaffold(title = "Private DNS", onBack = onBack) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp)) {
            val m = mode
            if (!loaded) item { ShellLoading() }
            if (loaded && m == null) item { Hint(shellNeeded()) }
            if (m != null) item {
                SettingsGroup {
                    ChoiceRow(
                        title = "Private DNS",
                        options = DNS_MODES,
                        selected = m,
                        icon = Icons.Rounded.Dns,
                        onSelect = { v -> if (v == "hostname" && host.isBlank()) editing = true else save(v) },
                    )
                    if (m == "hostname") NavigationRow(
                        title = "Provider hostname",
                        summary = host.ifBlank { "Not set" },
                        icon = Icons.Rounded.Edit,
                        showChevron = false,
                        onClick = { editing = true },
                    )
                }
                Hint(
                    when (m) {
                        "off" -> "DNS lookups aren't encrypted."
                        "hostname" -> "All DNS lookups go, encrypted, to this provider. If it can't be reached, there's no internet."
                        else -> "Encrypts DNS when your network's DNS server supports it."
                    },
                )
            }
            item { SystemLink("Android's network settings", "Private DNS is under Network & internet", Icons.Rounded.Dns, listOf(Settings.ACTION_WIRELESS_SETTINGS)) }
        }
    }

    if (editing) {
        var text by remember { mutableStateOf(host) }
        val valid = Regex("^[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)+$").matches(text.trim())
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Private DNS provider") },
            text = {
                androidx.compose.foundation.layout.Column {
                    OutlinedTextField(text, { text = it }, singleLine = true, isError = text.isNotEmpty() && !valid, label = { Text("Hostname") })
                    FlowRow {
                        DNS_PRESETS.forEach { (name, h) ->
                            AssistChip(onClick = { text = h }, label = { Text(name) }, modifier = Modifier.padding(end = 6.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(enabled = valid, onClick = { editing = false; save("hostname", text.trim()) }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } },
        )
    }
}


// ---------------------------------------------------------------- Built-in VPN profiles (root)

private data class VpnProfileRow(val key: String, val name: String, val type: Int, val server: String)

/** IKEv2 types Settings offers for new profiles, by VpnProfile.TYPE_* name. */
private val NEW_VPN_TYPES = listOf("IKEV2_IPSEC_USER_PASS" to "IKEv2/IPSec MSCHAPv2", "IKEV2_IPSEC_PSK" to "IKEv2/IPSec PSK")

/**
 * The VPNs Android's own VPN settings store. Android only lets its network system read or write them,
 * so this needs root (plain Shizuku is refused).
 */
@Composable
private fun BuiltInVpns() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val root = ShizukuShell.usesSu
    var profiles by remember { mutableStateOf<List<VpnProfileRow>?>(null) }
    var types by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var error by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var acting by remember { mutableStateOf<VpnProfileRow?>(null) }
    fun helper(args: String) = helperCommand(context, WifiMain::class.java) + " " + args
    suspend fun load() {
        val r = ShizukuShell.run(helper("vpnlist"))
        val json = r.output.lines().lastOrNull { it.startsWith("{") }
        if (json == null) { error = r.message.removePrefix("error: "); return }
        val o = org.json.JSONObject(json)
        val t = o.getJSONObject("types")
        types = t.keys().asSequence().associateWith { t.getInt(it) }
        val a = o.getJSONArray("profiles")
        profiles = (0 until a.length()).map { a.getJSONObject(it) }.map { VpnProfileRow(it.getString("key"), it.optString("name"), it.optInt("type"), it.optString("server")) }
        error = null
    }
    LaunchedEffect(root, com.codrutsoft.codysettings.core.ui.resumeCount()) { if (root) load() }
    fun typeLabel(t: Int) = types.entries.firstOrNull { it.value == t }?.key?.let { k -> NEW_VPN_TYPES.firstOrNull { it.first == k }?.second ?: k.replace('_', ' ') } ?: "VPN"

    SectionHeader("Built-in VPNs")
    if (!root) {
        Hint("Adding VPNs to Android's own list needs root: Android only lets its network system change them. Use Android's VPN settings below.")
        return
    }
    error?.let { Hint("Couldn't read them: $it") }
    SettingsGroup {
        profiles?.forEach { p ->
            NavigationRow(title = p.name.ifBlank { p.server }, summary = "${typeLabel(p.type)} · ${p.server}", icon = Icons.Rounded.VpnKey, onClick = { acting = p })
        }
        NavigationRow(title = "Add VPN", summary = "IKEv2/IPSec, like Android's VPN settings", icon = Icons.Rounded.Edit, showChevron = false, onClick = { adding = true })
    }

    acting?.let { p ->
        AlertDialog(
            onDismissRequest = { acting = null },
            title = { Text(p.name) },
            text = { Text("${typeLabel(p.type)}\n${p.server}") },
            confirmButton = {
                TextButton(onClick = {
                    acting = null
                    scope.launch {
                        val r = ShizukuShell.run(helper("vpnstart ${p.key}"))
                        Toast.makeText(context, if (r.ok) "Connecting…" else "Couldn't connect: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
                    }
                }) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = {
                    acting = null
                    scope.launch {
                        val r = ShizukuShell.run(helper("vpndel ${p.key}"))
                        if (!r.ok) Toast.makeText(context, "Couldn't delete it: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
                        load()
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
        )
    }

    if (adding) {
        val offered = NEW_VPN_TYPES.filter { it.first in types }
        var type by remember { mutableStateOf(offered.firstOrNull()?.first.orEmpty()) }
        var name by remember { mutableStateOf("") }
        var server by remember { mutableStateOf("") }
        var identity by remember { mutableStateOf("") }
        var user by remember { mutableStateOf("") }
        var secret by remember { mutableStateOf("") }
        val psk = type == "IKEV2_IPSEC_PSK"
        val valid = name.isNotBlank() && server.isNotBlank() && secret.isNotBlank() && (psk && identity.isNotBlank() || !psk && user.isNotBlank())
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Add VPN") },
            text = {
                androidx.compose.foundation.layout.Column {
                    ChoiceRow(title = "Type", options = offered, selected = type, onSelect = { type = it })
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(server, { server = it }, label = { Text("Server address") }, singleLine = true)
                    OutlinedTextField(identity, { identity = it }, label = { Text(if (psk) "IPSec identifier" else "IPSec identifier (optional)") }, singleLine = true)
                    if (!psk) OutlinedTextField(user, { user = it }, label = { Text("Username") }, singleLine = true)
                    OutlinedTextField(
                        secret, { secret = it }, label = { Text(if (psk) "IPSec pre-shared key" else "Password") }, singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = {
                    adding = false
                    val j = org.json.JSONObject().put("name", name.trim()).put("type", types.getValue(type)).put("server", server.trim())
                        .put("ipsecIdentifier", identity.trim().ifBlank { user.trim() }).put("saveLogin", true)
                    if (psk) j.put("ipsecSecret", secret) else j.put("username", user.trim()).put("password", secret)
                    val b64 = android.util.Base64.encodeToString(j.toString().toByteArray(), android.util.Base64.NO_WRAP)
                    scope.launch {
                        val r = ShizukuShell.run(helper("vpnadd $b64"))
                        Toast.makeText(context, if (r.ok) "Added" else "Couldn't add it: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
                        load()
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
}
