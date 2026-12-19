@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.codrutsoft.codysettings.feature.apps

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.ui.searchHas
import com.codrutsoft.codysettings.core.ui.searchStarts
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.key
import com.codrutsoft.codysettings.core.ui.permissionIcon
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.apps.AppEntry
import com.codrutsoft.codysettings.core.apps.PermissionKind
import com.codrutsoft.codysettings.core.apps.PermissionSummary
import com.codrutsoft.codysettings.core.ui.GroupedItem
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.SectionHeader

/** "Permission" pills at the start of the app filter row: pick one, clear it, or show only apps that have it allowed. */
@Composable
internal fun PermissionPills(
    permission: String?,
    label: String?,
    onPick: () -> Unit,
    onClear: () -> Unit,
) {
    // Emits its chips into the caller's row (the app filter pills).
    run {
        run {
            if (permission == null) {
                FilterChip(
                    selected = false,
                    onClick = onPick,
                    label = { Text(tr("Permission")) },
                    leadingIcon = { Icon(Icons.Rounded.Security, contentDescription = null, Modifier.size(18.dp)) },
                    shape = RoundedCornerShape(50),
                )
            } else {
                InputChip(
                    selected = true,
                    onClick = onPick,
                    label = { Text(tr("Permission: %1\$s", label)) },
                    leadingIcon = {
                        Icon(permissionIcon(permission) ?: Icons.Rounded.Key, contentDescription = null, Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        Icon(
                            Icons.Rounded.Clear,
                            contentDescription = tr("Clear permission filter"),
                            modifier = Modifier.size(18.dp).clip(CircleShape).clickable(onClick = onClear),
                        )
                    },
                    shape = RoundedCornerShape(50),
                )
            }
        }
    }
}

/** Permissions people look for most, shown first (in this order) on accent-colored cards. */
private val COMMON_PERMISSIONS = listOf(
    "android.permission.CAMERA",
    "android.permission.RECORD_AUDIO",
    "android.permission.ACCESS_FINE_LOCATION",
    "android.permission.ACCESS_BACKGROUND_LOCATION",
    "android.permission.READ_CONTACTS",
    "android.permission.READ_CALENDAR",
    "android.permission.READ_PHONE_STATE",
    "android.permission.CALL_PHONE",
    "android.permission.READ_CALL_LOG",
    "android.permission.READ_SMS",
    "android.permission.READ_MEDIA_IMAGES",
    "android.permission.READ_MEDIA_VIDEO",
    "android.permission.READ_MEDIA_AUDIO",
    "android.permission.READ_EXTERNAL_STORAGE",
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.BLUETOOTH_CONNECT",
    "android.permission.NEARBY_WIFI_DEVICES",
    "android.permission.ACTIVITY_RECOGNITION",
    "android.permission.BODY_SENSORS",
)

/**
 * Keeps upward scroll the list couldn't use (at the bottom) away from the sheet,
 * which otherwise bounces up and down. Pulling down at the top still reaches the sheet.
 */
private val KeepUpwardScroll = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.y < 0) Offset(0f, available.y) else Offset.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        if (available.y < 0) Velocity(0f, available.y) else Velocity.Zero
}

/** Searchable list of every permission used by installed apps, with icons and app counts. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PermissionPickerSheet(
    catalog: Map<String, PermissionSummary>,
    apps: List<AppEntry>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val counts = remember(apps) {
        val map = HashMap<String, Int>()
        apps.forEach { app -> app.permissions.keys.forEach { map[it] = (map[it] ?: 0) + 1 } }
        map
    }
    val (common, groups) = remember(catalog, counts, query) {
        val q = query.trim()
        val matching = catalog.values
            .filter { q.isEmpty() || it.label.searchHas(q) || it.name.searchHas(q) }
        val commonList = COMMON_PERMISSIONS.mapNotNull { name -> matching.firstOrNull { it.name == name } }
        val rest = (matching - commonList.toSet()).sortedBy { it.label.lowercase() }.groupBy { it.kind }
        commonList to rest
    }

    // Same colours as a page: the sheet is the background, the rows sit on lighter cards.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        com.codrutsoft.codysettings.core.ui.SearchField(query, { query = it })
        LazyColumn(
            Modifier
                .fillMaxHeight(0.85f)
                .nestedScroll(KeepUpwardScroll),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (common.isNotEmpty()) {
                item(key = "h:common") { SectionHeader(tr("Common")) }
                itemsIndexed(common, key = { _, p -> "c:" + p.name }) { i, p ->
                    val n = counts[p.name] ?: 0
                    GroupedItem(i, common.size) {
                        NavigationRow(
                            title = p.label,
                            summary = "$n ${if (n == 1) "app" else "apps"}",
                            icon = permissionIcon(p.name) ?: Icons.Rounded.Key,
                            showChevron = false,
                            onClick = { onPick(p.name) },
                        )
                    }
                }
            }
            listOf(
                PermissionKind.Runtime to tr("Runtime"),
                PermissionKind.Special to tr("Special access"),
                PermissionKind.Development to tr("ADB-only"),
            ).forEach { (kind, title) ->
                val list = groups[kind].orEmpty()
                if (list.isNotEmpty()) {
                    item(key = "h:$kind") { SectionHeader(title) }
                    itemsIndexed(list, key = { _, p -> p.name }) { i, p ->
                        val n = counts[p.name] ?: 0
                        GroupedItem(i, list.size) {
                            NavigationRow(
                                title = p.label,
                                summary = "${p.name.removePrefix("android.permission.")} · $n ${if (n == 1) "app" else "apps"}",
                                icon = permissionIcon(p.name) ?: Icons.Rounded.Key,
                                showChevron = false,
                                onClick = { onPick(p.name) },
                            )
                        }
                    }
                }
            }
            if (groups.isEmpty() && common.isEmpty()) {
                item {
                    Text(
                        tr("No permissions match"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(32.dp),
                    )
                }
            }
        }
    }
}
