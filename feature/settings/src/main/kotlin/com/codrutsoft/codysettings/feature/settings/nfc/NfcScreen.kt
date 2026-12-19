package com.codrutsoft.codysettings.feature.settings.nfc

import com.codrutsoft.codysettings.core.ui.shellAdb
import com.codrutsoft.codysettings.core.ui.helperAdb
import com.codrutsoft.codysettings.core.ui.settingsAdb
import com.codrutsoft.codysettings.core.ui.propAdb

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.feature.settings.reloadKey
import com.codrutsoft.codysettings.feature.settings.shizukuReady
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Contactless
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wallet
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShellResult
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.AppIcon
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.OptimisticSwitch
import com.codrutsoft.codysettings.core.ui.RefreshBox
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.core.ui.rememberPending
import com.codrutsoft.codysettings.feature.settings.ChoiceRow
import com.codrutsoft.codysettings.feature.settings.QuickToggle
import com.codrutsoft.codysettings.feature.settings.ToggleRow
import com.codrutsoft.codysettings.feature.settings.openSystemPage
import com.codrutsoft.codysettings.feature.settings.rememberToggleStates
import com.codrutsoft.codysettings.feature.settings.wifi.GroupHeader
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.launch

private fun appLabel(context: Context, pkg: String): String = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
}.getOrDefault(pkg)

private fun serviceLabel(context: Context, s: NfcService): String = runCatching {
    val pm = context.packageManager
    pm.getServiceInfo(s.component, PackageManager.GET_META_DATA).loadLabel(pm).toString()
}.getOrDefault(appLabel(context, s.component.packageName))

/** Runs [action], shows what happened, then re-reads NFC. */
@Composable
private fun rememberChange(): (String, suspend (Context) -> ShellResult) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return { label, action ->
        scope.launch {
            val r = action(context)
            if (!r.ok) Toast.makeText(context, "$label: ${r.message.removePrefix("error: ").ifBlank { "couldn't change it" }}", Toast.LENGTH_LONG).show()
            NfcRepository.refresh(context)
        }
    }
}

@Composable
internal fun NfcScreen(onBack: () -> Unit, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toggles by rememberToggleStates()
    val on = toggles[QuickToggle.Nfc] == true
    val snapshot by NfcRepository.snapshot.collectAsState()
    val error by NfcRepository.error.collectAsState()
    val change = rememberChange()
    var pulled by remember { mutableStateOf(false) }
    var tagAppsOpen by remember { mutableStateOf(false) }
    LaunchedEffect(on, reloadKey()) { NfcRepository.refresh(context) }

    ScreenScaffold(
        title = "NFC",
        onBack = onBack,
        actions = { IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, tr("NFC settings")) } },
    ) { padding ->
        RefreshBox(
            refreshing = pulled,
            onRefresh = { scope.launch { pulled = true; NfcRepository.refresh(context); pulled = false } },
            topPadding = padding.calculateTopPadding(),
        ) {
            com.codrutsoft.codysettings.core.ui.PageColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
            ) {
                item(key = "switch") { SettingsGroup { ToggleRow(QuickToggle.Nfc, on, tr("Enabled")) } }
                error?.let { item(key = "error") { Hint(it) } }
                val snap = snapshot
                if (snap != null) {
                    item(key = "payments") {
                        SectionHeader(tr("Contactless payments"))
                        SettingsGroup {
                            val apps = snap.payment.map { it.component.packageName }.distinct()
                            ChoiceRow(
                                title = if (NfcRepository.usesWalletRole) tr("Default wallet app") else tr("Default payment app"),
                                options = listOf<Pair<String?, String>>(null to tr("None")) + apps.map { it to appLabel(context, it) },
                                selected = snap.defaultPayment,
                                icon = Icons.Rounded.Wallet,
                                optionApp = { it },
                                summary = if (apps.isEmpty()) tr("No payment apps installed") else null,
                                onSelect = { pkg -> change(tr("Default payment app")) { NfcRepository.setDefaultPayment(it, pkg, snap.payment) } }, adb = if (NfcRepository.usesWalletRole) shellAdb("cmd role get-role-holders android.app.role.WALLET", snap.defaultPayment?.let { "cmd role add-role-holder android.app.role.WALLET $it" } ?: "cmd role clear-role-holders android.app.role.WALLET") else null,
                            )
                            if (apps.isNotEmpty()) {
                                ChoiceRow(
                                    title = tr("Pay with the default app"),
                                    options = listOf(false to tr("Always"), true to tr("Unless another payment app is open")),
                                    selected = snap.foreground,
                                    icon = Icons.Rounded.Payments,
                                    onSelect = { v -> change(tr("Pay with the default app")) { NfcRepository.setForeground(v) } }, adb = settingsAdb("secure", "nfc_payment_foreground", if (snap.foreground) "1" else "0"),
                                )
                            }
                        }
                    }
                    if (snap.other.isNotEmpty()) item(key = "other") {
                        SectionHeader(tr("Other NFC services"))
                        SettingsGroup {
                            snap.other.forEach { s ->
                                AppSwitchRow(
                                    pkg = s.component.packageName,
                                    title = serviceLabel(context, s),
                                    summary = listOf(s.description, if (s.onHost) "" else tr("on the SIM or secure chip")).filter { it.isNotBlank() }.joinToString(" · ")
                                        .ifBlank { appLabel(context, s.component.packageName) },
                                    checked = s.enabled,
                                    onChange = { v -> change(serviceLabel(context, s)) { NfcRepository.setOther(it, s.component, v) } },
                                )
                            }
                        }
                    }
                    snap.tagApps?.takeIf { it.isNotEmpty() }?.let { apps ->
                        item(key = "tagsHeader") {
                            GroupHeader(tr("Apps that open from NFC tags"), apps.size, tagAppsOpen) { tagAppsOpen = !tagAppsOpen }
                        }
                        if (tagAppsOpen) item(key = "tags") {
                            SettingsGroup {
                                apps.entries.sortedBy { appLabel(context, it.key).lowercase() }.forEach { (pkg, allowed) ->
                                    AppSwitchRow(
                                        pkg = pkg,
                                        title = appLabel(context, pkg),
                                        summary = tr("May open when a tag is read"),
                                        checked = allowed,
                                        onChange = { v -> change(appLabel(context, pkg)) { NfcRepository.setTagApp(it, pkg, v) } },
                                    )
                                }
                            }
                        }
                    }
                    item(key = "experimental") { Hint(tr("Experimental: not yet checked on a phone with NFC")) }
                }
                item(key = "link") {
                    Spacer(Modifier.size(12.dp))
                    SettingsGroup {
                        NavigationRow(
                            title = tr("Android's NFC settings"),
                            summary = tr("The phone's own NFC page"),
                            icon = Icons.Rounded.Nfc,
                            trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                            onClick = { openSystemPage(context, listOf(Settings.ACTION_NFC_SETTINGS), "NFC") },
                        )
                    }
                }
            }
        }
    }
}

