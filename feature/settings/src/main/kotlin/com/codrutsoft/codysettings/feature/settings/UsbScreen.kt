package com.codrutsoft.codysettings.feature.settings

import com.codrutsoft.codysettings.core.ui.shellAdb

import com.codrutsoft.codysettings.core.logging.tr

import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.core.ui.settingsAdb
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.launch

/** What a USB cable is used for. "" = charging only. ncm is the newer tethering some phones use. */
internal val USB_MODES = listOf("" to tr("Charging only"), "mtp" to tr("File transfer (MTP)"), "ptp" to tr("Photo transfer (PTP)"), "rndis" to tr("USB tethering"), "midi" to "MIDI")

private class UsbState(
    val connected: Boolean, val current: String, val default: String, val speed: String?,
    val debugging: Boolean, val audioRoutingOff: Boolean,
)

/** USB: the mode now, the mode used when you plug in unlocked, USB debugging, USB audio. Read and changed through the shell. */
@Composable
internal fun UsbScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UsbState?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var confirmTethering by remember { mutableStateOf<String?>(null) }
    suspend fun read() {
        val r = ShizukuShell.run(
            "dumpsys usb 2>/dev/null | grep -iE ' connected=|current_functions=|screen_unlocked_functions' | sed 's/^ *//'; " +
                "echo \"speed=$(svc usb getUsbSpeed 2>/dev/null)\"; " +
                "echo \"adb=$(settings get global adb_enabled)\"; echo \"audio=$(settings get secure usb_audio_automatic_routing_disabled)\"",
        )
        state = if (!r.ok) null else {
            val l = r.output.lines().map { it.trim() }
            fun v(prefix: String) = l.firstOrNull { it.startsWith(prefix, ignoreCase = true) }?.substringAfter('=')?.trim()
            fun mode(raw: String?) = raw?.lowercase()?.takeIf { it.isNotBlank() && it != "none" && it != "null" }
                ?.split(',')?.firstOrNull { f -> USB_MODES.any { it.first == f } }.orEmpty()
            UsbState(
                connected = v("connected=") == "true",
                current = mode(v("current_functions=")),
                default = mode(l.firstOrNull { it.contains("screen_unlocked_functions", true) }?.substringAfterLast('=')),
                speed = v("speed=")?.takeIf { it.isNotBlank() && it != "-1" && !it.contains("unknown", true) },
                debugging = v("adb=") == "1",
                audioRoutingOff = v("audio=") == "1",
            )
        }
        loaded = true
    }
    LaunchedEffect(reloadKey()) { read() }
    // Plugging or unplugging a cable: read again, and once more after Android has settled the USB mode.
    androidx.compose.runtime.DisposableEffect(Unit) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context, i: android.content.Intent) {
                if (isInitialStickyBroadcast) return
                scope.launch { read(); kotlinx.coroutines.delay(1_500); read() }
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction("android.hardware.usb.action.USB_STATE")
            addAction(android.content.Intent.ACTION_POWER_CONNECTED)
            addAction(android.content.Intent.ACTION_POWER_DISCONNECTED)
        }
        androidx.core.content.ContextCompat.registerReceiver(context, receiver, filter, androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    fun run(cmd: String, done: String?) = scope.launch {
        val r = ShizukuShell.run(cmd)
        if (!r.ok) Toast.makeText(context, "Couldn't: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
        else if (done != null) Toast.makeText(context, done, Toast.LENGTH_SHORT).show()
        read()
    }

    PageListPublic("USB", onBack) {
        val s = state
        if (!loaded) item { ShellLoading() }
        if (loaded && s == null) item { Hint(tr("Needs Shizuku (or root) to read and change USB settings here")) }
        if (s != null) {
            item {
                SectionHeader(tr("This connection"))
                SettingsGroup {
                    NavigationRow(
                        if (s.connected) tr("Connected") else tr("Not connected"),
                        summary = if (s.connected) s.speed?.let { tr("Speed: %1\$s", it) } ?: tr("Connected to a computer or charger") else tr("Plug in a USB cable to choose what it's used for"),
                        icon = Icons.Rounded.Cable, showChevron = false,
                    )
                    ChoiceRow(tr("Use USB for"), USB_MODES, s.current, { run("svc usb setFunctions $it", null) },
                        icon = Icons.Rounded.Usb, enabled = s.connected,
                        summary = tr("Only while this cable is plugged in"), adb = shellAdb("dumpsys usb | grep -m1 current_functions=", "svc usb setFunctions ${s.current}"))
                }
            }
            item {
                SectionHeader(tr("When you plug in"))
                SettingsGroup {
                    // Anything but "Charging only" makes Android switch USB modes at every lock and unlock, which restarts
                    // adb: Wireless debugging then comes back on a new port and Shizuku stops. USB tethering asks first.
                    ChoiceRow(tr("Default USB configuration"), USB_MODES, s.default,
                        { if (it == "rndis") confirmTethering = it else run("svc usb setScreenUnlockedFunctions $it", null) },
                        summary = tr("Used when you connect USB with the phone unlocked"), icon = Icons.Rounded.Usb, adb = shellAdb("dumpsys usb | grep -m1 screen_unlocked_functions", "svc usb setScreenUnlockedFunctions ${s.default}"))
                }
            }
            item {
                SectionHeader(tr("More"))
                SettingsGroup {
                    SwitchRow(tr("USB debugging"), s.debugging, { on -> run("settings put global adb_enabled ${if (on) 1 else 0}", null) },
                        summary = tr("ADB over a USB cable"), icon = Icons.Rounded.BugReport, adb = settingsAdb("global", "adb_enabled", if (s.debugging) "1" else "0"))
                    SwitchRow(tr("Disable USB audio routing"), s.audioRoutingOff,
                        { on -> run("settings put secure usb_audio_automatic_routing_disabled ${if (on) 1 else 0}", null) },
                        summary = tr("Don't send sound to USB headphones and DACs automatically · experimental"), icon = Icons.Rounded.Headphones,
                        adb = settingsAdb("secure", "usb_audio_automatic_routing_disabled", if (s.audioRoutingOff) "1" else "0"))
                }
            }
        }
    }
    if (confirmTethering != null) UsbTetheringWarning(
        onConfirm = { confirmTethering = null; run("svc usb setScreenUnlockedFunctions rndis", null) },
        onDismiss = { confirmTethering = null },
    )
}
