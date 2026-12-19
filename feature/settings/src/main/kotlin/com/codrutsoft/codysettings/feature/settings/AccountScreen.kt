package com.codrutsoft.codysettings.feature.settings

import com.codrutsoft.codysettings.core.logging.tr

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.feature.settings.shell.AccountMain
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.launch
import org.json.JSONArray

/** One account: what it syncs (switch each), sync now, remove. [key] is "type:name". */
@Composable
internal fun AccountScreen(key: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val type = key.substringBefore(':'); val name = key.substringAfter(':')
    val user = android.os.Process.myUid() / 100_000
    val helper = helperCommand(context, AccountMain::class.java)
    fun q(v: String) = "'" + v.replace("'", "'\\''") + "'"
    val who = "${q(type)} ${q(name)}"
    var items by remember { mutableStateOf<List<Pair<String, Boolean>>?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }
    suspend fun read() {
        val r = ShizukuShell.run("$helper sync $user $who")
        items = r.output.lines().lastOrNull { it.startsWith("[") }?.let { JSONArray(it) }?.let { a ->
            (0 until a.length()).map { a.getJSONObject(it).let { o -> o.getString("authority") to o.getBoolean("auto") } }
        }
        // Say what actually went wrong: Shizuku off, or the helper failing (e.g. an app installed with Apply Changes).
        error = when {
            items != null -> null
            !ShizukuShell.isAvailable -> tr("Needs Shizuku (or root) to change sync here")
            (r.output + r.error).let { it.contains("ClassNotFoundException") || it.trim().endsWith("Aborted") } ->
                tr("Couldn't start the sync helper. Reinstall the app fully (not with Apply Changes), then try again.")
            else -> tr("Couldn't read this account's sync: ") + r.message.removePrefix("error: ")
        }
        loaded = true
    }
    LaunchedEffect(reloadKey()) { read() }
    fun run(cmd: String, done: String?, after: suspend () -> Unit = { read() }) = scope.launch {
        val r = ShizukuShell.run(cmd)
        if (!r.ok) Toast.makeText(context, "Couldn't: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
        else if (done != null) Toast.makeText(context, done, Toast.LENGTH_SHORT).show()
        after()
    }
    fun openSystem() = openSystemPage(context, listOf(Settings.ACTION_SYNC_SETTINGS), "Accounts")

    PageListPublic(name, onBack) {
        item {
            SettingsGroup { NavigationRow(name, summary = accountLabel(type), icon = Icons.Rounded.AccountCircle, appIcon = accountApp(context, type)) }
        }
        item {
            SectionHeader(tr("Sync"))
            if (!loaded) ShellLoading()
            if (loaded) SettingsGroup {
                items?.forEach { (authority, on) ->
                    SwitchRow(authorityLabel(context, authority), on, { v -> run("$helper setsync $user $who ${q(authority)} ${if (v) 1 else 0}", null) },
                        summary = authority, icon = Icons.Rounded.Sync,
                        appIcon = runCatching { context.packageManager.resolveContentProvider(authority, 0)?.packageName }.getOrNull())
                }
                if (items?.isEmpty() == true) NavigationRow(tr("Nothing to sync"), icon = Icons.Rounded.Sync)
                if (items != null) NavigationRow(tr("Sync now"), summary = tr("Everything above that's on"), icon = Icons.Rounded.Sync, showChevron = false,
                    onClick = { run("$helper syncnow $user $who", tr("Syncing…")) })
                // Couldn't read sync here: say why, and offer Android's page for this account instead.
                if (items == null) NavigationRow(
                    tr("Sync in Android settings"), summary = error ?: tr("Couldn't read this account's sync"), icon = Icons.Rounded.Sync,
                    trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }, onClick = { openSystem() },
                )
            }
        }
        item {
            SectionHeader(tr("Account"))
            SettingsGroup {
                NavigationRow(tr("Remove account"), summary = tr("From this phone; the account itself isn't deleted"), icon = Icons.Rounded.DeleteForever,
                    showChevron = false, onClick = { confirmRemove = true })
                NavigationRow(tr("Open in Android settings"), summary = tr("Everything else for this account"), icon = Icons.Rounded.AccountCircle,
                    trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }, onClick = { openSystem() })
            }
        }
    }

    if (confirmRemove) AlertDialog(
        onDismissRequest = { confirmRemove = false },
        title = { Text(tr("Remove %1\$s?", name)) },
        text = { Text(tr("Its messages, contacts and other data are removed from this phone. The account itself stays, and you can add it again.")) },
        confirmButton = {
            TextButton(onClick = {
                confirmRemove = false
                scope.launch {
                    val r = ShizukuShell.run("$helper remove $who")
                    if (r.ok) { Toast.makeText(context, tr("Removed %1\$s", name), Toast.LENGTH_SHORT).show(); onBack() }
                    else {
                        // Android lets only the system and the account's own app remove it: finish there.
                        Toast.makeText(context, tr("Android only lets its own Settings remove this account. Opening it…"), Toast.LENGTH_LONG).show()
                        openSystem()
                    }
                }
            }) { Text(tr("Remove"), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text(tr("Cancel")) } },
    )
}

internal fun accountLabel(type: String) = when (type) {
    "com.google" -> tr("Google")
    "com.osp.app.signin" -> tr("Samsung account")
    "com.microsoft.workaccount", "com.microsoft.office" -> tr("Microsoft")
    "com.whatsapp" -> tr("WhatsApp")
    else -> type
}

private fun authorityLabel(context: android.content.Context, authority: String): String {
    val info = runCatching { context.packageManager.resolveContentProvider(authority, 0) }.getOrNull()
    return info?.loadLabel(context.packageManager)?.toString()?.takeIf { it.isNotBlank() && it != authority }
        ?: authority.substringAfterLast('.').replaceFirstChar { it.uppercase() }
}
