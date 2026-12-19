@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.codrutsoft.codysettings.feature.apps

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.ui.SearchField
import com.codrutsoft.codysettings.core.ui.searchHas
import com.codrutsoft.codysettings.core.ui.searchStarts
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.key
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Launch
import androidx.compose.material.icons.automirrored.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.widget.Toast
import com.codrutsoft.codysettings.core.apps.ActivityCatalog
import com.codrutsoft.codysettings.core.apps.ActivityEntry
import com.codrutsoft.codysettings.core.apps.IntentExtra
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.AppIcon
import com.codrutsoft.codysettings.core.ui.GroupedItem
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val PAGE = 300

/** Dialog state and actions shared by the Activities list and App info › Activities. */
@Stable
internal class ActivityUi(private val context: Context, private val scope: CoroutineScope) {
    var problem by mutableStateOf<String?>(null)
    var paramsFor by mutableStateOf<ActivityEntry?>(null)
    var shortcutFor by mutableStateOf<ActivityEntry?>(null)

    fun run(a: ActivityEntry) = runActivity(context, scope, a) { problem = it }

    fun copyName(a: ActivityEntry) {
        copy(context, tr("Activity"), a.flatName)
        Toast.makeText(context, tr("Copied"), Toast.LENGTH_SHORT).show()
    }

    fun runWithParams(a: ActivityEntry, action: String, data: String, extras: List<IntentExtra>) {
        paramsFor = null
        scope.launch {
            if (ShizukuShell.isAvailable) {
                val r = ActivityCatalog.runWithShizuku(a, action, data, extras)
                if (!r.ok) problem = explain(a, r.message)
            } else {
                val intent = Intent().setComponent(ComponentName(a.packageName, a.className))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (action.isNotBlank()) intent.action = action.trim()
                if (data.isNotBlank()) intent.data = android.net.Uri.parse(data.trim())
                extras.forEach { e ->
                    val v = e.value.trim()
                    when {
                        v.equals("true", true) || v.equals("false", true) -> intent.putExtra(e.key, v.toBoolean())
                        v.toIntOrNull() != null -> intent.putExtra(e.key, v.toInt())
                        v.toLongOrNull() != null -> intent.putExtra(e.key, v.toLong())
                        else -> intent.putExtra(e.key, v)
                    }
                }
                runCatching { context.startActivity(intent) }.onFailure { problem = explain(a, it.message ?: it.toString()) }
            }
        }
    }
}

@Composable
internal fun rememberActivityUi(): ActivityUi {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember { ActivityUi(context, scope) }
}

/** Show once per screen that uses an [ActivityUi]. */
@Composable
internal fun ActivityDialogs(ui: ActivityUi) {
    ui.problem?.let {
        AlertDialog(
            onDismissRequest = { ui.problem = null },
            confirmButton = { TextButton(onClick = { ui.problem = null }) { Text("OK") } },
            title = { Text(tr("Couldn't open it")) },
            text = { Text(it) },
        )
    }
    ui.paramsFor?.let { a ->
        RunWithParamsDialog(a, onDismiss = { ui.paramsFor = null }) { action, data, extras ->
            ui.runWithParams(a, action, data, extras)
        }
    }
    ui.shortcutFor?.let { a -> ShortcutDialog(a, onDismiss = { ui.shortcutFor = null }) }
}

/** Filters activities by search text and by the Exported / Private pills. */
internal fun List<ActivityEntry>.matching(query: String, exported: Boolean, private: Boolean): List<ActivityEntry> {
    val q = query.trim()
    return filter { a ->
        (if (a.exported) exported else private) &&
            (q.isEmpty() || a.title.searchHas(q) || a.className.searchHas(q) ||
                a.appLabel.searchHas(q) || a.packageName.searchHas(q))
    }
}

/** Exported / Private pills above an activity list. */
@Composable
internal fun ActivityKindPills(exported: Boolean, private: Boolean, onExported: (Boolean) -> Unit, onPrivate: (Boolean) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ){
        run { ToggleChip(tr("Exported"), exported, onExported) }
        run { ToggleChip(tr("Private"), private, onPrivate) }
    }
}

/** One activity row in a grouped list, wired to [ui]. */
@Composable
internal fun ActivityListItem(a: ActivityEntry, index: Int, count: Int, ui: ActivityUi, showApp: Boolean = true) {
    GroupedItem(index, count) {
        ActivityRow(
            a,
            showApp = showApp,
            onRun = { ui.run(a) },
            onRunWithParams = { ui.paramsFor = a },
            onShortcut = { ui.shortcutFor = a },
            onCopy = { ui.copyName(a) },
        )
    }
}

