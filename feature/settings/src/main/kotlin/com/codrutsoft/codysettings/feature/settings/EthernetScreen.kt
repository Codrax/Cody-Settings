package com.codrutsoft.codysettings.feature.settings

import com.codrutsoft.codysettings.core.logging.tr

import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Save
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.BarAction
import com.codrutsoft.codysettings.core.ui.FloatingActionBar
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.feature.settings.shell.WifiMain
import com.codrutsoft.codysettings.feature.settings.wifi.Choice
import com.codrutsoft.codysettings.feature.settings.wifi.Field
import com.codrutsoft.codysettings.feature.settings.wifi.FieldColumn
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import com.codrutsoft.codysettings.feature.settings.wifi.ProxyMode
import com.codrutsoft.codysettings.feature.settings.wifi.isIp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** One Ethernet port: what it's doing now, and its IP and proxy settings (like a Wi-Fi network). */
@Composable
internal fun EthernetScreen(name: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var config by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    var ipStatic by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("") }
    var prefix by remember { mutableStateOf("24") }
    var gateway by remember { mutableStateOf("") }
    var dns1 by remember { mutableStateOf("") }
    var dns2 by remember { mutableStateOf("") }
    var proxyMode by remember { mutableStateOf(ProxyMode.None) }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("") }
    var exclusion by remember { mutableStateOf("") }
    var pac by remember { mutableStateOf("") }

    suspend fun load() {
        val q = "'" + name.replace("'", "") + "'"
        val r = ShizukuShell.run(
            "echo \"state=$(ip -o link show $q | sed -n 's/.*state \\([A-Z]*\\).*/\\1/p' | tr A-Z a-z)\"; echo \"mac=$(ip -o link show $q | sed -n 's/.*link\\/ether \\([0-9a-f:]*\\).*/\\1/p')\"; echo \"speed=$(cat /sys/class/net/$q/speed 2>/dev/null)\"; " +
                "echo \"ip=$(ip -4 -o addr show $q | sed -n 's/.*inet \\([0-9./]*\\).*/\\1/p')\"; " +
                "echo \"gw=$(ip route show table all dev $q | sed -n 's/^default via \\([0-9.]*\\).*/\\1/p' | head -1)\"; " +
                helperCommand(context, WifiMain::class.java) + " ethget",
        )
        info = r.output.lines().filter { '=' in it && !it.startsWith("{") }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
        val json = r.output.lines().lastOrNull { it.startsWith("{") }
        val ports = json?.let { JSONObject(it).getJSONArray("ports") }
        val mine = ports?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.getString("name") == name } }
        if (mine == null) {
            error = if (json == null) r.message.removePrefix("error: ").ifBlank { "Couldn't read the settings" } else tr("Android doesn't manage this port, so its IP settings can't be changed")
            return
        }
        config = mine
        val ip = mine.getJSONObject("ip")
        ipStatic = ip.optString("mode") == "STATIC"
        ip.optString("address").takeIf { it.isNotBlank() }?.let { address = it.substringBefore('/'); prefix = it.substringAfter('/', "24") }
        gateway = ip.optString("gateway")
        val dns = ip.optJSONArray("dns")
        dns1 = dns?.optString(0).orEmpty(); dns2 = dns?.optString(1).orEmpty()
        val p = mine.getJSONObject("proxy")
        proxyMode = ProxyMode.entries.firstOrNull { it.wire == p.optString("mode") } ?: ProxyMode.None
        host = p.optString("host"); port = p.optInt("port", 0).takeIf { it > 0 }?.toString().orEmpty()
        exclusion = p.optString("exclusion"); pac = p.optString("pac")
        error = null
    }
    LaunchedEffect(reloadKey()) { load() }

    val valid = !ipStatic || (isIp(address) && prefix.toIntOrNull() in 0..32 && (gateway.isBlank() || isIp(gateway)) &&
        (dns1.isBlank() || isIp(dns1)) && (dns2.isBlank() || isIp(dns2)))

    ScreenScaffold(
        title = name,
        onBack = onBack,
        compactTitle = true,
        bottomBar = {
            if (config != null) FloatingActionBar(
                listOf(
                    BarAction(tr("Cancel"), Icons.Rounded.Close) { onBack() },
                    BarAction(tr("Save"), Icons.Rounded.Save, enabled = valid) {
                        val ip = JSONObject().put("mode", if (ipStatic) "STATIC" else "DHCP")
                        if (ipStatic) ip.put("address", "$address/$prefix").put("gateway", gateway)
                            .put("dns", JSONArray(listOf(dns1, dns2).filter { it.isNotBlank() }))
                        val proxy = JSONObject().put("mode", proxyMode.wire)
                        if (proxyMode == ProxyMode.Manual) proxy.put("host", host).put("port", port.toIntOrNull() ?: 0).put("exclusion", exclusion)
                        if (proxyMode == ProxyMode.Pac) proxy.put("pac", pac)
                        val b64 = Base64.encodeToString(JSONObject().put("ip", ip).put("proxy", proxy).toString().toByteArray(), Base64.NO_WRAP)
                        scope.launch {
                            val r = ShizukuShell.run(helperCommand(context, WifiMain::class.java) + " ethset '$name' $b64")
                            Toast.makeText(context, if (r.ok) tr("Saved") else "Couldn't save: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
                            load()
                        }
                    },
                ),
            )
        },
    ) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 120.dp)) {
            item {
                SectionHeader(tr("Info"))
                SettingsGroup {
                    // Some phones hide the link state from the shell: an address means a working link.
                    val up = info["state"] == "up" || (info["state"].orEmpty() in listOf("", "unknown") && !info["ip"].isNullOrBlank())
                    InfoRow(tr("Status"), if (up) tr("Connected") else tr("No cable"))
                    info["ip"]?.takeIf { it.isNotBlank() }?.let { InfoRow(tr("IP address"), it) }
                    info["gw"]?.takeIf { it.isNotBlank() }?.let { InfoRow(tr("Gateway"), it) }
                    info["speed"]?.toIntOrNull()?.takeIf { it > 0 }?.let { InfoRow(tr("Link speed"), if (it >= 1000) tr("%1\$s Gbps", it / 1000) else tr("%1\$s Mbps", it)) }
                    info["mac"]?.takeIf { it.isNotBlank() }?.let { InfoRow(tr("MAC address"), it) }
                }
            }
            error?.let { item { Hint(it) } }
            if (config != null) {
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
                            Field(tr("Host"), host, manual, KeyboardType.Uri) { host = it }
                            Field(tr("Port"), port, manual, KeyboardType.Number) { port = it }
                            Field(tr("Bypass for (comma separated)"), exclusion, manual, KeyboardType.Uri) { exclusion = it }
                            Field(tr("PAC URL"), pac, proxyMode == ProxyMode.Pac, KeyboardType.Uri) { pac = it }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(title: String, value: String) {
    com.codrutsoft.codysettings.core.ui.NavigationRow(title = title, summary = value, showChevron = false)
}
