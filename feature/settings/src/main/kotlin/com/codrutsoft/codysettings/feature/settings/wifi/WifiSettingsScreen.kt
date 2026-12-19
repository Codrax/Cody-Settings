package com.codrutsoft.codysettings.feature.settings.wifi

import com.codrutsoft.codysettings.feature.settings.relatedLinks
import com.codrutsoft.codysettings.feature.settings.RelatedLink
import com.codrutsoft.codysettings.core.ui.helperAdb
import com.codrutsoft.codysettings.core.ui.settingsAdb

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.feature.settings.reloadKey
import com.codrutsoft.codysettings.feature.settings.shizukuReady
import com.codrutsoft.codysettings.core.ui.NavigationRow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Autorenew
import com.codrutsoft.codysettings.core.ui.SectionHeader
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShellResult
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import kotlinx.coroutines.launch

/** Wi-Fi preferences: Hotspot 2.0, WEP and the advanced switches. Each is shown only where this Android has it. */
@Composable
internal fun WifiSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by WifiRepository.snapshot.collectAsState()
    LaunchedEffect(reloadKey()) { WifiRepository.refresh(context) }
    var restarting by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf<Map<String, AdvancedValue>?>(null) }
    LaunchedEffect(reloadKey()) { advanced = WifiRepository.readAdvanced(context) }

    fun change(label: String, action: suspend (Context) -> ShellResult) {
        scope.launch {
            val r = action(context)
            if (!r.ok) Toast.makeText(context, "$label: ${r.message.ifBlank { "couldn't change it" }}", Toast.LENGTH_LONG).show()
            WifiRepository.refresh(context)
            advanced = WifiRepository.readAdvanced(context)
        }
    }

    ScreenScaffold(title = tr("Wi-Fi settings"), onBack = onBack) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
        ) {
            item {
                val snap = snapshot
                if (snap != null && snap.passpoint == null && snap.wepAllowed == null && advanced?.isEmpty() == true) {
                    Text(
                        tr("This Android version doesn't offer these settings."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(32.dp),
                    )
                }
                SettingsGroup {
                    snap?.passpoint?.let { on ->
                        SwitchRow(
                            title = tr("Hotspot 2.0"),
                            summary = tr("Connect to Passpoint networks (airports, cafés, carriers) without signing in"),
                            icon = Icons.Rounded.WifiTethering,
                            checked = on,
                            onCheckedChange = { change(tr("Hotspot 2.0")) { c -> WifiRepository.setPasspoint(c, it) } }, adb = helperAdb(com.codrutsoft.codysettings.feature.settings.shell.WifiMain::class.java, null, "passpoint ${if (on) "on" else "off"}"),
                        )
                    }
                    snap?.wepAllowed?.let { on ->
                        SwitchRow(
                            title = tr("Allow WEP networks"),
                            summary = tr("WEP is old and easy to break; only turn on for devices that need it"),
                            icon = Icons.Rounded.Lock,
                            checked = on,
                            onCheckedChange = { change("WEP") { c -> WifiRepository.setWepAllowed(c, it) } }, adb = helperAdb(com.codrutsoft.codysettings.feature.settings.shell.WifiMain::class.java, null, "wep ${if (on) "on" else "off"}"),
                        )
                    }
                }
            }
            item(key = "restart") {
                SettingsGroup {
                    NavigationRow(
                        title = if (restarting) tr("Restarting Wi-Fi…") else tr("Restart Wi-Fi"),
                        summary = tr("Restarts the Wi-Fi chip and its software; you're reconnected after"),
                        icon = Icons.Rounded.RestartAlt,
                        showChevron = false,
                        enabled = !restarting,
                        onClick = {
                            scope.launch {
                                restarting = true
                                val r = WifiRepository.restartSubsystem(context)
                                Toast.makeText(context, if (r.ok) tr("Wi-Fi is restarting") else tr("Couldn't restart: %1\$s", r.message), Toast.LENGTH_SHORT).show()
                                kotlinx.coroutines.delay(4_000)
                                restarting = false
                                WifiRepository.refresh(context)
                            }
                        },
                    )
                }
            }
            // The header shows right away, with a spinner until the switches are read.
            if (advanced == null) item { SectionHeader(tr("Advanced"), loading = true) }
            advanced?.takeIf { it.isNotEmpty() }?.let { values ->
                item { SectionHeader(tr("Advanced")) }
                item {
                    SettingsGroup {
                        WifiAdvanced.all.forEach { option ->
                            val v = values[option.id] ?: return@forEach
                            SwitchRow(
                                title = option.title,
                                // A key this phone never wrote may not do anything here.
                                summary = if (option.globalKey != null && !v.present) "${option.summary} · experimental" else option.summary,
                                icon = advancedIcon(option),
                                checked = v.on,
                                onCheckedChange = { on -> change(option.title) { c -> WifiRepository.setAdvanced(c, option, on) } }, adb = option.globalKey?.let { settingsAdb("global", it, if (option.inverted != v.on) "1" else "0") } ?: helperAdb(com.codrutsoft.codysettings.feature.settings.shell.WifiMain::class.java, null, "adv-set ${option.id} ${if (v.on) "on" else "off"}"),
                            )
                        }
                    }
                }
            }
            relatedLinks(RelatedLink(tr("Wireless debugging"), tr("Developer"), "settings/Developer"))
        }
    }
}

private fun advancedIcon(option: WifiAdvanced): ImageVector = when (option) {
    WifiAdvanced.Wakeup -> Icons.Rounded.Autorenew
    WifiAdvanced.OpenNotifier -> Icons.Rounded.Notifications
    WifiAdvanced.ScanAlways -> Icons.Rounded.Radar
    WifiAdvanced.D2d -> Icons.Rounded.Devices
    WifiAdvanced.MobileDataAlwaysOn -> Icons.Rounded.SignalCellularAlt
    WifiAdvanced.TetherOffload -> Icons.Rounded.Speed
    WifiAdvanced.Verbose -> Icons.Rounded.BugReport
    WifiAdvanced.Throttle -> Icons.Rounded.Timer
    WifiAdvanced.NonPersistentMac -> Icons.Rounded.Shuffle
    WifiAdvanced.DisplayCertification -> Icons.Rounded.Cast
}
