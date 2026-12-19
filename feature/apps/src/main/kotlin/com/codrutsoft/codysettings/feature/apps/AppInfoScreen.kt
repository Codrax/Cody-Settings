package com.codrutsoft.codysettings.feature.apps

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.ui.SearchField
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.IconButton
import androidx.compose.foundation.lazy.rememberLazyListState
import com.codrutsoft.codysettings.core.ui.AppIcon
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.apps.ActivityCatalog
import com.codrutsoft.codysettings.core.apps.AppAction
import com.codrutsoft.codysettings.core.apps.AppComponent
import com.codrutsoft.codysettings.core.apps.AppFiles
import com.codrutsoft.codysettings.core.apps.AppFolder
import com.codrutsoft.codysettings.core.apps.AppPermission
import com.codrutsoft.codysettings.core.apps.AppRepository
import com.codrutsoft.codysettings.core.apps.AppSettingsRepository
import com.codrutsoft.codysettings.core.apps.AppStorage
import com.codrutsoft.codysettings.core.apps.DataUsage
import com.codrutsoft.codysettings.core.apps.PerAppSettings
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.shizuku.ShellResult
import com.codrutsoft.codysettings.core.shizuku.ShizukuManager
import com.codrutsoft.codysettings.core.shizuku.ShizukuState
import com.codrutsoft.codysettings.core.ui.BarAction
import com.codrutsoft.codysettings.core.ui.FloatingActionBar
import com.codrutsoft.codysettings.core.ui.LocalSettingsSync
import com.codrutsoft.codysettings.core.ui.PlaceholderScreen
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class AppInfoTab(val label: String, val icon: ImageVector) {
    Info(tr("Info"), Icons.Rounded.Info),
    Permissions(tr("Permissions"), Icons.Rounded.Security),
    Notifications(tr("Notifications"), Icons.Rounded.Notifications),
    Battery(tr("Battery"), Icons.Rounded.BatteryStd),
    Data(tr("Data"), Icons.Rounded.DataUsage),
    Defaults(tr("Defaults"), Icons.Rounded.Link),
    Activities(tr("Activities"), Icons.Rounded.Layers),
    Components(tr("Components"), Icons.Rounded.Extension),
}

