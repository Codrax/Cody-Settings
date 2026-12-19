@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.codrutsoft.codysettings.feature.apps

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.ui.searchHas
import com.codrutsoft.codysettings.core.ui.SearchField
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.key
import com.codrutsoft.codysettings.core.ui.OptimisticSwitch
import com.codrutsoft.codysettings.core.ui.LocalSettingsSync
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.codrutsoft.codysettings.core.ui.permissionIcon
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Shop
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.apps.AppComponent
import com.codrutsoft.codysettings.core.apps.AppFolder
import com.codrutsoft.codysettings.core.apps.BatteryMode
import com.codrutsoft.codysettings.core.apps.DataUsage
import com.codrutsoft.codysettings.core.apps.PerAppSettings
import com.codrutsoft.codysettings.core.apps.SPECIAL_ACCESS
import com.codrutsoft.codysettings.core.apps.AppEntry
import com.codrutsoft.codysettings.core.apps.AppPermission
import com.codrutsoft.codysettings.core.apps.AppStorage
import com.codrutsoft.codysettings.core.apps.ComponentType
import com.codrutsoft.codysettings.core.apps.DebloatInfo
import com.codrutsoft.codysettings.core.apps.RemovalSafety
import com.codrutsoft.codysettings.core.shizuku.ShizukuBanner
import com.codrutsoft.codysettings.core.ui.GroupedItem
import com.codrutsoft.codysettings.core.ui.IconTone
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.Pill
import com.codrutsoft.codysettings.core.ui.PillTone
import com.codrutsoft.codysettings.core.ui.RadioRow
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import java.text.DateFormat
import java.util.Date

// ---------- Info ----------

internal fun LazyListScope.infoTab(
    app: AppEntry,
    installer: String?,
    lastUsed: String,
    onCopy: (String, String) -> Unit,
    onPlayStore: () -> Unit,
) {
    app.debloat?.let { info ->
        item { SectionHeader(tr("Debloat info")) }
        item { DebloatSection(info, onCopy) }
    }

    item { SectionHeader(tr("Details")) }
    item {
        SettingsGroup {
            DetailRow(Icons.Rounded.NewReleases, tr("Version"), "${app.versionName ?: "?"} (${app.versionCode})", onCopy)
            DetailRow(Icons.Rounded.Code, "SDK", tr("Targets API %1\$s · min API %2\$s", app.targetSdk, app.minSdk), onCopy, IconTone.Secondary)
            DetailRow(Icons.Rounded.Badge, "UID", app.uid.toString(), onCopy, IconTone.Tertiary)
            DetailRow(Icons.Rounded.Storefront, tr("Installed by"), installer ?: if (app.isSystem) tr("System image") else tr("Unknown"), onCopy, IconTone.Secondary)
            DetailRow(Icons.Rounded.CalendarMonth, tr("First installed"), formatDate(app.firstInstallTime), onCopy)
            DetailRow(Icons.Rounded.Update, tr("Last updated"), formatDate(app.lastUpdateTime), onCopy, IconTone.Tertiary)
            DetailRow(Icons.Rounded.Schedule, tr("Last used"), lastUsed, onCopy, IconTone.Secondary)
        }
    }

    item { SectionHeader(tr("More")) }
    item {
        SettingsGroup {
            NavigationRow(
                title = tr("Play Store page"),
                icon = Icons.Rounded.Shop,
                trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                onClick = onPlayStore,
            )
            NavigationRow(
                title = tr("Copy package name"),
                icon = Icons.Rounded.ContentCopy,
                iconTone = IconTone.Secondary,
                showChevron = false,
                onClick = { onCopy(tr("Package name"), app.packageName) },
            )
        }
    }
}

