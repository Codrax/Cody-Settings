package com.codrutsoft.codysettings.feature.settings

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.ui.searchHighlight
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import com.codrutsoft.codysettings.core.ui.TonalIcon

/** How the Wi-Fi and Bluetooth lists are ordered. */
enum class ListSort(val label: String) { Signal(tr("Signal strength")), Name(tr("Name")) }

/** Hides weak networks / devices: the weakest signal still listed. */
enum class SignalFilter(val label: String, val minRssi: Int) {
    // Same steps as the Wi-Fi bars and their labels (signalLevel).
    All(tr("Show all"), Int.MIN_VALUE), Fair(tr("Fair or better"), -77), Good(tr("Good or better"), -66), Strong(tr("Excellent only"), -55),
}

/** Sort (and filter) choices per list, kept between visits. */
class ListPrefs(context: Context, private val list: String) {
    private val prefs = context.getSharedPreferences("lists", Context.MODE_PRIVATE)
    var sort: ListSort
        get() = runCatching { ListSort.valueOf(prefs.getString("$list.sort", null)!!) }.getOrDefault(ListSort.Signal)
        set(v) = prefs.edit().putString("$list.sort", v.name).apply()
    var filter: SignalFilter
        get() = runCatching { SignalFilter.valueOf(prefs.getString("$list.filter", null)!!) }.getOrDefault(SignalFilter.All)
        set(v) = prefs.edit().putString("$list.filter", v.name).apply()
}

/** Top-bar button: sort order, and with [filter] a signal filter too. */
@Composable
internal fun SortButton(sort: ListSort, onSort: (ListSort) -> Unit, filter: SignalFilter? = null, onFilter: (SignalFilter) -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, tr("Sort")) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(tr("Sort by"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding12())
            ListSort.entries.forEach { s ->
                DropdownMenuItem(
                    text = { Text(s.label) },
                    trailingIcon = { if (s == sort) Icon(Icons.Rounded.Check, null) },
                    onClick = { onSort(s); open = false },
                )
            }
            if (filter != null) {
                HorizontalDivider()
                Text(tr("Signal"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding12())
                SignalFilter.entries.forEach { f ->
                    DropdownMenuItem(
                        text = { Text(f.label) },
                        trailingIcon = { if (f == filter) Icon(Icons.Rounded.Check, null) },
                        onClick = { onFilter(f); open = false },
                    )
                }
            }
        }
    }
}

private fun Modifier.padding12() = padding(start = 12.dp, top = 8.dp, bottom = 4.dp)

/**
 * A row that opens a dropdown when tapped anywhere (e.g. AVRCP version). The chosen value shows under
 * the title, so long values never squeeze the title.
 */
@Composable
internal fun <T> ChoiceRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    summary: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    /** For app pickers: the package of each option, so its icon shows in the menu and, when picked, on the row. */
    optionApp: ((T) -> String?)? = null,
    adb: com.codrutsoft.codysettings.core.ui.AdbCommand? = null,
) {
    var open by remember { mutableStateOf(false) }
    var adbMenu by remember { mutableStateOf(false) }
    val showAdb = adb != null && com.codrutsoft.codysettings.core.ui.adbCommandsOn()
    val selectedApp = optionApp?.invoke(selected)?.takeIf { it.isNotBlank() }
    val value = options.firstOrNull { it.first == selected }?.second ?: selected.toString()
    Box {
        ListItem(
            modifier = Modifier.searchHighlight(title).combinedClickable(
                enabled = enabled || showAdb,
                onClick = { if (enabled) open = true },
                onLongClick = if (showAdb) ({ adbMenu = true }) else null,
            ),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = if (selectedApp != null) { { com.codrutsoft.codysettings.core.ui.AppIcon(selectedApp, 40.dp, dimmed = !enabled) } }
                else icon?.let { { TonalIcon(it) } },
            headlineContent = { Text(title, color = if (enabled) Color.Unspecified else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)) },
            supportingContent = {
                Column {
                    Text(value, color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    summary?.let { Text(it) }
                }
            },
            trailingContent = { Icon(Icons.Rounded.ArrowDropDown, null) },
        )
        if (showAdb) DropdownMenu(expanded = adbMenu, onDismissRequest = { adbMenu = false }) {
            com.codrutsoft.codysettings.core.ui.AdbMenuItems(adb!!) { adbMenu = false }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, offset = androidx.compose.ui.unit.DpOffset(72.dp, 0.dp)) {
            options.forEach { (v, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    leadingIcon = optionApp?.let { f ->
                        {
                            val pkg = f(v)?.takeIf { it.isNotBlank() }
                            if (pkg != null) com.codrutsoft.codysettings.core.ui.AppIcon(pkg, 28.dp)
                            else androidx.compose.foundation.layout.Spacer(Modifier.size(28.dp))
                        }
                    },
                    trailingIcon = { if (v == selected) Icon(Icons.Rounded.Check, null) },
                    onClick = { open = false; if (v != selected) onSelect(v) },
                )
            }
        }
    }
}

@Composable
internal fun rememberListPrefs(list: String): ListPrefs {
    val context = LocalContext.current
    return remember(list) { ListPrefs(context, list) }
}
