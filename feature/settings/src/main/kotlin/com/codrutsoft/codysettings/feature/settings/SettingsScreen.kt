package com.codrutsoft.codysettings.feature.settings

import com.codrutsoft.codysettings.core.ui.AdbMenuItems
import com.codrutsoft.codysettings.feature.settings.bluetooth.BluetoothTetheringScreen
import android.content.Context
import androidx.compose.material3.DropdownMenu
import com.codrutsoft.codysettings.core.ui.PageColumn
import com.codrutsoft.codysettings.core.ui.adbCommandsOn
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.feature.settings.nfc.NfcScreen
import com.codrutsoft.codysettings.feature.settings.nfc.NfcSettingsScreen
import com.codrutsoft.codysettings.feature.settings.flight.FlightModeScreen
import com.codrutsoft.codysettings.feature.settings.bluetooth.BluetoothScreen
import com.codrutsoft.codysettings.feature.settings.bluetooth.BluetoothSettingsScreen
import com.codrutsoft.codysettings.feature.settings.bluetooth.BluetoothHistoryScreen
import com.codrutsoft.codysettings.feature.settings.bluetooth.BluetoothDeviceScreen
import com.codrutsoft.codysettings.core.ui.DestinationMenuBox
import com.codrutsoft.codysettings.core.ui.Destinations
import com.codrutsoft.codysettings.core.ui.Destination
import com.codrutsoft.codysettings.core.ui.NavRequest
import com.codrutsoft.codysettings.core.ui.AppNavigator
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItem
import com.codrutsoft.codysettings.core.ui.rememberPending
import com.codrutsoft.codysettings.feature.settings.wifi.WifiNetworkScreen
import com.codrutsoft.codysettings.feature.settings.wifi.WifiScreen
import com.codrutsoft.codysettings.feature.settings.wifi.WifiSettingsScreen
import kotlinx.coroutines.launch
import com.codrutsoft.codysettings.core.ui.OptimisticSwitch
import com.codrutsoft.codysettings.core.ui.LocalSettingsSync
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.Crossfade
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.ui.PageStack
import com.codrutsoft.codysettings.core.ui.PlaceholderScreen
import com.codrutsoft.codysettings.core.ui.ScreenScaffold

