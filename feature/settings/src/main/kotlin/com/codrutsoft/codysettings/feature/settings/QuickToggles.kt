package com.codrutsoft.codysettings.feature.settings

import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.runtime.collectAsState
import com.codrutsoft.codysettings.feature.settings.shell.TetherMain
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import android.content.IntentFilter
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.nfc.NfcAdapter
import android.os.Handler
import android.os.Looper
import android.os.Vibrator
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell

/**
 * On/off switches shown next to some Settings rows, run through Shizuku.
 * Commands and the Settings.Global keys were checked on Android 17 (emulator):
 * each command flips its key, and the key reads back 1/0.
 * NFC couldn't be checked there (no NFC hardware), so it's marked experimental.
 * Hotspot has no shell command, so [TetherMain] (run in the shell process) calls the tethering
 * service directly; `$TETHER` is replaced by the command that starts it. Checked on Android 17.
 */
internal enum class QuickToggle(
    val label: String,
    /** Settings.Global key holding 1/0, or null when read another way. */
    val globalKey: String?,
    val on: String,
    val off: String,
    val feature: String? = null,
    val experimental: Boolean = false,
) {
    Wifi(tr("Wi-Fi"), Settings.Global.WIFI_ON, "cmd wifi set-wifi-enabled enabled", "cmd wifi set-wifi-enabled disabled", PackageManager.FEATURE_WIFI),
    MobileData(tr("Mobile data"), "mobile_data", "svc data enable", "svc data disable", PackageManager.FEATURE_TELEPHONY_DATA),
    Bluetooth(tr("Bluetooth"), Settings.Global.BLUETOOTH_ON, "cmd bluetooth_manager enable", "cmd bluetooth_manager disable", PackageManager.FEATURE_BLUETOOTH),
    // Straight to the NFC service: `svc nfc` gets killed (exit 137) on some phones.
    Nfc("NFC", null, "\$NFC enable", "\$NFC disable", PackageManager.FEATURE_NFC, experimental = true),
    FlightMode(tr("Flight mode"), Settings.Global.AIRPLANE_MODE_ON, "cmd connectivity airplane-mode enable", "cmd connectivity airplane-mode disable"),
    Hotspot(tr("Hotspot"), null, "\$TETHER start", "\$TETHER stop", PackageManager.FEATURE_WIFI),
    ;

    /** The shell command for turning this on or off. */
    fun command(context: Context, on: Boolean): String =
        (if (on) this.on else off).replace("\$TETHER", tetherCommand(context))
            .replace("\$NFC", helperCommand(context, com.codrutsoft.codysettings.feature.settings.shell.NfcMain::class.java))

    /** adb commands for the long-press menu; "set" puts it in the state [on]. */
    fun adb(on: Boolean): com.codrutsoft.codysettings.core.ui.AdbCommand = when (this) {
        Nfc -> com.codrutsoft.codysettings.core.ui.helperAdb(com.codrutsoft.codysettings.feature.settings.shell.NfcMain::class.java, null, if (on) "enable" else "disable")
        Hotspot -> com.codrutsoft.codysettings.core.ui.helperAdb(com.codrutsoft.codysettings.feature.settings.shell.TetherMain::class.java, null, if (on) "start" else "stop")
        else -> com.codrutsoft.codysettings.core.ui.shellAdb(globalKey?.let { "settings get global $it" }, if (on) this.on else off)
    }

    fun available(context: Context): Boolean = feature == null || context.packageManager.hasSystemFeature(feature)

    fun read(context: Context): Boolean = when {
        globalKey != null -> Settings.Global.getInt(context.contentResolver, globalKey, 0) != 0
        this == Nfc -> NfcAdapter.getDefaultAdapter(context)?.isEnabled == true
        this == Hotspot -> HotspotState.on.value
        else -> false
    }
}

/** Ringer modes, in the order the Sounds button cycles through them. Values match Settings.Global.MODE_RINGER. */
internal enum class RingerMode(val label: String, val value: Int, val command: String) {
    Sound(tr("Sound"), 2, "NORMAL"),
    Vibrate(tr("Vibrate"), 1, "VIBRATE"),
    Mute(tr("Mute"), 0, "SILENT"),
    ;

    companion object {
        fun of(value: Int) = entries.firstOrNull { it.value == value } ?: Sound
    }
}

/** Calls [onChange] when any of [keys] changes in Settings.Global, and when the screen comes back. */
@Composable
private fun WatchGlobal(keys: List<String>, onChange: () -> Unit) {
    val context = LocalContext.current
    DisposableEffect(keys) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = onChange()
        }
        keys.forEach { context.contentResolver.registerContentObserver(Settings.Global.getUriFor(it), false, observer) }
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    LifecycleResumeEffect(keys) {
        onChange()
        onPauseOrDispose { }
    }
}

