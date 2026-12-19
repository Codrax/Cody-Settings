package com.codrutsoft.codysettings.feature.settings

import com.codrutsoft.codysettings.core.logging.tr

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.codrutsoft.codysettings.core.ui.LocalSettingsSync
import com.codrutsoft.codysettings.core.ui.rememberPending
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.AppNavigator
import com.codrutsoft.codysettings.core.ui.NavRequest
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import kotlinx.coroutines.launch
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Top of Home: a row of round icon toggles (tap = on/off, long-press = open the page),
 * then the brightness slider underneath. No panel around it.
 */
@Composable
fun CommonSettingsGroup() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toggles by rememberToggleStates()
    val pills = listOf(
        Triple(QuickToggle.Wifi, "settings/Internet/wifi", Icons.Rounded.Wifi),
        Triple(QuickToggle.Bluetooth, "settings/Bluetooth", Icons.Rounded.Bluetooth),
        Triple(QuickToggle.Nfc, "settings/Nfc", Icons.Rounded.Nfc),
        Triple(QuickToggle.MobileData, "settings/Internet/mobile", Icons.Rounded.SignalCellularAlt),
        Triple(QuickToggle.FlightMode, "settings/FlightMode", Icons.Rounded.AirplanemodeActive),
    ).filter { toggles[it.first] != null }
    Column(Modifier.padding(top = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompositionLocalProvider(LocalSettingsSync provides commandsDone.intValue) {
                pills.forEach { (t, route, icon) ->
                    val on = toggles[t] == true
                    val pending = rememberPending(on)
                    val change = rememberToggleChange(t)
                    Pill(
                        icon = icon, label = t.label, on = pending.value ?: on, busy = pending.value != null,
                        onClick = { val next = !(pending.value ?: on); pending.value = next; change(next) },
                        onLongClick = { AppNavigator.go(NavRequest.Open(route)) },
                    )
                }
            }
        }
    }
}

/** A round toggle: filled when on, a faint ring while the change is applied. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.Pill(icon: ImageVector, label: String, on: Boolean, busy: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val bg by animateColorAsState(if (on) MaterialTheme.colorScheme.primary else Color.Transparent, label = "pill")
    val fg by animateColorAsState(if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, label = "pillIcon")
    Box(
        Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(50)).background(bg)
            .combinedClickable(onClickLabel = label, onClick = onClick, onLongClick = onLongClick)
            .semantics { contentDescription = label; stateDescription = if (on) tr("On") else tr("Off") },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = fg)
        if (busy) CircularProgressIndicator(Modifier.size(40.dp), color = fg.copy(alpha = 0.6f), strokeWidth = 2.dp)
    }
}

/**
 * Screen brightness (Settings.System screen_brightness, 0–255) and Adaptive brightness (screen_brightness_mode).
 * The slider follows how bright it looks, not the raw number, like Android's own.
 */
@Composable
internal fun BrightnessRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cr = context.contentResolver
    fun readLevel() = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
    fun readAuto() = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    var level by remember { mutableStateOf(readLevel()) }
    var auto by remember { mutableStateOf(readAuto()) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(Unit) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { level = readLevel(); auto = readAuto() }
        }
        cr.registerContentObserver(Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS), false, observer)
        cr.registerContentObserver(Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE), false, observer)
        onDispose { cr.unregisterContentObserver(observer) }
    }
    fun write(key: String, value: Int) {
        scope.launch {
            val ok = if (Settings.System.canWrite(context)) runCatching { Settings.System.putInt(cr, key, value) }.getOrDefault(false)
            else ShizukuShell.run("settings put system $key $value").ok
            if (!ok) Toast.makeText(context, tr("Changing brightness needs Shizuku"), Toast.LENGTH_SHORT).show()
        }
    }
    val gamma = 2.2
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.BrightnessMedium, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(tr("Brightness"), style = MaterialTheme.typography.titleMedium)
            Slider(
                value = dragging ?: (level / 255.0).pow(1 / gamma).toFloat(),
                onValueChange = { dragging = it },
                onValueChangeFinished = {
                    dragging?.let { level = (it.toDouble().pow(gamma) * 255).roundToInt().coerceIn(1, 255); write(Settings.System.SCREEN_BRIGHTNESS, level) }
                    dragging = null
                },
            )
        }
        IconButton(onClick = { auto = !auto; write(Settings.System.SCREEN_BRIGHTNESS_MODE, if (auto) 1 else 0) }) {
            Icon(
                Icons.Rounded.BrightnessAuto, contentDescription = tr("Adaptive brightness"),
                tint = if (auto) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            )
        }
    }
}
