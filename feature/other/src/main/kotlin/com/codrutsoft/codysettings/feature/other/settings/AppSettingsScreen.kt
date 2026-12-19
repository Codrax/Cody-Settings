package com.codrutsoft.codysettings.feature.other.settings

import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Tag
import com.codrutsoft.codysettings.core.shizuku.ShizukuState
import com.codrutsoft.codysettings.core.shizuku.RootStatus
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Interests
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.preferences.AppPreferences
import com.codrutsoft.codysettings.core.preferences.ThemeMode
import com.codrutsoft.codysettings.core.shizuku.ShizukuBanner
import com.codrutsoft.codysettings.core.shizuku.ShizukuManager
import com.codrutsoft.codysettings.core.shizuku.summary
import com.codrutsoft.codysettings.core.ui.IconTone
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.RadioRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.core.ui.isDark
import com.codrutsoft.codysettings.core.ui.supportsDynamicColor

/** Cody Settings' own options. */
@Composable
fun AppSettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { AppPreferences.get(context) }
    val settings by prefs.settings.collectAsState()
    val shizuku by ShizukuManager.state.collectAsState()
    val rootStatus by ShizukuManager.rootStatus.collectAsState()
    val dark = settings.isDark()

    ScreenScaffold(title = tr("Settings"), onBack = onBack, modifier = modifier) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(modifier = Modifier.fillMaxSize(), contentPadding = padding) {
            item { SectionHeader(tr("Theme")) }
            item {
                SettingsGroup {
                    ThemeMode.entries.forEach { mode ->
                        RadioRow(
                            title = when (mode) {
                                ThemeMode.System -> tr("Follow system")
                                ThemeMode.Light -> tr("Light")
                                ThemeMode.Dark -> tr("Dark")
                            },
                            selected = settings.themeMode == mode,
                            onClick = {
                                AppLog.i("Settings", "Theme → ${mode.name}")
                                prefs.setThemeMode(mode)
                            },
                        )
                    }
                }
            }

            item { SectionHeader(tr("Look")) }
            item {
                SettingsGroup {
                    SwitchRow(
                        title = tr("Material You colors"),
                        summary = if (supportsDynamicColor) tr("Colors from your wallpaper")
                        else tr("Needs Android 12 or newer"),
                        icon = Icons.Rounded.Palette,
                        checked = settings.dynamicColor && supportsDynamicColor,
                        enabled = supportsDynamicColor,
                        onCheckedChange = {
                            AppLog.i("Settings", "Material You colors → $it")
                            prefs.setDynamicColor(it)
                        },
                    )
                    SwitchRow(
                        title = tr("Pure black"),
                        summary = if (dark) tr("Black background in dark theme, saves power on AMOLED")
                        else tr("Only applies in dark theme"),
                        icon = Icons.Rounded.Contrast,
                        iconTone = IconTone.Secondary,
                        checked = settings.pureBlack,
                        onCheckedChange = {
                            AppLog.i("Settings", "Pure black → $it")
                            prefs.setPureBlack(it)
                        },
                    )
                    SwitchRow(
                        title = tr("Background shapes"),
                        summary = tr("Accent-colored shapes behind each page"),
                        icon = Icons.Rounded.Interests,
                        iconTone = IconTone.Tertiary,
                        checked = settings.backgroundShapes,
                        onCheckedChange = {
                            AppLog.i("Settings", "Background shapes → $it")
                            prefs.setBackgroundShapes(it)
                        },
                    )
                }
            }

            item { SectionHeader(tr("Access")) }
            item { ShizukuBanner() }
            item {
                SettingsGroup {
                    NavigationRow(
                        title = tr("Shizuku"),
                        summary = shizuku.summary(),
                        icon = Icons.Rounded.Bolt,
                        onClick = { ShizukuManager.openShizukuApp(context) },
                    )
                    SwitchRow(
                        title = tr("Use root"),
                        summary = when (rootStatus) {
                            RootStatus.Off -> tr("For rooted phones: works without Shizuku")
                            RootStatus.Checking -> tr("Asking for root…")
                            RootStatus.Works -> if (shizuku is ShizukuState.Granted && !(shizuku as ShizukuState.Granted).viaSu)
                                tr("Root works · Shizuku is used while it's connected") else tr("Root works")
                            RootStatus.Failed -> tr("Root not available or not allowed · tap to retry")
                        },
                        icon = Icons.Rounded.Tag,
                        iconTone = IconTone.Tertiary,
                        checked = settings.useRoot,
                        onCheckedChange = {
                            AppLog.i("Settings", "Use root → $it")
                            if (it && settings.useRoot) ShizukuManager.retryRoot() else prefs.setUseRoot(it)
                        },
                    )
                    SwitchRow(
                        title = "Copy adb commands",
                        summary = "Long-press a setting to copy the adb command that reads or changes it",
                        icon = Icons.Rounded.Tag,
                        iconTone = IconTone.Tertiary,
                        checked = settings.adbCommands,
                        onCheckedChange = { prefs.setAdbCommands(it) },
                    )
                    var confirmRemoval by remember { mutableStateOf(false) }
                    SwitchRow(
                        title = tr("Allow removing system apps"),
                        summary = tr("Uninstall removes preinstalled apps for your user. They stay on the phone and can be reinstalled from Apps › Uninstalled"),
                        icon = Icons.Rounded.DeleteForever,
                        iconTone = IconTone.Tertiary,
                        checked = settings.allowSystemRemoval,
                        onCheckedChange = { if (it) confirmRemoval = true else prefs.setAllowSystemRemoval(false) },
                        optimistic = false,
                    )
                    if (confirmRemoval) androidx.compose.material3.AlertDialog(
                        onDismissRequest = { confirmRemoval = false },
                        icon = { androidx.compose.material3.Icon(Icons.Rounded.Warning, null, tint = androidx.compose.material3.MaterialTheme.colorScheme.error) },
                        title = { androidx.compose.material3.Text(tr("Remove system apps?")) },
                        text = {
                            androidx.compose.material3.Text(
                                tr("Removing the wrong system app can break calls, the launcher, updates or the phone's start-up. Each app can be reinstalled later from Apps › Uninstalled, but its data is gone.\n\nIf the phone stops starting, a factory reset brings every app back."),
                            )
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = { confirmRemoval = false; prefs.setAllowSystemRemoval(true) }) {
                                androidx.compose.material3.Text(tr("Allow"), color = androidx.compose.material3.MaterialTheme.colorScheme.error)
                            }
                        },
                        dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmRemoval = false }) { androidx.compose.material3.Text(tr("Cancel")) } },
                    )
                }
            }
            item { SectionHeader(tr("Setup")) }
            item {
                SettingsGroup {
                    NavigationRow(
                        title = tr("Run setup again"),
                        summary = tr("Shizuku and the permissions Cody Settings uses"),
                        icon = Icons.Rounded.RestartAlt,
                        onClick = { AppPreferences.get(context).setSetupDone(false) },
                    )
                }
            }
        }
    }
}
