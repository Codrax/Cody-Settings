package com.codrutsoft.codysettings.feature.settings

import android.os.Build
import androidx.compose.foundation.layout.Column
import android.os.Process
import com.codrutsoft.codysettings.core.ui.SearchField
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.ui.LoadFailed
import com.codrutsoft.codysettings.core.ui.ListLoading
import com.codrutsoft.codysettings.core.ui.LoadingSkeleton
import com.codrutsoft.codysettings.core.ui.shellAdb

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.ui.searchHas
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assistant
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Contactless
import androidx.compose.material.icons.rounded.Emergency
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.automirrored.rounded.PhoneCallback
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val shellUser get() = Process.myUid() / 100_000

/** A default-app role: who can hold it is worked out from what each app declares, as the role controller does. */
private class RoleDef(
    val role: String,
    val title: String,
    val summary: String,
    val icon: ImageVector,
    /** Whether "None" is a choice (Android lets these roles be empty). */
    val allowNone: Boolean,
    val candidates: (PackageManager) -> Set<String>,
)

private fun activities(pm: PackageManager, intent: Intent) =
    pm.queryIntentActivities(intent, PackageManager.MATCH_ALL).map { it.activityInfo.packageName }.toSet()

private fun services(pm: PackageManager, action: String) =
    pm.queryIntentServices(Intent(action), PackageManager.MATCH_ALL).map { it.serviceInfo.packageName }.toSet()

private val ROLES = listOf(
    RoleDef("BROWSER", tr("Browser"), tr("Opens web links"), Icons.Rounded.Language, true) { pm ->
        // A browser handles http links for any site: its matching filter names no host.
        pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse("http://")).addCategory(Intent.CATEGORY_BROWSABLE),
            PackageManager.MATCH_ALL or PackageManager.GET_RESOLVED_FILTER)
            .filter { (it.filter?.countDataAuthorities() ?: 1) == 0 }.map { it.activityInfo.packageName }.toSet()
    },
    RoleDef("DIALER", tr("Phone"), tr("Makes and answers calls"), Icons.Rounded.Call, false) { pm ->
        activities(pm, Intent(Intent.ACTION_DIAL, Uri.parse("tel:")))
    },
    RoleDef("SMS", "SMS", tr("Sends and receives text messages"), Icons.Rounded.Sms, false) { pm ->
        pm.queryBroadcastReceivers(Intent("android.provider.Telephony.SMS_DELIVER"), PackageManager.MATCH_ALL).map { it.activityInfo.packageName }.toSet()
    },
    RoleDef("HOME", tr("Home screen"), tr("Launcher"), Icons.Rounded.Home, false) { pm ->
        activities(pm, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)) - "com.android.settings"
    },
    RoleDef("ASSISTANT", tr("Digital assistant"), tr("Long-press home or power"), Icons.Rounded.Assistant, true) { pm ->
        services(pm, "android.service.voice.VoiceInteractionService") + activities(pm, Intent(Intent.ACTION_ASSIST))
    },
    RoleDef("CALL_SCREENING", tr("Caller ID and spam"), tr("Identifies callers, blocks spam"), Icons.AutoMirrored.Rounded.PhoneCallback, true) { pm ->
        services(pm, "android.telecom.CallScreeningService")
    },
    RoleDef("WALLET", tr("Wallet"), tr("Contactless payments"), Icons.Rounded.Contactless, true) { pm ->
        services(pm, "android.nfc.cardemulation.action.HOST_APDU_SERVICE")
    },
    RoleDef("EMERGENCY", tr("Emergency app"), tr("Emergency information"), Icons.Rounded.Emergency, true) { pm ->
        activities(pm, Intent("android.telephony.action.EMERGENCY_ASSISTANCE"))
    },
    RoleDef("NOTES", tr("Notes"), tr("Notes from the lock screen and stylus"), Icons.AutoMirrored.Rounded.StickyNote2, true) { pm ->
        activities(pm, Intent("android.intent.action.CREATE_NOTE"))
    },
)

