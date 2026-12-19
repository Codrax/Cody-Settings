package com.codrutsoft.codysettings.feature.apps

import android.os.Process
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.feature.files.FileManagerScreen
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.apps.AppRepository
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.ui.AppNavigator
import com.codrutsoft.codysettings.core.ui.NavRequest
import com.codrutsoft.codysettings.core.ui.PageStack

/**
 * The Apps tab. Pages: the list ("list"), an app ("info:<package>"),
 * and a folder of that app ("folder:<label>|<path>"). Back pops one page, with predictive back.
 */
@Composable
fun AppsScreen(modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { AppRepository.ensureLoaded() }
    var stack by rememberSaveable { mutableStateOf(listOf("list")) }
    var mode by rememberSaveable { mutableStateOf(ListMode.Apps) }
    fun push(page: String) {
        AppLog.d("Nav", "Apps → $page")
        stack = stack + page
    }

    // A search result can ask to open an app.
    val navRequest by AppNavigator.request.collectAsState()
    LaunchedEffect(navRequest) {
        (navRequest as? NavRequest.OpenApp)?.let {
            mode = ListMode.Apps
            val before = stack
            stack = listOf("list", "info:${it.packageName}")
            AppNavigator.opened("Apps", before, stack)
            AppNavigator.consume()
        }
    }

    PageStack(stack = stack, onBack = { stack = AppNavigator.back("Apps", stack) }, modifier = modifier) { page ->
        when {
            page == "list" -> {
                val header = @Composable { ListModeSwitcher(mode) { mode = it } }
                Crossfade(mode, label = "apps-mode") { m ->
                    when (m) {
                        ListMode.Apps -> AppsListScreen(onOpenApp = { push("info:$it") }, header = header)
                        ListMode.Activities -> ActivitiesScreen(header = header)
                    }
                }
            }
            page.startsWith("info:") -> AppInfoScreen(
                packageName = page.removePrefix("info:"),
                onBack = { stack = AppNavigator.back("Apps", stack) },
                onBrowseFolder = { push("folder:${it.label}|${it.path}") },
            )
            page.startsWith("folder:") -> {
                val (label, path) = page.removePrefix("folder:").split('|', limit = 2)
                FileManagerScreen(
                    title = label,
                    rootPath = "/",
                    startPath = path,
                    homePath = "/storage/emulated/${Process.myUid() / 100_000}",
                    onBack = { stack = AppNavigator.back("Apps", stack) },
                )
            }
        }
    }
}

internal enum class ListMode(val label: String) { Apps(tr("Apps")), Activities(tr("Activities")) }

/** Apps | Activities switch at the top of the Apps tab. */
@Composable
private fun ListModeSwitcher(mode: ListMode, onChange: (ListMode) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        ListMode.entries.forEachIndexed { i, m ->
            SegmentedButton(
                selected = mode == m,
                onClick = { onChange(m) },
                shape = SegmentedButtonDefaults.itemShape(i, ListMode.entries.size),
                label = { Text(m.label) },
            )
        }
    }
}
