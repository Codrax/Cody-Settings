package com.codrutsoft.codysettings.feature.device

import com.codrutsoft.codysettings.core.ui.AdbMenuItems
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.Switch
import com.codrutsoft.codysettings.core.ui.adbCommandsOn
import com.codrutsoft.codysettings.core.ui.settingsAdb
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.logging.tr

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.AppNavigator
import com.codrutsoft.codysettings.core.ui.NavRequest
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.PageColumn
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.resumeCount
import kotlinx.coroutines.launch

// What each vendor offers

/** Where a vendor item leads. Tried in order; the first page that exists opens. */
private sealed interface Target {
    data class Action(val action: String) : Target
    data class Component(val pkg: String, val cls: String) : Target
    /** The app's own launcher page. */
    data class App(val pkg: String) : Target
    data class Store(val pkg: String) : Target
}

private sealed interface VendorItem {
    val title: String
    val summary: String
    val icon: ImageVector

    /** Opens the maker's own page. [path] says where to tap once there. */
    data class Link(override val title: String, override val summary: String, override val icon: ImageVector, val targets: List<Target>) : VendorItem

    /**
     * A setting changed here (through Shizuku): a switch (0/1), or a choice when [listKey] names the key that holds
     * the allowed values. Shown only if [key] exists on this phone; otherwise it falls back to a link to [targets].
     * Long-press opens the maker's page ("View page").
     */
    data class Toggle(
        override val title: String, override val summary: String, override val icon: ImageVector,
        val table: String, val key: String,
        val targets: List<Target> = emptyList(),
        val listKey: String? = null,
        val format: (String) -> String = { it },
    ) : VendorItem
}

private data class VendorSection(val title: String, val items: List<VendorItem>)

private fun link(title: String, summary: String, icon: ImageVector, vararg t: Target) = VendorItem.Link(title, summary, icon, t.toList())

/**
 * Phone makers. [manufacturers] / [brands] are Build.MANUFACTURER / Build.BRAND values (lowercase).
 * None of the pages below could be checked here (no such phone), so every one is marked experimental.
 */
internal enum class Vendor(
    val label: String,
    val color: Color,
    private val manufacturers: List<String>,
    private val brands: List<String> = emptyList(),
) {
    Samsung(tr("Samsung"), Color(0xFF1428A0), listOf("samsung")),
    Pixel(tr("Google Pixel"), Color(0xFF4285F4), listOf("google")),
    Xiaomi(tr("Xiaomi · Redmi · POCO"), Color(0xFFFF6900), listOf("xiaomi"), listOf("redmi", "poco")),
    Huawei(tr("Huawei"), Color(0xFFCF0A2C), listOf("huawei")),
    Honor(tr("Honor"), Color(0xFF0A0A0A), listOf("honor")),
    OnePlus(tr("OnePlus · OPPO · realme"), Color(0xFFF5010C), listOf("oneplus", "oppo", "realme")),
    Vivo(tr("vivo · iQOO"), Color(0xFF415FFF), listOf("vivo"), listOf("iqoo")),
    Motorola(tr("Motorola"), Color(0xFF001428), listOf("motorola")),
    Sony(tr("Sony"), Color(0xFF000000), listOf("sony")),
    Asus("ASUS", Color(0xFF00539B), listOf("asus")),
    Nothing(tr("Nothing"), Color(0xFF1A1A1A), listOf("nothing")),
    ;

    fun matches(): Boolean {
        val m = Build.MANUFACTURER.lowercase()
        val b = Build.BRAND.lowercase()
        // The emulator says "Google" too, but it's no Pixel.
        if (this == Pixel && (Build.MODEL.startsWith("sdk_") || Build.PRODUCT.startsWith("sdk_"))) return false
        return m in manufacturers || b in manufacturers || b in brands
    }

    /** One or two letters for the badge. */
    val mark: String get() = when (this) { Pixel -> "G"; OnePlus -> "1+"; Nothing -> "N"; else -> label.take(1).uppercase() }

    companion object {
        fun ofThisPhone(): Vendor? = entries.firstOrNull { it.matches() }
    }
}

private val SETTINGS = Target.Action(Settings.ACTION_SETTINGS)