/** Live on/off state of every available toggle. */
@Composable
internal fun rememberToggleStates(): State<Map<QuickToggle, Boolean>> {
    val context = LocalContext.current
    val available = remember { QuickToggle.entries.filter { it.available(context) } }
    val state = remember { mutableStateOf(available.associateWith { it.read(context) }) }
    val reread = { state.value = available.associateWith { it.read(context) } }
    WatchGlobal(available.mapNotNull { it.globalKey }, reread)
    val resumed = com.codrutsoft.codysettings.core.ui.resumeCount()
    LaunchedEffect(resumed) { if (resumed > 0) reread() }
    // NFC has no setting to watch; its on/off broadcast says when it changed.
    if (QuickToggle.Nfc in available) {
        DisposableEffect(Unit) {
            val receiver = object : android.content.BroadcastReceiver() {
                override fun onReceive(c: Context, i: android.content.Intent) = reread()
            }
            ContextCompat.registerReceiver(
                context, receiver, // Exported: the NFC service (not Android itself) sends it. It's a protected broadcast, so no app can fake it.
                android.content.IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED,
            )
            onDispose { context.unregisterReceiver(receiver) }
        }
    }
    if (QuickToggle.Hotspot in available) {
        WatchHotspot()
        val hotspot = HotspotState.on.value
        LaunchedEffect(hotspot) { reread() }
    }
    return state
}

/** Command that runs [TetherMain] in the shell process, from this app's APK. */
internal fun tetherCommand(context: Context): String = helperCommand(context, TetherMain::class.java)

/** Runs [main] (a class with a static main) from our APK in the shell process, through Shizuku or root. */
internal fun helperCommand(context: Context, main: Class<*>): String {
    val apk = context.applicationInfo.sourceDir.replace("'", "'\\''")
    return "CLASSPATH='$apk' app_process /system/bin ${main.name}"
}

/** Hotspot on/off: read once through the shell, then kept current by the system's broadcasts. */
internal object HotspotState {
    val on = mutableStateOf(false)
    private const val ACTION = "android.net.wifi.WIFI_AP_STATE_CHANGED"
    private const val EXTRA_STATE = "wifi_state"
    private const val ENABLED = 13
    private const val DISABLED = 11

    /** One per screen that shows the switch (a receiver can only be registered once). */
    fun newReceiver() = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(EXTRA_STATE, -1)) {
                ENABLED -> on.value = true
                DISABLED -> on.value = false
            }
        }
    }
    val filter = IntentFilter(ACTION)

    /** `dumpsys tethering` lists each interface; Wi-Fi ones (wlan*) in TetheredState mean the hotspot is on. */
    suspend fun readFromShell() {
        if (!ShizukuShell.isAvailable) return
        val r = ShizukuShell.run("dumpsys tethering")
        if (r.ok) on.value = Regex("""wlan\d+ - TetheredState""").containsMatchIn(r.output)
    }
}

@Composable
private fun WatchHotspot() {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val receiver = HotspotState.newReceiver()
        val sticky = ContextCompat.registerReceiver(context, receiver, HotspotState.filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        if (sticky != null) receiver.onReceive(context, sticky)
        onDispose { context.unregisterReceiver(receiver) }
    }
    LaunchedEffect(com.codrutsoft.codysettings.core.ui.resumeCount()) { HotspotState.readFromShell() }
}

@Composable
internal fun rememberRingerMode(): State<RingerMode> {
    val context = LocalContext.current
    val read = { RingerMode.of(Settings.Global.getInt(context.contentResolver, Settings.Global.MODE_RINGER, 2)) }
    val state = remember { mutableStateOf(read()) }
    WatchGlobal(listOf(Settings.Global.MODE_RINGER)) { state.value = read() }
    return state
}

/** The ringer modes this phone offers (no Vibrate without a vibrator). */
internal fun ringerModes(context: Context): List<RingerMode> {
    val vibrator = context.getSystemService(Vibrator::class.java)
    return if (vibrator?.hasVibrator() == true) RingerMode.entries else listOf(RingerMode.Sound, RingerMode.Mute)
}

/** Bumped after every command finishes, so switches waiting on a change can settle. */
internal val commandsDone = mutableIntStateOf(0)

internal suspend fun runToggle(context: Context, label: String, command: String, afterwards: suspend () -> Unit = {}) {
    if (!ShizukuShell.isAvailable) {
        Toast.makeText(context, tr("%1\$s: needs Shizuku (or root)", label), Toast.LENGTH_SHORT).show()
        commandsDone.intValue++
        return
    }
    AppLog.i("Settings", "$label: $command")
    val r = ShizukuShell.run(command)
    if (!r.ok) {
        AppLog.w("Settings", "$label failed: ${r.message}")
        Toast.makeText(context, "$label: ${r.message.ifBlank { "couldn't change it" }}", Toast.LENGTH_LONG).show()
    }
    afterwards()
    commandsDone.intValue++
}

/** Key for a page's reads: changes when Shizuku connects and each time the app comes back to the front. */
@Composable internal fun reloadKey(): Any = shizukuReady() to com.codrutsoft.codysettings.core.ui.resumeCount()

/** True once Shizuku (or root) is connected; pages key their first read on it, so they load as soon as it connects. */
@Composable internal fun shizukuReady(): Boolean =
    com.codrutsoft.codysettings.core.shizuku.ShizukuManager.state.collectAsState().value is com.codrutsoft.codysettings.core.shizuku.ShizukuState.Granted
