package com.codrutsoft.codysettings.feature.other

import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.material.icons.rounded.Dashboard
import com.codrutsoft.codysettings.core.ui.DestinationMenuBox
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.codrutsoft.codysettings.core.ui.IconTone
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.feature.other.about.appVersion

@Composable
internal fun OtherMenu(onOpen: (OtherPage) -> Unit, modifier: Modifier = Modifier) {
    val version = appVersion(LocalContext.current)
    ScreenScaffold(title = tr("Other"), modifier = modifier) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(modifier = Modifier.fillMaxSize(), contentPadding = padding) {
            item { OtherHero(version.name) }
            item { SectionHeader(tr("Tools")) }
            item {
                SettingsGroup {
                    DestinationMenuBox(otherDestination(OtherPage.Advanced)) { openMenu ->
                        NavigationRow(
                            title = tr("Advanced"),
                            summary = "Every setting, as adb shell sees it",
                            icon = Icons.Rounded.Build,
                            iconTone = IconTone.Tertiary,
                                                    onLongClick = openMenu,
                            onClick = { onOpen(OtherPage.Advanced) },
                        )
                    }
                    DestinationMenuBox(otherDestination(OtherPage.Files)) { openMenu ->
                        NavigationRow(
                            title = tr("Files"),
                            summary = tr("Browse the whole phone through Shizuku"),
                            icon = Icons.Rounded.Folder,
                                                    onLongClick = openMenu,
                            onClick = { onOpen(OtherPage.Files) },
                        )
                    }
                }
            }
            item { SectionHeader(tr("App")) }
            item {
                SettingsGroup {
                    DestinationMenuBox(otherDestination(OtherPage.Tiles)) { openMenu ->
                        NavigationRow(
                            title = tr("Quick Settings tiles"),
                            summary = tr("Wi-Fi, Bluetooth, NFC, hotspot… in the notification panel"),
                            icon = Icons.Rounded.Dashboard,
                            onLongClick = openMenu,
                            onClick = { onOpen(OtherPage.Tiles) },
                        )
                    }
                    DestinationMenuBox(otherDestination(OtherPage.AppSettings)) { openMenu ->
                        NavigationRow(
                            title = tr("Settings"),
                            summary = tr("Theme, colors, Shizuku"),
                            icon = Icons.Rounded.Tune,
                                                    onLongClick = openMenu,
                            onClick = { onOpen(OtherPage.AppSettings) },
                        )
                    }
                    DestinationMenuBox(otherDestination(OtherPage.Logs)) { openMenu ->
                        NavigationRow(
                            title = tr("Logs"),
                            summary = tr("What the app did, for troubleshooting"),
                            icon = Icons.AutoMirrored.Rounded.Article,
                            iconTone = IconTone.Secondary,
                                                    onLongClick = openMenu,
                            onClick = { onOpen(OtherPage.Logs) },
                        )
                    }
                    DestinationMenuBox(otherDestination(OtherPage.About)) { openMenu ->
                        NavigationRow(
                            title = tr("About"),
                            summary = tr("Version %1\$s, links", version.name),
                            icon = Icons.Rounded.Info,
                            iconTone = IconTone.Tertiary,
                                                    onLongClick = openMenu,
                            onClick = { onOpen(OtherPage.About) },
                        )
                    }
                }
            }
        }
    }
}