private fun sections(v: Vendor): List<VendorSection> = when (v) {
    Vendor.Samsung -> listOf(
        VendorSection(tr("Memory and battery"), listOf(
            VendorItem.Toggle(tr("RAM Plus"), tr("Swap file for more memory. Restart the phone after changing"), Icons.Rounded.Memory,
                "global", "ram_expand_size", listOf(Target.App("com.samsung.android.lool")), listKey = "ram_expand_size_list",
                format = { v -> v.toIntOrNull()?.let { mb -> if (mb == 0) tr("Off") else if (mb % 1024 == 0) tr("%1\$s GB", mb / 1024) else tr("%1\$s MB", mb) } ?: v }),
            VendorItem.Toggle(tr("Battery protection"), tr("Stop charging before full, to keep the battery healthy"), Icons.Rounded.BatteryChargingFull,
                "global", "protect_battery", listOf(Target.Component("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"), Target.App("com.samsung.android.lool"))),
            // Each row is a switch when the phone has the key, otherwise a link to the maker's page.
            VendorItem.Toggle(tr("Fast charging"), tr("Charge faster with a fast charger"), Icons.Rounded.BatteryChargingFull,
                "system", "adaptive_fast_charging", listOf(Target.Component("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"), Target.App("com.samsung.android.lool"))),
            VendorItem.Toggle(tr("Super fast charging"), tr("With a Super Fast Charging (PD) charger"), Icons.Rounded.BatteryChargingFull,
                "system", "super_fast_charging", listOf(Target.Component("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"), Target.App("com.samsung.android.lool"))),
            VendorItem.Toggle(tr("Fast wireless charging"), tr("Faster on a supported wireless charger; may be louder and warmer"), Icons.Rounded.BatteryChargingFull,
                "system", "wireless_fast_charging", listOf(Target.Component("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"), Target.App("com.samsung.android.lool"))),
            link(tr("Wireless power sharing"), tr("Charge earbuds or a watch on the back of the phone. Battery › Wireless power sharing"), Icons.Rounded.BatteryChargingFull,
                Target.Component("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"), Target.App("com.samsung.android.lool")),
            VendorItem.Toggle(tr("Show charging information"), tr("Charging speed and time left, on the lock screen and Always On Display"), Icons.Rounded.BatteryChargingFull,
                "system", "charging_info_always", listOf(Target.Component("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"), Target.App("com.samsung.android.lool"))),
            link(tr("Sleeping apps"), tr("Apps Samsung stops in the background. Battery › Background usage limits"), Icons.Rounded.Block,
                Target.Component("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"), Target.App("com.samsung.android.lool")),
        )),
        VendorSection(tr("Display"), listOf(
            link(tr("Screen mode"), tr("Display › Screen mode (Vivid / Natural)"), Icons.Rounded.Tune, Target.Action(Settings.ACTION_DISPLAY_SETTINGS)),
            VendorItem.Toggle(tr("Eye comfort shield"), tr("Samsung's blue light filter. Adaptive and schedule: Display › Eye comfort shield"), Icons.Rounded.Tune,
                "system", "blue_light_filter", listOf(Target.Action(Settings.ACTION_DISPLAY_SETTINGS))),
            link(tr("Easy mode"), tr("Display › Easy mode: bigger icons and text, simpler layout"), Icons.Rounded.Smartphone, Target.Action(Settings.ACTION_DISPLAY_SETTINGS)),
            link(tr("Navigation bar options"), tr("Display › Navigation bar: button order, gesture hints, swipe gestures"), Icons.Rounded.Gesture, Target.Action(Settings.ACTION_DISPLAY_SETTINGS)),
            VendorItem.Toggle(tr("Gesture hint"), tr("The bar at the bottom with gesture navigation"), Icons.Rounded.Gesture,
                "global", "navigation_bar_gesture_hint", listOf(Target.Action(Settings.ACTION_DISPLAY_SETTINGS))),
            link(tr("Accidental touch protection"), tr("Display › Accidental touch protection: ignore touches in a pocket or bag"), Icons.Rounded.Block, Target.Action(Settings.ACTION_DISPLAY_SETTINGS)),
            VendorItem.Toggle(tr("Touch sensitivity"), tr("Higher sensitivity, for screen protectors"), Icons.Rounded.Gesture,
                "system", "auto_adjust_touch", listOf(Target.Action(Settings.ACTION_DISPLAY_SETTINGS))),
        )),
        VendorSection(tr("Notifications"), listOf(
            link(tr("Notification pop-up style"), tr("Notifications › Notification pop-up style: Brief or Detailed"), Icons.Rounded.Tune, SETTINGS),
            link(tr("Lock screen notification style"), tr("Lock screen › Notifications: icons only or details"), Icons.Rounded.Tune, SETTINGS),
            link(tr("Show app icons"), tr("Notifications › Advanced settings › Show app icons"), Icons.Rounded.Extension, SETTINGS),
            link(tr("Notification sorting"), tr("Notifications › Advanced settings › Sort by time or priority"), Icons.Rounded.Tune, SETTINGS),
        )),
        VendorSection(tr("Connections"), listOf(
            link(tr("Block pairing requests"), tr("Bluetooth › ⋮ › Advanced settings"), Icons.Rounded.Block, Target.Action(Settings.ACTION_BLUETOOTH_SETTINGS)),
            // One UI's SIM manager; the option itself isn't a key the shell can change.
            link(tr("Dual SIM always on"), tr("In One UI's SIM manager: take calls on one SIM while the other is busy"),
                Icons.Rounded.SimCard, Target.Action(Settings.ACTION_MANAGE_ALL_SIM_PROFILES_SETTINGS)),
        )),
        VendorSection(tr("Sounds and vibration"), listOf(
            link(tr("Ringtone for each SIM"), tr("Sounds and vibration › Ringtone"), Icons.Rounded.SimCard, Target.Action(Settings.ACTION_SOUND_SETTINGS)),
            link(tr("Use Volume keys for media"), tr("Sounds and vibration › Volume"), Icons.AutoMirrored.Rounded.VolumeUp, Target.Action(Settings.ACTION_SOUND_SETTINGS)),
            link(tr("Vibration patterns"), tr("Sounds and vibration › Call / Notification vibration pattern"), Icons.Rounded.Vibration, Target.Action(Settings.ACTION_SOUND_SETTINGS)),
            link(tr("Keyboard sound and vibration"), tr("Sounds and vibration › System sound/vibration control"), Icons.Rounded.Keyboard, Target.Action(Settings.ACTION_SOUND_SETTINGS)),
            link(tr("Dolby Atmos and equalizer"), tr("Sounds and vibration › Sound quality and effects"), Icons.Rounded.MusicNote, Target.Action(Settings.ACTION_SOUND_SETTINGS)),
        )),
        VendorSection(tr("Customization"), listOf(
            link(tr("Side button"), tr("Advanced features › Side button"), Icons.Rounded.Gesture, SETTINGS),
            link(tr("Modes and Routines"), tr("Automations by time, place or app"), Icons.Rounded.Tune, Target.App("com.samsung.android.app.routines")),
            link(tr("Good Lock"), tr("Samsung's customization modules"), Icons.Rounded.Extension,
                Target.App("com.samsung.android.goodlock"), Target.Store("com.samsung.android.goodlock")),
        )),
    )
    Vendor.Pixel -> listOf(
        VendorSection(tr("Battery"), listOf(
            VendorItem.Toggle(tr("Adaptive charging"), tr("Finish charging just before you unplug"), Icons.Rounded.BatteryChargingFull, "secure", "adaptive_charging_enabled",
                listOf(Target.Action(Intent.ACTION_POWER_USAGE_SUMMARY))),
        )),
        VendorSection(tr("Display"), listOf(
            link(tr("Increase touch sensitivity"), tr("Display › Increase touch sensitivity: for screen protectors"), Icons.Rounded.Gesture, Target.Action(Settings.ACTION_DISPLAY_SETTINGS)),
            link(tr("Prevent accidental touches"), tr("Display › Prevent accidental touches"), Icons.Rounded.Block, Target.Action(Settings.ACTION_DISPLAY_SETTINGS)),
        )),
        VendorSection(tr("Pixel features"), listOf(
            link(tr("Quick Tap"), tr("System › Gestures › Quick Tap"), Icons.Rounded.Gesture, SETTINGS),
            link(tr("Now Playing"), tr("Sound & vibration › Now Playing"), Icons.Rounded.MusicNote, Target.Action(Settings.ACTION_SOUND_SETTINGS)),
        )),
    )
    Vendor.Xiaomi -> listOf(
        VendorSection(tr("Background apps"), listOf(
            link(tr("Autostart"), tr("Which apps may start on their own"), Icons.Rounded.RocketLaunch,
                Target.Component("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            link(tr("Battery saver for apps"), tr("No restrictions / Battery saver per app"), Icons.Rounded.BatteryChargingFull,
                Target.Component("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")),
            link(tr("Security app"), tr("Cleaner, permissions, speed boost"), Icons.Rounded.Security, Target.App("com.miui.securitycenter")),
        )),
        VendorSection(tr("System"), listOf(
            link(tr("MIUI / HyperOS optimization"), tr("Developer options › Turn on MIUI optimization"), Icons.Rounded.Tune, Target.Action(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)),
        )),
    )
    Vendor.Huawei -> listOf(
        VendorSection(tr("Background apps"), listOf(
            link(tr("App launch"), tr("Let apps start and run in the background"), Icons.Rounded.RocketLaunch,
                Target.Component("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"), Target.App("com.huawei.systemmanager")),
            link(tr("Phone Manager"), tr("Cleaner, battery, app launch"), Icons.Rounded.Security, Target.App("com.huawei.systemmanager")),
        )),
    )
    Vendor.Honor -> listOf(
        VendorSection(tr("Background apps"), listOf(
            link(tr("App launch"), tr("Battery › App launch"), Icons.Rounded.RocketLaunch, Target.Action(Intent.ACTION_POWER_USAGE_SUMMARY)),
            link(tr("Optimizer"), tr("Cleaner, battery, app launch"), Icons.Rounded.Security, Target.App("com.hihonor.systemmanager")),
        )),
    )
    Vendor.OnePlus -> listOf(
        VendorSection(tr("Background apps"), listOf(
            link(tr("Auto launch"), tr("Which apps may start on their own"), Icons.Rounded.RocketLaunch,
                Target.Component("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"), Target.App("com.coloros.phonemanager")),
            link(tr("Phone Manager"), tr("Cleaner, battery, privacy"), Icons.Rounded.Security, Target.App("com.coloros.phonemanager")),
        )),
    )
    Vendor.Vivo -> listOf(
        VendorSection(tr("Background apps"), listOf(
            link(tr("Background startup"), tr("Which apps may start in the background"), Icons.Rounded.RocketLaunch,
                Target.Component("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"), Target.App("com.iqoo.secure")),
            link(tr("i Manager"), tr("Cleaner, battery, app manager"), Icons.Rounded.Security, Target.App("com.iqoo.secure")),
        )),
    )
    Vendor.Motorola -> listOf(
        VendorSection(tr("Moto"), listOf(
            link(tr("Moto gestures"), tr("Chop for flashlight, twist for camera…"), Icons.Rounded.Gesture, Target.App("com.motorola.actions")),
        )),
    )
    Vendor.Sony -> listOf(
        VendorSection(tr("Battery"), listOf(
            link(tr("STAMINA mode and Battery Care"), tr("Battery"), Icons.Rounded.BatteryChargingFull, Target.Action(Intent.ACTION_POWER_USAGE_SUMMARY)),
        )),
    )
    Vendor.Asus -> listOf(
        VendorSection(tr("Background apps"), listOf(
            link(tr("Auto-start manager"), tr("Which apps may start on their own"), Icons.Rounded.RocketLaunch,
                Target.Component("com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity"), Target.App("com.asus.mobilemanager")),
        )),
    )
    Vendor.Nothing -> listOf(
        VendorSection(tr("Nothing"), listOf(
            link(tr("Glyph Interface"), tr("Settings › Glyph Interface"), Icons.Rounded.Extension, SETTINGS),
        )),
    )
}

private fun open(context: Context, targets: List<Target>) {
    val pm = context.packageManager
    for (t in targets) {
        val intent = when (t) {
            is Target.Action -> Intent(t.action)
            is Target.Component -> Intent().setComponent(ComponentName(t.pkg, t.cls))
            is Target.App -> pm.getLaunchIntentForPackage(t.pkg) ?: continue
            is Target.Store -> Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${t.pkg}"))
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
    Toast.makeText(context, tr("This phone has no such page"), Toast.LENGTH_SHORT).show()
}

// Screen

/** This tab's one page, and that page as opened by a link. */
private val LIST = listOf(tr("Vendor"))
private val LINKED = LIST + "link"

/** The Vendor tab: settings only one phone maker has. Opens on this phone's maker; others can be looked at too. */
@Composable
fun DeviceScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val mine = remember { Vendor.ofThisPhone() }
    var selectedName by rememberSaveable { mutableStateOf(mine?.name) }
    val selected = selectedName?.let { n -> Vendor.entries.firstOrNull { it.name == n } }
    var asking by remember { mutableStateOf<Vendor?>(null) }
    var askingNone by remember { mutableStateOf(false) }

    // "vendor/<name>": a link from another tab's page. Back returns there.
    val navRequest by AppNavigator.request.collectAsState()
    var fromLink by remember { mutableStateOf(false) }
    LaunchedEffect(navRequest) {
        val route = (navRequest as? NavRequest.Open)?.route ?: return@LaunchedEffect
        if (!route.startsWith("vendor/")) return@LaunchedEffect
        AppNavigator.consume()
        Vendor.entries.firstOrNull { it.name == route.substringAfter('/') }?.let { selectedName = it.name }
        fromLink = AppNavigator.origin != "Device"
        AppNavigator.opened("Device", LIST, LINKED)
    }
    BackHandler(enabled = fromLink) { fromLink = false; AppNavigator.back("Device", LINKED) }

    ScreenScaffold(
        title = tr("Vendor"),
        modifier = modifier,
        actions = {
            VendorPicker(mine, selected) { v ->
                if (v == mine) selectedName = v?.name
                else if (v == null) askingNone = true else asking = v
            }
        },
    ) { padding ->
        PageColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp)) {
            item {
                SettingsGroup {
                    NavigationRow(
                        title = Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL,
                        summary = tr("Android %1\$s · API %2\$s", Build.VERSION.RELEASE, Build.VERSION.SDK_INT) + (mine?.let { " · ${it.label}" } ?: ""),
                        icon = Icons.Rounded.Smartphone,
                        showChevron = false,
                    )
                }
            }
            if (selected == null) item {
                Text(
                    if (mine == null) tr("Nothing for %1\$s phones yet. Pick a vendor at the top to look at theirs.", Build.MANUFACTURER)
                    else tr("No vendor picked"),
                    Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected != null) {
                if (selected != mine) item {
                    Text(
                        tr("These are %1\$s settings. On this phone they will most likely do nothing.", selected.label),
                        Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                sections(selected).forEach { section ->
                    item {
                        SectionHeader(section.title)
                        SettingsGroup { section.items.forEach { VendorRow(it) } }
                    }
                }
                item {
                    Text(
                        tr("Arrow = opens %1\$s's own page; the summary says where to tap.", selected.label),
                        Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }

    asking?.let { v ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(tr("Show %1\$s settings?", v.label)) },
            text = {
                Text(
                    (if (mine != null) tr("This is a %1\$s phone. ", mine.label) else tr("This phone isn't a %1\$s. ", v.label)) +
                        tr("%1\$s settings will most likely do nothing here, or open pages that don't exist.", v.label),
                )
            },
            confirmButton = { TextButton(onClick = { selectedName = v.name; asking = null }) { Text(tr("Show anyway")) } },
            dismissButton = { TextButton(onClick = { asking = null }) { Text(tr("Cancel")) } },
        )
    }
    if (askingNone) AlertDialog(
        onDismissRequest = { askingNone = false },
        title = { Text(tr("Hide %1\$s settings?", mine?.label)) },
        text = { Text(tr("This is a %1\$s phone; with None, its own settings won't be shown.", mine?.label)) },
        confirmButton = { TextButton(onClick = { selectedName = null; askingNone = false }) { Text(tr("Hide")) } },
        dismissButton = { TextButton(onClick = { askingNone = false }) { Text(tr("Cancel")) } },
    )
}

/** Small dropdown in the top bar. This phone's vendor (or None) first, a line, then all the others. */
@Composable
private fun VendorPicker(mine: Vendor?, selected: Vendor?, onPick: (Vendor?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(50)).clickable { open = true }.padding(start = 6.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            VendorLogo(selected, 24)
            Text(selected?.label?.substringBefore(" ·") ?: "None", style = MaterialTheme.typography.labelLarge)
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = tr("Vendor"))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable fun entry(v: Vendor?, note: String? = null) = DropdownMenuItem(
                text = {
                    Text(
                        (v?.label ?: tr("None")) + (note?.let { " · $it" } ?: ""),
                        fontWeight = if (v == selected) FontWeight.Bold else null,
                    )
                },
                leadingIcon = { VendorLogo(v, 24) },
                onClick = { open = false; onPick(v) },
            )
            entry(mine, "this phone")
            HorizontalDivider()
            if (mine != null) entry(null)
            Vendor.entries.filter { it != mine }.forEach { entry(it) }
        }
    }
}

/** The vendor's badge (brand color + initial); a plain phone for None. */
@Composable
private fun VendorLogo(v: Vendor?, size: Int) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(v?.color ?: MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        if (v == null) Icon(Icons.Rounded.Smartphone, null, Modifier.size((size * 0.6).dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        else Text(v.mark, color = Color.White, fontSize = (size * 0.42).sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun VendorRow(item: VendorItem) {
    val context = LocalContext.current
    when (item) {
        is VendorItem.Link -> NavigationRow(
            title = item.title,
            summary = item.summary,
            icon = item.icon,
            trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
            onClick = { open(context, item.targets) },
        )
        is VendorItem.Toggle -> SettingRow(item)
    }
}

/** A vendor setting this phone has: switch or choice; long-press for "View page". Falls back to a link when the key is missing. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SettingRow(item: VendorItem.Toggle) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // null = not read yet; exists=false = this phone doesn't have the key.
    var state by remember { mutableStateOf<Triple<Boolean, String?, List<String>>?>(null) }
    var noShell by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    suspend fun read() {
        val list = item.listKey?.let { "; echo \"L=$(settings get ${item.table} $it)\"" } ?: ""
        // Listed = the phone has this key (even when it's empty).
        val r = ShizukuShell.run("echo \"V=$(settings list ${item.table} | grep -m1 '^${item.key}=')\"$list")
        if (!r.ok) { noShell = true; return }
        val m = r.output.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
        val line = m["V"].orEmpty()
        val exists = line.startsWith(item.key + "=")
        val v = line.substringAfter('=', "").takeIf { exists }?.let { if (it == "null") "" else it }
        // The phone's own list of allowed values (numbers in any separator).
        val listed = m["L"]?.takeIf { it != "null" }?.split(Regex("[^0-9]+"))?.filter { it.isNotEmpty() }.orEmpty()
        // Off (0) and the current value are always choices; the phone's list may hold only the sizes.
        val options = if (item.listKey == null) emptyList()
        else (listOf("0") + listed + listOfNotNull(v?.takeIf { it.isNotEmpty() })).distinct().sortedBy { it.toLongOrNull() ?: Long.MAX_VALUE }
        state = Triple(exists, v, options)
    }
    LaunchedEffect(resumeCount()) { read() }
    fun write(v: String) = scope.launch {
        val r = ShizukuShell.run("settings put ${item.table} ${item.key} $v")
        if (!r.ok) Toast.makeText(context, tr("Couldn't change this setting"), Toast.LENGTH_LONG).show()
        read()
    }

    val s = state
    if (s != null && !s.first) {
        // Not on this phone: the maker's page, if any.
        if (item.targets.isNotEmpty()) VendorRow(VendorItem.Link(item.title, item.summary, item.icon, item.targets))
        return
    }
    val value = s?.second
    val isChoice = item.listKey != null
    val showAdb = adbCommandsOn()
    Box {
        // The app's standard row, so the icon gets the same tonal circle as everywhere else.
        NavigationRow(
            title = item.title,
            summary = (if (isChoice && value != null) item.format(value) + " · " else "") +
                item.summary + if (noShell) tr(" · needs Shizuku") else "",
            icon = item.icon,
            enabled = s != null,
            showChevron = false,
            trailing = if (isChoice) null else {
                { Switch(checked = value == "1", onCheckedChange = { write(if (it) "1" else "0") }, enabled = s != null) }
            },
            onLongClick = if (item.targets.isNotEmpty() || showAdb) ({ menu = true }) else null,
            onClick = { if (isChoice) choosing = true else write(if (value == "1") "0" else "1") },
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (item.targets.isNotEmpty()) DropdownMenuItem(text = { Text(tr("View page")) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }, onClick = { menu = false; open(context, item.targets) })
            if (showAdb) AdbMenuItems(
                settingsAdb(item.table, item.key, value),
            ) { menu = false }
        }
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
            s?.third?.forEach { o ->
                DropdownMenuItem(
                    text = { Text(item.format(o), fontWeight = if (o == value) FontWeight.Bold else null) },
                    onClick = { choosing = false; write(o) },
                )
            }
        }
    }
}
