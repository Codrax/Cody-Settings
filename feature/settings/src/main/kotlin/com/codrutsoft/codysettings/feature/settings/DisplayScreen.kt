package com.codrutsoft.codysettings.feature.settings

import com.codrutsoft.codysettings.core.ui.shellAdb
import com.codrutsoft.codysettings.core.ui.settingsAdb

import com.codrutsoft.codysettings.core.logging.tr

import android.app.UiModeManager
import android.content.Context
import android.content.res.Resources
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.view.Display
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/*
 * Verified on Android 17 (emulator):
 *  - `cmd uimode night yes|no|auto|custom_schedule`, `cmd uimode time start|end HH:MM`; UiModeManager reads them.
 *  - Settings.Secure night_display_activated / _auto_mode (0 none, 1 custom, 2 sunset–sunrise) /
 *    _custom_start_time / _custom_end_time (ms after midnight) / _color_temperature (kelvin).
 *  - Settings.System peak_refresh_rate / min_refresh_rate.
 */

private fun sysInt(name: String, type: String): Int? {
    val id = Resources.getSystem().getIdentifier(name, type, "android").takeIf { it != 0 } ?: return null
    return runCatching { if (type == "bool") (if (Resources.getSystem().getBoolean(id)) 1 else 0) else Resources.getSystem().getInteger(id) }.getOrNull()
}

private val TIME = DateTimeFormatter.ofPattern(tr("HH:mm"))

private data class NightLight(val on: Boolean, val auto: Int, val start: LocalTime, val end: LocalTime, val kelvin: Int?)
private data class Refresh(val peak: Float?, val min: Float?)

private suspend fun readDisplay(): Pair<NightLight, Refresh>? {
    val keys = listOf("secure" to "night_display_activated", "secure" to "night_display_auto_mode", "secure" to "night_display_custom_start_time",
        "secure" to "night_display_custom_end_time", "secure" to "night_display_color_temperature", "system" to "peak_refresh_rate", "system" to "min_refresh_rate")
    val r = ShizukuShell.run(keys.joinToString("; ") { (t, k) -> "echo \"$k=$(settings get $t $k)\"" })
    if (!r.ok) return null
    val m = r.output.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim().takeIf { v -> v != "null" && v.isNotEmpty() } }
    fun time(k: String, def: LocalTime) = m[k]?.toLongOrNull()?.let { LocalTime.ofSecondOfDay((it / 1000) % 86400) } ?: def
    return NightLight(
        on = m["night_display_activated"] == "1",
        auto = m["night_display_auto_mode"]?.toIntOrNull() ?: 0,
        start = time("night_display_custom_start_time", LocalTime.of(22, 0)),
        end = time("night_display_custom_end_time", LocalTime.of(6, 0)),
        kelvin = m["night_display_color_temperature"]?.toIntOrNull(),
    ) to Refresh(m["peak_refresh_rate"]?.toFloatOrNull(), m["min_refresh_rate"]?.toFloatOrNull())
}

