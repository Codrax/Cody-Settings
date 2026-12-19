package com.codrutsoft.codysettings

import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.ui.graphics.vector.ImageVector

/** The bottom navigation tabs, in display order. Filled icon when selected, outlined otherwise. */
enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    Home(tr("Home"), Icons.Rounded.Home, Icons.Outlined.Home),
    Settings(tr("Settings"), Icons.Rounded.Settings, Icons.Outlined.Settings),
    Apps(tr("Apps"), Icons.Rounded.Apps, Icons.Outlined.Apps),
    Device(tr("Vendor"), Icons.Rounded.Smartphone, Icons.Outlined.Smartphone),
    Other(tr("Other"), Icons.Rounded.Widgets, Icons.Outlined.Widgets),
}
