package com.codrutsoft.codysettings.feature.settings

import com.codrutsoft.codysettings.core.ui.shellAdb
import com.codrutsoft.codysettings.core.ui.helperAdb
import com.codrutsoft.codysettings.core.ui.AdbCommand

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.ui.searchHas
import com.codrutsoft.codysettings.core.ui.searchStarts
import android.app.ActivityManager
import android.content.Context
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.AdsClick
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.FormatTextdirectionRToL
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.PhonelinkSetup
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.ViewQuilt
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Window
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.AppNavigator
import com.codrutsoft.codysettings.core.ui.NavRequest
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.feature.settings.shell.DevMain
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.launch

// All checked on Android 17: the Settings.* constant's real value, or the command run as the shell.
private val SHOW_TOUCHES_K = SKey("system", "show_touches")
private val STAY_AWAKE_K = SKey("global", "stay_on_while_plugged_in")
private val KEY_PRESSES = SKey("system", "show_key_presses")
private val TOUCHPAD_VIS = SKey("system", "touchpad_visualizer")
private val FORCE_RTL = SKey("global", "debug.force_rtl")
private val OVERLAY_DISPLAYS = SKey("global", "overlay_display_devices")
private val DALTONIZER_ON = SKey("secure", "accessibility_display_daltonizer_enabled")
private val DALTONIZER = SKey("secure", "accessibility_display_daltonizer")
private val CRASH_DIALOG = SKey("secure", "show_first_crash_dialog_dev_option")
private val FORCE_EXTERNAL = SKey("global", "force_allow_on_external")
private val OTA_OFF = SKey("global", "ota_disable_automatic_update")
private val FORCE_RESIZABLE = SKey("global", "force_resizable_activities")
private val FREEFORM = SKey("global", "enable_freeform_support")
private val NON_RESIZABLE_MW = SKey("global", "enable_non_resizable_multi_window")
private val WIN_SCALE = SKey("global", "window_animation_scale")
private val TRANS_SCALE = SKey("global", "transition_animation_scale")
private val ANIM_SCALE = SKey("global", "animator_duration_scale")

/** Tells running apps to re-read debug.* properties (what Android's developer options do after setprop). */
private const val POKE = "service call activity 1599295570 >/dev/null 2>&1"

/* ---------------- Display: stay awake, show taps ---------------- */

@Composable
internal fun DisplayExtras() {
    val (s, write) = rememberShellKeys(listOf(STAY_AWAKE_K, SHOW_TOUCHES_K))
    if (s.values == null) return
    SectionHeader(tr("Screen on and touches"))
    SettingsGroup {
        SwitchRow(tr("Stay awake while charging"), (s.int(STAY_AWAKE_K) ?: 0) != 0, { v -> write(STAY_AWAKE_K, if (v) "7" else "0") },
            summary = tr("The screen never turns off while plugged in"), icon = Icons.Rounded.BatteryChargingFull, adb = s.adb(STAY_AWAKE_K))
        SwitchRow(tr("Show taps"), s.on(SHOW_TOUCHES_K, false), { v -> write(SHOW_TOUCHES_K, if (v) "1" else "0") },
            summary = tr("A dot where you touch the screen"), icon = Icons.Rounded.TouchApp, adb = s.adb(SHOW_TOUCHES_K))
    }
}

/* ---------------- Accessibility ---------------- */

private val SCALE_STEPS = listOf(0f, 0.5f, 1f, 1.5f, 2f, 5f, 10f)
private fun scaleLabel(v: Float) = if (v == 0f) tr("Off") else "${if (v % 1f == 0f) v.toInt().toString() else v.toString()}×"

@Composable
private fun ScaleSlider(title: String, value: Float, onSet: (Float) -> Unit) {
    var index by remember(value) { mutableFloatStateOf(SCALE_STEPS.indexOfFirst { it >= value }.coerceAtLeast(0).toFloat()) }
    NavigationRow(title, summary = scaleLabel(SCALE_STEPS[index.toInt()]), icon = Icons.Rounded.Animation)
    Slider(index, { index = it }, Modifier.fillMaxWidth().padding(horizontal = 20.dp), valueRange = 0f..6f, steps = 5,
        onValueChangeFinished = { onSet(SCALE_STEPS[index.toInt()]) })
}