/** An app's icon, a title, and a switch (or nothing, when [checked] is null: Android can't switch it). */
@Composable
private fun AppSwitchRow(pkg: String, title: String, summary: String, checked: Boolean?, onChange: (Boolean) -> Unit) {
    val pending = rememberPending(checked ?: false)
    ListItem(
        modifier = if (checked != null) Modifier.clickable { val next = !(pending.value ?: checked); pending.value = next; onChange(next) } else Modifier,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { AppIcon(pkg, 40.dp) },
        headlineContent = { Text(title) },
        supportingContent = { Text(summary) },
        trailingContent = checked?.let { { OptimisticSwitch(checked = it, onCheckedChange = onChange, pending = pending) } },
    )
}

@Composable
internal fun NfcSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by NfcRepository.snapshot.collectAsState()
    val change = rememberChange()
    var props by remember { mutableStateOf<Map<String, String>?>(null) }
    LaunchedEffect(reloadKey()) {
        if (snapshot == null) NfcRepository.refresh(context)
        props = NfcProperty.read()
    }
    val rootNote = tr(" · needs root")

    ScreenScaffold(title = tr("NFC settings"), onBack = onBack) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
        ) {
            item(key = "general") {
                val snap = snapshot
                SettingsGroup {
                    snap?.secure?.let { v ->
                        SwitchRow(
                            title = tr("Require device unlock for NFC"),
                            summary = tr("Payments and transit only work while the phone is unlocked"),
                            icon = Icons.Rounded.Lock,
                            checked = v,
                            onCheckedChange = { on -> change(tr("Require unlock")) { NfcRepository.setSecure(it, on) } }, adb = helperAdb(com.codrutsoft.codysettings.feature.settings.shell.NfcMain::class.java, null, "secure ${if (v) "on" else "off"}"),
                        )
                    }
                    snap?.reader?.let { v ->
                        SwitchRow(
                            title = tr("Read NFC tags"),
                            summary = tr("Let the phone read tags and cards, not only pay · experimental"),
                            icon = Icons.Rounded.Contactless,
                            checked = v,
                            onCheckedChange = { on -> change(tr("Read NFC tags")) { NfcRepository.setReader(it, on) } }, adb = helperAdb(com.codrutsoft.codysettings.feature.settings.shell.NfcMain::class.java, null, "reader ${if (v) "on" else "off"}"),
                        )
                    }
                    snap?.powerSave?.let { v ->
                        SwitchRow(
                            title = tr("NFC power saving"),
                            summary = tr("Stops looking for tags to save battery · experimental"),
                            icon = Icons.Rounded.BatterySaver,
                            checked = v,
                            onCheckedChange = { on -> change(tr("Power saving")) { NfcRepository.setPowerSave(it, on) } }, adb = helperAdb(com.codrutsoft.codysettings.feature.settings.shell.NfcMain::class.java, null, "powersave ${if (v) "on" else "off"}"),
                        )
                    }
                    NavigationRow(
                        title = tr("Contactless payments"),
                        summary = tr("Android's own payments page"),
                        icon = Icons.Rounded.Payments,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                        onClick = { openSystemPage(context, listOf(Settings.ACTION_NFC_PAYMENT_SETTINGS, Settings.ACTION_NFC_SETTINGS), "Contactless payments") },
                    )
                }
            }
            item(key = "advanced") {
                SectionHeader(tr("Advanced"), loading = props == null)
                val values = props
                if (values != null) SettingsGroup {
                    NfcProperty.entries.forEach { p ->
                        val writable = ShizukuShell.usesSu
                        SwitchRow(
                            title = p.title,
                            summary = p.summary + if (writable) "" else rootNote,
                            icon = Icons.Rounded.BugReport,
                            checked = values[p.key] == p.on,
                            enabled = writable,
                            onCheckedChange = { on ->
                                scope.launch {
                                    val r = NfcProperty.write(p, on)
                                    Toast.makeText(context, if (r.ok) tr("Restart the phone to apply") else "${p.title}: ${r.message}", Toast.LENGTH_LONG).show()
                                    props = NfcProperty.read()
                                }
                            }, adb = propAdb(p.key, values[p.key]),
                        )
                    }
                    NavigationRow(
                        title = tr("Developer options"),
                        summary = tr("Android's own page for these settings"),
                        icon = Icons.Rounded.DeveloperMode,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                        onClick = { openSystemPage(context, listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), "Developer options") },
                    )
                }
            }
        }
    }
}
