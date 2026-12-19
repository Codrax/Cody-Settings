package com.codrutsoft.codysettings.feature.apps

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.apps.AppEntry
import com.codrutsoft.codysettings.core.ui.routeIntent
import com.codrutsoft.codysettings.core.ui.shortcutIconSize
import com.codrutsoft.codysettings.core.ui.ShortcutTarget
import com.codrutsoft.codysettings.core.ui.ShortcutIcon
import com.codrutsoft.codysettings.core.ui.ShortcutDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.Icon
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.codrutsoft.codysettings.core.apps.ActivityEntry
import com.codrutsoft.codysettings.core.apps.IntentExtra
import com.codrutsoft.codysettings.core.logging.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Action, data URI and extras (one `key=value` per line; true/false, numbers and text are typed automatically). */
@Composable
internal fun RunWithParamsDialog(
    a: ActivityEntry,
    onDismiss: () -> Unit,
    onRun: (action: String, data: String, extras: List<IntentExtra>) -> Unit,
) {
    var action by rememberSaveable { mutableStateOf("") }
    var data by rememberSaveable { mutableStateOf("") }
    var extras by rememberSaveable { mutableStateOf("") }
    val parsed = extras.lines().filter { it.isNotBlank() }.map { line ->
        IntentExtra(line.substringBefore('=').trim(), line.substringAfter('=', ""))
    }
    val badLine = extras.lines().any { it.isNotBlank() && ('=' !in it || it.substringBefore('=').isBlank()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Run with parameters")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(a.flatName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(action, { action = it }, label = { Text(tr("Action")) },
                    placeholder = { Text("android.intent.action.VIEW") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(data, { data = it }, label = { Text(tr("Data URI")) },
                    placeholder = { Text("https://example.com") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    extras, { extras = it },
                    label = { Text(tr("Extras")) },
                    placeholder = { Text("key=value\nenabled=true\ncount=3") },
                    isError = badLine,
                    supportingText = { Text(if (badLine) tr("Each line needs key=value") else tr("One per line. true/false and numbers keep their type.")) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(enabled = !badLine, onClick = { onRun(action, data, parsed) }) { Text(tr("Run")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

/** Pins a home screen shortcut to an activity, with a custom name and icon. */
@Composable
internal fun ShortcutDialog(a: ActivityEntry, onDismiss: () -> Unit) {
    val private = !a.exported || a.permission != null
    ShortcutDialog(
        defaultName = a.title,
        icons = listOf(
            ShortcutIcon(tr("Activity icon")) { c ->
                c.packageManager.getActivityIcon(ComponentName(a.packageName, a.className)).toBitmap(shortcutIconSize(c), shortcutIconSize(c))
            },
            ShortcutIcon(tr("App icon")) { c ->
                c.packageManager.getApplicationIcon(a.packageName).toBitmap(shortcutIconSize(c), shortcutIconSize(c))
            },
        ),
        targets = listOf(
            ShortcutTarget(a.title) { c ->
                // Exported activities without a permission open straight from the launcher; others go through Shizuku.
                if (!private) {
                    Intent(Intent.ACTION_MAIN).setComponent(ComponentName(a.packageName, a.className))
                } else {
                    Intent(c, RunActivity::class.java)
                        .setAction(Intent.ACTION_VIEW)
                        .putExtra(RunActivity.EXTRA_PACKAGE, a.packageName)
                        .putExtra(RunActivity.EXTRA_CLASS, a.className)
                }
            },
        ),
        idPrefix = "act:${a.flatName}",
        onDismiss = onDismiss,
        note = if (private) tr("This activity opens through Shizuku, so Shizuku must be running when you tap the shortcut.") else null,
    )
}

/** Pins a home screen shortcut to an app: open the app itself, or its page here. */
@Composable
internal fun AppShortcutDialog(app: AppEntry, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val launch = remember(app.packageName) { context.packageManager.getLaunchIntentForPackage(app.packageName) }
    ShortcutDialog(
        defaultName = app.label,
        icons = listOf(
            ShortcutIcon(tr("App icon")) { c ->
                c.packageManager.getApplicationIcon(app.packageName).toBitmap(shortcutIconSize(c), shortcutIconSize(c))
            },
        ),
        targets = listOfNotNull(
            launch?.let { ShortcutTarget(tr("The app")) { Intent(launch) } },
            ShortcutTarget(tr("App info here")) { c -> routeIntent(c, "apps/info:${app.packageName}") },
        ),
        idPrefix = "app:${app.packageName}",
        onDismiss = onDismiss,
    )
}
