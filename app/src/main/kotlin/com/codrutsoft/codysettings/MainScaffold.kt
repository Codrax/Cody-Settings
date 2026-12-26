package com.codrutsoft.codysettings

import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import android.content.res.Configuration
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import com.codrutsoft.codysettings.core.ui.LocalPageDepth
import com.codrutsoft.codysettings.core.ui.AppNavigator
import com.codrutsoft.codysettings.core.ui.NavRequest
import com.codrutsoft.codysettings.feature.apps.AppsScreen
import com.codrutsoft.codysettings.feature.device.DeviceScreen
import com.codrutsoft.codysettings.feature.home.HomeScreen
import com.codrutsoft.codysettings.feature.other.OtherScreen
import com.codrutsoft.codysettings.feature.settings.SettingsScreen

/** Root layout: the current tab's screen above the bottom navigation bar, or beside a side rail in landscape and on tablets. */
@Composable
fun MainScaffold() {
    var currentTab by rememberSaveable { mutableStateOf(AppTab.Home) }
    // Keeps each tab's scroll position, search and open page when switching tabs.
    val tabStates = rememberSaveableStateHolder()
    // Pages open in each tab; the bottom navigation only shows on a tab's first page.
    val depths = remember { AppTab.entries.associateWith { mutableIntStateOf(1) } }
    val config = LocalConfiguration.current
    val wide = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenWidthDp >= 600
    val showNav = !wide && depths.getValue(currentTab).intValue <= 1

    // Search results (and other tabs) can send the user to another tab.
    val navRequest by AppNavigator.request.collectAsState()
    // Back from a page another tab opened: return to that tab.
    val returnTo by AppNavigator.returnTo.collectAsState()
    LaunchedEffect(returnTo) {
        returnTo?.let { name -> AppTab.entries.firstOrNull { it.name == name }?.let { currentTab = it } }
        AppNavigator.returned()
    }
    LaunchedEffect(navRequest) {
        if (navRequest != null) AppNavigator.origin = currentTab.name
        when (navRequest) {
            is NavRequest.OpenApp, is NavRequest.AppsWithPermission -> currentTab = AppTab.Apps
            NavRequest.SettingsTab -> {
                currentTab = AppTab.Settings
                AppNavigator.consume()
            }
            // The tab named by the route opens the page itself.
            is NavRequest.Open -> when ((navRequest as NavRequest.Open).route.substringBefore('/')) {
                "settings" -> currentTab = AppTab.Settings
                "other" -> currentTab = AppTab.Other
                "vendor" -> currentTab = AppTab.Device
                // "apps/info:<package>": that app's page.
                "apps" -> {
                    val route = (navRequest as NavRequest.Open).route
                    if (route == "apps") { currentTab = AppTab.Apps; AppNavigator.consume() } // just the Apps tab
                    else AppNavigator.go(NavRequest.OpenApp(route.substringAfter("info:")))
                }
                else -> AppNavigator.consume()
            }
            null -> Unit
        }
    }

    Scaffold(
        bottomBar = {
            AnimatedVisibility(
                visible = showNav,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
            ) {
            NavigationBar {
                AppTab.entries.forEach { tab ->
                    val selected = tab == currentTab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { currentTab = tab },
                        icon = {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = null,
                            )
                        },
                        label = { Text(tab.label) },
                    )
                }
            }
            }
        },
    ) { innerPadding ->
      Row(Modifier.fillMaxSize()) {
        // Wide screens: the tabs sit in a rail on the left and stay there on every page.
        if (wide) NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer, windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)) {
            Spacer(Modifier.weight(1f))
            AppTab.entries.forEach { tab ->
                val selected = tab == currentTab
                NavigationRailItem(
                    selected = selected,
                    onClick = { currentTab = tab },
                    icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = null) },
                    label = { Text(tab.label) },
                )
            }
            Spacer(Modifier.weight(1f))
        }
        val tabModifier = Modifier
            .fillMaxSize()
            .padding(bottom = innerPadding.calculateBottomPadding())
            // Only the bottom bar's space is used up here; each page's title bar still
            // needs the status bar inset at the top.
            .consumeWindowInsets(PaddingValues(bottom = innerPadding.calculateBottomPadding()))
            // The rail already keeps clear of the cutout and system bars on the left.
            .let { if (wide) it.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)) else it }

        // Material "fade through" between tabs.
        AnimatedContent(
            targetState = currentTab,
            // Clipped: the page background shapes and the tab animation would otherwise draw over the rail.
            modifier = Modifier.weight(1f).clipToBounds(),
            transitionSpec = {
                (fadeIn(tween(220, delayMillis = 60)) + scaleIn(tween(220, delayMillis = 60), initialScale = 0.96f))
                    .togetherWith(fadeOut(tween(90)))
            },
            label = "tabs",
        ) { tab ->
            tabStates.SaveableStateProvider(tab.name) {
              CompositionLocalProvider(LocalPageDepth provides depths.getValue(tab)) {
                when (tab) {
                    AppTab.Home -> HomeScreen(tabModifier)
                    AppTab.Settings -> SettingsScreen(tabModifier)
                    AppTab.Apps -> AppsScreen(tabModifier)
                    AppTab.Device -> DeviceScreen(tabModifier)
                    AppTab.Other -> OtherScreen(tabModifier)
                }
              }
            }
        }
      }
    }
}
