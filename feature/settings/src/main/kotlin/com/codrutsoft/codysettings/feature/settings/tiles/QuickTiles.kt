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
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.routeIntent
import com.codrutsoft.codysettings.feature.settings.HotspotState
import com.codrutsoft.codysettings.feature.settings.QuickToggle
import com.codrutsoft.codysettings.feature.settings.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    ;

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

/** Shows a [QuickToggle] and flips it through Shizuku (or root). */
internal abstract class ToggleTile(private val toggle: QuickToggle) : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onStartListening() {
        update()
        if (toggle == QuickToggle.Hotspot) scope.launch { HotspotState.readFromShell(); update() }
    }

    private fun update() {
        val tile = qsTile ?: return
        tile.state = if (toggle.read(this)) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    override fun onClick() {
        if (!ShizukuShell.isAvailable) {
            Toast.makeText(this, tr("%1\$s: needs Shizuku (or root)", toggle.label), Toast.LENGTH_SHORT).show()
            return
        }
        val on = qsTile?.state != Tile.STATE_ACTIVE
        qsTile?.let { it.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE; it.updateTile() }
        scope.launch {
            val r = ShizukuShell.run(toggle.command(this@ToggleTile, on))
            if (!r.ok) Toast.makeText(this@ToggleTile, tr("%1\$s: couldn't change it", toggle.label), Toast.LENGTH_LONG).show()
            delay(1_500) // the switch takes a moment to report its new state
            if (toggle == QuickToggle.Hotspot) HotspotState.readFromShell()
            update()
        }
    }
}

/** Opens a page of the app. */
abstract class LinkTile(private val route: String) : TileService() {
    override fun onStartListening() {
        qsTile?.let { it.state = Tile.STATE_INACTIVE; it.updateTile() }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = routeIntent(this, route)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, route.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION") startActivityAndCollapse(intent)
        }
    }
}

internal class WifiTile : ToggleTile(QuickToggle.Wifi)
internal class BluetoothTile : ToggleTile(QuickToggle.Bluetooth)
internal class NfcTile : ToggleTile(QuickToggle.Nfc)
internal class HotspotTile : ToggleTile(QuickToggle.Hotspot)
internal class FlightModeTile : ToggleTile(QuickToggle.FlightMode)
internal class MobileDataTile : ToggleTile(QuickToggle.MobileData)
class FilesTile : LinkTile("other/Files")
class AppsTile : LinkTile("apps")
