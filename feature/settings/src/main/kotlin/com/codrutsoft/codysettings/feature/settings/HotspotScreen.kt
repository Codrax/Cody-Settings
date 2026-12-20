package com.codrutsoft.codysettings.feature.settings
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import android.os.Build
import android.util.Base64
import com.codrutsoft.codysettings.core.ui.PageColumn
import com.codrutsoft.codysettings.feature.settings.shell.WifiMain
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.ui.loadFailed
import com.codrutsoft.codysettings.core.ui.loadingSkeleton
import com.codrutsoft.codysettings.core.ui.helperAdb


import com.codrutsoft.codysettings.core.logging.tr

import android.provider.Settings
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.WifiTethering
import android.widget.Toast
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Shuffle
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
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.feature.settings.wifi.WifiRepository
import kotlinx.coroutines.launch
import org.json.JSONObject
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SettingsGroup

/** Hotspot: on/off, and the phone's own page for name, password and tethering. */
@Composable
internal fun HotspotScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val toggles by rememberToggleStates()
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf<JSONObject?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) } // "ssid" or "password"
    LaunchedEffect(reloadKey()) { config = WifiRepository.hotspotConfig(context); loaded = true }
    fun save(changes: JSONObject) {
        scope.launch {
            val r = WifiRepository.setHotspotConfig(context, changes)
            Toast.makeText(context, if (r.ok) tr("Saved") else tr("Couldn't save"), Toast.LENGTH_SHORT).show()
            config = WifiRepository.hotspotConfig(context)
        }
    }
    ScreenScaffold(title = tr("Hotspot"), onBack = onBack) { padding ->
        PageColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
        ) {
            item { SettingsGroup { ToggleRow(QuickToggle.Hotspot, toggles[QuickToggle.Hotspot] == true, tr("Enabled")) } }
            val c = config
            if (!loaded) loadingSkeleton(4, 3)
            if (loaded && c == null) {
                if (Build.VERSION.SDK_INT >= 30) loadFailed()
                else item { Hint(tr("On this Android version, the name and password can only be changed in Android's hotspot settings.")) }
            }
            if (c != null) {
                val security = c.optInt("security", 1)
                item {
                    SectionHeader(tr("Network"))
                    SettingsGroup {
                        NavigationRow(title = tr("Hotspot name"), summary = c.optString("ssid"), icon = Icons.Rounded.Badge, showChevron = false, onClick = { editing = "ssid" })
                        ChoiceRow(
                            title = tr("Security"),
                            icon = Icons.Rounded.Lock,
                            options = listOf(0 to tr("Open (no password)"), 1 to "WPA2", 2 to "WPA2/WPA3", 3 to "WPA3"),
                            selected = security,
                            onSelect = { v ->
                                // A secured hotspot needs a password: open the editor when there's none yet.
                                if (v != 0 && c.optString("password").length < 8) editing = "password:$v"
                                else save(JSONObject().put("security", v).put("password", c.optString("password")))
                            }, adb = apAdb(JSONObject().put("security", security).put("password", c.optString("password"))),
                        )
                        if (security != 0) {
                            NavigationRow(title = tr("Password"), summary = c.optString("password"), icon = Icons.Rounded.Key, showChevron = false, onClick = { editing = "password:$security" })
                        }
                        ChoiceRow(
                            title = tr("Band"),
                            icon = Icons.Rounded.Router,
                            options = buildList {
                                add(1 to tr("2.4 GHz"))
                                if (c.optBoolean("supported5")) { add(2 to "5 GHz"); add(3 to "2.4 or 5 GHz") }
                                if (c.optBoolean("supported6")) add(4 to "6 GHz")
                            },
                            selected = c.optInt("band", 1),
                            onSelect = { v -> save(JSONObject().put("band", v)) }, adb = apAdb(JSONObject().put("band", c.optInt("band", 1))),
                        )
                    }
                }
                item {
                    SectionHeader(tr("Advanced"))
                    SettingsGroup {
                        SwitchRow(
                            title = tr("Hide hotspot name"), summary = tr("Devices must type the name to connect"), icon = Icons.Rounded.VisibilityOff,
                            checked = c.optBoolean("hidden"), onCheckedChange = { v -> save(JSONObject().put("hidden", v)) }, adb = apAdb(JSONObject().put("hidden", c.optBoolean("hidden"))),
                        )
                        SwitchRow(
                            title = tr("Turn off automatically"), summary = tr("When no devices are connected for a while"), icon = Icons.Rounded.TimerOff,
                            checked = c.optBoolean("autoShutdown"), onCheckedChange = { v -> save(JSONObject().put("autoShutdown", v)) }, adb = apAdb(JSONObject().put("autoShutdown", c.optBoolean("autoShutdown"))),
                        )
                        ChoiceRow(
                            title = tr("Maximum connected devices"), icon = Icons.Rounded.Group,
                            options = listOf(0 to tr("No limit")) + (1..10).map { it to "$it" },
                            selected = c.optInt("maxClients"),
                            onSelect = { v -> save(JSONObject().put("maxClients", v)) }, adb = apAdb(JSONObject().put("maxClients", c.optInt("maxClients"))),
                        )
                        if (c.has("macRandom")) ChoiceRow(
                            title = tr("Hotspot MAC address"), icon = Icons.Rounded.Shuffle,
                            options = listOf(0 to tr("Device MAC"), 1 to tr("Randomized (stays the same)"), 2 to tr("Randomized each time")),
                            selected = c.optInt("macRandom"),
                            onSelect = { v -> save(JSONObject().put("macRandom", v)) }, adb = apAdb(JSONObject().put("macRandom", c.optInt("macRandom"))),
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.size(12.dp))
                SettingsGroup {
                    NavigationRow(
                        title = tr("Android's hotspot settings"),
                        summary = tr("USB, Bluetooth and Ethernet tethering"),
                        icon = Icons.Rounded.WifiTethering,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                        onClick = { openSystemPage(context, listOf("android.settings.TETHER_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS), "Hotspot") },
                    )
                }
            }
        }
    }

    editing?.let { what ->
        val c = config ?: return@let
        val isName = what == "ssid"
        var text by remember(what) { mutableStateOf(if (isName) c.optString("ssid") else c.optString("password")) }
        val valid = if (isName) text.isNotBlank() && text.toByteArray().size <= 32 else text.length in 8..63
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (isName) tr("Hotspot name") else tr("Password")) },
            text = {
                OutlinedTextField(
                    text, { text = it }, singleLine = true, isError = !valid,
                    supportingText = { Text(if (isName) tr("Up to 32 characters") else "8 to 63 characters") },
                )
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = {
                    editing = null
                    save(
                        if (isName) JSONObject().put("ssid", text)
                        else JSONObject().put("security", what.substringAfter(':').toInt()).put("password", text),
                    )
                }) { Text(tr("Save")) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(tr("Cancel")) } },
        )
    }
}

/** A hotspot setting through the Wi-Fi helper: apset takes the change as Base64 JSON. */
private fun apAdb(change: JSONObject) = helperAdb(WifiMain::class.java, "apget",
    "apset " + Base64.encodeToString(change.toString().toByteArray(), Base64.NO_WRAP))