@Composable
internal fun DisplayScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ui = remember { context.getSystemService(UiModeManager::class.java) }
    var night by remember { mutableStateOf(ui.nightMode) }
    var customStart by remember { mutableStateOf<LocalTime?>(null) }
    var customEnd by remember { mutableStateOf<LocalTime?>(null) }
    var state by remember { mutableStateOf<Pair<NightLight, Refresh>?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var editingTime by remember { mutableStateOf<Pair<String, LocalTime>?>(null) }

    fun readTheme() {
        night = ui.nightMode
        if (Build.VERSION.SDK_INT >= 30) { customStart = ui.customNightModeStart; customEnd = ui.customNightModeEnd }
    }
    suspend fun reload() { readTheme(); state = readDisplay(); loaded = true }
    LaunchedEffect(reloadKey()) { reload() }
    fun run(label: String, cmd: String) {
        scope.launch {
            val r = ShizukuShell.run(cmd)
            if (!r.ok) Toast.makeText(context, "$label: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
            reload()
        }
    }

    // Refresh rates this screen offers at its current resolution.
    val rates = remember {
        val d = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val mode = d.mode
        d.supportedModes.filter { it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight }
            .map { Math.round(it.refreshRate) }.distinct().sorted()
    }
    val darkNow = (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
    val scheduled = night == UiModeManager.MODE_NIGHT_AUTO || night == UiModeManager.MODE_NIGHT_CUSTOM
    val nightLightAvailable = remember { sysInt("config_nightDisplayAvailable", "bool") != 0 }
    val kMin = remember { sysInt("config_nightDisplayColorTemperatureMin", "integer") ?: 2596 }
    val kMax = remember { sysInt("config_nightDisplayColorTemperatureMax", "integer") ?: 4082 }
    val kDefault = remember { sysInt("config_nightDisplayColorTemperatureDefault", "integer") ?: 2850 }

    ScreenScaffold(title = tr("Display"), onBack = onBack) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ThemeCard(tr("Light"), dark = false, selected = !darkNow, Modifier.weight(1f)) { run(tr("Theme"), "cmd uimode night no") }
                    ThemeCard(tr("Dark"), dark = true, selected = darkNow, Modifier.weight(1f)) { run(tr("Theme"), "cmd uimode night yes") }
                }
            }
            item {
                SettingsGroup {
                    ChoiceRow(
                        title = tr("Dark theme schedule"),
                        options = listOf(0 to tr("None"), 1 to tr("Sunset to sunrise"), 2 to tr("Custom times")),
                        selected = when (night) { UiModeManager.MODE_NIGHT_AUTO -> 1; UiModeManager.MODE_NIGHT_CUSTOM -> 2; else -> 0 },
                        icon = Icons.Rounded.Schedule,
                        summary = if (scheduled) tr("Turns on and off by itself") else null,
                        onSelect = { v ->
                            run(tr("Dark theme schedule"), when (v) { 1 -> "cmd uimode night auto"; 2 -> "cmd uimode night custom_schedule"; else -> "cmd uimode night ${if (darkNow) "yes" else "no"}" })
                        }, adb = shellAdb("cmd uimode night", when (night) { UiModeManager.MODE_NIGHT_AUTO -> "cmd uimode night auto"; UiModeManager.MODE_NIGHT_CUSTOM -> "cmd uimode night custom_schedule"; else -> "cmd uimode night ${if (darkNow) "yes" else "no"}" }),
                    )
                    if (night == UiModeManager.MODE_NIGHT_CUSTOM) {
                        val s = customStart ?: LocalTime.of(22, 0)
                        val e = customEnd ?: LocalTime.of(6, 0)
                        NavigationRow(title = tr("Turns on at"), summary = s.format(TIME), icon = Icons.Rounded.DarkMode, showChevron = false, onClick = { editingTime = "dark_start" to s })
                        NavigationRow(title = tr("Turns off at"), summary = e.format(TIME), icon = Icons.Rounded.LightMode, showChevron = false, onClick = { editingTime = "dark_end" to e })
                    }
                }
            }
            item {
                SectionHeader(tr("Brightness"))
                SettingsGroup { BrightnessRow() }
            }
            item {
                SectionHeader(tr("Screen"))
                SettingsGroup {
                    val refresh = state?.second
                    if (rates.size <= 1) {
                        NavigationRow(title = tr("Refresh rate"), summary = tr("%1\$s Hz · this screen has only one", rates.firstOrNull() ?: 60), icon = Icons.Rounded.Speed, showChevron = false)
                    } else if (refresh != null) {
                        val max = rates.last()
                        // Adaptive: up to the top rate, dropping when nothing moves. Fixed: always that rate.
                        val selected = when {
                            refresh.min != null && refresh.min > 0f && refresh.peak != null && Math.round(refresh.peak) == Math.round(refresh.min) -> "fixed:${Math.round(refresh.peak)}"
                            refresh.peak != null && Math.round(refresh.peak) < max -> "fixed:${Math.round(refresh.peak)}"
                            else -> "adaptive"
                        }
                        ChoiceRow(
                            title = tr("Refresh rate"),
                            options = listOf("adaptive" to tr("Adaptive (up to %1\$s Hz)", max)) + rates.reversed().map { "fixed:$it" to tr("%1\$s Hz", it) },
                            selected = selected,
                            icon = Icons.Rounded.Speed,
                            onSelect = { v ->
                                if (v == "adaptive") run(tr("Refresh rate"), "settings put system peak_refresh_rate $max; settings put system min_refresh_rate 0")
                                else { val hz = v.removePrefix("fixed:"); run("Refresh rate", "settings put system peak_refresh_rate $hz; settings put system min_refresh_rate $hz") }
                            }, adb = shellAdb("settings get system peak_refresh_rate", if (selected == "adaptive") "settings put system peak_refresh_rate $max; settings put system min_refresh_rate 0" else selected.removePrefix("fixed:").let { "settings put system peak_refresh_rate $it; settings put system min_refresh_rate $it" }),
                        )
                    }
                }
            }
            item { MoreScreenSettings(::run) }
            // Only where the screen supports it: elsewhere turning it on can black out the whole screen.
            if (nightLightAvailable) state?.first?.let { nl ->
                item {
                    SectionHeader(tr("Eye comfort shield"))
                    SettingsGroup {
                        SwitchRow(
                            tr("Eye comfort shield"), nl.on, { v -> run(tr("Eye comfort shield"), "settings put secure night_display_activated ${if (v) 1 else 0}") },
                            summary = tr("Warmer colors, easier on the eyes at night (Night Light)"), icon = Icons.Rounded.NightsStay, adb = settingsAdb("secure", "night_display_activated", if (nl.on) "1" else "0"),
                        )
                        if (nl.on || nl.auto != 0) {
                            ChoiceRow(
                                title = tr("Schedule"),
                                options = listOf(0 to tr("None (only when turned on)"), 2 to tr("Sunset to sunrise"), 1 to tr("Custom times")),
                                selected = nl.auto,
                                icon = Icons.Rounded.Schedule,
                                onSelect = { v -> run(tr("Schedule"), "settings put secure night_display_auto_mode $v") }, adb = settingsAdb("secure", "night_display_auto_mode", nl.auto.toString()),
                            )
                            if (nl.auto == 1) {
                                NavigationRow(title = tr("Turns on at"), summary = nl.start.format(TIME), icon = Icons.Rounded.DarkMode, showChevron = false, onClick = { editingTime = "nl_start" to nl.start })
                                NavigationRow(title = tr("Turns off at"), summary = nl.end.format(TIME), icon = Icons.Rounded.WbSunny, showChevron = false, onClick = { editingTime = "nl_end" to nl.end })
                            }
                            TemperatureRow(nl.kelvin ?: kDefault, kMin, kMax) { k -> run(tr("Color temperature"), "settings put secure night_display_color_temperature $k") }
                        }
                    }
                }
            }
            item { DisplayExtras() }
            if (!loaded) item { ShellLoading() }
            if (loaded && state == null) item { Hint(tr("Needs Shizuku (or root) for refresh rate and Eye comfort shield")) }
            item {
                Spacer(Modifier.size(12.dp))
                SettingsGroup {
                    NavigationRow(
                        title = tr("Android's display settings"), summary = tr("Font size, screen timeout, more"),
                        icon = Icons.Rounded.WbSunny,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                        onClick = { openSystemPage(context, listOf(Settings.ACTION_DISPLAY_SETTINGS), "Display") },
                    )
                }
            }
        }
    }

    editingTime?.let { (which, t) ->
        TimeDialog(t, onDismiss = { editingTime = null }) { picked ->
            editingTime = null
            val hhmm = picked.format(TIME)
            val ms = picked.toSecondOfDay() * 1000L
            when (which) {
                "dark_start" -> run(tr("Dark theme"), "cmd uimode time start $hhmm")
                "dark_end" -> run(tr("Dark theme"), "cmd uimode time end $hhmm")
                "nl_start" -> run(tr("Eye comfort shield"), "settings put secure night_display_custom_start_time $ms")
                "nl_end" -> run(tr("Eye comfort shield"), "settings put secure night_display_custom_end_time $ms")
            }
        }
    }
}