/** Every activity of every installed app. Private ones are red and are started through Shizuku. */
@Composable
internal fun ActivitiesScreen(header: @Composable () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { ActivityCatalog.ensureLoaded(context.applicationContext) }
    val all by ActivityCatalog.activities.collectAsState()
    val ui = rememberActivityUi()

    var query by rememberSaveable { mutableStateOf("") }
    var showExported by rememberSaveable { mutableStateOf(true) }
    var showPrivate by rememberSaveable { mutableStateOf(true) }
    var shown by rememberSaveable(query, showExported, showPrivate) { mutableStateOf(PAGE) }
    val visible = remember(all, query, showExported, showPrivate) {
        all.orEmpty().matching(query, showExported, showPrivate)
    }

    ScreenScaffold(title = tr("Activities"), modifier = modifier) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            item { header() }
            item { SearchField(query, onChange = { query = it }, placeholder = tr("Search")) }
            item { ActivityKindPills(showExported, showPrivate, { showExported = it }, { showPrivate = it }) }
            if (all == null) {
                item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                item { ActivityCount(visible.size) }
                val page = visible.take(shown)
                itemsIndexed(page, key = { _, a -> a.flatName }) { i, a -> ActivityListItem(a, i, page.size, ui) }
                if (visible.size > shown) {
                    item {
                        TextButton(onClick = { shown += PAGE }, modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                            Text(tr("Show more (%1\$s left)", visible.size - shown))
                        }
                    }
                }
            }
        }
    }
    ActivityDialogs(ui)
}

@Composable
internal fun ActivityCount(n: Int) {
    Text(
        "$n ${if (n == 1) "activity" else "activities"}",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
    )
}

@Composable
private fun ActivityRow(
    a: ActivityEntry,
    showApp: Boolean,
    onRun: () -> Unit,
    onRunWithParams: () -> Unit,
    onShortcut: () -> Unit,
    onCopy: () -> Unit,
) {
    val red = MaterialTheme.colorScheme.error
    var menu by remember { mutableStateOf(false) }
    ListItem(
        modifier = Modifier.clickable(onClick = onRun),
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        leadingContent = { AppIcon(a.packageName, 40.dp, dimmed = !a.enabled) },
        headlineContent = {
            Text(
                a.title,
                color = if (a.exported) MaterialTheme.colorScheme.onSurface else red,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Text(
                buildString {
                    if (showApp) append(a.appLabel).append(" · ")
                    append(a.className.removePrefix(a.packageName))
                    if (!a.enabled) append(tr(" · disabled"))
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = if (a.exported) MaterialTheme.colorScheme.onSurfaceVariant else red.copy(alpha = 0.8f),
            )
        },
        trailingContent = {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = tr("More")) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(tr("Run")) },
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                        onClick = { menu = false; onRun() },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Run with parameters")) },
                        leadingIcon = { Icon(Icons.Rounded.Tune, null) },
                        onClick = { menu = false; onRunWithParams() },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Create shortcut")) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.AddToHomeScreen, null) },
                        onClick = { menu = false; onShortcut() },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Copy name")) },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                        onClick = { menu = false; onCopy() },
                    )
                }
            }
        },
    )
}

/**
 * Exported activities open directly (falling back to Shizuku if they need a permission we lack);
 * private ones go through Shizuku.
 */
internal fun runActivity(context: Context, scope: CoroutineScope, a: ActivityEntry, onProblem: (String) -> Unit) {
    AppLog.i("Activities", "Run ${a.flatName}")
    if (a.exported) {
        val intent = Intent().setComponent(ComponentName(a.packageName, a.className)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val direct = runCatching { context.startActivity(intent) }
        if (direct.isSuccess) return
        val err = direct.exceptionOrNull()
        if (err is ActivityNotFoundException || !ShizukuShell.isAvailable) {
            onProblem(explain(a, err?.message ?: "unknown error"))
            return
        }
    } else if (!ShizukuShell.isAvailable) {
        onProblem(tr("Private activities open through Shizuku. Start Shizuku and try again."))
        return
    }
    scope.launch {
        val r = ActivityCatalog.runWithShizuku(a)
        if (!r.ok) onProblem(explain(a, r.message))
    }
}

/** Turns Android's error into something readable; the private-activity case gets a real explanation. */
internal fun explain(a: ActivityEntry, error: String): String = when {
    "Permission Denial" in error -> tr("Android refused to open it.\n\n%1\$s", error)
    else -> error
}

@Composable
private fun ToggleChip(label: String, selected: Boolean, onChange: (Boolean) -> Unit) {
    FilterChip(
        selected = selected,
        onClick = { onChange(!selected) },
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Rounded.Check, contentDescription = null, Modifier.size(18.dp)) }
        } else null,
        shape = RoundedCornerShape(50),
    )
}