/** What the UAD-ng list says about this app: rating, which list, description, related packages. */
@Composable
private fun DebloatSection(info: DebloatInfo, onCopy: (String, String) -> Unit) {
    val (tone, iconTone, meaning) = when (info.safety) {
        RemovalSafety.Recommended -> Triple(PillTone.Primary, IconTone.Primary, tr("Safe to remove for most people"))
        RemovalSafety.Advanced -> Triple(PillTone.Secondary, IconTone.Secondary, tr("Removing it may break some features"))
        RemovalSafety.Expert -> Triple(PillTone.Warning, IconTone.Tertiary, tr("Only remove if you know what it does"))
        RemovalSafety.Unsafe -> Triple(PillTone.Error, IconTone.Error, tr("Removing it can break the system or bootloop"))
    }
    val listName = when (info.list) {
        "Oem" -> tr("Manufacturer (OEM)")
        "Aosp" -> tr("Android (AOSP)")
        "Carrier" -> tr("Carrier")
        "Google" -> tr("Google")
        "Misc" -> tr("Miscellaneous")
        else -> info.list
    }
    SettingsGroup {
        NavigationRow(
            title = info.safety.name,
            summary = meaning,
            icon = Icons.Rounded.Shield,
            iconTone = iconTone,
            trailing = { Pill(info.safety.name, tone) },
        )
        if (info.description.isNotBlank()) {
            Text(
                text = info.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 72.dp, end = 20.dp, bottom = 12.dp),
            )
        }
        NavigationRow(title = tr("List"), summary = listName, icon = Icons.Rounded.Category, iconTone = IconTone.Secondary)
        if (info.dependencies.isNotEmpty()) {
            val text = info.dependencies.joinToString("\n")
            NavigationRow(
                title = tr("Related packages"),
                summary = text,
                icon = Icons.Rounded.Link,
                iconTone = IconTone.Tertiary,
                showChevron = false,
                onClick = { onCopy(tr("Related packages"), text) },
            )
        }
        if (info.neededBy.isNotEmpty()) {
            val text = info.neededBy.joinToString("\n")
            NavigationRow(
                title = tr("Needed by"),
                summary = text,
                icon = Icons.Rounded.Warning,
                iconTone = IconTone.Error,
                showChevron = false,
                onClick = { onCopy(tr("Needed by"), text) },
            )
        }
        Text(
            text = tr("From the Universal Android Debloater (UAD-ng) list"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 10.dp),
        )
    }
}

// ---------- Permissions ----------

