package com.codrutsoft.codysettings.feature.settings

import android.os.Build
import android.content.ClipData
import android.content.ClipboardManager
import com.codrutsoft.codysettings.feature.settings.shell.DevMain
import com.codrutsoft.codysettings.core.ui.PageColumn
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.ui.loadFailed
import com.codrutsoft.codysettings.core.ui.loadingSkeleton
import com.codrutsoft.codysettings.core.logging.tr

import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.launch

/** What the page shows, read in one shell call. Global keys are AOSP's (Settings.Global.ADB_*). */
private val READS = listOf(
    "usb" to "settings get global adb_enabled",
    "wifi" to "settings get global adb_wifi_enabled",
    "timeout" to "settings get global adb_allowed_connection_time",
    "verify" to "settings get global verifier_verify_adb_installs",
    // Some phones (One UI) leave the property empty; adb's own dump has the port then.
    "tls" to "p=\$(getprop service.adb.tls.port); [ \${p:-0} = 0 ] && p=\$(dumpsys adb 2>/dev/null | sed -n 's/.*tls_port=\\([0-9]*\\).*/\\1/p' | head -1); echo \$p",
    "tcp" to "getprop service.adb.tcp.port",
    "ip" to "ip -4 -o addr show wlan0 | sed -n 's/.*inet \\([0-9.]*\\).*/\\1/p'",
)
private const val WEEK_MS = 604_800_000L

private suspend fun readAdb(): Map<String, String>? {
    val r = ShizukuShell.run(READS.joinToString("; ") { (k, c) -> "echo \"$k=$($c)\"" })
    if (!r.ok) return null
    return r.output.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
}