internal fun linkAppLabel(context: Context, pkg: String): String =
    runCatching { context.packageManager.getApplicationInfo(pkg, 0).loadLabel(context.packageManager).toString() }.getOrDefault(pkg)

@Composable
internal fun DefaultAppsScreen(onBack: () -> Unit, onOpenLinks: () -> Unit) {
    val context = LocalContext.current
    // role -> holder ("" when none); null = couldn't read.
    var holders by remember { mutableStateOf<Map<String, String>?>(null) }
    var available by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loaded by remember { mutableStateOf(false) }
    val candidates = remember { mutableStateOf<Map<String, List<Pair<String, String>>>>(emptyMap()) }
    val hasRoles = Build.VERSION.SDK_INT >= 29 // before that, only Android's own page can change these
    suspend fun read() {
        if (!hasRoles) { loaded = true; return }
        val u = shellUser
        val script = "dumpsys role | grep -o 'name=android.app.role.[A-Z_]*'; echo '##'; " +
            ROLES.joinToString("; ") { "echo \"${it.role}=\$(cmd role get-role-holders --user $u android.app.role.${it.role})\"" }
        val r = ShizukuShell.run(script)
        if (r.ok || r.output.contains("##")) {
            val (roles, held) = r.output.split("##", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            available = roles.lines().map { it.trim().removePrefix("name=android.app.role.") }.filter { it.isNotEmpty() }.toSet()
            holders = held.lines().mapNotNull { l -> l.trim().split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1].trim() } }.toMap()
        }
        loaded = true
    }
    LaunchedEffect(Unit) {
        candidates.value = withContext(Dispatchers.Default) {
            ROLES.associate { def ->
                def.role to def.candidates(context.packageManager).map { it to linkAppLabel(context, it) }.sortedBy { it.second.lowercase() }
            }
        }
    }
    LaunchedEffect(reloadKey()) { read() }
    val run = rememberRun { read() }

    PageList(tr("Default apps"), onBack) {
        item {
            if (!loaded) LoadingSkeleton(6)
            if (loaded && holders == null && hasRoles) LoadFailed()
        }
        holders?.let { h ->
            item {
                SettingsGroup {
                    ROLES.filter { it.role in available || available.isEmpty() }.forEach { def ->
                        val holder = h[def.role].orEmpty()
                        val options = buildList {
                            if (def.allowNone || holder.isEmpty()) add("" to tr("None"))
                            addAll(candidates.value[def.role].orEmpty())
                            if (holder.isNotEmpty() && none { it.first == holder }) add(holder to linkAppLabel(context, holder))
                        }
                        if (options.size <= 1 && holder.isEmpty()) return@forEach // nothing installed can take it
                        ChoiceRow(
                            title = def.title, options = options, selected = holder, summary = def.summary, icon = def.icon, optionApp = { it },
                            onSelect = { pkg ->
                                val u = shellUser
                                run(
                                    if (pkg.isEmpty()) "cmd role clear-role-holders --user $u android.app.role.${def.role}"
                                    else "cmd role add-role-holder --user $u android.app.role.${def.role} $pkg"
                                )
                            }, adb = shellAdb("cmd role get-role-holders --user $shellUser android.app.role.${def.role}", if (holder.isEmpty()) "cmd role clear-role-holders --user $shellUser android.app.role.${def.role}" else "cmd role add-role-holder --user $shellUser android.app.role.${def.role} $holder"),
                        )
                    }
                }
            }
        }
        item {
            SectionHeader(tr("Links"))
            SettingsGroup {
                if (Build.VERSION.SDK_INT >= 31) NavigationRow(tr("Opening links"), summary = tr("Which app opens which link"), icon = Icons.Rounded.Link, onClick = onOpenLinks)
                SystemLink("Android's default apps", "Everything else", Icons.Rounded.Home, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            }
        }
    }
}