/** Details, settings and actions for one app, split into tabs under a fixed header. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun AppInfoScreen(
    packageName: String,
    onBack: () -> Unit,
    onBrowseFolder: (AppFolder) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apps by AppRepository.apps.collectAsState()
    val lastUsedMap by AppRepository.lastUsed.collectAsState()
    val hasUsageAccess by AppRepository.hasUsageAccess.collectAsState()
    val shizukuState by ShizukuManager.state.collectAsState()
    val shizuku = shizukuState is ShizukuState.Granted
    val app = apps?.firstOrNull { it.packageName == packageName }

    if (app == null) {
        PlaceholderScreen(
            title = tr("App info"),
            description = tr("This app is no longer installed."),
            onBack = onBack,
            modifier = modifier,
        )
        return
    }

    var tab by rememberSaveable { mutableStateOf(AppInfoTab.Info) }
    // Components can be slow for big apps, so load them only once that tab is opened.
    var componentsWanted by rememberSaveable { mutableStateOf(false) }
    if (tab == AppInfoTab.Components) componentsWanted = true
    // Bumped after every change, to re-read the settings.
    var reload by remember { mutableIntStateOf(0) }
    // Which reload each read has finished; switches settle only when both caught up.
    var permissionsReadFor by remember { mutableIntStateOf(0) }
    var settingsReadFor by remember { mutableIntStateOf(0) }

    val installer by produceState<String?>(null, packageName) {
        value = withContext(Dispatchers.IO) { AppRepository.installerOf(packageName) }
    }
    val permissions by produceState<List<AppPermission>?>(null, packageName, app.lastUpdateTime, reload) {
        value = withContext(Dispatchers.IO) { AppRepository.permissionsOf(packageName) }
        permissionsReadFor = reload
    }
    val storage by produceState<AppStorage?>(null, packageName, app.lastUpdateTime, hasUsageAccess) {
        value = withContext(Dispatchers.IO) { AppRepository.storageOf(packageName) }
    }
    val components by produceState<List<AppComponent>?>(null, packageName, componentsWanted) {
        if (componentsWanted) value = withContext(Dispatchers.IO) { AppRepository.componentsOf(packageName) }
    }
    val settings by produceState<PerAppSettings?>(null, packageName, shizuku, reload) {
        value = if (shizuku) AppSettingsRepository.load(app) else null
        settingsReadFor = reload
    }
    val folders by produceState<List<AppFolder>>(emptyList(), packageName, shizuku) {
        value = if (shizuku) AppFiles.foldersOf(packageName) else emptyList()
    }
    val dataUsage by produceState<DataUsage?>(null, app.uid, hasUsageAccess, tab == AppInfoTab.Data) {
        if (tab == AppInfoTab.Data) value = withContext(Dispatchers.IO) { AppRepository.dataUsageOf(app.uid) }
    }

    /** Runs a settings change, reports failures, then re-reads everything. */
    fun change(what: String, block: suspend () -> ShellResult) {
        scope.launch {
            val r = block()
            if (!r.ok) Toast.makeText(context, "$what failed: ${r.message}", Toast.LENGTH_LONG).show()
            else AppLog.i("Apps", "$what: ${app.packageName}")
            reload++
        }
    }
    val pkg = app.packageName
    val settingActions = remember(pkg, app.uid) {
        AppSettingActions(
            setPermission = { perm, on -> change(tr("Permission %1\$s", perm)) { AppSettingsRepository.setRuntimePermission(pkg, perm, on) } },
            setOp = { sa, on -> change(sa.title) { AppSettingsRepository.setOp(pkg, sa.op, if (on) "allow" else sa.offMode) } },
            setManageIfUnused = { on -> change(tr("Manage if unused")) { AppSettingsRepository.setManageIfUnused(pkg, on) } },
            setNotifications = { on -> change(tr("Notifications")) { AppSettingsRepository.setNotifications(pkg, on) } },
            setBattery = { mode -> change(tr("Battery: %1\$s", mode.label)) { AppSettingsRepository.setBattery(pkg, mode) } },
            setBackgroundData = { on -> change(tr("Background data")) { AppSettingsRepository.setBackgroundData(app.uid, on) } },
            setUnrestrictedData = { on -> change(tr("Unrestricted data")) { AppSettingsRepository.setUnrestrictedData(app.uid, on) } },
            setDataSaver = { on -> change(tr("Data Saver")) { AppSettingsRepository.setDataSaver(on) } },
            setOpenLinks = { on -> change(tr("Open supported links")) { AppSettingsRepository.setOpenLinks(pkg, on) } },
            setAllLinks = { on -> change(tr("Link choices")) { AppSettingsRepository.setAllLinksSelected(pkg, on) } },
            setLink = { domain, on -> change(domain) { AppSettingsRepository.setLinkSelected(pkg, domain, on) } },
        )
    }

    // Export APK: a single .apk, or a .apks zip when the app is split.
    val exportApk = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.android.package-archive"),
    ) { uri -> if (uri != null) scope.launch { exportApks(context, storage, uri, zip = false) } }
    val exportApks = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> if (uri != null) scope.launch { exportApks(context, storage, uri, zip = true) } }

    val launchIntent = if (app.isUninstalled) null else context.packageManager.getLaunchIntentForPackage(packageName)
    val runner = rememberAppActionRunner()
    fun act(action: AppAction) = runner.request(action, listOf(app))

    // Samsung-style bar pinned to the bottom. Past six buttons, the rest go into "More".
    val barActions = buildList {
        add(BarAction(tr("Open"), Icons.Rounded.PlayArrow, enabled = launchIntent != null) {
            launchIntent?.let { context.startActivity(it) }
        })
        if (app.isUninstalled) {
            add(BarAction(tr("Install"), Icons.Rounded.InstallMobile) { act(AppAction.Install) })
        } else {
            add(BarAction(tr("Uninstall"), Icons.Rounded.Delete) { act(AppAction.Uninstall) })
        }
        if (AppAction.Enable.appliesTo(app)) add(BarAction(tr("Enable"), Icons.Rounded.CheckCircle) { act(AppAction.Enable) })
        else add(BarAction(tr("Disable"), Icons.Rounded.Block, enabled = AppAction.Disable.appliesTo(app)) { act(AppAction.Disable) })
        add(BarAction(tr("Force stop"), Icons.Rounded.Stop, enabled = AppAction.ForceStop.appliesTo(app)) { act(AppAction.ForceStop) })
        add(BarAction(tr("System info"), Icons.AutoMirrored.Rounded.OpenInNew) { openSystemAppInfo(context, packageName) })
        add(BarAction(tr("Archive"), Icons.Rounded.Archive, enabled = AppAction.Archive.appliesTo(app)) { act(AppAction.Archive) })
        if (AppAction.UninstallUpdates.appliesTo(app)) {
            add(BarAction(tr("Uninstall updates"), Icons.Rounded.History) { act(AppAction.UninstallUpdates) })
        }
    }

    AppActionDialogs(runner)

    // Activities tab: same list as Apps › Activities, only this app's.
    val activityUi = rememberActivityUi()
    ActivityDialogs(activityUi)
    var actQuery by rememberSaveable { mutableStateOf("") }
    var permQuery by rememberSaveable(packageName) { mutableStateOf("") }
    var notifQuery by rememberSaveable(packageName) { mutableStateOf("") }
    var actExported by rememberSaveable { mutableStateOf(true) }
    var actPrivate by rememberSaveable { mutableStateOf(true) }
    val allActivities by ActivityCatalog.activities.collectAsState()
    LaunchedEffect(tab == AppInfoTab.Activities) {
        if (tab == AppInfoTab.Activities) ActivityCatalog.ensureLoaded(context.applicationContext)
    }
    val ownActivities = remember(allActivities, packageName) { allActivities?.filter { it.packageName == packageName } }
    LaunchedEffect(runner.running) { if (runner.running == null) reload++ }
    // Back from another app (stock App info, Play Store…): show what changed there.
    val resumed = com.codrutsoft.codysettings.core.ui.resumeCount()
    LaunchedEffect(resumed) { if (resumed > 0) reload++ }
    // Installed, uninstalled or updated while this page is open.
    val packageChanges by AppRepository.changes.collectAsState()
    LaunchedEffect(packageChanges) { if (packageChanges > 0) reload++ }

    var showManifest by rememberSaveable { mutableStateOf(false) }
    if (showManifest) {
        ManifestScreen(packageName, app.label, onBack = { showManifest = false })
        return
    }

    val swipe = rememberTabSwipe()
    val listState = rememberLazyListState()
    // A new tab starts right under the tab bar if the header was scrolled away.
    fun showTab(t: AppInfoTab) {
        if (t == tab) return
        tab = t
        if (listState.firstVisibleItemIndex > 0) scope.launch { listState.scrollToItem(1) }
    }

    ScreenScaffold(
        title = tr("App info"),
        onBack = onBack,
        modifier = modifier,
        compactTitle = true,
        actions = {
            if (!app.isUninstalled) {
                IconButton(onClick = { showManifest = true }) { Icon(Icons.Rounded.Code, contentDescription = tr("View manifest")) }
            }
        },
        bottomBar = { FloatingActionBar(barActions) },
    ) { padding ->
        CompositionLocalProvider(LocalSettingsSync provides minOf(permissionsReadFor, settingsReadFor)) {
        LazyColumn(
            state = listState,
            // Top padding as a modifier (not content padding) so the tab bar sticks right under the title.
            modifier = Modifier
                .fillMaxSize()
                .tabSwipe(swipe) { dir ->
                    val next = AppInfoTab.entries.getOrNull(tab.ordinal + dir) ?: return@tabSwipe false
                    showTab(next)
                    true
                }
                .padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp),
        ) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AppIcon(packageName, 80.dp, dimmed = !app.isEnabled || app.isUninstalled)
                    Text(app.label, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    Text(
                        packageName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    AppPills(app)
                }
            }

            stickyHeader(key = "tabs") {
                PrimaryScrollableTabRow(
                    selectedTabIndex = tab.ordinal,
                    containerColor = MaterialTheme.colorScheme.surface,
                    edgePadding = 8.dp,
                ) {
                    AppInfoTab.entries.forEach { t ->
                        Tab(
                            selected = tab == t,
                            onClick = { showTab(t) },
                            text = { Text(t.label, maxLines = 1) },
                            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            icon = { Icon(t.icon, contentDescription = null) },
                        )
                    }
                }
            }

            // The tab's own rows, which follow a swipe.
            with(ModifiedLazyListScope(this, swipe.contentModifier)) {
            val copyLabeled: (String, String) -> Unit = { label, text -> copy(context, label, text) }
            val grantUsage = { grantUsageAccess(context, scope) }
            when (tab) {
                AppInfoTab.Info -> {
                infoTab(
                    app = app,
                    installer = installer,
                    lastUsed = lastUsedSummary(lastUsedMap[packageName], hasUsageAccess).removePrefix("Last used: "),
                    onCopy = copyLabeled,
                    onPlayStore = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName")),
                            )
                        }
                    },
                )
                storageTab(
                    storage = storage,
                    hasUsageAccess = hasUsageAccess,
                    folders = folders,
                    onCopy = copyLabeled,
                    onGrantUsage = grantUsage,
                    onManage = { openSystemAppInfo(context, packageName) },
                    onExport = {
                        val version = app.versionName?.replace(Regex("[^A-Za-z0-9._-]"), "_") ?: app.versionCode.toString()
                        val name = "${app.packageName}-$version"
                        if (storage?.splitApks.isNullOrEmpty()) exportApk.launch("$name.apk") else exportApks.launch("$name.apks")
                    },
                    onBrowse = onBrowseFolder,
                )
                }
                AppInfoTab.Permissions -> permissionsTab(
                    app, permissions, settings, shizuku, settingActions,
                    onCopy = { copy(context, tr("Permission"), it) },
                    query = permQuery, onQuery = { permQuery = it },
                )
                AppInfoTab.Notifications -> notificationsTab(app, settings, shizuku, settingActions, notifQuery, { notifQuery = it }) {
                    openStock(
                        context,
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
                        packageName,
                    )
                }
                AppInfoTab.Battery -> batteryTab(settings, shizuku, settingActions) { openSystemAppInfo(context, packageName) }
                AppInfoTab.Data -> dataTab(dataUsage, hasUsageAccess, settings, shizuku, settingActions, onGrantUsage = grantUsage)
                AppInfoTab.Defaults -> defaultsTab(settings, shizuku, settingActions) {
                    openStock(context, Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS), packageName)
                }
                AppInfoTab.Activities -> {
                    item { SearchField(actQuery, onChange = { actQuery = it }, placeholder = tr("Search")) }
                    item { ActivityKindPills(actExported, actPrivate, { actExported = it }, { actPrivate = it }) }
                    val list = ownActivities
                    if (list == null) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    } else {
                        val shown = list.matching(actQuery, actExported, actPrivate)
                        item { ActivityCount(shown.size) }
                        itemsIndexed(shown, key = { _, a -> "act:" + a.className }) { i, a ->
                            ActivityListItem(a, i, shown.size, activityUi, showApp = false)
                        }
                    }
                }
                AppInfoTab.Components -> componentsTab(
                    packageName = packageName,
                    components = components,
                    onCopy = { copy(context, tr("Component"), it) },
                )
            }
            }
        }
        }
    }
}

internal fun copy(context: Context, label: String, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
}

/** Opens Android's own App info page, or the full app list if that page can't be opened. */
internal fun openSystemAppInfo(context: Context, packageName: String) {
    val detail = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
    runCatching { context.startActivity(detail) }.onFailure {
        AppLog.w("Apps", "System App info page unavailable, opening app list")
        context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS))
    }
}

/** Opens a stock settings page; if this phone doesn't have it, the app's App info page instead. */
internal fun openStock(context: Context, intent: Intent, packageName: String) {
    runCatching { context.startActivity(intent) }.onFailure { openSystemAppInfo(context, packageName) }
}
