@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.codrutsoft.codysettings.feature.home

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.ui.searchHas
import com.codrutsoft.codysettings.core.ui.searchStarts
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.key
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.apps.AppRepository
import com.codrutsoft.codysettings.core.shizuku.ShizukuManager
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.shizuku.ShizukuState
import com.codrutsoft.codysettings.core.ui.AppIcon
import com.codrutsoft.codysettings.core.ui.AppNavigator
import com.codrutsoft.codysettings.core.ui.GroupedItem
import com.codrutsoft.codysettings.core.ui.IconTone
import com.codrutsoft.codysettings.core.ui.NavRequest
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.permissionIcon

private enum class SearchCategory(val label: String, val onByDefault: Boolean) {
    Settings(tr("Settings"), true),
    Vendor(tr("Vendor settings"), true),
    Apps(tr("Apps"), true),
    Permissions(tr("Permissions"), true),
    Advanced(tr("Advanced"), false),
}

/** Setting categories of the Settings tab (pages themselves come later). */
private data class SettingEntry(val title: String, val keywords: String, val icon: ImageVector)

private val SETTINGS = listOf(
    SettingEntry(tr("Internet"), "wifi wi-fi network internet", Icons.Rounded.Language),
    SettingEntry(tr("Bluetooth"), "bluetooth pair devices", Icons.Rounded.Bluetooth),
    SettingEntry("NFC", "nfc contactless pay tap", Icons.Rounded.Nfc),
    SettingEntry(tr("Mobile data"), "mobile data cellular sim roaming", Icons.Rounded.SignalCellularAlt),
    SettingEntry(tr("Hotspot"), "hotspot tethering share connection", Icons.Rounded.WifiTethering),
    SettingEntry(tr("Flight mode"), "flight airplane aeroplane mode", Icons.Rounded.AirplanemodeActive),
    SettingEntry(tr("Sounds and vibration"), "sound volume ringtone vibration", Icons.AutoMirrored.Rounded.VolumeUp),
    SettingEntry(tr("Notifications"), "notifications alerts do not disturb", Icons.Rounded.Notifications),
    SettingEntry(tr("Display"), "display screen brightness dark mode font", Icons.Rounded.DisplaySettings),
)

private const val MAX_PER_SECTION = 30

private data class RawSetting(val table: String, val key: String, val value: String)