internal fun LazyListScope.permissionsTab(
    app: AppEntry,
    permissions: List<AppPermission>?,
    settings: PerAppSettings?,
    shizuku: Boolean,
    actions: AppSettingActions,
    onCopy: (String) -> Unit,
    query: String = "",
    onQuery: (String) -> Unit = {},
) {
    if (!shizuku) item { ShizukuBanner() }
    if (permissions == null) {
        loadingItem()
        return
    }
    item(key = "perm-search") { SearchField(query, onQuery) }
    val q = query.trim()
    fun AppPermission.hit() = q.isEmpty() || label.searchHas(q) || name.searchHas(q)

    if (q.isEmpty()) item { SectionHeader(tr("Unused app")) }
    if (q.isEmpty()) item {
        SettingsGroup {
            SwitchRow(
                title = tr("Manage app if unused"),
                summary = tr("Remove permissions, delete temporary files and stop notifications if the app isn't used for a few months"),
                icon = Icons.Rounded.AutoDelete,
                checked = settings?.manageIfUnused ?: false,
                enabled = settings != null,
                onCheckedChange = actions.setManageIfUnused,
            )
        }
    }

    val requested = permissions.associate { it.name to it.granted }
    val special = SPECIAL_ACCESS.filter { it.permission == null || it.permission in requested }
        .filter { q.isEmpty() || it.title.searchHas(q) || it.summary.searchHas(q) || (it.permission ?: it.op).searchHas(q) }
    if (special.isNotEmpty()) item { SectionHeader(tr("Special access")) }
    if (special.isNotEmpty()) item {
        SettingsGroup {
            special.forEach { sa ->
                val mode = settings?.opModes?.get(sa.op)
                val on = mode == "allow" || (mode == "default" && sa.permission != null && requested[sa.permission] == true)
                SwitchRow(
                    title = sa.title,
                    summary = sa.summary,
                    icon = permissionIcon(sa.permission ?: sa.op) ?: Icons.Rounded.Key,
                    iconTone = if (sa.permission == null) IconTone.Tertiary else IconTone.Primary,
                    checked = on,
                    enabled = settings != null,
                    onCheckedChange = { actions.setOp(sa, it) },
                )
            }
        }
    }

    val runtime = permissions.filter { it.runtime && it.hit() }
    val development = permissions.filter { it.development && !it.runtime && it.hit() }
    val other = permissions.filterNot { it.toggleable }.filter { it.hit() }
    if (q.isNotEmpty() && special.isEmpty() && runtime.isEmpty() && development.isEmpty() && other.isEmpty()) {
        item { emptyText(tr("No permissions match")) }
    }

    if (runtime.isNotEmpty()) {
        item { SectionHeader(tr("Runtime · %1\$s of %2\$s allowed", runtime.count { it.granted }, runtime.size)) }
        itemsIndexed(runtime, key = { _, p -> "r:" + p.name }) { i, perm ->
            GroupedItem(i, runtime.size) { PermissionRow(perm, shizuku, actions, onCopy) }
        }
    }
    if (development.isNotEmpty()) {
        item { SectionHeader(tr("ADB-only · %1\$s of %2\$s granted", development.count { it.granted }, development.size)) }
        itemsIndexed(development, key = { _, p -> "d:" + p.name }) { i, perm ->
            GroupedItem(i, development.size) { PermissionRow(perm, shizuku, actions, onCopy) }
        }
    }
    if (other.isNotEmpty()) {
        item { SectionHeader(tr("Other · %1\$s", other.size)) }
        itemsIndexed(other, key = { _, p -> "o:" + p.name }) { i, perm ->
            GroupedItem(i, other.size) { PermissionRow(perm, shizuku, actions, onCopy) }
        }
    }
}

@Composable
private fun PermissionRow(perm: AppPermission, shizuku: Boolean, actions: AppSettingActions, onCopy: (String) -> Unit) {
    NavigationRow(
        title = perm.label,
        summary = perm.name,
        icon = permissionIcon(perm.name) ?: if (perm.granted) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
        iconTone = if (perm.granted) IconTone.Primary else IconTone.Secondary,
        showChevron = false,
        trailing = {
            when {
                perm.toggleable -> OptimisticSwitch(
                    checked = perm.granted,
                    enabled = shizuku,
                    onCheckedChange = { actions.setPermission(perm.name, it) },
                )
                perm.unknown -> Pill(tr("Unknown"))
                perm.granted -> Pill(tr("Granted"), PillTone.Primary)
                else -> Pill(tr("Not granted"))
            }
        },
        onClick = { onCopy(perm.name) },
    )
}

// ---------- Notifications ----------

internal fun LazyListScope.notificationsTab(
    app: com.codrutsoft.codysettings.core.apps.AppEntry?,
    settings: PerAppSettings?,
    shizuku: Boolean,
    actions: AppSettingActions,
    query: String = "",
    onQuery: (String) -> Unit = {},
    onOpenStock: () -> Unit,
) {
    if (!shizuku) item { ShizukuBanner() }
    item { SectionHeader(tr("Notifications")) }
    item {
        SettingsGroup {
            val allowed = settings?.notificationsAllowed
            if (settings != null && allowed == null) {
                NavigationRow(
                    tr("Managed by Android"),
                    summary = tr("This app has no notification permission to switch"),
                    icon = Icons.Rounded.Notifications,
                )
            } else {
                SwitchRow(
                    title = tr("Allow notifications"),
                    icon = Icons.Rounded.Notifications,
                    checked = allowed ?: false,
                    enabled = settings != null,
                    onCheckedChange = actions.setNotifications,
                )
            }
        }
    }
    if (app != null) item(key = "categories:${app.packageName}") {
        NotificationCategories(app, notificationsOn = settings?.notificationsAllowed != false, query = query, onQuery = onQuery)
    }
    item {
        androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 12.dp))
        SettingsGroup {
            StockRow(tr("Android's notification settings"), tr("Everything else for this app's notifications"), Icons.Rounded.Tune, onOpenStock)
        }
    }
}

