package com.codrutsoft.codysettings.feature.settings

import com.codrutsoft.codysettings.core.ui.PageColumn
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.ui.LoadFailed
import com.codrutsoft.codysettings.core.ui.ListLoading
import com.codrutsoft.codysettings.core.logging.tr

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.AppIcon
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.OptimisticSwitch
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.rememberPending
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.launch

/** Print services are on unless listed in Settings.Secure "disabled_print_services" (component names, ':'-separated). */
private const val DISABLED = "disabled_print_services"

private data class PrintService(val component: ComponentName, val label: String)

private fun printServices(context: Context): List<PrintService> {
    val pm = context.packageManager
    return pm.queryIntentServices(Intent("android.printservice.PrintService"), PackageManager.GET_META_DATA).map {
        PrintService(ComponentName(it.serviceInfo.packageName, it.serviceInfo.name), it.loadLabel(pm).toString())
    }.sortedBy { it.label.lowercase() }
}

private suspend fun readDisabled(): Set<String>? {
    val r = ShizukuShell.run("settings get secure $DISABLED")
    if (!r.ok) return null
    return r.output.trim().takeIf { it != "null" }?.split(':')?.filter { it.isNotBlank() }?.toSet().orEmpty()
}

@Composable
internal fun PrintingScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val services = remember { printServices(context) }
    var disabled by remember { mutableStateOf<Set<String>?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(reloadKey()) { disabled = readDisabled(); loaded = true }

    fun set(s: PrintService, on: Boolean) {
        val now = disabled ?: return
        val name = s.component.flattenToString()
        val next = if (on) now - name - s.component.flattenToShortString() else now + name
        scope.launch {
            val value = next.joinToString(":")
            val r = ShizukuShell.run(if (value.isEmpty()) "settings delete secure $DISABLED" else "settings put secure $DISABLED '$value'")
            if (!r.ok) Toast.makeText(context, tr("Couldn't change this setting"), Toast.LENGTH_LONG).show()
            disabled = readDisabled()
        }
    }

    ScreenScaffold(title = tr("Printing"), onBack = onBack) { padding ->
        PageColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp)) {
            item {
                SectionHeader(tr("Print services"))
                if (services.isEmpty()) Hint(tr("No print services installed"))
                else SettingsGroup {
                    services.forEach { s ->
                        val off = disabled
                        val on = off != null && s.component.flattenToString() !in off && s.component.flattenToShortString() !in off
                        val pending = rememberPending(on)
                        ListItem(
                            modifier = if (off != null) Modifier.clickable { val v = !(pending.value ?: on); pending.value = v; set(s, v) } else Modifier,
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { AppIcon(s.component.packageName, 40.dp) },
                            headlineContent = { Text(s.label) },
                            supportingContent = { Text(if (on) tr("On") else tr("Off")) },
                            trailingContent = { OptimisticSwitch(checked = on, onCheckedChange = { set(s, it) }, enabled = off != null, pending = pending) },
                        )
                    }
                }
                if (!loaded) ListLoading()
                if (loaded && disabled == null) LoadFailed()
            }
            item {
                Spacer(Modifier.size(12.dp))
                SettingsGroup {
                    NavigationRow(
                        title = tr("Android's printing settings"),
                        summary = tr("Printers, add a service"),
                        icon = Icons.Rounded.Print,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                        onClick = { openSystemPage(context, listOf(Settings.ACTION_PRINT_SETTINGS), "Printing") },
                    )
                }
            }
        }
    }
}
