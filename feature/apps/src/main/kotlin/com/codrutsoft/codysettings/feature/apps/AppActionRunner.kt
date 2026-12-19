package com.codrutsoft.codysettings.feature.apps

import com.codrutsoft.codysettings.core.preferences.AppPreferences
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.logging.tr

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.codrutsoft.codysettings.core.apps.ActionResult
import com.codrutsoft.codysettings.core.apps.AppAction
import com.codrutsoft.codysettings.core.apps.AppActions
import com.codrutsoft.codysettings.core.apps.AppEntry
import com.codrutsoft.codysettings.core.apps.RemovalSafety
import com.codrutsoft.codysettings.core.shizuku.ShizukuManager
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Runs app actions (uninstall, force stop, …) through Shizuku: asks for confirmation
 * on risky ones, shows progress, and reports what failed. Show [AppActionDialogs] once per screen.
 */
@Stable
internal class AppActionRunner(private val scope: CoroutineScope, private val context: Context) {
    var pending by mutableStateOf<Pair<AppAction, List<AppEntry>>?>(null)
        private set
    var running by mutableStateOf<AppAction?>(null)
        private set
    var failures by mutableStateOf<Pair<AppAction, List<ActionResult>>?>(null)
        private set
    var needsShizuku by mutableStateOf(false)
        private set

    /** Called after an action finishes (e.g. to clear a selection). */
    var onFinished: () -> Unit = {}

    fun request(action: AppAction, apps: List<AppEntry>) {
        val targets = apps.filter { action.appliesTo(it) }
        if (targets.isEmpty()) return
        if (!ShizukuShell.isAvailable) {
            // Without Shizuku, a single user app can still go through the system uninstall dialog.
            val only = targets.singleOrNull()
            if (action == AppAction.Uninstall && only != null && !only.isSystem) {
                context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${only.packageName}")))
            } else {
                needsShizuku = true
            }
            return
        }
        if (action.needsConfirm) pending = action to targets else execute(action, targets)
    }

    fun confirm() {
        val (action, targets) = pending ?: return
        pending = null
        execute(action, targets)
    }

    fun dismiss() {
        pending = null
        failures = null
        needsShizuku = false
    }

    private fun execute(action: AppAction, targets: List<AppEntry>) {
        scope.launch {
            running = action
            val allowSystem = AppPreferences.get(context).settings.value.allowSystemRemoval
            val results = AppActions.run(action, targets, context.packageName, if (allowSystem) AppActions.systemRemoverCommand(context) else null)
            running = null
            val failed = results.filterNot { it.ok }
            if (failed.isEmpty()) {
                val text = results.singleOrNull()?.message ?: "${action.pastTense} ${results.size} apps"
                Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            } else {
                failures = action to results
            }
            onFinished()
        }
    }
}

@Composable
internal fun rememberAppActionRunner(): AppActionRunner {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    return remember { AppActionRunner(scope, context) }
}

@Composable
internal fun AppActionDialogs(runner: AppActionRunner) {
    val context = LocalContext.current

    runner.pending?.let { (action, apps) ->
        ConfirmDialog(action, apps, onConfirm = runner::confirm, onDismiss = runner::dismiss)
    }

    runner.running?.let { action ->
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            confirmButton = {},
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator()
                    Spacer(Modifier.width(20.dp))
                    Text("${action.label}…")
                }
            },
        )
    }

    runner.failures?.let { (action, results) ->
        val failed = results.filterNot { it.ok }
        AlertDialog(
            onDismissRequest = runner::dismiss,
            title = { Text("${action.label}: ${results.size - failed.size} of ${results.size} done") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    failed.take(10).forEach {
                        Column {
                            Text(it.app.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                it.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    if (failed.size > 10) Text(tr("…and %1\$s more. Details are in Other › Logs.", failed.size - 10))
                }
            },
            confirmButton = { TextButton(onClick = runner::dismiss) { Text("OK") } },
        )
    }

    if (runner.needsShizuku) {
        AlertDialog(
            onDismissRequest = runner::dismiss,
            title = { Text(tr("Needs Shizuku")) },
            text = { Text(tr("This action runs with ADB rights through Shizuku. Start Shizuku and allow Cody Settings, then try again.")) },
            confirmButton = {
                TextButton(onClick = {
                    runner.dismiss()
                    ShizukuManager.openShizukuApp(context)
                }) { Text(tr("Open Shizuku")) }
            },
            dismissButton = { TextButton(onClick = runner::dismiss) { Text(tr("Cancel")) } },
        )
    }
}

@Composable
private fun ConfirmDialog(action: AppAction, apps: List<AppEntry>, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val risky = apps.count { it.safety == RemovalSafety.Unsafe || it.safety == RemovalSafety.Expert }
    val explanation = when (action) {
        AppAction.Uninstall -> buildString {
            if (apps.any { !it.isSystem }) append(tr("User apps are removed with their data. "))
            if (apps.any { it.isSystem }) append(tr("System apps are removed for your user only; bring them back with Install."))
        }.trim()
        AppAction.Disable -> tr("Disabled apps stop running and disappear from the launcher until you enable them.")
        AppAction.Archive -> tr("The app is removed but its data and icon stay. Reinstalling it restores everything.")
        AppAction.UninstallUpdates -> tr("Goes back to the version that came with the phone.")
        else -> ""
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (apps.size == 1) "${action.label} ${apps[0].label}?" else tr("%1\$s %2\$s apps?", action.label, apps.size)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (apps.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        apps.take(8).forEach {
                            Text("• ${it.label}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (apps.size > 8) Text("• …and ${apps.size - 8} more")
                    }
                }
                if (explanation.isNotEmpty()) Text(explanation, style = MaterialTheme.typography.bodyMedium)
                if (risky > 0) {
                    Text(
                        if (apps.size == 1) tr("UAD rates this app %1\$s: removing it can break your phone.", apps[0].safety?.name)
                        else tr("%1\$s of these are rated Expert or Unsafe by UAD: removing them can break your phone.", risky),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = if (action == AppAction.Uninstall || risky > 0) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else ButtonDefaults.textButtonColors(),
            ) { Text(action.label) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}
