package com.codrutsoft.codysettings.feature.settings.bluetooth

import com.codrutsoft.codysettings.core.ui.helperAdb

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.feature.settings.reloadKey
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.feature.settings.helperCommand
import com.codrutsoft.codysettings.feature.settings.openSystemPage
import com.codrutsoft.codysettings.feature.settings.shell.BluetoothMain
import com.codrutsoft.codysettings.feature.settings.shizukuReady
import com.codrutsoft.codysettings.feature.settings.tetherCommand
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

private data class PanState(val on: Boolean, val devices: List<Pair<String, String>>)

/** Share this phone's internet with paired devices over Bluetooth. */
@Composable
internal fun BluetoothTetheringScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<PanState?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    suspend fun read() {
        val r = ShizukuShell.run(helperCommand(context, BluetoothMain::class.java) + " pan")
        val json = r.output.lines().lastOrNull { it.startsWith("{") }
        if (json == null) { error = r.message.removePrefix("error: ").ifBlank { "Couldn't read Bluetooth tethering" }; return }
        val o = JSONObject(json)
        val d = o.getJSONArray("devices")
        state = PanState(o.getBoolean("on"), (0 until d.length()).map { d.getJSONObject(it).let { j -> j.getString("address") to j.optString("name") } })
        error = null
    }
    LaunchedEffect(reloadKey()) { while (true) { read(); delay(5_000) } }

    ScreenScaffold(title = tr("Bluetooth tethering"), onBack = onBack) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp)) {
            error?.let { item { Hint(it) } }
            state?.let { s ->
                item {
                    SettingsGroup {
                        SwitchRow(
                            title = tr("Bluetooth tethering"),
                            summary = tr("Share this phone's internet with paired devices over Bluetooth"),
                            icon = Icons.Rounded.Share,
                            checked = s.on,
                            onCheckedChange = { on ->
                                scope.launch {
                                    val r = ShizukuShell.run(tetherCommand(context) + (if (on) " start" else " stop") + " 2")
                                    if (!r.ok) Toast.makeText(context, "Bluetooth tethering: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
                                    delay(800)
                                    read()
                                }
                            }, adb = helperAdb(com.codrutsoft.codysettings.feature.settings.shell.TetherMain::class.java, null, if (s.on) "start 2" else "stop 2"),
                        )
                    }
                    Hint(tr("On the other device, pair with this phone and choose it for internet access (for example, \"Join PAN\" or \"Connect using → Access point\")."))
                }
                if (s.devices.isNotEmpty()) item {
                    SectionHeader(tr("Using this phone's internet"))
                    SettingsGroup {
                        s.devices.forEach { (address, name) ->
                            NavigationRow(title = name.ifBlank { address }, summary = address, icon = Icons.Rounded.BluetoothConnected, showChevron = false)
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.size(12.dp))
                SettingsGroup {
                    NavigationRow(
                        title = tr("Android's tethering settings"),
                        summary = tr("Hotspot and tethering page"),
                        icon = Icons.Rounded.Devices,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                        onClick = { openSystemPage(context, listOf("android.settings.TETHER_SETTINGS"), "Tethering") },
                    )
                }
            }
        }
    }
}
