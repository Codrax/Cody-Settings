package com.codrutsoft.codysettings.feature.settings.tiles

import com.codrutsoft.codysettings.core.logging.tr

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.routeIntent
import com.codrutsoft.codysettings.feature.settings.HotspotState
import com.codrutsoft.codysettings.feature.settings.QuickToggle
import com.codrutsoft.codysettings.feature.settings.R
import com.codrutsoft.codysettings.feature.settings.RingerMode
import com.codrutsoft.codysettings.feature.settings.Sim
import com.codrutsoft.codysettings.feature.settings.helperCommand
import com.codrutsoft.codysettings.feature.settings.readSims
import com.codrutsoft.codysettings.feature.settings.ringerModes
import com.codrutsoft.codysettings.feature.settings.setRingerMode
import com.codrutsoft.codysettings.feature.settings.shell.SimMain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** A Quick Settings tile the user can turn on in the app. */
enum class QuickTile(val label: String, val icon: Int, val service: Class<out TileService>) {
    Wifi(tr("Wi-Fi"), R.drawable.ic_tile_wifi, WifiTile::class.java),
    Bluetooth(tr("Bluetooth"), R.drawable.ic_tile_bluetooth, BluetoothTile::class.java),
    Nfc("NFC", R.drawable.ic_tile_nfc, NfcTile::class.java),
    Hotspot(tr("Hotspot"), R.drawable.ic_tile_hotspot, HotspotTile::class.java),
    FlightMode(tr("Flight mode"), R.drawable.ic_tile_flight, FlightModeTile::class.java),
    MobileData(tr("Mobile data"), R.drawable.ic_tile_data, MobileDataTile::class.java),
    Files(tr("Files"), R.drawable.ic_tile_files, FilesTile::class.java),
    Apps(tr("Apps"), R.drawable.ic_tile_apps, AppsTile::class.java),
    Settings(tr("Settings"), R.drawable.ic_tile_settings, SettingsTile::class.java),
    SoundMode(tr("Sound mode"), R.drawable.ic_tile_sound, SoundModeTile::class.java),
    Sim1(tr("SIM %1\$s", 1), R.drawable.ic_tile_sim, Sim1Tile::class.java),
    Sim2(tr("SIM %1\$s", 2), R.drawable.ic_tile_sim, Sim2Tile::class.java),
    UsbDebugging(tr("USB debugging"), R.drawable.ic_tile_usb, UsbDebuggingTile::class.java),
    Animations(tr("Animations"), R.drawable.ic_tile_animation, AnimationsTile::class.java),
    ;

    /** Whether this phone has what the tile switches. [sims] null = not known (yet). */
    internal fun exists(context: Context, sims: List<Sim>?): Boolean = when (this) {
        Wifi -> QuickToggle.Wifi.available(context)
        Bluetooth -> QuickToggle.Bluetooth.available(context)
        Nfc -> QuickToggle.Nfc.available(context)
        MobileData -> QuickToggle.MobileData.available(context)
        Sim1, Sim2 -> sims.orEmpty().any { it.active && it.canTurnOff && it.slot == if (this == Sim1) 0 else 1 }
        else -> true
    }

    private fun component(context: Context) = ComponentName(context, service)

    fun isEnabled(context: Context) =
        context.packageManager.getComponentEnabledSetting(component(context)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    fun setEnabled(context: Context, on: Boolean) = context.packageManager.setComponentEnabledSetting(
        component(context),
        if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        PackageManager.DONT_KILL_APP,
    )

    /** Asks Android to put the tile in the Quick Settings panel (13+); elsewhere the user adds it from the edit panel. */
    fun requestAdd(context: Context, onResult: (Int) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        context.getSystemService(StatusBarManager::class.java).requestAddTileService(
            component(context), label, Icon.createWithResource(context, icon), context.mainExecutor, onResult,
        )
    }
}

/** A tile that shows a state and changes it through Shizuku (or root). */
internal abstract class StateTile(private val tile: QuickTile) : TileService() {
    protected val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Null = nothing to switch on this phone. */
    protected abstract fun isOn(): Boolean?
    protected abstract suspend fun change(on: Boolean): Boolean
    /** Reads what only the shell can tell. */
    protected open suspend fun refresh() {}
    /** Ask to unlock the phone first. */
    protected open val needsUnlock = false
    /** Some settings can be changed without the shell. */
    protected open val needsShell = true
    protected open fun decorate(t: Tile) {}