/** One search over settings, vendor settings, apps, permissions and (optionally) raw Android settings. */
@Composable
internal fun SearchScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var enabled by rememberSaveable {
        mutableStateOf(SearchCategory.entries.filter { it.onByDefault }.map { it.name }.toSet())
    }
    fun on(c: SearchCategory) = c.name in enabled

    LaunchedEffect(Unit) { AppRepository.ensureLoaded() }
    val apps by AppRepository.apps.collectAsState()
    val catalog by AppRepository.permissionCatalog.collectAsState()
    val shizuku by ShizukuManager.state.collectAsState()

    // Raw settings are read once, only when Advanced is switched on.
    val raw by produceState<List<RawSetting>?>(null, on(SearchCategory.Advanced), shizuku is ShizukuState.Granted) {
        if (on(SearchCategory.Advanced) && shizuku is ShizukuState.Granted && value == null) {
            val out = ShizukuShell.run("for t in system secure global; do echo \"@@\$t\"; settings list \$t; done").output
            var table = ""
            value = out.lines().mapNotNull { line ->
                when {
                    line.startsWith("@@") -> { table = line.removePrefix("@@"); null }
                    '=' in line -> RawSetting(table, line.substringBefore('='), line.substringAfter('='))
                    else -> null
                }
            }
        }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    val q = query.trim()
    ScreenScaffold(title = tr("Search"), onBack = onBack, modifier = modifier) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            item {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(tr("Search")) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Clear, tr("Clear")) }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .focusRequester(focus),
                )
            }
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ){
                    SearchCategory.entries.forEach { c ->
                        run {
                            FilterChip(
                                selected = on(c),
                                onClick = { enabled = if (on(c)) enabled - c.name else enabled + c.name },
                                label = { Text(c.label) },
                                leadingIcon = if (on(c)) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, Modifier.size(18.dp)) }
                                } else null,
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                }
            }

            if (q.isEmpty()) {
                item { Hint(tr("Type to search. Use the pills to choose what's searched.")) }
                return@LazyColumn
            }

            if (on(SearchCategory.Settings)) {
                // The setting's own name, with where it is underneath; names that match come first.
                val hits = com.codrutsoft.codysettings.feature.settings.SETTINGS_INDEX
                    .filter { it.title.searchHas(q) || it.keywords.searchHas(q) || it.path.searchHas(q) }
                    .sortedWith(compareBy({ !it.title.searchStarts(q) }, { !it.title.searchHas(q) }, { it.title.length }))
                section(tr("Settings"), hits.size) {
                    itemsIndexed(hits.take(MAX_PER_SECTION), key = { _, s -> "s:" + s.route + s.title }) { i, s ->
                        GroupedItem(i, minOf(hits.size, MAX_PER_SECTION)) {
                            NavigationRow(
                                s.title, summary = s.path,
                                icon = SETTINGS.firstOrNull { e -> s.path.startsWith(e.title) }?.icon ?: Icons.Rounded.Settings,
                                highlight = false,
                                onClick = {
                                    com.codrutsoft.codysettings.core.ui.SearchHighlight.set(s.title)
                                    AppNavigator.go(NavRequest.Open(s.route))
                                },
                            )
                        }
                    }
                }
            }
            if (on(SearchCategory.Vendor)) {
                section(tr("Vendor settings"), 0) {}
            }
            if (on(SearchCategory.Apps)) {
                val hits = apps.orEmpty().filter { it.label.searchHas(q) || it.packageName.searchHas(q) }
                section(tr("Apps"), hits.size) {
                    itemsIndexed(hits.take(MAX_PER_SECTION), key = { _, a -> "a:" + a.packageName }) { i, a ->
                        GroupedItem(i, minOf(hits.size, MAX_PER_SECTION)) {
                            NavigationRow(
                                title = a.label,
                                summary = a.packageName,
                                trailing = { AppIcon(a.packageName, 36.dp) },
                                showChevron = false,
                                onClick = { AppNavigator.go(NavRequest.OpenApp(a.packageName)) },
                            )
                        }
                    }
                }
            }
            if (on(SearchCategory.Permissions)) {
                val hits = catalog.values.filter { it.label.searchHas(q) || it.name.searchHas(q) }
                    .sortedBy { it.label.lowercase() }
                section(tr("Permissions"), hits.size) {
                    itemsIndexed(hits.take(MAX_PER_SECTION), key = { _, p -> "p:" + p.name }) { i, p ->
                        GroupedItem(i, minOf(hits.size, MAX_PER_SECTION)) {
                            NavigationRow(
                                title = p.label,
                                summary = p.name.removePrefix("android.permission."),
                                icon = permissionIcon(p.name) ?: Icons.Rounded.Key,
                                iconTone = IconTone.Secondary,
                                onClick = { AppNavigator.go(NavRequest.AppsWithPermission(p.name)) },
                            )
                        }
                    }
                }
            }
            if (on(SearchCategory.Advanced)) {
                val all = raw
                if (shizuku !is ShizukuState.Granted) {
                    item { SectionHeader(tr("Advanced")) }
                    item { Hint(tr("Advanced search reads Android's settings tables and needs Shizuku.")) }
                } else if (all == null) {
                    item { SectionHeader(tr("Advanced")) }
                    item { Hint(tr("Reading settings…")) }
                } else {
                    val hits = all.filter { it.key.searchHas(q) || it.value.searchHas(q) }
                    section(tr("Advanced · system, secure, global"), hits.size) {
                        itemsIndexed(hits.take(MAX_PER_SECTION), key = { _, r -> "r:${r.table}:${r.key}" }) { i, r ->
                            GroupedItem(i, minOf(hits.size, MAX_PER_SECTION)) {
                                NavigationRow(
                                    title = r.key,
                                    summary = "${r.table} = ${r.value.ifEmpty { "(empty)" }}",
                                    icon = Icons.Rounded.DataObject,
                                    iconTone = IconTone.Tertiary,
                                    showChevron = false,
                                    onClick = {
                                        val clip = android.content.ClipData.newPlainText("Setting", "${r.table} ${r.key}")
                                        context.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(clip)
                                        Toast.makeText(context, tr("Copied %1\$s %2\$s", r.table, r.key), Toast.LENGTH_SHORT).show()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A titled result section; says so when nothing matched, and when only the first results are shown. */
private fun LazyListScope.section(title: String, count: Int, content: LazyListScope.() -> Unit) {
    item(key = "h:$title") { SectionHeader(if (count > 0) "$title · $count" else title) }
    if (count == 0) {
        item(key = "e:$title") { Hint(if (title == tr("Vendor settings")) tr("No vendor settings yet") else tr("No matches")) }
    } else {
        content()
        if (count > MAX_PER_SECTION) item(key = "m:$title") { Hint(tr("Showing the first %1\$s. Type more to narrow it down.", MAX_PER_SECTION)) }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
    )
}