@Composable
internal fun AccessibilityScreen(onBack: () -> Unit) {
    val (s, write) = rememberShellKeys(listOf(WIN_SCALE, TRANS_SCALE, ANIM_SCALE))
    fun v(k: SKey) = s.values?.get(k)?.toFloatOrNull() ?: 1f
    val all = listOf(WIN_SCALE, TRANS_SCALE, ANIM_SCALE)
    PageListPublic(tr("Accessibility"), onBack) {
        if (!s.loaded) item { ShellLoading() }
        if (s.loaded && s.values == null) item { Hint(tr("Needs Shizuku (or root) for the settings here")) }
        if (s.values != null) item {
            SectionHeader(tr("Animations"))
            SettingsGroup {
                SwitchRow(tr("Remove animations"), all.all { v(it) == 0f }, { off -> all.forEach { k -> write(k, if (off) "0" else "1") } },
                    summary = tr("Less motion on screen"), icon = Icons.Rounded.Animation, adb = animAdb(all.all { v(it) == 0f }))
                ScaleSlider(tr("Window animation scale"), v(WIN_SCALE)) { write(WIN_SCALE, it.toString()) }
                ScaleSlider(tr("Transition animation scale"), v(TRANS_SCALE)) { write(TRANS_SCALE, it.toString()) }
                ScaleSlider(tr("Animator duration scale"), v(ANIM_SCALE)) { write(ANIM_SCALE, it.toString()) }
            }
        }
        item {
            Spacer(Modifier.size(12.dp))
            SettingsGroup {
                SystemLink("Android's accessibility settings", "TalkBack, vision, hearing, interaction", Icons.Rounded.Accessibility, Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
        }
    }
}

/* ---------------- Advanced: multi-window ---------------- */

internal fun LazyListScope.multiWindowItems(s: ShellKeys, write: (SKey, String) -> Unit) {
    if (s.values == null) return
    fun flip(k: SKey) = { v: Boolean -> write(k, if (v) "1" else "0") }
    item {
        SectionHeader(tr("Multi-window"))
        SettingsGroup {
            SwitchRow(tr("Force activities to be resizable"), s.on(FORCE_RESIZABLE, false), flip(FORCE_RESIZABLE),
                summary = tr("Every app can be resized for split screen and windows"), icon = Icons.Rounded.CropFree, adb = s.adb(FORCE_RESIZABLE))
            SwitchRow(tr("Multi-window for all apps"), s.on(NON_RESIZABLE_MW, false), flip(NON_RESIZABLE_MW),
                summary = tr("Allow apps that don't support it in split screen"), icon = Icons.Rounded.ViewQuilt, adb = s.adb(NON_RESIZABLE_MW))
            SwitchRow(tr("Freeform windows"), s.on(FREEFORM, false), flip(FREEFORM),
                summary = tr("Floating, desktop-style windows · restart the phone after changing"), icon = Icons.Rounded.Window, adb = s.adb(FREEFORM))
        }
    }
}

internal val MULTI_WINDOW_KEYS = listOf(FORCE_RESIZABLE, NON_RESIZABLE_MW, FREEFORM)

/* ---------------- Developer ---------------- */

internal val DEV_MORE_KEYS = listOf(KEY_PRESSES, TOUCHPAD_VIS, FORCE_RTL, OVERLAY_DISPLAYS, DALTONIZER_ON, DALTONIZER, CRASH_DIALOG, FORCE_EXTERNAL, OTA_OFF)

/** Everything read with plain commands (props, overlays, WebView, density, logcat, process limit). */
internal class DevState {
    var props by mutableStateOf<Map<String, String>>(emptyMap())
    var cutouts by mutableStateOf<List<Pair<String, Boolean>>>(emptyList())
    var transparentNav by mutableStateOf<Boolean?>(null)
    var webviews by mutableStateOf<List<String>>(emptyList())
    var webview by mutableStateOf("")
    var usbDefault by mutableStateOf<String?>(null)
    var smallestWidth by mutableStateOf<Int?>(null)
    var minPx by mutableStateOf<Int?>(null)
    var log by mutableStateOf<String?>(null)
    var procLimit by mutableStateOf<Int?>(null)
}

@Composable
internal fun rememberDevState(): Pair<DevState, suspend () -> Unit> {
    val context = LocalContext.current
    val st = remember { DevState() }
    val read: suspend () -> Unit = {
        val r = ShizukuShell.run(
            "for p in debug.layout debug.hwui.force_dark debug.egl.force_msaa persist.sys.strictmode.visual; do echo \"P:\$p=$(getprop \$p)\"; done; cmd overlay list 2>/dev/null | grep -E 'cutout.emulation|navbar.transparent' | sed 's/^/O:/'; dumpsys webviewupdate 2>/dev/null | grep -E 'Valid package|Current WebView package' | sed 's/^/W:/'; dumpsys usb 2>/dev/null | grep -iE 'screen.?unlocked.?functions' | head -1 | sed 's/^/U:/'; " +
                "echo \"S:$(wm size | tail -1)\"; echo \"D:$(wm density | tail -1)\"; logcat -g 2>/dev/null | grep '^main' | sed 's/^/L:/'; " +
                helperCommand(context, DevMain::class.java) + " proclimit | sed 's/^/X:/'",
        )
        val lines = r.output.lines()
        st.props = lines.filter { it.startsWith("P:") }.associate { it.removePrefix("P:").substringBefore('=') to it.substringAfter('=').trim() }
        val ov = lines.filter { it.startsWith("O:") }.map { it.removePrefix("O:").trim() }
        st.cutouts = ov.filter { "cutout.emulation" in it }.map { it.substringAfter("] ").trim() to it.startsWith("[x]") }
        st.transparentNav = ov.firstOrNull { "navbar.transparent" in it }?.startsWith("[x]")
        st.webviews = lines.filter { it.startsWith("W:") && "Valid package" in it }.map { it.substringAfter("Valid package ").substringBefore(' ') }
        st.webview = lines.firstOrNull { it.startsWith("W:") && "Current WebView" in it }?.substringAfter(": (")?.substringBefore(',').orEmpty()
        st.usbDefault = lines.firstOrNull { it.startsWith("U:") }?.substringAfterLast(':')?.substringAfterLast('=')?.trim()
        // Smallest width in dp = shorter side in px × 160 / density.
        val size = lines.firstOrNull { it.startsWith("S:") }?.substringAfterLast(": ")?.split('x')?.mapNotNull { it.trim().toIntOrNull() }
        val dens = lines.firstOrNull { it.startsWith("D:") }?.substringAfterLast(": ")?.trim()?.toIntOrNull()
        st.minPx = size?.minOrNull()
        st.smallestWidth = if (st.minPx != null && dens != null && dens > 0) st.minPx!! * 160 / dens else null
        st.log = lines.firstOrNull { it.startsWith("L:") }?.substringAfter("ring buffer is ")?.substringBefore(" (")
        st.procLimit = lines.firstOrNull { it.startsWith("X:") }?.removePrefix("X:")?.trim()?.toIntOrNull()
    }
    LaunchedEffect(reloadKey()) { read() }
    return st to read
}

private val COLOR_SPACES = listOf(-1 to tr("Off"), 0 to tr("Monochromacy"), 11 to tr("Deuteranomaly (red-green)"), 12 to tr("Protanomaly (red-green)"), 13 to tr("Tritanomaly (blue-yellow)"))
private val SECONDARY = listOf("" to tr("None"), "720x480/142" to "480p", "1280x720/213" to "720p", "1920x1080/320" to "1080p", "3840x2160/320" to "4K",
    "1280x720/213,1920x1080/320" to "720p and 1080p")
private val PROC_LIMITS = listOf(-1 to tr("Standard limit"), 0 to tr("No background processes"), 1 to tr("At most 1 process"), 2 to tr("At most 2 processes"),
    3 to tr("At most 3 processes"), 4 to tr("At most 4 processes"))
private val LOG_SIZES = listOf("64K" to tr("64 KB"), "256K" to tr("256 KB"), "1M" to tr("1 MB"), "2M" to tr("2 MB"), "4M" to tr("4 MB"), "16M" to tr("16 MB"))

/** The developer rows added on top of the ADB section. */
internal fun LazyListScope.developerMore(
    s: ShellKeys, write: (SKey, String) -> Unit, st: DevState,
    run: (String) -> Unit, devCmd: String, onMinWidth: () -> Unit,
) {
    if (s.values == null) return
    fun flip(k: SKey) = { v: Boolean -> write(k, if (v) "1" else "0") }
    fun prop(name: String) = st.props[name] == "true" || st.props[name] == "1"
    fun setProp(name: String, on: Boolean) = run("setprop $name ${if (on) "true" else "false"}; $POKE")
    val root = ShizukuShell.usesSu
    item {
        SectionHeader(tr("System"))
        SettingsGroup {
            SwitchRow(tr("Automatic system updates"), !s.on(OTA_OFF, false), { v -> write(OTA_OFF, if (v) "0" else "1") },
                summary = tr("Install updates when the phone restarts"), icon = Icons.Rounded.SystemUpdate, adb = s.adb(OTA_OFF))
            if (st.webviews.isNotEmpty()) ChoiceRow(tr("WebView implementation"), st.webviews.map { it to webViewLabel(it) }, st.webview,
                { run("cmd webviewupdate set-webview-implementation $it") }, icon = Icons.Rounded.Web, optionApp = { it }, adb = shellAdb("dumpsys webviewupdate | grep 'Current WebView package'", "cmd webviewupdate set-webview-implementation ${st.webview}"))
            ChoiceRow(tr("Logger buffer size"), LOG_SIZES, LOG_SIZES.firstOrNull { (k, _) -> st.log?.startsWith(k.dropLast(1) + " ") == true && st.log!!.contains(if (k.endsWith("K")) "KiB" else "MiB") }?.first ?: "",
                { run("logcat -G $it") }, summary = st.log?.let { tr("Now %1\$s per log · until restart", it) } ?: tr("Until restart"), icon = Icons.Rounded.Notes, adb = shellAdb("logcat -g", "logcat -G <size>"))
        }
    }
    item {
        SectionHeader(tr("Input"))
        SettingsGroup {
            SwitchRow(tr("Show key presses"), s.on(KEY_PRESSES, false), flip(KEY_PRESSES), summary = tr("Physical keys you press"), icon = Icons.Rounded.Keyboard, adb = s.adb(KEY_PRESSES))
            SwitchRow(tr("Show touchpad input"), s.on(TOUCHPAD_VIS, false), flip(TOUCHPAD_VIS), summary = tr("Fingers on a connected touchpad"), icon = Icons.Rounded.AdsClick, adb = s.adb(TOUCHPAD_VIS))
        }
    }
    item {
        SectionHeader(tr("Drawing"))
        SettingsGroup {
            SwitchRow(tr("Show layout bounds"), prop("debug.layout"), { setProp("debug.layout", it) }, summary = tr("Outlines of every view, margins"), icon = Icons.Rounded.GridOn, adb = propPokeAdb("debug.layout", prop("debug.layout")))
            SwitchRow(tr("Force right-to-left layout"), s.on(FORCE_RTL, false), { v -> run("settings put global debug.force_rtl ${if (v) 1 else 0}; setprop debug.force_rtl ${if (v) 1 else 0}; $POKE") },
                summary = tr("Mirror screens as for Arabic or Hebrew · reopen apps"), icon = Icons.Rounded.FormatTextdirectionRToL, adb = s.adb(FORCE_RTL))
            SwitchRow(tr("Show surface updates"), false, { v -> run("service call SurfaceFlinger 1002 i32 ${if (v) 1 else 0}") },
                summary = tr("Flash windows when they redraw · needs root"), icon = Icons.Rounded.Layers, enabled = root, adb = shellAdb(null, "service call SurfaceFlinger 1002 i32 1"))
            ChoiceRow(tr("Simulate secondary display"), SECONDARY, s.values?.get(OVERLAY_DISPLAYS) ?: "",
                { v -> if (v.isEmpty()) run("settings delete global overlay_display_devices") else write(OVERLAY_DISPLAYS, v) }, icon = Icons.Rounded.Tv, adb = s.adb(OVERLAY_DISPLAYS))
            NavigationRow(tr("Smallest width"), summary = st.smallestWidth?.let { "$it dp" } ?: tr("Unknown"), icon = Icons.Rounded.PhonelinkSetup, showChevron = false,
                enabled = st.minPx != null, onClick = onMinWidth)
            if (st.cutouts.isNotEmpty()) ChoiceRow(tr("Simulate display cutout"),
                listOf("" to tr("Device default")) + st.cutouts.map { it.first to it.first.substringAfterLast('.').replaceFirstChar { c -> c.uppercase() } },
                st.cutouts.firstOrNull { it.second }?.first ?: "",
                { v -> run(if (v.isEmpty()) st.cutouts.filter { it.second }.joinToString("; ") { "cmd overlay disable ${it.first}" }.ifEmpty { "true" }
                    else "cmd overlay enable-exclusive --category $v") }, icon = Icons.Rounded.CropFree, adb = shellAdb("cmd overlay list android | grep cutout", "cmd overlay enable-exclusive --category " + (st.cutouts.firstOrNull { it.second }?.first ?: "<overlay>")))
            st.transparentNav?.let { on ->
                SwitchRow(tr("Transparent navigation bar"), on, { v -> run("cmd overlay ${if (v) "enable" else "disable"} com.android.internal.systemui.navbar.transparent") },
                    icon = Icons.Rounded.Widgets, adb = shellAdb("cmd overlay list android | grep navbar", "cmd overlay ${if (on) "enable" else "disable"} com.android.internal.systemui.navbar.transparent"))
            }
        }
    }
    item {
        SectionHeader(tr("Hardware-accelerated rendering"))
        SettingsGroup {
            SwitchRow(tr("Force dark mode"), prop("debug.hwui.force_dark"), { setProp("debug.hwui.force_dark", it) },
                summary = tr("Dark theme even in apps without one · reopen apps"), icon = Icons.Rounded.DarkMode, adb = propPokeAdb("debug.hwui.force_dark", prop("debug.hwui.force_dark")))
            SwitchRow(tr("Force 4x MSAA"), prop("debug.egl.force_msaa"), { setProp("debug.egl.force_msaa", it) },
                summary = tr("Smoother edges in OpenGL ES 2 apps · reopen apps"), icon = Icons.Rounded.Contrast, adb = propPokeAdb("debug.egl.force_msaa", prop("debug.egl.force_msaa")))
            SwitchRow(tr("Disable HW overlays"), false, { v -> run("service call SurfaceFlinger 1008 i32 ${if (v) 1 else 0}") },
                summary = tr("Always use the GPU to compose the screen · needs root"), icon = Icons.Rounded.Layers, enabled = root, adb = shellAdb(null, "service call SurfaceFlinger 1008 i32 1"))
            val cs = if (s.on(DALTONIZER_ON, false)) s.int(DALTONIZER) ?: -1 else -1
            ChoiceRow(tr("Simulate color space"), COLOR_SPACES, cs, { v ->
                if (v < 0) write(DALTONIZER_ON, "0") else run("settings put secure accessibility_display_daltonizer $v; settings put secure accessibility_display_daltonizer_enabled 1")
            }, icon = Icons.Rounded.ColorLens, adb = s.adb(DALTONIZER_ON))
        }
    }
    item {
        SectionHeader(tr("Apps"))
        SettingsGroup {
            SwitchRow(tr("Strict mode"), prop("persist.sys.strictmode.visual"), { v -> run("$devCmd strictmode ${if (v) 1 else 0}") },
                summary = tr("Flash the screen when an app does long work on its main thread"), icon = Icons.Rounded.BugReport, adb = AdbCommand("adb shell getprop persist.sys.strictmode.visual", helperAdb(DevMain::class.java, null, "strictmode ${if (prop("persist.sys.strictmode.visual")) 1 else 0}").set))
            ChoiceRow(tr("Background process limit"), PROC_LIMITS, st.procLimit ?: -1, { run("$devCmd proclimit $it") },
                summary = tr("Until restart"), icon = Icons.Rounded.Memory, adb = helperAdb(DevMain::class.java, "proclimit", "proclimit ${st.procLimit ?: -1}"))
            SwitchRow(tr("Always show crash dialog"), s.on(CRASH_DIALOG, false), flip(CRASH_DIALOG), summary = tr("Every time an app stops"), icon = Icons.Rounded.Report, adb = s.adb(CRASH_DIALOG))
            SwitchRow(tr("Force allow apps on external"), s.on(FORCE_EXTERNAL, false), flip(FORCE_EXTERNAL),
                summary = tr("Any app can be moved to an SD card"), icon = Icons.Rounded.SdCard, adb = s.adb(FORCE_EXTERNAL))
        }
    }
}

private fun webViewLabel(pkg: String) = when (pkg) {
    "com.google.android.webview" -> tr("Android System WebView")
    "com.google.android.webview.beta" -> tr("WebView Beta")
    "com.google.android.webview.dev" -> tr("WebView Dev")
    "com.google.android.webview.canary" -> tr("WebView Canary")
    "com.android.chrome" -> tr("Chrome")
    else -> pkg
}

@Composable
internal fun MinWidthDialog(st: DevState, onDismiss: () -> Unit, run: (String) -> Unit) {
    var text by remember { mutableStateOf(st.smallestWidth?.toString() ?: "") }
    val dp = text.toIntOrNull()
    val ok = dp != null && dp in 240..1600
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Smallest width")) },
        text = {
            OutlinedTextField(text, { text = it.filter(Char::isDigit).take(4) }, singleLine = true, isError = text.isNotEmpty() && !ok,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                supportingText = { Text(tr("In dp, 240–1600. Bigger = everything smaller. Changes the screen density.")) })
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = { onDismiss(); st.minPx?.let { px -> run("wm density ${px * 160 / dp!!}") } }) { Text(tr("Set")) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onDismiss(); run("wm density reset") }) { Text(tr("Reset")) }
                TextButton(onClick = onDismiss) { Text(tr("Cancel")) }
            }
        },
    )
}