// ---------- Battery ----------

internal fun LazyListScope.batteryTab(
    settings: PerAppSettings?,
    shizuku: Boolean,
    actions: AppSettingActions,
    onOpenStock: () -> Unit,
) {
    if (!shizuku) item { ShizukuBanner() }
    item { SectionHeader(tr("Background usage")) }
    item {
        SettingsGroup {
            // Select right away; the real mode is shown once it's re-read.
            var pendingMode by remember { mutableStateOf<BatteryMode?>(null) }
            var syncAtChange by remember { mutableStateOf(-1) }
            val sync = LocalSettingsSync.current as? Int ?: 0
            LaunchedEffect(settings?.battery) { if (settings?.battery == pendingMode) pendingMode = null }
            LaunchedEffect(sync) { if (pendingMode != null && sync > syncAtChange) pendingMode = null }
            BatteryMode.entries.forEach { mode ->
                RadioRow(
                    title = mode.label,
                    summary = mode.summary,
                    selected = (pendingMode ?: settings?.battery) == mode,
                    // Changing it needs Shizuku (or root); Android's choice is locked for some apps.
                    enabled = shizuku && settings != null && !settings.batteryLockedBySystem,
                    onClick = {
                        if (settings != null && !settings.batteryLockedBySystem) {
                            pendingMode = mode
                            syncAtChange = sync
                            actions.setBattery(mode)
                        }
                    },
                )
            }
            if (settings?.batteryLockedBySystem == true) {
                Text(
                    tr("Android keeps this app unrestricted; it can't be changed."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                )
            }
        }
    }
    item {
        SettingsGroup {
            StockRow(tr("Battery usage"), tr("Usage since last full charge, in Android's App info"), Icons.Rounded.BatteryChargingFull, onOpenStock)
        }
    }
}

// ---------- Data ----------

internal fun LazyListScope.dataTab(
    usage: DataUsage?,
    hasUsageAccess: Boolean,
    settings: PerAppSettings?,
    shizuku: Boolean,
    actions: AppSettingActions,
    onGrantUsage: () -> Unit,
) {
    if (!shizuku) item { ShizukuBanner() }
    item { SectionHeader(tr("Last 30 days")) }
    item {
        val context = LocalContext.current
        fun size(b: Long) = Formatter.formatShortFileSize(context, b)
        SettingsGroup {
            when {
                !hasUsageAccess -> NavigationRow(
                    title = tr("Data use needs usage access"),
                    summary = tr("Allow it to see how much data this app used"),
                    icon = Icons.Rounded.QueryStats,
                    iconTone = IconTone.Tertiary,
                    showChevron = false,
                    trailing = { FilledTonalButton(onClick = onGrantUsage) { Text(tr("Allow")) } },
                )
                usage == null -> NavigationRow(tr("Loading…"), icon = Icons.Rounded.DataUsage)
                else -> {
                    NavigationRow(
                        title = tr("Mobile data · %1\$s", size(usage.mobileTotal)),
                        summary = tr("Foreground %1\$s · background %2\$s", size(usage.mobileForeground), size(usage.mobileBackground)),
                        icon = Icons.Rounded.SignalCellularAlt,
                    )
                    NavigationRow(
                        title = tr("Wi-Fi · %1\$s", size(usage.wifiTotal)),
                        summary = tr("Foreground %1\$s · background %2\$s", size(usage.wifiForeground), size(usage.wifiBackground)),
                        icon = Icons.Rounded.Wifi,
                        iconTone = IconTone.Secondary,
                    )
                }
            }
        }
    }
    item { SectionHeader(tr("Mobile data")) }
    item {
        SettingsGroup {
            SwitchRow(
                title = tr("Background data"),
                summary = tr("Let the app use mobile data while you're not using it"),
                icon = Icons.Rounded.SyncAlt,
                checked = settings?.backgroundData ?: true,
                enabled = settings != null,
                onCheckedChange = actions.setBackgroundData,
            )
            SwitchRow(
                title = tr("Unrestricted data"),
                summary = tr("Ignore Data Saver for this app"),
                icon = Icons.Rounded.AllInclusive,
                iconTone = IconTone.Secondary,
                checked = settings?.unrestrictedData ?: false,
                enabled = settings != null,
                onCheckedChange = actions.setUnrestrictedData,
            )
            SwitchRow(
                title = tr("Data Saver"),
                summary = tr("For the whole phone: stop background data for apps that aren't unrestricted"),
                icon = Icons.Rounded.DataSaverOn,
                iconTone = IconTone.Tertiary,
                checked = settings?.dataSaverOn ?: false,
                enabled = settings != null,
                onCheckedChange = actions.setDataSaver,
            )
        }
    }
}

// ---------- Defaults ----------

internal fun LazyListScope.defaultsTab(
    settings: PerAppSettings?,
    shizuku: Boolean,
    actions: AppSettingActions,
    onOpenDefaultApps: () -> Unit,
) {
    if (!shizuku) item { ShizukuBanner() }
    if (shizuku && settings == null) {
        loadingItem()
        return
    }
    item { SectionHeader(tr("Open by default")) }
    item {
        SettingsGroup {
            val openLinks = settings?.openLinks
            if (openLinks == null) {
                NavigationRow(tr("No web links"), summary = tr("This app doesn't say it opens any websites"), icon = Icons.Rounded.Link)
            } else {
                SwitchRow(
                    title = tr("Open supported links"),
                    summary = tr("Open links to the sites below in this app"),
                    icon = Icons.Rounded.Link,
                    checked = openLinks,
                    onCheckedChange = actions.setOpenLinks,
                )
                NavigationRow(
                    title = tr("Add all supported links"),
                    icon = Icons.Rounded.AddLink,
                    iconTone = IconTone.Secondary,
                    showChevron = false,
                    onClick = { actions.setAllLinks(true) },
                )
                NavigationRow(
                    title = tr("Remove link choices"),
                    summary = tr("Verified sites stay"),
                    icon = Icons.Rounded.LinkOff,
                    iconTone = IconTone.Tertiary,
                    showChevron = false,
                    onClick = { actions.setAllLinks(false) },
                )
            }
        }
    }
    settings?.domains?.takeIf { it.isNotEmpty() }?.let { domains ->
        item { SectionHeader(tr("Supported links · %1\$s", domains.size)) }
        itemsIndexed(domains, key = { _, d -> "dom:" + d.domain }) { i, d ->
            GroupedItem(i, domains.size) {
                // Verified sites always open in the app, so their switch is fixed on.
                SwitchRow(
                    title = d.domain,
                    summary = if (d.verified) tr("Verified · follows Open supported links") else null,
                    checked = d.verified || d.selected,
                    enabled = shizuku && !d.verified,
                    onCheckedChange = { actions.setLink(d.domain, it) },
                )
            }
        }
    }
    item { SectionHeader(tr("Default app")) }
    item {
        SettingsGroup {
            val roles = settings?.roles.orEmpty()
            NavigationRow(
                title = if (roles.isEmpty()) tr("Not a default app") else tr("Default for"),
                summary = roles.joinToString(", ").ifEmpty { null },
                icon = Icons.Rounded.Star,
            )
            StockRow(tr("Change default apps"), tr("Android's Default apps page"), Icons.Rounded.Apps, onOpenDefaultApps)
        }
    }
}

// ---------- Storage ----------

internal fun LazyListScope.storageTab(
    storage: AppStorage?,
    hasUsageAccess: Boolean,
    folders: List<AppFolder>,
    onCopy: (String, String) -> Unit,
    onGrantUsage: () -> Unit,
    onManage: () -> Unit,
    onExport: () -> Unit,
    onBrowse: (AppFolder) -> Unit,
) {
    if (storage == null) {
        loadingItem()
        return
    }
    item { SectionHeader(tr("Space used")) }
    item {
        val context = LocalContext.current
        fun size(bytes: Long?) = bytes?.let { Formatter.formatShortFileSize(context, it) } ?: "—"
        SettingsGroup {
            if (!hasUsageAccess) {
                NavigationRow(
                    title = tr("Sizes need usage access"),
                    summary = tr("Allow it to see how much space this app uses"),
                    icon = Icons.Rounded.QueryStats,
                    iconTone = IconTone.Tertiary,
                    showChevron = false,
                    trailing = { FilledTonalButton(onClick = onGrantUsage) { Text(tr("Allow")) } },
                )
            } else {
                val total = listOfNotNull(storage.appBytes, storage.dataBytes, storage.cacheBytes)
                    .takeIf { it.isNotEmpty() }?.sum()
                NavigationRow(tr("App"), summary = size(storage.appBytes), icon = Icons.Rounded.Apps)
                NavigationRow(tr("User data"), summary = size(storage.dataBytes), icon = Icons.Rounded.DataObject, iconTone = IconTone.Secondary)
                NavigationRow(tr("Cache"), summary = size(storage.cacheBytes), icon = Icons.Rounded.Cached, iconTone = IconTone.Tertiary)
                NavigationRow(tr("Total"), summary = size(total), icon = Icons.Rounded.PieChart)
            }
            StockRow(tr("Clear data or cache"), tr("In Android's App info › Storage"), Icons.Rounded.CleaningServices, onManage)
        }
    }

    item { SectionHeader("APK") }
    item {
        SettingsGroup {
            NavigationRow(
                title = if (storage.splitApks.isEmpty()) tr("Export APK") else tr("Export APKs"),
                summary = if (storage.splitApks.isEmpty()) tr("Save a copy of the app's APK")
                else tr("Base + %1\$s split APKs, saved together as one .apks file", storage.splitApks.size),
                icon = Icons.Rounded.Download,
                onClick = onExport,
            )
        }
    }

    if (folders.isNotEmpty()) {
        item { SectionHeader(tr("Folders")) }
        item {
            SettingsGroup {
                folders.forEach { f ->
                    NavigationRow(
                        title = f.label,
                        summary = f.path,
                        icon = Icons.Rounded.FolderOpen,
                        iconTone = IconTone.Secondary,
                        onClick = { onBrowse(f) },
                    )
                }
            }
        }
    }

    item { SectionHeader(tr("Locations")) }
    item {
        SettingsGroup {
            DetailRow(Icons.Rounded.Inventory2, "APK", storage.apkPath ?: tr("Unknown"), onCopy)
            if (storage.splitApks.isNotEmpty()) {
                DetailRow(
                    Icons.Rounded.Layers,
                    tr("Split APKs · %1\$s", storage.splitApks.size),
                    storage.splitApks.joinToString("\n") { it.substringAfterLast('/') },
                    onCopy,
                    IconTone.Secondary,
                )
            }
            DetailRow(Icons.Rounded.Folder, tr("Data"), storage.dataDir ?: tr("Unknown"), onCopy, IconTone.Tertiary)
            DetailRow(Icons.Rounded.Memory, tr("Native libraries"), storage.nativeLibDir ?: tr("None"), onCopy, IconTone.Secondary)
        }
    }
}

/** A row that opens one of Android's own pages (marked with the ↗ arrow). */
@Composable
private fun StockRow(title: String, summary: String, icon: ImageVector, onClick: () -> Unit) {
    NavigationRow(
        title = title,
        summary = summary,
        icon = icon,
        iconTone = IconTone.Secondary,
        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
        onClick = onClick,
    )
}

// ---------- Components ----------

internal fun LazyListScope.componentsTab(
    packageName: String,
    components: List<AppComponent>?,
    onCopy: (String) -> Unit,
) {
    if (components == null) {
        loadingItem()
        return
    }
    if (components.isEmpty()) {
        emptyItem(tr("No components found"))
        return
    }
    item(key = "component-filter") {
        // Selection lives in the item; the list below reads it through ComponentList.
        ComponentList(packageName, components, onCopy)
    }
}

/** Type chips plus the list of components of the chosen type. */
@Composable
private fun ComponentList(packageName: String, components: List<AppComponent>, onCopy: (String) -> Unit) {
    // A list item lays its children on top of each other: stack the chips above the list.
    androidx.compose.foundation.layout.Column { ComponentListContent(packageName, components, onCopy) }
}

@Composable
private fun ComponentListContent(packageName: String, components: List<AppComponent>, onCopy: (String) -> Unit) {
    val counts = components.groupingBy { it.type }.eachCount()
    val firstType = ComponentType.entries.firstOrNull { (counts[it] ?: 0) > 0 } ?: ComponentType.Activity
    var type by rememberSaveable(packageName) { mutableStateOf(firstType) }
    val shown = components.filter { it.type == type }.sortedBy { it.name }

    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ){
        ComponentType.entries.forEach { t ->
            run {
                FilterChip(
                    selected = type == t,
                    onClick = { type = t },
                    label = { Text("${t.label} · ${counts[t] ?: 0}") },
                    shape = RoundedCornerShape(50),
                )
            }
        }
    }
    if (shown.isEmpty()) {
        Text(
            tr("None"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 16.dp),
        )
    }
    shown.forEachIndexed { i, c ->
        GroupedItem(i, shown.size) {
            NavigationRow(
                title = c.name.removePrefix(packageName).let { if (it.startsWith(".")) it else c.name.substringAfterLast('.') },
                summary = c.name + (c.permission?.let { tr("\nNeeds %1\$s", it) } ?: ""),
                showChevron = false,
                trailing = {
                    androidx.compose.foundation.layout.Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (c.exported) Pill(tr("Exported"), PillTone.Tertiary)
                        if (!c.enabled) Pill(tr("Disabled"), PillTone.Error)
                    }
                },
                onClick = { onCopy(c.name) },
            )
        }
    }
}