    override fun onStartListening() {
        update()
        scope.launch { awaitShell(); refresh(); update() }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** Shizuku connects a moment after the app's process starts. */
    private suspend fun awaitShell(): Boolean =
        withTimeoutOrNull(2_000) { while (!ShizukuShell.isAvailable) delay(100); true } ?: false

    protected fun update() {
        val t = qsTile ?: return
        t.label = tile.label
        t.state = when (isOn()) { true -> Tile.STATE_ACTIVE; false -> Tile.STATE_INACTIVE; null -> Tile.STATE_UNAVAILABLE }
        decorate(t)
        t.updateTile()
    }

    override fun onClick() {
        if (needsUnlock && isLocked) unlockAndRun { click() } else click()
    }

    private fun click() {
        val on = qsTile?.state != Tile.STATE_ACTIVE
        scope.launch {
            if (needsShell && !awaitShell()) {
                Toast.makeText(this@StateTile, tr("%1\$s: needs Shizuku (or root)", tile.label), Toast.LENGTH_SHORT).show()
                return@launch
            }
            qsTile?.let { it.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE; it.updateTile() }
            // Closing the panel ends this service; the change must still finish.
            val ok = withContext(NonCancellable) { change(on) }
            if (!ok) Toast.makeText(this@StateTile, tr("%1\$s: couldn't change it", tile.label), Toast.LENGTH_LONG).show()
            delay(1_500) // the switch takes a moment to report its new state
            refresh()
            update()
        }
    }
}

/** Shows a [QuickToggle] and flips it. */
internal abstract class ToggleTile(tile: QuickTile, private val toggle: QuickToggle) : StateTile(tile) {
    override fun isOn() = toggle.read(this)
    override suspend fun change(on: Boolean) = ShizukuShell.run(toggle.command(this, on)).ok
    override suspend fun refresh() { if (toggle == QuickToggle.Hotspot) HotspotState.readFromShell() }
}

/**
 * Settings.Global keys written by the app itself. Turning off USB debugging can stop Shizuku, so the shell may be
 * gone when it's time to turn it back on; the permission, granted through the shell once, stays.
 */
internal abstract class GlobalTile(tile: QuickTile) : StateTile(tile) {
    private fun granted() = checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED
    override val needsShell get() = !granted()
    protected suspend fun put(vararg values: Pair<String, String>): Boolean {
        if (!granted()) ShizukuShell.run("pm grant $packageName $PERMISSION")
        return runCatching { values.all { (k, v) -> Settings.Global.putString(contentResolver, k, v) } }
            .onFailure { AppLog.w("Tiles", "${values.first().first}: ${it.message}") }.getOrDefault(false)
    }

    private companion object { const val PERMISSION = "android.permission.WRITE_SECURE_SETTINGS" }
}

internal class UsbDebuggingTile : GlobalTile(QuickTile.UsbDebugging) {
    override val needsUnlock = true
    override fun isOn() = Settings.Global.getInt(contentResolver, Settings.Global.ADB_ENABLED, 0) != 0
    override suspend fun change(on: Boolean) = put(Settings.Global.ADB_ENABLED to if (on) "1" else "0")
}

/** On = animations play. */
internal class AnimationsTile : GlobalTile(QuickTile.Animations) {
    private val keys = listOf(Settings.Global.WINDOW_ANIMATION_SCALE, Settings.Global.TRANSITION_ANIMATION_SCALE, Settings.Global.ANIMATOR_DURATION_SCALE)
    override fun isOn() = keys.any { Settings.Global.getFloat(contentResolver, it, 1f) != 0f }
    override suspend fun change(on: Boolean) = put(*keys.map { it to if (on) "1" else "0" }.toTypedArray())
}

/** Goes through Sound, Vibrate (with a vibrator) and Mute. */
internal class SoundModeTile : StateTile(QuickTile.SoundMode) {
    override fun isOn() = RingerMode.read(this) != RingerMode.Mute
    override suspend fun change(on: Boolean): Boolean {
        val modes = ringerModes(this)
        val next = modes[(modes.indexOf(RingerMode.read(this)) + 1) % modes.size]
        setRingerMode(this, next)
        delay(300)
        update()
        return true // setRingerMode tells when it fails
    }

    override fun decorate(t: Tile) {
        val mode = RingerMode.read(this)
        t.label = mode.label
        t.icon = Icon.createWithResource(this, when (mode) {
            RingerMode.Sound -> R.drawable.ic_tile_sound
            RingerMode.Vibrate -> R.drawable.ic_tile_vibrate
            RingerMode.Mute -> R.drawable.ic_tile_mute
        })
    }
}

/** Turns the SIM in [slot] on or off. */
internal abstract class SimTile(tile: QuickTile, private val slot: Int) : StateTile(tile) {
    private var sim: Sim? = null
    private var read = false
    override val needsUnlock = true
    // Until it's read (or without Shizuku) it stays tappable: the tap says what's missing.
    override fun isOn(): Boolean? = if (!read) false else sim?.on
    override suspend fun refresh() {
        val s = readSims(this) ?: return
        sim = s.sims.firstOrNull { it.active && it.slot == slot && it.canTurnOff }
        read = true
    }

    override suspend fun change(on: Boolean): Boolean {
        if (!read) refresh()
        val s = sim ?: return false
        // The tile may have been tapped before the SIM was read, so go by the SIM.
        return ShizukuShell.run("${helperCommand(this, SimMain::class.java)} power ${s.id} ${if (s.on) 0 else 1}").ok
    }

    override fun decorate(t: Tile) {
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = sim?.name
    }
}

/** Opens a page of the app. */
abstract class LinkTile(private val route: String?) : TileService() {
    override fun onStartListening() {
        qsTile?.let { it.state = Tile.STATE_INACTIVE; it.updateTile() }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = if (route != null) routeIntent(this, route)
        else (packageManager.getLaunchIntentForPackage(packageName) ?: return)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, route.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION") startActivityAndCollapse(intent)
        }
    }
}

internal class WifiTile : ToggleTile(QuickTile.Wifi, QuickToggle.Wifi)
internal class BluetoothTile : ToggleTile(QuickTile.Bluetooth, QuickToggle.Bluetooth)
internal class NfcTile : ToggleTile(QuickTile.Nfc, QuickToggle.Nfc)
internal class HotspotTile : ToggleTile(QuickTile.Hotspot, QuickToggle.Hotspot)
internal class FlightModeTile : ToggleTile(QuickTile.FlightMode, QuickToggle.FlightMode)
internal class MobileDataTile : ToggleTile(QuickTile.MobileData, QuickToggle.MobileData)
class FilesTile : LinkTile("other/Files")
class AppsTile : LinkTile("apps")
/** The app, where it was left. */
class SettingsTile : LinkTile(null)
internal class Sim1Tile : SimTile(QuickTile.Sim1, 0)
internal class Sim2Tile : SimTile(QuickTile.Sim2, 1)