/* ---------------- Performance ---------------- */

private data class ProcMem(val name: String, val kb: Long)
private data class Svc(val pkg: String, val cls: String)

@Composable
internal fun PerformanceScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var top by remember { mutableStateOf<List<ProcMem>?>(null) }
    var services by remember { mutableStateOf<List<Svc>?>(null) }
    var swap by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    val mem = remember(tick) { ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) } }
    suspend fun read() {
        loading = true
        val r = ShizukuShell.run(
            "grep -E '^Swap(Total|Free):' /proc/meminfo; echo '##S'; dumpsys activity services 2>/dev/null | grep 'ServiceRecord{'; " +
                "echo '##M'; dumpsys meminfo 2>/dev/null | sed -n '/Total PSS by process/,/^$/p'",
        )
        if (r.ok || r.output.isNotBlank()) {
            val (head, rest) = r.output.split("##S", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            val (svc, m) = rest.split("##M", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            fun kb(name: String) = Regex("$name:\\s+(\\d+)").find(head)?.groupValues?.get(1)?.toLongOrNull()
            swap = kb("SwapTotal")?.let { t -> t to (kb("SwapFree") ?: 0) }
            // "ServiceRecord{1a2b u0 com.pkg/.Service c:…}"
            services = Regex("ServiceRecord\\{\\S+ u\\d+ ([^/\\s]+)/(\\S+)").findAll(svc)
                .map { Svc(it.groupValues[1], it.groupValues[2].removeSuffix("}")) }.distinct().toList()
            // "    312,345K: system (pid 1234)"
            top = Regex("([\\d,]+)K: (.+?) \\(pid").findAll(m).map { ProcMem(it.groupValues[2].trim(), it.groupValues[1].replace(",", "").toLong()) }.take(20).toList()
        } else services = null
        loading = false
    }
    LaunchedEffect(reloadKey()) { read() }

    ScreenScaffold(title = tr("Performance"), onBack = onBack, actions = {
        IconButton(onClick = { tick++; scope.launch { read() } }) { Icon(Icons.Rounded.Refresh, tr("Refresh")) }
    }) { padding ->
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.padding(top = 0.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
        ) {
            item {
                SectionHeader(tr("Memory"))
                SettingsGroup {
                    val used = mem.totalMem - mem.availMem
                    Column(Modifier.padding(20.dp)) {
                        Text("${Formatter.formatShortFileSize(context, used)} used of ${Formatter.formatShortFileSize(context, mem.totalMem)}", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.size(8.dp))
                        LinearProgressIndicator(progress = { used.toFloat() / mem.totalMem }, Modifier.fillMaxWidth())
                        Spacer(Modifier.size(8.dp))
                        Text("${Formatter.formatShortFileSize(context, mem.availMem)} free" + if (mem.lowMemory) tr(" · low on memory") else "",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        swap?.takeIf { it.first > 0 }?.let { (t, f) ->
                            Text(tr("Swap: %1\$s used of %2\$s", Formatter.formatShortFileSize(context, (t - f) * 1024), Formatter.formatShortFileSize(context, t * 1024)),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            top?.takeIf { it.isNotEmpty() }?.let { list ->
                item {
                    SectionHeader(tr("Using the most memory"))
                    SettingsGroup {
                        list.forEach { p ->
                            NavigationRow(appLabel(context, p.name) ?: p.name, summary = Formatter.formatShortFileSize(context, p.kb * 1024) + if (appLabel(context, p.name) != null) " · ${p.name}" else "",
                                icon = Icons.Rounded.Memory, appIcon = p.name.substringBefore(':').takeIf { appLabel(context, p.name) != null },
                                showChevron = appLabel(context, p.name) != null,
                                // Processes of an app ("com.app:remote") open that app; system processes have no page.
                                onClick = if (appLabel(context, p.name) != null) ({ AppNavigator.go(NavRequest.Open("apps/info:" + p.name.substringBefore(':'))) }) else null)
                        }
                    }
                }
            }
            item {
                SectionHeader(tr("Running services") + (services?.let { " · ${it.size}" } ?: ""), loading = loading)
                com.codrutsoft.codysettings.core.ui.SearchField(query, { query = it })
            }
            val q = query.trim()
            val shown = services.orEmpty().filter { q.isEmpty() || it.pkg.searchHas(q) || it.cls.searchHas(q) || appLabel(context, it.pkg)?.searchHas(q) == true }
                .groupBy { it.pkg }.toList().sortedBy { (pkg, _) -> appLabel(context, pkg) ?: pkg }
            if (services == null && loading) item { ShellLoading() }
            if (services == null && !loading) item { Hint(tr("Needs Shizuku (or root) to list running services")) }
            items(shown, key = { it.first }) { (pkg, list) ->
                SettingsGroup(Modifier.padding(vertical = 4.dp)) {
                    NavigationRow(appLabel(context, pkg) ?: pkg, summary = list.joinToString("\n") { it.cls.removePrefix(".") .substringAfterLast(".") } , icon = Icons.Rounded.SettingsApplications, appIcon = pkg,
                        onClick = { AppNavigator.go(NavRequest.Open("apps/info:$pkg")) })
                }
            }
        }
    }
}

private val labels = HashMap<String, String?>()
private fun appLabel(context: Context, pkg: String): String? = labels.getOrPut(pkg) {
    runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg.substringBefore(':'), 0)).toString() }.getOrNull()
}

/** [PageList] for other files. */
@Composable
internal fun PageListPublic(title: String, onBack: () -> Unit, content: LazyListScope.() -> Unit) {
    ScreenScaffold(title = title, onBack = onBack) { padding ->
        androidx.compose.foundation.lazy.LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
            content = content,
        )
    }
}


/** Shown before USB tethering becomes the default USB configuration. */
@Composable
internal fun UsbTetheringWarning(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        icon = { androidx.compose.material3.Icon(Icons.Rounded.Usb, null) },
        title = { Text(tr("Make USB tethering the default?")) },
        text = {
            Text(
                "Android will switch the USB mode every time you lock and unlock the phone, even on a charger. Each switch restarts adb: Wireless debugging comes back on a new port and Shizuku stops until you start it again.",
            )
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onConfirm) { Text(tr("Use USB tethering")) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

/** Animations off (all three scales 0) or back to 1. */
private fun animAdb(off: Boolean) = (if (off) "0" else "1").let { n ->
    shellAdb("settings get global animator_duration_scale", "settings put global window_animation_scale $n; settings put global transition_animation_scale $n; settings put global animator_duration_scale $n")
}

/** A debug property that apps read when told to (the POKE). */
private fun propPokeAdb(name: String, on: Boolean) = shellAdb("getprop $name", "setprop $name $on; $POKE")