/** What `pm get-app-links` says about one app. */
internal data class AppLinks(
    val pkg: String,
    val allowed: Boolean,
    val verified: Set<String>,
    val selected: Set<String>,
    val domains: Set<String>,
)

private val VERIFIED_STATES = setOf("verified", "approved", "migrated", "restored", "system_configured", "pre_verified")

internal fun parseAppLinks(text: String): List<AppLinks> {
    val out = mutableListOf<AppLinks>()
    var pkg: String? = null
    var allowed = true
    val verified = mutableSetOf<String>(); val selected = mutableSetOf<String>(); val all = mutableSetOf<String>()
    var section = ""
    fun flush() { pkg?.let { out += AppLinks(it, allowed, verified.toSet(), selected.toSet(), all.toSet()) } }
    for (raw in text.lines()) {
        if (raw.isBlank()) continue
        val indent = raw.length - raw.trimStart().length
        val line = raw.trim()
        when {
            indent == 2 && line.endsWith(":") -> {
                flush(); pkg = line.removeSuffix(":").substringBefore(' ')
                allowed = true; verified.clear(); selected.clear(); all.clear(); section = ""
            }
            line == "Domain verification state:" -> section = "state"
            line == "Enabled:" -> section = "on"
            line == "Disabled:" -> section = "off"
            line.startsWith("Verification link handling allowed:") -> allowed = line.endsWith("true")
            line.startsWith("User ") || line.startsWith("ID:") || line.startsWith("Signatures:") || line == "Selection state:" -> {}
            section == "state" && ':' in line -> {
                val (d, s) = line.split(':', limit = 2).map { it.trim() }
                all += d; if (s in VERIFIED_STATES) verified += d
            }
            section == "on" -> { all += line; selected += line }
            section == "off" -> all += line
        }
    }
    flush()
    return out
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OpeningLinksScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<AppLinks>?>(null) }
    var labels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var loaded by remember { mutableStateOf(false) }
    var byLink by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var expanded by remember { mutableStateOf<String?>(null) }
    suspend fun read() {
        val r = ShizukuShell.run("pm get-app-links --user $shellUser")
        if (r.ok) {
            val pm = context.packageManager
            val parsed = withContext(Dispatchers.Default) {
                parseAppLinks(r.output).filter { a ->
                    a.domains.isNotEmpty() && runCatching { pm.getApplicationInfo(a.pkg, 0) }.isSuccess
                }
            }
            labels = parsed.associate { it.pkg to linkAppLabel(context, it.pkg) }
            apps = parsed.sortedBy { labels[it.pkg]?.lowercase() }
        }
        loaded = true
    }
    LaunchedEffect(reloadKey()) { read() }
    val run = rememberRun { read() }
    val u = shellUser

    /** Gives [domain] to [pkg] (or to no app), taking it from whichever app had picked it, as Android's page does. */
    fun assign(domain: String, pkg: String?) {
        val list = apps ?: return
        val cmds = list.filter { domain in it.selected && it.pkg != pkg }
            .map { "pm set-app-links-user-selection --user $u --package ${it.pkg} false $domain" }
            .plus(listOfNotNull(pkg?.let { "pm set-app-links-user-selection --user $u --package $it true $domain" }))
        if (cmds.isNotEmpty()) run(cmds.joinToString("; "))
    }

    PageList(tr("Opening links"), onBack) {
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                SegmentedButton(!byLink, { byLink = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text(tr("By app")) }
                SegmentedButton(byLink, { byLink = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text(tr("By link")) }
            }
            Spacer(Modifier.padding(top = 4.dp))
            SearchField(query, { query = it })
            if (!loaded) ListLoading()
            if (loaded && apps == null) LoadFailed()
        }
        val list = apps ?: return@PageList
        val q = query.trim()
        if (!byLink) {
            val shown = list.filter { a -> q.isEmpty() || labels[a.pkg].orEmpty().searchHas(q) || a.pkg.searchHas(q) || a.domains.any { it.searchHas(q) } }
            item { SectionHeader("${shown.size} apps can open links") }
            shown.forEach { a ->
                item(key = "app:${a.pkg}") {
                    SettingsGroup {
                        val opens = (a.verified + a.selected).size
                        NavigationRow(
                            labels[a.pkg] ?: a.pkg,
                            summary = if (!a.allowed) tr("Doesn't open links · %1\$s supported", a.domains.size)
                                else tr("Opens %1\$s of %2\$s links", opens, a.domains.size) + if (a.verified.isNotEmpty()) " · ${a.verified.size} verified" else "",
                            icon = Icons.Rounded.Link, appIcon = a.pkg, showChevron = false,
                            trailing = {
                                Switch(a.allowed, { v -> run("pm set-app-links-allowed --user $u --package ${a.pkg} $v") })
                            },
                            onClick = { expanded = if (expanded == a.pkg) null else a.pkg },
                        )
                        if (expanded == a.pkg) a.domains.sorted().forEach { d ->
                            val isVerified = d in a.verified
                            val owner = list.firstOrNull { o -> o.allowed && d in o.verified && o.pkg != a.pkg }
                                ?: list.firstOrNull { o -> d in o.selected && o.pkg != a.pkg && o.allowed }
                            Row(
                                Modifier.fillMaxWidth().clickable(enabled = a.allowed && !isVerified) { assign(d, if (d in a.selected) null else a.pkg) }
                                    .padding(start = 56.dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(d, style = MaterialTheme.typography.bodyMedium)
                                    val note = when {
                                        isVerified -> tr("Verified")
                                        owner != null -> tr("Opens in %1\$s", labels[owner.pkg])
                                        else -> null
                                    }
                                    if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (isVerified) Icon(Icons.Rounded.Verified, tr("Verified"), Modifier.padding(12.dp), tint = MaterialTheme.colorScheme.primary)
                                else Checkbox(d in a.selected, { v -> assign(d, if (v) a.pkg else null) }, enabled = a.allowed)
                            }
                        }
                    }
                }
            }
        } else {
            // Every link that an app with "Open supported links" on declares, with the app that opens it.
            val active = list.filter { it.allowed }
            val domains = active.flatMap { it.domains }.toSortedSet()
                .filter { d -> q.isEmpty() || d.searchHas(q) || active.any { d in it.domains && labels[it.pkg].orEmpty().searchHas(q) } }
            item { SectionHeader("${domains.size} links") }
            // Grouped by site (the last two parts of the address), so related links sit together.
            domains.groupBy { it.split('.').takeLast(2).joinToString(".") }.toSortedMap().forEach { (site, ds) ->
                item(key = "site:$site") {
                    SectionHeader(site)
                    SettingsGroup {
                        ds.forEach { d ->
                            val apps4 = active.filter { d in it.domains }
                            val verifiedBy = apps4.firstOrNull { d in it.verified }
                            val owner = verifiedBy ?: apps4.firstOrNull { d in it.selected }
                            ChoiceRow(
                                title = d,
                                options = listOf<String?>(null).map { it to tr("Browser (no app)") } + apps4.map { it.pkg to (labels[it.pkg] ?: it.pkg) },
                                selected = owner?.pkg,
                                summary = if (verifiedBy != null) tr("Verified for %1\$s", labels[verifiedBy.pkg]) else null,
                                icon = Icons.Rounded.Link,
                                optionApp = { it },
                                enabled = verifiedBy == null,
                                onSelect = { assign(d, it) }, adb = shellAdb("pm get-app-links --user $u", "pm set-app-links-user-selection --user $u --package ${owner?.pkg ?: "<package>"} true $d"),
                            )
                        }
                    }
                }
            }
        }
    }
}
