@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.codrutsoft.codysettings.feature.apps

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.ui.SearchField
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import com.codrutsoft.codysettings.core.ui.RefreshBox
import androidx.compose.material.icons.rounded.AddToHomeScreen
import kotlinx.coroutines.launch
import android.widget.Toast
import com.codrutsoft.codysettings.core.apps.PermissionKind
import com.codrutsoft.codysettings.core.apps.AppSettingsRepository
import com.codrutsoft.codysettings.core.ui.OptimisticSwitch
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.rememberModalBottomSheetState
import com.codrutsoft.codysettings.core.ui.SwitchRow
import androidx.compose.material3.TextButton
import android.text.format.Formatter
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.key
import com.codrutsoft.codysettings.core.ui.AppIcon
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.provider.Settings
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.apps.AppAction
import com.codrutsoft.codysettings.core.apps.AppEntry
import com.codrutsoft.codysettings.core.apps.AppRepository
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.preferences.AppPreferences
import com.codrutsoft.codysettings.core.preferences.AppsDisplay
import com.codrutsoft.codysettings.core.preferences.AppsSort
import com.codrutsoft.codysettings.core.ui.AppNavigator
import com.codrutsoft.codysettings.core.ui.BarAction
import com.codrutsoft.codysettings.core.ui.NavRequest
import com.codrutsoft.codysettings.core.ui.FloatingActionBar
import com.codrutsoft.codysettings.core.ui.RadioRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppsListScreen(
    onOpenApp: (String) -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val prefs = remember { AppPreferences.get(context) }
    val settings by prefs.settings.collectAsState()
    val apps by AppRepository.apps.collectAsState()
    val loading by AppRepository.loading.collectAsState()
    val lastUsed by AppRepository.lastUsed.collectAsState()
    val sizes by AppRepository.sizes.collectAsState()
    LaunchedEffect(settings.appsSort, apps) {
        if (settings.appsSort == AppsSort.Size && apps != null) AppRepository.loadSizes()
    }
    val hasUsageAccess by AppRepository.hasUsageAccess.collectAsState()

    var query by rememberSaveable { mutableStateOf("") }
    var filters by rememberSaveable { mutableStateOf(DefaultFilters) }
    var selected by rememberSaveable { mutableStateOf(setOf<String>()) }
    var showSheet by rememberSaveable { mutableStateOf(false) }
    var permission by rememberSaveable { mutableStateOf<String?>(null) }
    // Permission groups the user folded away ("allowed" / "denied").
    var collapsed by rememberSaveable { mutableStateOf(setOf<String>()) }
    var showPermissionPicker by rememberSaveable { mutableStateOf(false) }
    val catalog by AppRepository.permissionCatalog.collectAsState()

    // A search result can ask to show the apps that use one permission.
    val navRequest by AppNavigator.request.collectAsState()
    LaunchedEffect(navRequest) {
        (navRequest as? NavRequest.AppsWithPermission)?.let {
            permission = it.permission
            AppNavigator.consume()
        }
    }

    val visible = remember(apps, query, filters, settings.appsSort, settings.appsSortDescending, sizes, permission) {
        apps.orEmpty().filtered(
            query, filters, settings.appsSort, permission,
            descending = settings.appsSortDescending,
            sizes = sizes,
        )
    }
    val selecting = selected.isNotEmpty()
    val selectedApps = remember(apps, selected) { apps.orEmpty().filter { it.packageName in selected } }
    val runner = rememberAppActionRunner()
    runner.onFinished = { selected = emptySet() }
    fun act(action: AppAction) = runner.request(action, selectedApps)
    fun can(action: AppAction) = selectedApps.any { action.appliesTo(it) }

    // Actions for the selected apps; anything past five goes into "More".
    var shortcutFor by remember { mutableStateOf<AppEntry?>(null) }
    val barActions = listOfNotNull(
        // With one app picked, a shortcut to it comes first.
        selectedApps.singleOrNull()?.takeIf { !it.isUninstalled }?.let { app ->
            BarAction(tr("Shortcut"), Icons.Rounded.AddToHomeScreen) { shortcutFor = app }
        },
        BarAction(tr("Uninstall"), Icons.Rounded.Delete, can(AppAction.Uninstall)) { act(AppAction.Uninstall) },
        BarAction(tr("Install"), Icons.Rounded.InstallMobile, can(AppAction.Install)) { act(AppAction.Install) },
        BarAction(tr("Archive"), Icons.Rounded.Archive, can(AppAction.Archive)) { act(AppAction.Archive) },
        BarAction(tr("Force stop"), Icons.Rounded.Block, can(AppAction.ForceStop)) { act(AppAction.ForceStop) },
        BarAction(tr("Disable"), Icons.Rounded.Block, can(AppAction.Disable)) { act(AppAction.Disable) },
        BarAction(tr("Enable"), Icons.Rounded.CheckCircle, can(AppAction.Enable)) { act(AppAction.Enable) },
        BarAction(tr("Uninstall updates"), Icons.Rounded.History, can(AppAction.UninstallUpdates)) { act(AppAction.UninstallUpdates) },
        BarAction(tr("Select all shown"), Icons.Rounded.SelectAll) { selected = selected + visible.map { it.packageName } },
        BarAction(tr("Copy package names"), Icons.Rounded.ContentCopy) {
            context.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("Package names", selected.sorted().joinToString("\n")))
            AppLog.i("Apps", "Copied ${selected.size} package names")
        },
    )

    AppActionDialogs(runner)
    shortcutFor?.let { app ->
        AppShortcutDialog(app, onDismiss = {
            shortcutFor = null
            selected = emptySet()
        })
    }
    BackHandler(enabled = selecting) { selected = emptySet() }

    var pulled by remember { mutableStateOf(false) }
    val listScope = rememberCoroutineScope()
    ScreenScaffold(
        title = if (selecting) "${selected.size} selected" else tr("Apps"),
        onBack = if (selecting) ({ selected = emptySet() }) else null,
        modifier = modifier,
        bottomBar = {
            AnimatedVisibility(
                visible = selecting,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) { FloatingActionBar(barActions) }
        },
        actions = {
            if (!selecting) {
                // A spinner in place of the button while the list reloads.
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    if (loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    else IconButton(onClick = { AppRepository.refresh() }) { Icon(Icons.Rounded.Refresh, contentDescription = tr("Reload")) }
                }
                IconButton(onClick = { showSheet = true }) {
                    Icon(Icons.Rounded.FilterList, contentDescription = tr("Sort and display"))
                }
            }
        },
    ) { padding ->
        RefreshBox(
            refreshing = pulled,
            onRefresh = {
                pulled = true
                AppRepository.refresh()
                listScope.launch {
                    // Wait for the reload to start (briefly) and then to finish.
                    withTimeoutOrNull(1_500) { AppRepository.loading.first { it } }
                    AppRepository.loading.first { !it }
                    pulled = false
                }
            },
            topPadding = padding.calculateTopPadding(),
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp),
        ) {
            if (!selecting) item { header() }
            item { SearchField(query, onChange = { query = it }) }
            item {
                FilterPills(filters, onChange = { filters = it }) {
                    PermissionPills(
                        permission = permission,
                        label = permission?.let { catalog[it]?.label ?: it.substringAfterLast('.') },
                        onPick = { showPermissionPicker = true },
                        onClear = { permission = null },
                    )
                }
            }

            if (settings.appsDisplay == AppsDisplay.LastUsed && !hasUsageAccess) {
                item {
                    val scope = rememberCoroutineScope()
                    UsageAccessBanner(onGrant = { grantUsageAccess(context, scope) })
                }
            }

            if (apps == null) {
                item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 32.dp, end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (visible.size == 1) "1 app" else "${visible.size} apps",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        // Small toggle: sort field + direction. Tap flips ascending/descending.
                        TextButton(onClick = { prefs.setAppsSortDescending(!settings.appsSortDescending) }) {
                            Text(settings.appsSort.label, style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                if (settings.appsSortDescending) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                                contentDescription = if (settings.appsSortDescending) tr("Descending") else tr("Ascending"),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                // With a permission picked, apps that have it come first, then the ones that don't.
                // Each group can be folded away by tapping its header.
                val groups = if (permission == null) listOf(Triple<String?, String, List<AppEntry>>(null, "", visible)) else {
                    val (allowed, denied) = visible.partition { it.permissions[permission] == true }
                    listOf(Triple(tr("Allowed"), "allowed", allowed), Triple(tr("Not allowed"), "denied", denied))
                        .filter { it.third.isNotEmpty() }
                }
                // Runtime and ADB-only permissions can be switched with pm grant/revoke; special access can't.
                val canToggle = permission != null &&
                    catalog[permission]?.kind.let { it == PermissionKind.Runtime || it == PermissionKind.Development }
                groups.forEach { (title, id, all) ->
                    val open = id !in collapsed
                    if (title != null) item(key = "group:$id") {
                        GroupHeader(
                            title = title,
                            count = all.size,
                            expanded = open,
                            onToggle = { collapsed = if (open) collapsed + id else collapsed - id },
                            modifier = Modifier.animateItem(),
                        )
                    }
                    val list = if (open) all else emptyList()
                    items(list, key = { it.packageName }) { app ->
                        AppRow(
                            app = app,
                            display = settings.appsDisplay,
                            lastUsed = lastUsed[app.packageName],
                            hasUsageAccess = hasUsageAccess,
                            size = if (settings.appsSort == AppsSort.Size) sizes?.get(app.packageName) else null,
                            selected = app.packageName in selected,
                            onClick = {
                                if (selecting) selected = selected.toggle(app.packageName)
                                else onOpenApp(app.packageName)
                            },
                            onLongClick = { selected = selected.toggle(app.packageName) },
                            modifier = Modifier.animateItem(),
                            trailing = if (canToggle && !selecting) {
                                { PermissionSwitch(app, permission!!) }
                            } else null,
                        )
                    }
                }
            }
        }
        }
    }

    if (showPermissionPicker) {
        PermissionPickerSheet(
            catalog = catalog,
            apps = apps.orEmpty(),
            onPick = {
                permission = it
                showPermissionPicker = false
            },
            onDismiss = { showPermissionPicker = false },
        )
    }

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            DisplaySheet(
                sort = settings.appsSort,
                descending = settings.appsSortDescending,
                display = settings.appsDisplay,
                onSort = prefs::setAppsSort,
                onDescending = prefs::setAppsSortDescending,
                onDisplay = prefs::setAppsDisplay,
            )
        }
    }
}