/** The Settings tab: Samsung-style category cards, plus the page each one opens. */
@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var stack by rememberSaveable { mutableStateOf(listOf("menu")) }
    val back = { stack = AppNavigator.back("Settings", stack) }

    // A favorite or a shortcut can ask for a page, e.g. "settings/Internet/wifi".
    val navRequest by AppNavigator.request.collectAsState()
    LaunchedEffect(navRequest) {
        val route = (navRequest as? NavRequest.Open)?.route?.removePrefix("settings/") ?: return@LaunchedEffect
        if (route == (navRequest as NavRequest.Open).route) return@LaunchedEffect // not a Settings route
        AppNavigator.consume()
        val before = stack
        stack = settingsStackFor(route, context) ?: return@LaunchedEffect
        AppNavigator.opened("Settings", before, stack)
    }

    PageStack(stack = stack, onBack = back, modifier = modifier, tab = "settings") { page ->
        if (page == "menu") {
            SettingsMenu(onOpen = {
                AppLog.d("Nav", "Settings → ${it.name}")
                stack = stack + it.name
            })
        } else if (page == "Internet/wifi") {
            WifiScreen(
                onBack = back,
                onOpenNetwork = { stack = stack + "wifi:net:$it" },
                onOpenSettings = { stack = stack + "wifi:settings" },
            )
        } else if (page == "Bluetooth") {
            BluetoothScreen(
                onBack = back,
                onOpenDevice = { stack = stack + "bt:dev:$it" },
                onOpenSettings = { stack = stack + "bt:settings" },
                onOpenTethering = { stack = stack + "bt:tether" },
            )
        } else if (page == "bt:tether") {
            BluetoothTetheringScreen(onBack = back)
        } else if (page == "Nfc") {
            NfcScreen(onBack = back, onOpenSettings = { stack = stack + "nfc:settings" })
        } else if (page == "nfc:settings") {
            NfcSettingsScreen(onBack = back)
        } else if (page == "Notifications") {
            NotificationsScreen(onBack = back)
        } else if (page == "DoNotDisturb") {
            DoNotDisturbScreen(onBack = back)
        } else if (page == "Personalization") {
            PersonalizationScreen(onBack = back, onOpenDisplay = { stack = stack + tr("Display") })
        } else if (page == "Display") {
            DisplayScreen(onBack = back)
        } else if (page == "Sounds") {
            SoundScreen(onBack = back, onOpen = { stack = stack + it })
        } else if (page == "Sounds/notifvib") {
            NotificationVibrationScreen(onBack = back)
        } else if (page == "Sounds/sysvib") {
            SystemVibrationScreen(onBack = back)
        } else if (page == "Printing") {
            PrintingScreen(onBack = back)
        } else if (page == "Internet/mobile") {
            MobileDataScreen(onBack = back)
        } else if (page == "Internet/cable") {
            CableScreen(onBack = back, onOpenPort = { stack = stack + "cable:eth:$it" })
        } else if (page.startsWith("cable:eth:")) {
            EthernetScreen(name = page.removePrefix("cable:eth:"), onBack = back)
        } else if (page == "Internet/vpn") {
            VpnScreen(onBack = back)
        } else if (page == "Internet/dns") {
            PrivateDnsScreen(onBack = back)
        } else if (page == "Developer") {
            DeveloperScreen(onBack = back)
        } else if (page == "LockScreen") {
            LockScreenScreen(onBack = back, onOpenNotifications = { stack = stack + tr("Notifications") })
        } else if (page == "Security") {
            SecurityScreen(onBack = back)
        } else if (page == "Accounts") {
            AccountsScreen(onBack = back, onOpenAccount = { stack = stack + "acct:$it" })
        } else if (page.startsWith("acct:")) {
            AccountScreen(key = page.removePrefix("acct:"), onBack = back)
        } else if (page == "Advanced") {
            AdvancedSettingsScreen(onBack = back)
        } else if (page == "General") {
            GeneralScreen(onBack = back)
        } else if (page == "About") {
            AboutPhoneScreen(onBack = back)
        } else if (page == "Accessibility") {
            AccessibilityScreen(onBack = back)
        } else if (page == "Usb") {
            UsbScreen(onBack = back)
        } else if (page == "Sim") {
            SimScreen(onBack = back)
        } else if (page == "DefaultApps") {
            DefaultAppsScreen(onBack = back, onOpenLinks = { stack = stack + "Links" })
        } else if (page == "Links") {
            OpeningLinksScreen(onBack = back)
        } else if (page == "Performance") {
            PerformanceScreen(onBack = back)
        } else if (page == "Hotspot") {
            HotspotScreen(onBack = back)
        } else if (page == "FlightMode") {
            FlightModeScreen(onBack = back)
        } else if (page == "bt:settings") {
            BluetoothSettingsScreen(onBack = back, onOpenHistory = { stack = stack + "bt:history" })
        } else if (page == "bt:history") {
            BluetoothHistoryScreen(onBack = back)
        } else if (page.startsWith("bt:dev:")) {
            BluetoothDeviceScreen(address = page.removePrefix("bt:dev:"), onBack = back)
        } else if (page == "wifi:settings") {
            WifiSettingsScreen(onBack = back)
        } else if (page.startsWith("wifi:net:")) {
            WifiNetworkScreen(key = page.removePrefix("wifi:net:"), onBack = back)
        } else if (page.contains('/')) {
            // A row inside a category page, e.g. "Internet/wifi".
            val (cat, id) = page.split('/', limit = 2)
            val item = SUB_ITEMS[SettingsCategory.valueOf(cat)]?.firstOrNull { it.id == id }
            PlaceholderScreen(title = item?.title ?: id, description = item?.summary.orEmpty(), onBack = back)
        } else {
            val category = SettingsCategory.valueOf(page)
            val items = SUB_ITEMS[category]
            if (items == null) {
                PlaceholderScreen(title = category.title, description = category.summary, onBack = back)
            } else {
                CategoryPage(category, items, onBack = back, onOpen = { stack = stack + "${category.name}/${it.id}" })
            }
        }
    }
}

