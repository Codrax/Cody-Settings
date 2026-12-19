package com.codrutsoft.codysettings.feature.home

import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.runtime.remember
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import com.codrutsoft.codysettings.core.ui.LocalAppSettings
import com.codrutsoft.codysettings.core.ui.DestinationMenuBox
import com.codrutsoft.codysettings.core.ui.Destinations
import com.codrutsoft.codysettings.core.ui.NavRequest
import com.codrutsoft.codysettings.core.ui.AppNavigator
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItem
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuBanner
import com.codrutsoft.codysettings.core.ui.IconTone
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.PageStack
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup

/** The Home tab: the home page, and the search page it opens. */
@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    var stack by rememberSaveable { mutableStateOf(listOf("home")) }
    PageStack(stack = stack, onBack = { stack = stack.dropLast(1) }, modifier = modifier) { page ->
        when (page) {
            "home" -> HomePage(onSearch = { stack = stack + "search" })
            "search" -> SearchScreen(onBack = { stack = stack.dropLast(1) })
        }
    }
}

@Composable
private fun HomePage(onSearch: () -> Unit) {
    ScreenScaffold(title = tr("Cody Settings")) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = padding) {
            item { com.codrutsoft.codysettings.feature.settings.CommonSettingsGroup() }
            item { SearchBarButton(onSearch) }
            item { ShizukuBanner() }
            item { FavoritesHeader() }
            item { FavoritesRow() }
            item { RecentGroup() }
        }
    }
}

/** Pill-shaped "search" field that opens the search page. */
@Composable
private fun SearchBarButton(onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null)
            Text(
                tr("Search"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

/** Pages the user favorited (long-press a row → Favorite), as a row of icons that scrolls sideways. Long-press one for its menu. */
@Composable
private fun FavoritesRow() {
    val favorites = LocalAppSettings.current.favorites.mapNotNull { Destinations[it] }
    if (favorites.isEmpty()) {
        SettingsGroup {
            NavigationRow(
                tr("No favorites"),
                summary = tr("Long-press a setting and choose Favorite to pin it here"),
                icon = Icons.Rounded.Star,
                iconTone = IconTone.Tertiary,
            )
        }
        return
    }
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(favorites.size) { i ->
            val d = favorites[i]
            DestinationMenuBox(d) { openMenu ->
                Column(
                    Modifier.width(84.dp).clip(RoundedCornerShape(16.dp))
                        .combinedClickable(onClick = { AppNavigator.go(NavRequest.Open(d.route)) }, onLongClick = openMenu)
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(d.color), contentAlignment = Alignment.Center) {
                        Icon(d.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        d.title, style = MaterialTheme.typography.labelMedium, maxLines = 2, minLines = 2,
                        overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** The pages opened last, newest first (Settings and Other pages, as they're opened). */
@Composable
private fun RecentGroup() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val recent = LocalAppSettings.current.recent.mapNotNull { Destinations[it] }.take(6)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SectionHeader(tr("Recently used")) }
        if (recent.isNotEmpty()) androidx.compose.material3.TextButton(
            onClick = { com.codrutsoft.codysettings.core.preferences.AppPreferences.get(context).clearRecent() },
            modifier = Modifier.padding(end = 12.dp),
        ) { Text(tr("Clear")) }
    }
    SettingsGroup {
        if (recent.isEmpty()) {
            NavigationRow(tr("Nothing yet"), summary = tr("Settings you open show up here"), icon = Icons.Rounded.History, iconTone = IconTone.Secondary)
        }
        recent.forEach { d ->
            DestinationMenuBox(d) { openMenu ->
                ListItem(
                    modifier = Modifier.combinedClickable(onClick = { AppNavigator.go(NavRequest.Open(d.route)) }, onLongClick = openMenu),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(d.color), contentAlignment = Alignment.Center) {
                            Icon(d.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    },
                    headlineContent = { Text(d.title) },
                    supportingContent = { Text(d.summary, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
    }
}


/** "Favorites", with an Edit button that opens [ReorderFavoritesDialog] once there are two or more. */
@Composable
private fun FavoritesHeader() {
    val count = LocalAppSettings.current.favorites.count { Destinations[it] != null }
    var editing by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SectionHeader(tr("Favorites")) }
        if (count > 1) androidx.compose.material3.TextButton(onClick = { editing = true }, modifier = Modifier.padding(end = 12.dp)) { Text(tr("Reorder")) }
    }
    if (editing) ReorderFavoritesDialog { editing = false }
}

/** Drag the handle (or use the arrows) to change the favorites' order; saved when you tap Done. */
@Composable
private fun ReorderFavoritesDialog(onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val saved = LocalAppSettings.current.favorites.filter { Destinations[it] != null }
    var order by remember { mutableStateOf(saved) }
    val rowHeight = 60.dp
    val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { rowHeight.toPx() }
    var dragging by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    fun move(from: Int, to: Int) {
        if (to !in order.indices || from == to) return
        order = order.toMutableList().apply { add(to, removeAt(from)) }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Reorder favorites")) },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                order.forEachIndexed { i, route ->
                    val d = Destinations[route] ?: return@forEachIndexed
                    val isDragged = dragging == route
                    Row(
                        Modifier.fillMaxWidth().height(rowHeight)
                            .zIndex(if (isDragged) 1f else 0f)
                            .graphicsLayer { translationY = if (isDragged) dragOffset else 0f }
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isDragged) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.DragHandle, tr("Drag to move"),
                            Modifier.padding(horizontal = 8.dp).size(24.dp).pointerInput(route) {
                                detectDragGestures(
                                    onDragStart = { dragging = route; dragOffset = 0f },
                                    onDragEnd = { dragging = null; dragOffset = 0f },
                                    onDragCancel = { dragging = null; dragOffset = 0f },
                                ) { change, amount ->
                                    change.consume()
                                    dragOffset += amount.y
                                    val at = order.indexOf(route)
                                    // Swap with the neighbour once dragged past half a row.
                                    if (dragOffset > rowPx / 2 && at < order.lastIndex) { move(at, at + 1); dragOffset -= rowPx }
                                    else if (dragOffset < -rowPx / 2 && at > 0) { move(at, at - 1); dragOffset += rowPx }
                                }
                            },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Box(Modifier.size(36.dp).clip(CircleShape).background(d.color), contentAlignment = Alignment.Center) {
                            Icon(d.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Text(d.title, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        androidx.compose.material3.IconButton(onClick = { move(i, i - 1) }, enabled = i > 0) {
                            Icon(Icons.Rounded.KeyboardArrowUp, tr("Move up"))
                        }
                        androidx.compose.material3.IconButton(onClick = { move(i, i + 1) }, enabled = i < order.lastIndex) {
                            Icon(Icons.Rounded.KeyboardArrowDown, tr("Move down"))
                        }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                com.codrutsoft.codysettings.core.preferences.AppPreferences.get(context).setFavorites(order)
                onDismiss()
            }) { Text(tr("Done")) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}