private fun Set<String>.toggle(item: String) = if (item in this) this - item else this + item

@Composable
private fun FilterPills(
    filters: Set<AppFilter>,
    onChange: (Set<AppFilter>) -> Unit,
    leading: @Composable () -> Unit = {},
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ){
        leading()
        AppFilter.entries.forEach { filter ->
            // Divider between the kind pills (User/System) and the state pills.
            if (filter == AppFilter.Enabled) {
                run { VerticalDivider(Modifier.height(24.dp)) }
            }
            key(filter.name) {
                val on = filter in filters
                FilterChip(
                    selected = on,
                    onClick = { onChange(if (on) filters - filter else filters + filter) },
                    label = { Text(filter.label) },
                    leadingIcon = if (on) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else null,
                    shape = RoundedCornerShape(50),
                )
            }
        }
    }
}

@Composable
private fun UsageAccessBanner(onGrant: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(Icons.Rounded.QueryStats, contentDescription = null)
            Text(
                tr("Allow usage access to see when each app was last used."),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(onClick = onGrant) { Text(tr("Allow")) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(
    app: AppEntry,
    display: AppsDisplay,
    lastUsed: Long?,
    hasUsageAccess: Boolean,
    size: Long?,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) scheme.secondaryContainer else scheme.surfaceContainerLow,
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            // Tapping the icon selects the app (same as a long press).
            Box(Modifier.clip(CircleShape).clickable(onClickLabel = if (selected) tr("Deselect") else tr("Select"), onClick = onLongClick)) {
                AppIcon(app.packageName, 44.dp, dimmed = !app.isEnabled || app.isUninstalled)
                if (selected) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(scheme.primary),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Check, contentDescription = tr("Selected"), tint = scheme.onPrimary) }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(app.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val context = LocalContext.current
                Text(
                    if (size != null) "${Formatter.formatShortFileSize(context, size)} · ${app.packageName}" else app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                when (display) {
                    AppsDisplay.InfoPills -> AppPills(app, Modifier.padding(top = 6.dp))
                    AppsDisplay.Permissions -> AppPermissionPills(app, Modifier.padding(top = 6.dp))
                    AppsDisplay.LastUsed -> DetailText(lastUsedSummary(lastUsed, hasUsageAccess))
                    AppsDisplay.None -> Unit
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                trailing()
            }
        }
    }
}

@Composable
private fun DetailText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp),
    )
}

