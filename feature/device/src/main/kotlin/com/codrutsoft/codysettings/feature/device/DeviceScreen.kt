package com.codrutsoft.codysettings.feature.device

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.core.ui.resumeCount
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- what each vendor offers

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
    Samsung("Samsung", Color(0xFF1428A0), listOf("samsung")),
    Pixel("Google Pixel", Color(0xFF4285F4), listOf("google")),
    Xiaomi("Xiaomi · Redmi · POCO", Color(0xFFFF6900), listOf("xiaomi"), listOf("redmi", "poco")),
    Huawei("Huawei", Color(0xFFCF0A2C), listOf("huawei")),
    Honor("Honor", Color(0xFF0A0A0A), listOf("honor")),
    OnePlus("OnePlus · OPPO · realme", Color(0xFFF5010C), listOf("oneplus", "oppo", "realme")),
    Vivo("vivo · iQOO", Color(0xFF415FFF), listOf("vivo"), listOf("iqoo")),
    Motorola("Motorola", Color(0xFF001428), listOf("motorola")),
    Sony("Sony", Color(0xFF000000), listOf("sony")),
    Asus("ASUS", Color(0xFF00539B), listOf("asus")),
    Nothing("Nothing", Color(0xFF1A1A1A), listOf("nothing")),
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
        VendorSection("Memory and battery", listOf(
            VendorItem.Toggle("RAM Plus", "Swap file for more memory. Restart the phone after changing", Icons.Rounded.Memory,
                "global", "ram_expand_size", listOf(Target.App("com.samsung.android.lool")), listKey = "ram_expand_size_list",
                format = { v -> v.toIntOrNull()?.let { mb -> if (mb == 0) "Off" else if (mb % 1024 == 0) "${mb / 1024} GB" else "$mb MB" } ?: v }),
            VendorItem.Toggle("Battery protection", "Stop charging before full, to keep the battery healthy", Icons.Rounded.BatteryChargingFull,
                "global", "protect_battery", listOf(Target.Component("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"), Target.App("com.samsung.android.lool"))),
            // Key names not yet checked on a phone: each row is a switch only if the phone has the key, otherwise a link.
            VendorItem.Toggle("Fast charging", "Charge faster with a fast charger", Icons.Rounded.BatteryChargingFull,
                "system", "adaptive_fast_charging", listOf(Target.Component("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"), Target.App("com.samsung.android.lool"))),
            VendorItem.Toggle("Super fast charging", "With a Super Fast Charging (PD) charger", Icons.Rounded.BatteryChargingFull,
                "system", "super_fast_charging", listOf(Target.Component("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"), Target.App("com.samsung.android.lool"))),
            VendorItem.Toggle("Fast wireless charging", "Faster on a supported wireless charger; may be louder and warmer", Icons.Rounded.BatteryChargingFull,
                "system", "wireless_fast_charging", listOf(Target.Component("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"), Target.App("com.samsung.android.lool"))),
            link("Wireless power sharing", "Charge earbuds or a watch on the back of the phone. Battery › Wireless power sharing", Icons.Rounded.BatteryChargingFull,
                Target.Component("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"), Target.App("com.samsung.android.lool")),
            VendorItem.Toggle("Show charging information", "Charging speed and time left, on the lock screen and Always On Display", Icons.Rounded.BatteryChargingFull,
                "system", "charging_info_always", listOf(Target.Component("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"), Target.App("com.samsung.android.lool"))),
            link("Sleeping apps", "Apps Samsung stops in the background. Battery › Background usage limits", Icons.Rounded.Block,
                Target.Component("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"), Target.App("com.samsung.android.lool")),
        )),
        VendorSection("Display", listOf(
            link("Screen mode", "Display › Screen mode (Vivid / Natural)", Icons.Rounded.Tune, Target.Action(Settings.ACTION_DISPLAY_SETTINGS)),
            VendorItem.Toggle("Eye comfort shield", "Samsung's blue light filter. Adaptive and schedule: Display › Eye comfort shield", Icons.Rounded.Tune,
                "system", "blue_light_filter", listOf(Target.Action(Settings.ACTION_DISPLAY_SETTINGS))),
            link("Easy mode", "Display › Easy mode: bigger icons and text, simpler layout", Icons.Rounded.Smartphone, Target.Action(Settings.ACTION_DISPLAY_SETTINGS)),
            link("Navigation bar options", "Display › Navigation bar: button order, gesture hints, swipe gestures", Icons.Rounded.Gesture, Target.Action(Settings.ACTION_DISPLAY_SETTINGS)),
            VendorItem.Toggle("Gesture hint", "The bar at the bottom with gesture navigation", Icons.Rounded.Gesture,
                "global", "navigation_bar_gesture_hint", listOf(Target.Action(Settings.ACTION_DISPLAY_SETTINGS))),
            link("Accidental touch protection", "Display › Accidental touch protection: ignore touches in a pocket or bag", Icons.Rounded.Block, Target.Action(Settings.ACTION_DISPLAY_SETTINGS)),
            VendorItem.Toggle("Touch sensitivity", "Higher sensitivity, for screen protectors", Icons.Rounded.Gesture,
                "system", "auto_adjust_touch", listOf(Target.Action(Settings.ACTION_DISPLAY_SETTINGS))),
        )),
        VendorSection("Notifications", listOf(
            link("Notification pop-up style", "Notifications › Notification pop-up style: Brief or Detailed", Icons.Rounded.Tune, SETTINGS),
            link("Lock screen notification style", "Lock screen › Notifications: icons only or details", Icons.Rounded.Tune, SETTINGS),
            link("Show app icons", "Notifications › Advanced settings › Show app icons", Icons.Rounded.Extension, SETTINGS),
            link("Notification sorting", "Notifications › Advanced settings › Sort by time or priority", Icons.Rounded.Tune, SETTINGS),
        )),
        VendorSection("Connections", listOf(
            link("Block pairing requests", "Bluetooth › ⋮ › Advanced settings", Icons.Rounded.Block, Target.Action(Settings.ACTION_BLUETOOTH_SETTINGS)),
            // One UI's SIM manager (the S23 answers this action with it); the option itself isn't a key the shell can change.
            link("Dual SIM always on", "In One UI's SIM manager: take calls on one SIM while the other is busy",
                Icons.Rounded.SimCard, Target.Action(Settings.ACTION_MANAGE_ALL_SIM_PROFILES_SETTINGS)),
        )),
        VendorSection("Sounds and vibration", listOf(
            link("Ringtone for each SIM", "Sounds and vibration › Ringtone", Icons.Rounded.SimCard, Target.Action(Settings.ACTION_SOUND_SETTINGS)),
            link("Use Volume keys for media", "Sounds and vibration › Volume", Icons.AutoMirrored.Rounded.VolumeUp, Target.Action(Settings.ACTION_SOUND_SETTINGS)),
            link("Vibration patterns", "Sounds and vibration › Call / Notification vibration pattern", Icons.Rounded.Vibration, Target.Action(Settings.ACTION_SOUND_SETTINGS)),
            link("Keyboard sound and vibration", "Sounds and vibration › System sound/vibration control", Icons.Rounded.Keyboard, Target.Action(Settings.ACTION_SOUND_SETTINGS)),
            link("Dolby Atmos and equalizer", "Sounds and vibration › Sound quality and effects", Icons.Rounded.MusicNote, Target.Action(Settings.ACTION_SOUND_SETTINGS)),
        )),
        VendorSection("Customization", listOf(
            link("Side button", "Advanced features › Side button", Icons.Rounded.Gesture, SETTINGS),
            link("Modes and Routines", "Automations by time, place or app", Icons.Rounded.Tune, Target.App("com.samsung.android.app.routines")),
            link("Good Lock", "Samsung's customization modules", Icons.Rounded.Extension,
                Target.App("com.samsung.android.goodlock"), Target.Store("com.samsung.android.goodlock")),
        )),
    )
    Vendor.Pixel -> listOf(
        VendorSection("Battery", listOf(
            VendorItem.Toggle("Adaptive charging", "Finish charging just before you unplug", Icons.Rounded.BatteryChargingFull, "secure", "adaptive_charging_enabled",
                listOf(Target.Action(Intent.ACTION_POWER_USAGE_SUMMARY))),
        )),
        VendorSection("Display", listOf(
            link("Increase touch sensitivity", "Display › Increase touch sensitivity: for screen protectors", Icons.Rounded.Gesture, Target.Action(Settings.ACTION_DISPLAY_SETTINGS)),
            link("Prevent accidental touches", "Display › Prevent accidental touches", Icons.Rounded.Block, Target.Action(Settings.ACTION_DISPLAY_SETTINGS)),
        )),
        VendorSection("Pixel features", listOf(
            link("Quick Tap", "System › Gestures › Quick Tap", Icons.Rounded.Gesture, SETTINGS),
            link("Now Playing", "Sound & vibration › Now Playing", Icons.Rounded.MusicNote, Target.Action(Settings.ACTION_SOUND_SETTINGS)),
        )),
    )
    Vendor.Xiaomi -> listOf(
        VendorSection("Background apps", listOf(
            link("Autostart", "Which apps may start on their own", Icons.Rounded.RocketLaunch,
                Target.Component("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            link("Battery saver for apps", "No restrictions / Battery saver per app", Icons.Rounded.BatteryChargingFull,
                Target.Component("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")),
            link("Security app", "Cleaner, permissions, speed boost", Icons.Rounded.Security, Target.App("com.miui.securitycenter")),
        )),
        VendorSection("System", listOf(
            link("MIUI / HyperOS optimization", "Developer options › Turn on MIUI optimization", Icons.Rounded.Tune, Target.Action(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)),
        )),
    )
    Vendor.Huawei -> listOf(
        VendorSection("Background apps", listOf(
            link("App launch", "Let apps start and run in the background", Icons.Rounded.RocketLaunch,
                Target.Component("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"), Target.App("com.huawei.systemmanager")),
            link("Phone Manager", "Cleaner, battery, app launch", Icons.Rounded.Security, Target.App("com.huawei.systemmanager")),
        )),
    )
    Vendor.Honor -> listOf(
        VendorSection("Background apps", listOf(
            link("App launch", "Battery › App launch", Icons.Rounded.RocketLaunch, Target.Action(Intent.ACTION_POWER_USAGE_SUMMARY)),
            link("Optimizer", "Cleaner, battery, app launch", Icons.Rounded.Security, Target.App("com.hihonor.systemmanager")),
        )),
    )
    Vendor.OnePlus -> listOf(
        VendorSection("Background apps", listOf(
            link("Auto launch", "Which apps may start on their own", Icons.Rounded.RocketLaunch,
                Target.Component("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"), Target.App("com.coloros.phonemanager")),
            link("Phone Manager", "Cleaner, battery, privacy", Icons.Rounded.Security, Target.App("com.coloros.phonemanager")),
        )),
    )
    Vendor.Vivo -> listOf(
        VendorSection("Background apps", listOf(
            link("Background startup", "Which apps may start in the background", Icons.Rounded.RocketLaunch,
                Target.Component("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"), Target.App("com.iqoo.secure")),
            link("i Manager", "Cleaner, battery, app manager", Icons.Rounded.Security, Target.App("com.iqoo.secure")),
        )),
    )
    Vendor.Motorola -> listOf(
        VendorSection("Moto", listOf(
            link("Moto gestures", "Chop for flashlight, twist for camera…", Icons.Rounded.Gesture, Target.App("com.motorola.actions")),
        )),
    )
    Vendor.Sony -> listOf(
        VendorSection("Battery", listOf(
            link("STAMINA mode and Battery Care", "Battery", Icons.Rounded.BatteryChargingFull, Target.Action(Intent.ACTION_POWER_USAGE_SUMMARY)),
        )),
    )
    Vendor.Asus -> listOf(
        VendorSection("Background apps", listOf(
            link("Auto-start manager", "Which apps may start on their own", Icons.Rounded.RocketLaunch,
                Target.Component("com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity"), Target.App("com.asus.mobilemanager")),
        )),
    )
    Vendor.Nothing -> listOf(
        VendorSection("Nothing", listOf(
            link("Glyph Interface", "Settings › Glyph Interface", Icons.Rounded.Extension, SETTINGS),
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
    Toast.makeText(context, "This phone has no such page", Toast.LENGTH_SHORT).show()
}

// ---------------------------------------------------------------- screen

/** The Vendor tab: settings only one phone maker has. Opens on this phone's maker; others can be looked at too. */
@Composable
fun DeviceScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val mine = remember { Vendor.ofThisPhone() }
    var selectedName by rememberSaveable { mutableStateOf(mine?.name) }
    val selected = selectedName?.let { n -> Vendor.entries.firstOrNull { it.name == n } }
    var asking by remember { mutableStateOf<Vendor?>(null) }
    var askingNone by remember { mutableStateOf(false) }

    ScreenScaffold(
        title = "Vendor",
        modifier = modifier,
        actions = {
            VendorPicker(mine, selected) { v ->
                if (v == mine) selectedName = v?.name
                else if (v == null) askingNone = true else asking = v
            }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp)) {
            item {
                SettingsGroup {
                    NavigationRow(
                        title = Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL,
                        summary = "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}" + (mine?.let { " · ${it.label}" } ?: ""),
                        icon = Icons.Rounded.Smartphone,
                        showChevron = false,
                    )
                }
            }
            if (selected == null) item {
                Text(
                    if (mine == null) "Nothing for ${Build.MANUFACTURER} phones yet. Pick a vendor at the top to look at theirs."
                    else "No vendor picked",
                    Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected != null) {
                if (selected != mine) item {
                    Text(
                        "These are ${selected.label} settings. On this phone they will most likely do nothing.",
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
                        "Arrow = opens ${selected.label}'s own page; the summary says where to tap. These pages are experimental: " +
                            "they couldn't be checked on a real ${selected.label} phone yet.",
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
            title = { Text("Show ${v.label} settings?") },
            text = {
                Text(
                    (if (mine != null) "This is a ${mine.label} phone. " else "This phone isn't a ${v.label}. ") +
                        "${v.label} settings will most likely do nothing here, or open pages that don't exist.",
                )
            },
            confirmButton = { TextButton(onClick = { selectedName = v.name; asking = null }) { Text("Show anyway") } },
            dismissButton = { TextButton(onClick = { asking = null }) { Text("Cancel") } },
        )
    }
    if (askingNone) AlertDialog(
        onDismissRequest = { askingNone = false },
        title = { Text("Hide ${mine?.label} settings?") },
        text = { Text("This is a ${mine?.label} phone; with None, its own settings won't be shown.") },
        confirmButton = { TextButton(onClick = { selectedName = null; askingNone = false }) { Text("Hide") } },
        dismissButton = { TextButton(onClick = { askingNone = false }) { Text("Cancel") } },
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
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Vendor")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable fun entry(v: Vendor?, note: String? = null) = DropdownMenuItem(
                text = {
                    Text(
                        (v?.label ?: "None") + (note?.let { " · $it" } ?: ""),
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
            summary = item.summary + " · experimental",
            icon = item.icon,
            trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
            onClick = { open(context, item.targets) },
        )
        is VendorItem.Toggle -> SettingRow(item)
    }
}

/** A vendor setting this phone has: switch or choice; long-press for "View page". Falls back to a link when the key is missing. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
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
        if (!r.ok) Toast.makeText(context, "Couldn't change it: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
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
    val showAdb = com.codrutsoft.codysettings.core.ui.adbCommandsOn()
    Box {
        // The app's standard row, so the icon gets the same tonal circle as everywhere else.
        NavigationRow(
            title = item.title,
            summary = (if (isChoice && value != null) item.format(value) + " · " else "") +
                item.summary + " · experimental" + if (noShell) " · needs Shizuku" else "",
            icon = item.icon,
            enabled = s != null,
            showChevron = false,
            trailing = if (isChoice) null else {
                { androidx.compose.material3.Switch(checked = value == "1", onCheckedChange = { write(if (it) "1" else "0") }, enabled = s != null) }
            },
            onLongClick = if (item.targets.isNotEmpty() || showAdb) ({ menu = true }) else null,
            onClick = { if (isChoice) choosing = true else write(if (value == "1") "0" else "1") },
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (item.targets.isNotEmpty()) DropdownMenuItem(text = { Text("View page") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }, onClick = { menu = false; open(context, item.targets) })
            if (showAdb) com.codrutsoft.codysettings.core.ui.AdbMenuItems(
                com.codrutsoft.codysettings.core.ui.settingsAdb(item.table, item.key, value),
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