/** A tiny phone screen drawn in light or dark colors, with the name under it. */
@Composable
private fun ThemeCard(label: String, dark: Boolean, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg = if (dark) Color(0xFF1B1B1F) else Color(0xFFF7F7FB)
    val line = if (dark) Color(0xFF46464F) else Color(0xFFDCDCE4)
    val accent = MaterialTheme.colorScheme.primary
    Column(modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.8f).clip(RoundedCornerShape(18.dp)).background(bg)
                .border(if (selected) 3.dp else 1.dp, if (selected) accent else line, RoundedCornerShape(18.dp))
                .padding(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.width(48.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(accent))
                repeat(3) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(16.dp).clip(CircleShape).background(accent.copy(alpha = 0.6f)))
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(line))
                    }
                }
            }
            Icon(
                if (dark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode, null,
                Modifier.align(Alignment.BottomEnd).size(22.dp), tint = if (dark) Color(0xFFE4E1E6) else Color(0xFF1B1B1F),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.Bold else null, color = if (selected) accent else MaterialTheme.colorScheme.onSurface)
    }
}

/** Night Light warmth: left is warmer (lower kelvin). */
@Composable
private fun TemperatureRow(kelvin: Int, min: Int, max: Int, onSet: (Int) -> Unit) {
    var drag by remember { mutableStateOf<Float?>(null) }
    // Slider goes cool → warm, so it reads like Android's "intensity".
    val pos = drag ?: (1f - (kelvin - min).toFloat() / (max - min)).coerceIn(0f, 1f)
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Thermostat, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(tr("Color temperature"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${Math.round(max - pos * (max - min))} K", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Slider(value = pos, onValueChange = { drag = it }, onValueChangeFinished = {
                drag?.let { onSet(Math.round(max - it * (max - min))) }; drag = null
            })
            Row { Text(tr("Cooler"), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f)); Text(tr("Warmer"), style = MaterialTheme.typography.labelSmall) }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state) },
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

