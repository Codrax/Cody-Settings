package com.codrutsoft.codysettings.feature.other

import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.Color
import com.codrutsoft.codysettings.core.ui.Destination
import com.codrutsoft.codysettings.core.ui.Destinations

/** The Other tab's pages as favorites / shortcut targets. */
internal fun otherDestination(page: OtherPage): Destination = when (page) {
    OtherPage.Menu -> Destination("other/Menu", tr("Other"), tr("Tools, settings, about"), Icons.Rounded.Tune, Color(0xFF5C6BC0))
    OtherPage.Advanced -> Destination("other/Advanced", tr("Advanced"), "Every setting, as adb shell sees it", Icons.Rounded.Build, Color(0xFFD81B60))
    OtherPage.Files -> Destination("other/Files", tr("Files"), tr("Browse the whole phone"), Icons.Rounded.Folder, Color(0xFF1E88E5))
    OtherPage.Tiles -> Destination("other/Tiles", tr("Quick Settings tiles"), tr("Tiles for the notification panel"), Icons.Rounded.Dashboard, Color(0xFF3E8BFF))
    OtherPage.AppSettings -> Destination("other/AppSettings", tr("Cody Settings settings"), tr("Theme, colors, Shizuku"), Icons.Rounded.Tune, Color(0xFF5C6BC0))
    OtherPage.Logs -> Destination("other/Logs", tr("Logs"), tr("What the app did"), Icons.AutoMirrored.Rounded.Article, Color(0xFF00897B))
    OtherPage.About -> Destination("other/About", tr("About"), tr("Version, links"), Icons.Rounded.Info, Color(0xFF8E24AA))
}

/** Makes the Other tab's pages available to favorites and shortcuts. Call once at startup. */
fun registerOtherDestinations() {
    Destinations.register(OtherPage.entries.filter { it != OtherPage.Menu }.map(::otherDestination))
}