@Composable
private fun SettingsMenu(onOpen: (SettingsCategory) -> Unit) {
    val context = LocalContext.current
    val groups = SettingsCategory.entries.groupBy { it.group }.toSortedMap().values.toList()
    val toggles by rememberToggleStates()
    ScreenScaffold(title = tr("Settings")) { padding ->
        PageColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(groups, key = { it.first().name }) { group ->
                CategoryCard(group, toggles) { category ->
                    val action = category.systemAction
                    if (action == null) onOpen(category)
                    else openSystemPage(context, listOfNotNull(action, category.fallbackAction), category.title)
                }
            }
        }
    }
}

/** One rounded card holding a few categories, like One UI's Settings. */
@Composable
private fun CategoryCard(
    categories: List<SettingsCategory>,
    toggles: Map<QuickToggle, Boolean>,
    onClick: (SettingsCategory) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(vertical = 6.dp)) {
            categories.forEachIndexed { i, category ->
                if (i > 0) RowDivider()
                val toggle = category.toggle
                DestinationMenuBox(category.destination()) { openMenu ->
                    CategoryRow(
                        category.title,
                        category.summary,
                        category.icon, category.color,
                        external = category.systemAction != null,
                        trailing = if (category == SettingsCategory.Sounds) { { RingerButton(category.color) } }
                        else toggle?.let { t -> toggles[t]?.let { on -> { ToggleSwitch(t, on) } } },
                        onLongClick = openMenu,
                        onClick = { onClick(category) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun CategoryRow(
    title: String,
    summary: String,
    icon: ImageVector,
    color: Color,
    external: Boolean = false,
    /** Replaces the colored icon. */
    leading: (@Composable () -> Unit)? = null,
    /** Shown at the end, after a thin divider (e.g. a switch). */
    trailing: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) leading() else RoundIcon(icon, color)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(
                summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            Box(Modifier.width(1.dp).height(32.dp).background(MaterialTheme.colorScheme.outlineVariant))
            Spacer(Modifier.width(14.dp))
            trailing()
        }
        // Rows that hand over to the stock Settings app are marked with an arrow.
        if (external) {
            Spacer(Modifier.width(12.dp))
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = tr("Opens system settings"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(40.dp).clip(CircleShape).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

/** Switch for a [QuickToggle]; moves right away and settles once the phone reports the new state. */
@Composable
internal fun ToggleSwitch(toggle: QuickToggle, checked: Boolean) {
    CompositionLocalProvider(LocalSettingsSync provides commandsDone.intValue) {
        val change = rememberToggleChange(toggle)
        OptimisticSwitch(checked = checked, onCheckedChange = change)
    }
}

/** A row with a [QuickToggle] switch at the end; tapping anywhere on the row flips it too. */
@Composable
internal fun ToggleRow(toggle: QuickToggle, checked: Boolean, title: String, summary: String? = null) {
    CompositionLocalProvider(LocalSettingsSync provides commandsDone.intValue) {
        val pending = rememberPending(checked)
        val change = rememberToggleChange(toggle)
        val showAdb = adbCommandsOn()
        var menu by remember { mutableStateOf(false) }
        Box {
        ListItem(
            modifier = Modifier.combinedClickable(
                onClick = {
                    val next = !(pending.value ?: checked)
                    pending.value = next
                    change(next)
                },
                onLongClick = if (showAdb) ({ menu = true }) else null,
            ),
            headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
            supportingContent = summary?.let { { Text(it) } },
            trailingContent = { OptimisticSwitch(checked = checked, onCheckedChange = change, pending = pending) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            AdbMenuItems(toggle.adb(pending.value ?: checked)) { menu = false }
        }
        }
    }
}

@Composable
internal fun rememberToggleChange(toggle: QuickToggle): (Boolean) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return { on ->
        scope.launch {
            runToggle(context, toggle.label, toggle.command(context, on)) {
                // Hotspot has no setting to watch; ask the shell for the result before the switch settles.
                if (toggle == QuickToggle.Hotspot) HotspotState.readFromShell()
            }
        }
    }
}

/** Button at the end of the Sounds row: tap to cycle Sound → Vibrate → Mute. */
@Composable
internal fun RingerButton(color: Color) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mode by rememberRingerMode()
    val modes = remember { ringerModes(context) }
    val icon = when (mode) {
        RingerMode.Sound -> Icons.AutoMirrored.Rounded.VolumeUp
        RingerMode.Vibrate -> Icons.Rounded.Vibration
        RingerMode.Mute -> Icons.AutoMirrored.Rounded.VolumeOff
    }
    val next = modes[(modes.indexOf(mode).coerceAtLeast(0) + 1) % modes.size]
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (mode == RingerMode.Sound) color.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClickLabel = tr("Switch to %1\$s", next.label)) {
                scope.launch { runToggle(context, tr("Sound mode"), "cmd audio set-ringer-mode ${next.command}") }
            },
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(icon, label = "ringer") {
            Icon(
                it,
                contentDescription = tr("Sound mode: %1\$s", mode.label),
                tint = if (mode == RingerMode.Sound) color else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** Opens a stock Settings page: the first of [actions] this phone has, else the Settings home page. */
internal fun openSystemPage(context: Context, actions: List<String>, title: String) {
    for (action in actions + Settings.ACTION_SETTINGS) {
        try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (e: ActivityNotFoundException) {
            AppLog.w("Settings", "No page for $action")
        }
    }
    Toast.makeText(context, tr("Couldn't open %1\$s", title), Toast.LENGTH_SHORT).show()
}

/** A category's own page: its rows in one card, same look as the main list. */
@Composable
private fun CategoryPage(category: SettingsCategory, items: List<SubItem>, onBack: () -> Unit, onOpen: (SubItem) -> Unit) {
    val toggles by rememberToggleStates()
    ScreenScaffold(title = category.title, onBack = onBack) { padding ->
        PageColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        ) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        items.forEachIndexed { i, item ->
                            if (i > 0) RowDivider()
                            val t = item.toggle
                            DestinationMenuBox(item.destination(category)) { openMenu ->
                                CategoryRow(
                                    item.title, item.summary, item.icon, item.color,
                                    trailing = t?.let { toggles[it]?.let { on -> { ToggleSwitch(t, on) } } },
                                    onLongClick = openMenu,
                                    onClick = { onOpen(item) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RowDivider() {
    HorizontalDivider(
        Modifier.padding(start = 76.dp, end = 20.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
}

private fun SettingsCategory.destination() = Destination("settings/$name", title, summary, icon, color)

private fun SubItem.destination(category: SettingsCategory) =
    Destination("settings/${category.name}/$id", title, summary, icon, color)

/** Makes every Settings page available to favorites and shortcuts. Call once at startup. */
fun registerSettingsDestinations() {
    Destinations.register(SettingsCategory.entries.map { it.destination() })
    Destinations.register(SUB_ITEMS.flatMap { (category, items) -> items.map { it.destination(category) } })
}


/** The pages to show for a route like "Internet/wifi"; null when it names nothing here. */
private fun settingsStackFor(route: String, context: Context): List<String>? {
    // Sub-pages of Bluetooth and Wi-Fi, e.g. "settings/bt:dev:<address>".
    when {
        route.startsWith("bt:") -> return listOf("menu", "Bluetooth", route)
        route == "Links" -> return listOf("menu", "DefaultApps", "Links")
        route.startsWith("nfc:") -> return listOf("menu", "Nfc", route)
        route.startsWith("wifi:") -> return listOf("menu", "Internet", "Internet/wifi", route)
    }
    val parts = route.split('/', limit = 2)
    val category = SettingsCategory.entries.firstOrNull { it.name == parts[0] } ?: return null
    val action = category.systemAction
    return when {
        action != null -> {
            openSystemPage(context, listOfNotNull(action, category.fallbackAction), category.title)
            null
        }
        parts.size == 2 -> listOf("menu", category.name, route)
        else -> listOf("menu", category.name)
    }
}
