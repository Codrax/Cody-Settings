package com.codrutsoft.codysettings.core.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** Which accent color family a row's icon circle uses. */
enum class IconTone { Primary, Secondary, Tertiary, Error }

/** Small colored label above a group of rows. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, loading: Boolean = false) {
    androidx.compose.foundation.layout.Box(modifier.padding(top = 20.dp, bottom = 8.dp)) {
        // The spinner sits in the margin, so the label doesn't move when it goes away.
        if (loading) {
            androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.padding(start = 10.dp).size(14.dp).align(androidx.compose.ui.Alignment.CenterStart),
                strokeWidth = 2.dp,
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 32.dp, end = 32.dp),
        )
    }
}

/** Rounded card that holds a group of rows. */
@Composable
fun SettingsGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(vertical = 6.dp), content = content)
    }
}

/** An icon inside a tonal circle, colored from the wallpaper palette. */
@Composable
fun TonalIcon(icon: ImageVector, tone: IconTone = IconTone.Primary, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val (bg, fg) = when (tone) {
        IconTone.Primary -> scheme.primaryContainer to scheme.onPrimaryContainer
        IconTone.Secondary -> scheme.secondaryContainer to scheme.onSecondaryContainer
        IconTone.Tertiary -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        IconTone.Error -> scheme.errorContainer to scheme.onErrorContainer
    }
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
    }
}

/**
 * A tappable row. [showChevron] marks rows that open another page;
 * pass [trailing] to show something else on the right.
 */
@Composable
fun NavigationRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    iconTone: IconTone = IconTone.Primary,
    showChevron: Boolean = true,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    /** E.g. to open a [DestinationMenuBox] menu. */
    onLongClick: (() -> Unit)? = null,
    /** A package whose app icon replaces [icon] (falls back to [icon] when blank). */
    appIcon: String? = null,
    /** The setting's adb commands: long-press copies them when that's switched on in the app's settings. */
    adb: AdbCommand? = null,
    /** False where the row only points at a setting (search results): the setting's own page flashes it. */
    highlight: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val hl = if (highlight) Modifier.searchHighlight(title) else Modifier
    val adbMenu = adb != null && onLongClick == null && adbCommandsOn()
    var menu by remember { mutableStateOf(false) }
    val longClick = onLongClick ?: if (adbMenu) ({ menu = true }) else null
    androidx.compose.foundation.layout.Box {
    ListItem(
        modifier = when {
            onClick != null || longClick != null ->
                // Long-press still copies the commands when the row itself is greyed out.
                modifier.then(hl).combinedClickable(enabled = enabled || adbMenu, onClick = { if (enabled) onClick?.invoke() }, onLongClick = longClick)
            else -> modifier.then(hl)
        },
        headlineContent = { Text(title) },
        supportingContent = summary?.let { { Text(it) } },
        leadingContent = if (!appIcon.isNullOrBlank()) { { AppIcon(appIcon, 40.dp, dimmed = !enabled) } }
            else icon?.let { { TonalIcon(it, iconTone) } },
        trailingContent = trailing ?: if (showChevron && onClick != null) {
            { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null) }
        } else null,
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
            headlineColor = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        ),
    )
    if (adbMenu) androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
        AdbMenuItems(adb!!) { menu = false }
    }
    }
}

/** A row with an on/off switch; tapping anywhere on the row toggles it. */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    iconTone: IconTone = IconTone.Primary,
    enabled: Boolean = true,
    /** A package whose app icon replaces [icon]. */
    appIcon: String? = null,
    adb: AdbCommand? = null,
    /** False for switches that ask first: they move only once the change is confirmed and made. */
    optimistic: Boolean = true,
) {
    // The switch itself can be tapped or dragged; tapping the row toggles it too.
    val pending = rememberPending(checked)
    val change: (Boolean) -> Unit = { next -> if (optimistic) pending.value = next; onCheckedChange(next) }
    NavigationRow(
        title = title,
        summary = summary,
        icon = icon,
        iconTone = iconTone,
        enabled = enabled,
        modifier = modifier,
        appIcon = appIcon,
        adb = adb,
        showChevron = false,
        trailing = { SwitchWithSpinner(checked, pending, onCheckedChange, enabled, showSpinner = false, optimistic = optimistic) },
        onClick = { change(!(pending.value ?: checked)) },
    )
}

/** One choice in a single-choice group. */
@Composable
fun RadioRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
) {
    ListItem(
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        headlineContent = { Text(title) },
        supportingContent = summary?.let { { Text(it) } },
        leadingContent = { RadioButton(selected = selected, onClick = null, enabled = enabled) },
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
            headlineColor = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            supportingColor = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
        ),
    )
}

/**
 * One row of a group built from separate list items: large rounded corners on the
 * group's first and last row, small ones in between (Android 16 style).
 * Use for long lists where one [SettingsGroup] would be too heavy.
 */
@Composable
fun GroupedItem(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable () -> Unit,
) {
    val big = 28.dp
    val small = 6.dp
    val shape = RoundedCornerShape(
        topStart = if (index == 0) big else small,
        topEnd = if (index == 0) big else small,
        bottomStart = if (index == count - 1) big else small,
        bottomEnd = if (index == count - 1) big else small,
    )
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 1.dp),
        shape = shape,
        color = color,
    ) { content() }
}
