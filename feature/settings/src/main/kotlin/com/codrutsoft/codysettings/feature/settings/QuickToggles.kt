package com.codrutsoft.codysettings.feature.settings

import android.media.AudioManager
import android.os.Build.VERSION.SDK_INT
import com.codrutsoft.codysettings.core.ui.AdbCommand
import com.codrutsoft.codysettings.feature.settings.shell.NfcMain
import com.codrutsoft.codysettings.core.shizuku.ShizukuManager
import com.codrutsoft.codysettings.core.shizuku.ShizukuState
import com.codrutsoft.codysettings.core.ui.helperAdb
import com.codrutsoft.codysettings.core.ui.resumeCount
import com.codrutsoft.codysettings.core.ui.shellAdb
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * On/off switches shown next to some Settings rows, run through Shizuku.
 * Commands and the Settings.Global keys were checked on Android 17 (emulator):
 * each command flips its key, and the key reads back 1/0.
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
) {
    Wifi(tr("Wi-Fi"), Settings.Global.WIFI_ON, if (SDK_INT >= 30) "cmd wifi set-wifi-enabled enabled" else "svc wifi enable",
        if (SDK_INT >= 30) "cmd wifi set-wifi-enabled disabled" else "svc wifi disable", PackageManager.FEATURE_WIFI),
    MobileData(tr("Mobile data"), "mobile_data", "svc data enable", "svc data disable", if (SDK_INT >= 33) PackageManager.FEATURE_TELEPHONY_DATA else PackageManager.FEATURE_TELEPHONY),
    Bluetooth(tr("Bluetooth"), Settings.Global.BLUETOOTH_ON, if (SDK_INT >= 33) "cmd bluetooth_manager enable" else "svc bluetooth enable",
        if (SDK_INT >= 33) "cmd bluetooth_manager disable" else "svc bluetooth disable", PackageManager.FEATURE_BLUETOOTH),
    // Straight to the NFC service: `svc nfc` gets killed (exit 137) on some phones.
    Nfc("NFC", null, "\$NFC enable", "\$NFC disable", PackageManager.FEATURE_NFC),
    FlightMode(tr("Flight mode"), Settings.Global.AIRPLANE_MODE_ON, "cmd connectivity airplane-mode enable", "cmd connectivity airplane-mode disable"),
    Hotspot(tr("Hotspot"), null, "\$TETHER start", "\$TETHER stop", PackageManager.FEATURE_WIFI),
    ;

    /** The shell command for turning this on or off. */
    fun command(context: Context, on: Boolean): String =
        (if (on) this.on else off).replace("\$TETHER", tetherCommand(context))
            .replace("\$NFC", helperCommand(context, NfcMain::class.java))

    /** adb commands for the long-press menu; "set" puts it in the state [on]. */
    fun adb(on: Boolean): AdbCommand = when (this) {
        Nfc -> helperAdb(NfcMain::class.java, null, if (on) "enable" else "disable")
        Hotspot -> helperAdb(TetherMain::class.java, null, if (on) "start" else "stop")
        else -> shellAdb(globalKey?.let { "settings get global $it" }, if (on) this.on else off)
    }

    fun available(context: Context): Boolean = feature == null || context.packageManager.hasSystemFeature(feature)

    fun read(context: Context): Boolean = when {
        // 3 = off because of flight mode; older Android keeps it after flight mode ends, with Wi-Fi back on.
        this == Wifi && Settings.Global.getInt(context.contentResolver, Settings.Global.WIFI_ON, 0) == 3 ->
            Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 0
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

        /** On older Android, Mute is Do not disturb with the ringer setting left alone; only the audio service tells. */
        fun read(context: Context): RingerMode =
            if (SDK_INT < 31) of(context.getSystemService(AudioManager::class.java).ringerMode)
            else of(Settings.Global.getInt(context.contentResolver, Settings.Global.MODE_RINGER, 2))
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
    val resumed = resumeCount()
    LaunchedEffect(resumed) { if (resumed > 0) reread() }
    // NFC has no setting to watch; its on/off broadcast says when it changed.
    if (QuickToggle.Nfc in available) {
        DisposableEffect(Unit) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) = reread()
            }
            ContextCompat.registerReceiver(
                context, receiver, // Exported: the NFC service (not Android itself) sends it. It's a protected broadcast, so no app can fake it.
                IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED,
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
        query()?.let { on.value = it }
    }

    /**
     * Waits until the hotspot is [target]: the start and stop commands return before it's really up or down.
     * Reads that still show the old state are ignored, so switches don't jump back while waiting.
     */
    suspend fun awaitState(target: Boolean) {
        val reached = withTimeoutOrNull(5_000) {
            while (on.value != target) {
                if (query() == target) on.value = target else delay(200)
            }
            true
        }
        if (reached == null) readFromShell()
    }

    private suspend fun query(): Boolean? {
        if (!ShizukuShell.isAvailable) return null
        // Tethering was part of the connectivity service before Android 11.
        val r = ShizukuShell.run(if (SDK_INT >= 30) "dumpsys tethering" else "dumpsys connectivity tethering")
        return if (r.ok) Regex("""wlan\d+ - TetheredState""").containsMatchIn(r.output) else null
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
    LaunchedEffect(resumeCount()) { HotspotState.readFromShell() }
}

@Composable
internal fun rememberRingerMode(): State<RingerMode> {
    val context = LocalContext.current
    val read = { RingerMode.read(context) }
    val state = remember { mutableStateOf(read()) }
    WatchGlobal(listOf(Settings.Global.MODE_RINGER, "zen_mode")) { state.value = read() }
    return state
}

/** The ringer modes this phone offers (no Vibrate without a vibrator). */
internal fun ringerModes(context: Context): List<RingerMode> {
    val vibrator = context.getSystemService(Vibrator::class.java)
    return if (vibrator?.hasVibrator() == true) RingerMode.entries else listOf(RingerMode.Sound, RingerMode.Mute)
}

/** Bumped after every command finishes, so switches waiting on a change can settle. */
internal val commandsDone = mutableIntStateOf(0)

/** Sets the sound mode: through the shell, or from the app where the audio service has no such command (older Android). */
internal suspend fun setRingerMode(context: Context, mode: RingerMode) =
    runToggle(context, tr("Sound mode"), "cmd audio set-ringer-mode ${mode.command}") {
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio.ringerMode != mode.value) {
            // Mute counts as Do not disturb, which apps need access to change.
            if (mode == RingerMode.Mute) ShizukuShell.run("cmd notification allow_dnd ${context.packageName}")
            runCatching { audio.ringerMode = mode.value }.onFailure { AppLog.w("Settings", "Sound mode: ${it.message}") }
        }
    }

internal suspend fun runToggle(context: Context, label: String, command: String, afterwards: suspend (ok: Boolean) -> Unit = {}) {
    if (!ShizukuShell.isAvailable) {
        Toast.makeText(context, tr("%1\$s: needs Shizuku (or root)", label), Toast.LENGTH_SHORT).show()
        commandsDone.intValue++
        return
    }
    AppLog.i("Settings", "$label: $command")
    val r = ShizukuShell.run(command)
    if (!r.ok) {
        AppLog.w("Settings", "$label failed: ${r.message}")
        Toast.makeText(context, tr("%1\$s: couldn't change it", label), Toast.LENGTH_LONG).show()
    }
    afterwards(r.ok)
    commandsDone.intValue++
}

/** Key for a page's reads: changes when Shizuku connects and each time the app comes back to the front. */
@Composable internal fun reloadKey(): Any = shizukuReady() to resumeCount()

/** True once Shizuku (or root) is connected; pages key their first read on it, so they load as soon as it connects. */
@Composable internal fun shizukuReady(): Boolean =
    ShizukuManager.state.collectAsState().value is ShizukuState.Granted