internal fun permissionSummary(app: AppEntry): String = when (app.runtimePermissionsRequested) {
    0 -> tr("No permissions")
    else -> "${app.runtimePermissionsGranted} of ${app.runtimePermissionsRequested} permissions allowed"
}

internal fun lastUsedSummary(lastUsed: Long?, hasUsageAccess: Boolean): String = when {
    !hasUsageAccess -> tr("Last used: needs usage access")
    lastUsed == null -> tr("Not used in the last year")
    else -> tr("Used ") + DateUtils.getRelativeTimeSpanString(lastUsed, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
}

@Composable
private fun DisplaySheet(
    sort: AppsSort,
    descending: Boolean,
    display: AppsDisplay,
    onSort: (AppsSort) -> Unit,
    onDescending: (Boolean) -> Unit,
    onDisplay: (AppsDisplay) -> Unit,
) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        SectionHeader(tr("Sort by"))
        AppsSort.entries.forEach { value ->
            RadioRow(value.label, selected = sort == value, onClick = { onSort(value) })
        }
        SwitchRow(
            title = tr("Descending"),
            summary = if (sort == AppsSort.Name) tr("Z to A") else tr("Newest or largest first"),
            checked = descending,
            onCheckedChange = onDescending,
        )
        SectionHeader(tr("Show under each app"))
        listOf(
            AppsDisplay.InfoPills to tr("Info pills"),
            AppsDisplay.Permissions to tr("Permissions"),
            AppsDisplay.LastUsed to tr("Last used"),
            AppsDisplay.None to tr("Nothing"),
        ).forEach { (value, label) ->
            RadioRow(label, selected = display == value, onClick = { onDisplay(value) })
        }
    }
}

/** Tappable header for a group of apps; the arrow shows whether the group is open. */
@Composable
private fun GroupHeader(title: String, count: Int, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val turn by animateFloatAsState(if (expanded) 0f else -90f, label = "chevron")
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onToggle)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$title · $count",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            Icons.Rounded.ExpandMore,
            contentDescription = if (expanded) tr("Collapse") else tr("Expand"),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp).rotate(turn),
        )
    }
}

/** Switch for one permission of one app, used when the list is filtered by that permission. */
@Composable
private fun PermissionSwitch(app: AppEntry, permission: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    OptimisticSwitch(
        checked = app.permissions[permission] == true,
        onCheckedChange = { on ->
            scope.launch {
                val r = AppSettingsRepository.setRuntimePermission(app.packageName, permission, on)
                if (r.ok) {
                    AppRepository.markPermission(app.packageName, permission, on)
                } else {
                    AppLog.w("AppsList", "pm ${if (on) "grant" else "revoke"} $permission for ${app.packageName}: ${r.message}")
                    Toast.makeText(context, "${app.label}: ${r.message.ifBlank { "couldn't change it" }}", Toast.LENGTH_LONG).show()
                }
            }
        },
    )
}