@Composable
internal fun DeveloperScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var v by remember { mutableStateOf<Map<String, String>?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var confirmUsbOff by remember { mutableStateOf(false) }
    var editingPort by remember { mutableStateOf(false) }
    LaunchedEffect(reloadKey()) { v = readAdb(); loaded = true }

    fun run(label: String, cmd: String, note: String? = null) {
        scope.launch {
            val r = ShizukuShell.run(cmd)
            Toast.makeText(context, if (r.ok) note ?: tr("%1\$s changed", label) else tr("%1\$s: couldn't change it", label), Toast.LENGTH_SHORT).show()
            v = readAdb()
        }
    }

    val (extras, writeExtra) = rememberShellKeys(DEVELOPER_EXTRA_KEYS)
    val (more, writeMore) = rememberShellKeys(DEV_MORE_KEYS)
    val (dev, readDev) = rememberDevState()
    val runDev = rememberRun { readDev(); more.read() }
    var editingWidth by remember { mutableStateOf(false) }
    if (editingWidth) MinWidthDialog(dev, onDismiss = { editingWidth = false }, run = runDev)
    ScreenScaffold(title = tr("Developer"), onBack = onBack) { padding ->
        PageColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp)) {
            val m = v
            if (!loaded) loadingSkeleton(6, 3)
            if (loaded && m == null) loadFailed()
            if (m != null) {
                item {
                    SectionHeader("ADB")
                    SettingsGroup {
                        SwitchRow(
                            title = tr("USB debugging"), summary = tr("ADB over a USB cable"), icon = Icons.Rounded.Usb,
                            checked = m["usb"] == "1",
                            onCheckedChange = { on -> if (on) run(tr("USB debugging"), "settings put global adb_enabled 1") else confirmUsbOff = true },
                            optimistic = false,
                        )
                        val tls = m["tls"]?.toIntOrNull()?.takeIf { it > 0 }
                        val ip = m["ip"].orEmpty()
                        if (Build.VERSION.SDK_INT >= 30) SwitchRow(
                            title = tr("Wireless debugging"),
                            summary = if (m["wifi"] == "1" && tls != null && ip.isNotBlank()) tr("On · pair or connect to %1\$s:%2\$s", ip, tls) else tr("ADB over Wi-Fi (pairing code)"),
                            icon = Icons.Rounded.Wifi,
                            checked = m["wifi"] == "1",
                            onCheckedChange = { on -> run(tr("Wireless debugging"), "settings put global adb_wifi_enabled ${if (on) 1 else 0}") },
                        )
                        // The port changes each time Wireless debugging starts; tap to copy the connect command.
                        if (m["wifi"] == "1") NavigationRow(
                            title = tr("Current ADB port"),
                            summary = when {
                                tls == null -> tr("Not listening yet")
                                ip.isNotBlank() -> "$ip:$tls · tap to copy adb connect"
                                else -> tr("Port %1\$s", tls)
                            },
                            icon = Icons.Rounded.Lan,
                            showChevron = false,
                            onClick = {
                                if (tls != null && ip.isNotBlank()) {
                                    val cmd = "adb connect $ip:$tls"
                                    context.getSystemService(ClipboardManager::class.java)
                                        .setPrimaryClip(ClipData.newPlainText("ADB", cmd))
                                    Toast.makeText(context, tr("Copied %1\$s", cmd), Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                        val tcp = m["tcp"]?.toIntOrNull()?.takeIf { it > 0 }
                        NavigationRow(
                            title = tr("Static ADB port"),
                            summary = (if (tcp != null) "Listening on ${if (ip.isNotBlank()) "$ip:" else "port "}$tcp" else "Off · e.g. 5555, like adb tcpip") +
                                if (ShizukuShell.usesSu) "" else tr(" · needs root"),
                            icon = Icons.Rounded.Lan,
                            showChevron = false,
                            enabled = ShizukuShell.usesSu,
                            onClick = { editingPort = true },
                        )
                        if (Build.VERSION.SDK_INT >= 29) SwitchRow(
                            title = tr("Keep ADB authorizations"),
                            summary = tr("Don't forget computers after 7 days without connecting"),
                            icon = Icons.Rounded.Timer,
                            checked = m["timeout"] == "0",
                            onCheckedChange = { on ->
                                run(tr("Authorization timeout"), if (on) "settings put global adb_allowed_connection_time 0" else "settings put global adb_allowed_connection_time $WEEK_MS")
                            },
                        )
                        SwitchRow(
                            title = tr("Verify apps over USB"),
                            summary = tr("Check apps installed through ADB for harmful behavior"),
                            icon = Icons.Rounded.VerifiedUser,
                            checked = m["verify"] != "0",
                            onCheckedChange = { on -> run(tr("Verify apps over USB"), "settings put global verifier_verify_adb_installs ${if (on) 1 else 0}") },
                        )
                    }
                    if (!ShizukuShell.usesSu) Hint("Without root, set a static port from a computer: adb tcpip 5555 (lasts until reboot).")
                }
            }
            developerExtras(extras, writeExtra)
            developerMore(more, writeMore, dev, runDev, helperCommand(context, DevMain::class.java), onMinWidth = { editingWidth = true })
            item {
                Spacer(Modifier.size(12.dp))
                SettingsGroup {
                    NavigationRow(
                        title = tr("Android's developer options"),
                        summary = tr("Everything else"),
                        icon = Icons.Rounded.Code,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                        onClick = { openSystemPage(context, listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), "Developer options") },
                    )
                }
            }
        }
    }

    if (confirmUsbOff) AlertDialog(
        onDismissRequest = { confirmUsbOff = false },
        title = { Text(tr("Turn off USB debugging?")) },
        text = { Text(tr("If Shizuku was started through ADB, it stops too, and this app loses access until you start it again.")) },
        confirmButton = { TextButton(onClick = { confirmUsbOff = false; run(tr("USB debugging"), "settings put global adb_enabled 0") }) { Text(tr("Turn off")) } },
        dismissButton = { TextButton(onClick = { confirmUsbOff = false }) { Text(tr("Cancel")) } },
    )

    if (editingPort) {
        var text by remember { mutableStateOf(v?.get("tcp")?.takeIf { it.toIntOrNull()?.let { p -> p > 0 } == true } ?: "5555") }
        val port = text.toIntOrNull()
        val valid = text.isEmpty() || (port != null && port in 1024..65535)
        AlertDialog(
            onDismissRequest = { editingPort = false },
            title = { Text(tr("Static ADB port")) },
            text = {
                OutlinedTextField(
                    text, { text = it.filter(Char::isDigit).take(5) }, singleLine = true, isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = { Text(tr("1024–65535; empty turns it off. ADB restarts.")) },
                )
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = {
                    editingPort = false
                    val p = port ?: -1
                    // adbd reads the port when it starts; the persist copy keeps it after a reboot.
                    run(tr("ADB port"), "setprop service.adb.tcp.port $p; setprop persist.adb.tcp.port $p; stop adbd; start adbd", if (p > 0) tr("ADB listens on port %1\$s", p) else tr("Static port off"))
                }) { Text(tr("Save")) }
            },
            dismissButton = { TextButton(onClick = { editingPort = false }) { Text(tr("Cancel")) } },
        )
    }
}
