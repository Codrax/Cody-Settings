package com.codrutsoft.codysettings.core.ui

import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll

/**
 * Standard page: accent shapes in the background, a large collapsing title,
 * an optional back arrow, and the page content.
 * [content] receives the padding to apply so it doesn't sit under the title bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    /** Optional bar pinned to the bottom (e.g. [FloatingActionBar]); content scrolls behind it. */
    bottomBar: @Composable () -> Unit = {},
    /** A single-line title next to the back arrow instead of the large one (for detail pages). */
    compactTitle: Boolean = false,
    content: @Composable (PaddingValues) -> Unit,
) {
    val scrollBehavior = if (compactTitle) TopAppBarDefaults.pinnedScrollBehavior()
    else TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    // Inside a PageStack the background is drawn once, behind every page, so it stays still in transitions.
    val ownBackground = !LocalSharedBackground.current
    Box(if (ownBackground) modifier.background(MaterialTheme.colorScheme.surface) else modifier) {
        if (ownBackground && LocalAppSettings.current.backgroundShapes) AccentShapesBackground()
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = Color.Transparent,
            bottomBar = bottomBar,
            topBar = {
                if (compactTitle) {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        if (onBack != null) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Back"))
                            }
                        }
                    },
                    actions = actions,
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                )
                } else {
                LargeTopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        if (onBack != null) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Back"))
                            }
                        }
                    },
                    actions = actions,
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                )
                }
            },
            content = content,
        )
    }
}