// ---------------------------------------------------------------- screen mode, zoom, font, timeout, navigation

/** AOSP color modes (Settings.System display_color_mode); vendor modes are 256 and up. */
private fun colorModeName(m: Int) = when (m) { 0 -> tr("Natural"); 1 -> tr("Boosted"); 2 -> tr("Saturated"); 3 -> tr("Adaptive"); else -> tr("Vendor mode %1\$s", m - 255) }

private val TIMEOUTS = listOf(15_000, 30_000, 60_000, 120_000, 300_000, 600_000, 1_800_000)
private fun timeoutLabel(ms: Int) = when {
    ms >= Int.MAX_VALUE / 2 -> tr("Never")
    ms < 60_000 -> "${ms / 1000} seconds"
    ms == 60_000 -> "1 minute"
    else -> "${ms / 60_000} minutes"
}

/** Screen zoom steps like Android's own: one smaller, default, then up to 3 larger (as wide as 320 dp allows). */
private fun zoomSteps(context: Context): List<Int> {
    val def = android.util.DisplayMetrics.DENSITY_DEVICE_STABLE
    val dm = context.resources.displayMetrics
    val minPx = minOf(dm.widthPixels, dm.heightPixels)
    val maxScale = minOf(1.5, (minPx / 320.0) / (def / 160.0))
    val larger = if (maxScale <= 1.0) 0 else ((maxScale - 1) / 0.09).toInt().coerceIn(1, 3)
    val step = if (larger > 0) (maxScale - 1) / larger else 0.0
    return listOf((def * 0.85).toInt()) + def + (1..larger).map { (def * (1 + step * it)).toInt() }
}