// ---------- Shared ----------

/** A detail line; tapping it copies the value. */
@Composable
private fun DetailRow(
    icon: ImageVector,
    title: String,
    value: String,
    onCopy: (String, String) -> Unit,
    tone: IconTone = IconTone.Primary,
) {
    NavigationRow(
        title = title,
        summary = value,
        icon = icon,
        iconTone = tone,
        showChevron = false,
        onClick = { onCopy(title, value) },
    )
}

private fun LazyListScope.loadingItem() {
    item {
        Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    }
}

private fun LazyListScope.emptyItem(text: String) {
    item {
        Text(
            text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 32.dp),
        )
    }
}

private fun formatDate(time: Long): String =
    if (time <= 0) tr("Unknown") else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))

/** Callbacks the settings tabs use to change things (all through Shizuku). */
internal class AppSettingActions(
    val setPermission: (String, Boolean) -> Unit,
    val setOp: (com.codrutsoft.codysettings.core.apps.SpecialAccess, Boolean) -> Unit,
    val setManageIfUnused: (Boolean) -> Unit,
    val setNotifications: (Boolean) -> Unit,
    val setBattery: (BatteryMode) -> Unit,
    val setBackgroundData: (Boolean) -> Unit,
    val setUnrestrictedData: (Boolean) -> Unit,
    val setDataSaver: (Boolean) -> Unit,
    val setOpenLinks: (Boolean) -> Unit,
    val setAllLinks: (Boolean) -> Unit,
    val setLink: (String, Boolean) -> Unit,
)


@Composable
private fun emptyText(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 32.dp, vertical = 16.dp))
}
