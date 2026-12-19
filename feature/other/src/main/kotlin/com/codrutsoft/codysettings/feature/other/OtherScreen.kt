package com.codrutsoft.codysettings.feature.other

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.ui.NavRequest
import com.codrutsoft.codysettings.core.ui.AppNavigator
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import com.codrutsoft.codysettings.feature.files.FileManagerScreen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.ui.PageStack
import com.codrutsoft.codysettings.core.ui.PlaceholderScreen
import com.codrutsoft.codysettings.feature.other.about.AboutScreen
import com.codrutsoft.codysettings.feature.other.logs.LogsScreen
import com.codrutsoft.codysettings.feature.other.settings.AppSettingsScreen

internal enum class OtherPage { Menu, Advanced, Files, Tiles, AppSettings, Logs, About }

/** The Other tab: a menu, plus the pages it opens, with animated (predictive) back. */
@Composable
fun OtherScreen(modifier: Modifier = Modifier) {
    var stack by rememberSaveable { mutableStateOf(listOf(OtherPage.Menu.name)) }

    // A favorite or a shortcut can ask for a page, e.g. "other/Files".
    val navRequest by AppNavigator.request.collectAsState()
    LaunchedEffect(navRequest) {
        val route = (navRequest as? NavRequest.Open)?.route ?: return@LaunchedEffect
        if (!route.startsWith("other/")) return@LaunchedEffect
        AppNavigator.consume()
        val page = OtherPage.entries.firstOrNull { it.name == route.removePrefix("other/") } ?: return@LaunchedEffect
        val before = stack
        stack = if (page == OtherPage.Menu) listOf(OtherPage.Menu.name) else listOf(OtherPage.Menu.name, page.name)
        AppNavigator.opened("Other", before, stack)
    }
    val back = { stack = AppNavigator.back("Other", stack) }
    val open: (OtherPage) -> Unit = {
        AppLog.d("Nav", "Other → ${it.name}")
        stack = stack + it.name
    }

    PageStack(stack = stack, onBack = back, modifier = modifier, tab = "other") { page ->
        when (OtherPage.valueOf(page)) {
            OtherPage.Menu -> OtherMenu(onOpen = open)
            OtherPage.Advanced -> com.codrutsoft.codysettings.feature.other.advanced.AdvancedScreen(onBack = back)
            OtherPage.Files -> FileManagerScreen(
                title = tr("Files"),
                rootPath = "/",
                homePath = "/storage/emulated/${android.os.Process.myUid() / 100_000}",
                onBack = back,
            )
            OtherPage.Tiles -> com.codrutsoft.codysettings.feature.settings.tiles.QuickTilesScreen(onBack = back)
            OtherPage.AppSettings -> AppSettingsScreen(onBack = back)
            OtherPage.Logs -> LogsScreen(onBack = back)
            OtherPage.About -> AboutScreen(onBack = back)
        }
    }
}