@Composable
private fun MoreScreenSettings(run: (String, String) -> Unit) {
    val context = LocalContext.current
    val cr = context.contentResolver
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(reloadKey()) { tick++ }
    val colorModes = remember {
        val id = Resources.getSystem().getIdentifier("config_availableColorModes", "array", "android")
        if (id == 0) emptyList() else runCatching { Resources.getSystem().getIntArray(id).toList() }.getOrDefault(emptyList())
    }
    val steps = remember { zoomSteps(context) }
    val density = remember(tick) { context.resources.configuration.densityDpi }
    val timeout = remember(tick) { Settings.System.getInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, 30_000) }
    val navMode = remember(tick) { runCatching { Settings.Secure.getInt(cr, "navigation_mode") }.getOrNull() }
    var colorMode by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(tick) {
        if (colorModes.size > 1) colorMode = ShizukuShell.run("settings get system display_color_mode").output.trim().toIntOrNull() ?: colorModes.first()
    }

    SettingsGroup {
        if (colorModes.size > 1) ChoiceRow(
            title = tr("Screen mode"), options = colorModes.map { it to colorModeName(it) }, selected = colorMode ?: colorModes.first(),
            icon = Icons.Rounded.Palette,
            onSelect = { m -> colorMode = m; run(tr("Screen mode"), "settings put system display_color_mode $m") }, adb = settingsAdb("system", "display_color_mode", (colorMode ?: colorModes.first()).toString()),
        )
        // Zoom: snap to the nearest step.
        var drag by remember { mutableStateOf<Float?>(null) }
        val index = steps.indices.minByOrNull { kotlin.math.abs(steps[it] - density) } ?: 1
        val labels = listOf(tr("Small"), tr("Default"), tr("Large"), tr("Larger"), tr("Largest"))
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ZoomIn, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Row {
                    Text(tr("Screen zoom"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(labels.getOrElse((drag?.let { Math.round(it) } ?: index)) { "" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Slider(
                    value = drag ?: index.toFloat(), valueRange = 0f..(steps.size - 1).toFloat(), steps = (steps.size - 2).coerceAtLeast(0),
                    onValueChange = { drag = it },
                    onValueChangeFinished = {
                        drag?.let { val i = Math.round(it); if (i != index) run(tr("Screen zoom"), if (i == 1) "wm density reset" else "wm density ${steps[i]}") }
                        drag = null
                    },
                )
            }
        }
        NavigationRow(
            title = tr("Font size and style"), summary = tr("Android's text size, bold text and font settings"),
            icon = Icons.Rounded.TextFields,
            trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
            onClick = { openSystemPage(context, listOf("android.settings.TEXT_READING_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS), "Font size") },
        )
        ChoiceRow(
            title = tr("Screen timeout"),
            options = (TIMEOUTS + listOf(timeout)).distinct().sorted().map { it to timeoutLabel(it) },
            selected = timeout, icon = Icons.Rounded.Timer,
            onSelect = { ms -> run(tr("Screen timeout"), "settings put system screen_off_timeout $ms") }, adb = settingsAdb("system", "screen_off_timeout", timeout.toString()),
        )
        if (navMode != null) ChoiceRow(
            title = tr("Navigation"), options = listOf(2 to tr("Gestures"), 0 to "3-button navigation"), selected = if (navMode == 2) 2 else 0,
            icon = Icons.Rounded.Navigation,
            onSelect = { m ->
                val overlay = if (m == 2) "gestural" else "threebutton"
                run(tr("Navigation"), "cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.$overlay")
            }, adb = shellAdb("settings get secure navigation_mode", "cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.${if (navMode == 2) "gestural" else "threebutton"}"),
        )
    }
}
