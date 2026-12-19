@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.codrutsoft.codysettings.feature.other.logs

import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.key
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.logging.LogEntry
import com.codrutsoft.codysettings.core.logging.LogLevel
import com.codrutsoft.codysettings.core.ui.ScreenScaffold

/** The app's own log, newest first, with level filters, share and clear. */
@Composable
fun LogsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val entries by AppLog.entries.collectAsState()
    // Debug is hidden by default; the rest are shown.
    var hidden by rememberSaveable { mutableStateOf(setOf(LogLevel.Debug.name)) }
    val visible = remember(entries, hidden) {
        entries.filter { it.level.name !in hidden }.asReversed()
    }

    ScreenScaffold(
        title = tr("Logs"),
        onBack = onBack,
        modifier = modifier,
        actions = {
            IconButton(
                enabled = entries.isNotEmpty(),
                onClick = {
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, "Cody Settings logs")
                        .putExtra(Intent.EXTRA_TEXT, AppLog.export())
                    context.startActivity(Intent.createChooser(send, tr("Share logs")))
                },
            ) { Icon(Icons.Rounded.Share, contentDescription = tr("Share logs")) }
            IconButton(enabled = entries.isNotEmpty(), onClick = AppLog::clear) {
                Icon(Icons.Rounded.Delete, contentDescription = tr("Clear logs"))
            }
        },
    ) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(modifier = Modifier.fillMaxSize(), contentPadding = padding) {
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ){
                    LogLevel.entries.forEach { level ->
                        val shown = level.name !in hidden
                        FilterChip(
                            selected = shown,
                            onClick = { hidden = if (shown) hidden + level.name else hidden - level.name },
                            label = { Text(level.name) },
                        )
                    }
                }
            }
            if (visible.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (entries.isEmpty()) tr("No logs yet") else tr("Nothing matches these filters"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(visible) { entry -> LogRow(entry) }
            }
        }
    }
}

@Composable
private fun LogRow(entry: LogEntry) {
    val color = when (entry.level) {
        LogLevel.Debug -> MaterialTheme.colorScheme.onSurfaceVariant
        LogLevel.Info -> MaterialTheme.colorScheme.onSurface
        LogLevel.Warn -> Color(0xFFE6A100)
        LogLevel.Error -> MaterialTheme.colorScheme.error
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        if (entry.previousSession) {
            Text(
                tr("From previous session"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Text(
            text = entry.format(),
            color = color,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
