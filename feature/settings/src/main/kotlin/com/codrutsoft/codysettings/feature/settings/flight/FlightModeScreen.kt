package com.codrutsoft.codysettings.feature.settings.flight

import com.codrutsoft.codysettings.core.ui.settingsAdb

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.feature.settings.ShellLoading
import com.codrutsoft.codysettings.feature.settings.reloadKey
import com.codrutsoft.codysettings.feature.settings.shizukuReady
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.feature.settings.QuickToggle
import com.codrutsoft.codysettings.feature.settings.ToggleRow
import com.codrutsoft.codysettings.feature.settings.openSystemPage
import com.codrutsoft.codysettings.feature.settings.rememberToggleStates
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.launch

/** A radio in Settings.Global.AIRPLANE_MODE_RADIOS, by the name Android uses there. */
private enum class Radio(val id: String, val label: String, val icon: ImageVector, val feature: String?) {
    Wifi("wifi", tr("Wi-Fi"), Icons.Rounded.Wifi, PackageManager.FEATURE_WIFI),
    Bluetooth("bluetooth", tr("Bluetooth"), Icons.Rounded.Bluetooth, PackageManager.FEATURE_BLUETOOTH),
    Nfc("nfc", "NFC", Icons.Rounded.Nfc, PackageManager.FEATURE_NFC),
    Uwb("uwb", tr("Ultra-wideband (UWB)"), Icons.Rounded.Radar, "android.hardware.uwb"),
    ;

    fun available(context: Context) = feature == null || context.packageManager.hasSystemFeature(feature)
}

private const val RADIOS = "airplane_mode_radios"
private const val TOGGLEABLE = "airplane_mode_toggleable_radios"
private const val REMEMBER = "apm_enhancement_enabled"

private data class FlightConfig(val radios: List<String>, val toggleable: List<String>, val remember: Boolean?)

private suspend fun readConfig(): FlightConfig? {
    val r = ShizukuShell.run(listOf(RADIOS, TOGGLEABLE, REMEMBER).joinToString("; ") { "echo \"$it=$(settings get global $it)\"" })
    if (!r.ok) return null
    val m = r.output.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
    fun list(k: String) = m[k]?.takeIf { it != "null" }?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    return FlightConfig(list(RADIOS), list(TOGGLEABLE), m[REMEMBER]?.takeIf { it != "null" }?.let { it == "1" })
}

@Composable
internal fun FlightModeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toggles by rememberToggleStates()
    val on = toggles[QuickToggle.FlightMode] == true
    var config by remember { mutableStateOf<FlightConfig?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(reloadKey()) { config = readConfig(); loaded = true }

    fun put(key: String, value: String) {
        scope.launch {
            val r = ShizukuShell.run("settings put global $key '$value'")
            if (!r.ok) Toast.makeText(context, tr("Couldn't change it: %1\$s", r.message), Toast.LENGTH_LONG).show()
            config = readConfig()
        }
    }

    ScreenScaffold(title = tr("Flight mode"), onBack = onBack) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
        ) {
            item(key = "switch") { SettingsGroup { ToggleRow(QuickToggle.FlightMode, on, tr("Enabled")) } }
            val c = config
            if (!loaded) item { ShellLoading() }
            if (loaded && c == null) item(key = "needs") { Hint(tr("Needs Shizuku (or root) for the options below")) }
            if (c != null) {
                val radios = Radio.entries.filter { it.available(context) }
                item(key = "radios") {
                    SectionHeader(tr("Flight mode turns off"))
                    SettingsGroup {
                        radios.forEach { radio ->
                            SwitchRow(
                                title = radio.label,
                                icon = radio.icon,
                                checked = radio.id in c.radios,
                                onCheckedChange = { v -> put(RADIOS, (if (v) c.radios + radio.id else c.radios - radio.id).distinct().joinToString(",")) }, adb = settingsAdb("global", RADIOS, c.radios.joinToString(",")),
                            )
                        }
                    }
                    Hint(tr("Calls and mobile data always turn off. Changes apply the next time flight mode turns on."))
                }
                item(key = "toggleable") {
                    SectionHeader(tr("Can be turned back on in flight mode"))
                    SettingsGroup {
                        radios.filter { it == Radio.Wifi || it == Radio.Bluetooth || it == Radio.Nfc }.forEach { radio ->
                            SwitchRow(
                                title = radio.label,
                                icon = radio.icon,
                                checked = radio.id in c.toggleable,
                                onCheckedChange = { v -> put(TOGGLEABLE, (if (v) c.toggleable + radio.id else c.toggleable - radio.id).distinct().joinToString(",")) }, adb = settingsAdb("global", TOGGLEABLE, c.toggleable.joinToString(",")),
                            )
                        }
                    }
                }
                c.remember?.let { remember ->
                    item(key = "remember") {
                        Spacer(Modifier.size(12.dp))
                        SettingsGroup {
                            SwitchRow(
                                title = tr("Remember Wi-Fi and Bluetooth"),
                                summary = tr("If you turn them back on in flight mode, they stay on next time · experimental"),
                                icon = Icons.Rounded.Memory,
                                checked = remember,
                                onCheckedChange = { v -> put(REMEMBER, if (v) "1" else "0") }, adb = settingsAdb("global", REMEMBER, if (remember) "1" else "0"),
                            )
                        }
                    }
                }
            }
            item(key = "link") {
                Spacer(Modifier.size(12.dp))
                SettingsGroup {
                    NavigationRow(
                        title = tr("Android's flight mode settings"),
                        summary = tr("The phone's own page"),
                        icon = Icons.Rounded.AirplanemodeActive,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                        onClick = { openSystemPage(context, listOf(Settings.ACTION_AIRPLANE_MODE_SETTINGS), "Flight mode") },
                    )
                }
            }
        }
    }
}
