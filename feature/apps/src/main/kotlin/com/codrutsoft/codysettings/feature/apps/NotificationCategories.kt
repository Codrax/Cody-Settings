package com.codrutsoft.codysettings.feature.apps

import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.foundation.layout.size
import com.codrutsoft.codysettings.core.ui.searchHas
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.NotificationsPaused
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.apps.AppEntry
import com.codrutsoft.codysettings.core.apps.shell.NotifMain
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import kotlinx.coroutines.launch
import org.json.JSONObject

/** One notification category of an app. */
private data class Category(
    val id: String, val name: String, val desc: String, val importance: Int,
    val group: String, val conversation: Boolean, val blockable: Boolean,
)

/** Importance levels, as Android's page names them. */
private val LEVELS = listOf(
    4 to tr("Sound and pop-up"),
    3 to tr("Sound"),
    2 to tr("Silent"),
    1 to tr("Silent and minimized"),
    0 to tr("Off"),
)

private fun levelIcon(importance: Int) = when (importance) {
    4 -> Icons.Rounded.NotificationsActive
    3 -> Icons.Rounded.NotificationsNone
    0 -> Icons.Rounded.NotificationsOff
    else -> Icons.Rounded.NotificationsPaused
}

/**
 * The app's notification categories (channels), each with how it alerts: sound and pop-up, sound, silent… or off.
 * Read and changed through the shell, as Android's own page does.
 */
@Composable
internal fun NotificationCategories(app: AppEntry, notificationsOn: Boolean, query: String = "", onQuery: (String) -> Unit = {}) {
    androidx.compose.foundation.layout.Column { CategoriesContent(app, notificationsOn, query, onQuery) }
}

@Composable
private fun CategoriesContent(app: AppEntry, notificationsOn: Boolean, query: String, onQuery: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apk = context.applicationInfo.sourceDir.replace("'", "'\\''")
    val helper = "CLASSPATH='$apk' app_process /system/bin ${NotifMain::class.java.name}"
    var categories by remember(app.packageName) { mutableStateOf<List<Category>?>(null) }
    var groups by remember(app.packageName) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var loaded by remember(app.packageName) { mutableStateOf(false) }
    var error by remember(app.packageName) { mutableStateOf<String?>(null) }
    // The category being changed: it shows a spinner until the new value is read back.
    var changing by remember(app.packageName) { mutableStateOf<String?>(null) }
    suspend fun read() {
        val r = ShizukuShell.run("$helper list ${app.packageName} ${app.uid}")
        val json = r.output.lines().lastOrNull { it.startsWith("{") }
        if (json != null) {
            val o = JSONObject(json)
            groups = o.getJSONObject("groups").let { g -> g.keys().asSequence().associateWith { g.getString(it) } }
            val a = o.getJSONArray("channels")
            categories = (0 until a.length()).map { i ->
                a.getJSONObject(i).run {
                    Category(getString("id"), getString("name"), optString("desc"), getInt("importance"),
                        optString("group"), optBoolean("conversation"), optBoolean("blockable", true))
                }
            }
            error = null
        } else {
            error = when {
                !ShizukuShell.isAvailable -> tr("Needs Shizuku (or root) to change categories here")
                (r.output + r.error).let { it.contains("ClassNotFoundException") || it.trim().endsWith("Aborted") } -> "Couldn't start the helper. Reinstall the app fully (not with Apply Changes)."
                else -> tr("Couldn't read the categories: ") + r.message.removePrefix("error: ")
            }
        }
        loaded = true
    }
    LaunchedEffect(app.packageName, ShizukuShell.isAvailable) { read() }

    SectionHeader(tr("Categories"))
    if (!loaded) {
        Box(Modifier.padding(16.dp).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val list = categories
    if (list == null || list.isEmpty()) {
        SettingsGroup {
            NavigationRow(
                if (list == null) tr("Categories aren't available here") else tr("No categories"),
                summary = error ?: tr("This app hasn't made any notification categories yet"),
                icon = Icons.Rounded.NotificationsNone,
            )
        }
        return
    }
    // Search by category, its description or its group.
    if (list.size > 3) com.codrutsoft.codysettings.core.ui.SearchField(query, onQuery)
    val q = query.trim()
    val shown = list.filter { c ->
        q.isEmpty() || c.name.searchHas(q) || c.desc.searchHas(q) || (groups[c.group] ?: c.group).searchHas(q)
    }
    if (shown.isEmpty()) Text(
        tr("No categories match"), color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 32.dp, vertical = 16.dp),
    )
    // Grouped as the app groups them; categories without a group come first.
    shown.groupBy { it.group }.toList().sortedBy { (g, _) -> if (g.isEmpty()) "" else "1" + (groups[g] ?: g) }.forEach { (g, items) ->
        if (g.isNotEmpty()) Text(
            groups[g] ?: g, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 32.dp, top = 8.dp, bottom = 4.dp),
        )
        SettingsGroup {
            items.forEach { c ->
                // Android won't let some system apps' categories be turned off.
                val canOff = !app.isSystem || c.blockable
                CategoryRow(c, enabled = notificationsOn, busy = changing == c.id, levels = LEVELS.filter { it.first != 0 || canOff }) { level ->
                    if (changing != null) return@CategoryRow // one change at a time
                    changing = c.id
                    scope.launch {
                        val r = ShizukuShell.run("$helper set ${app.packageName} ${app.uid} '${c.id.replace("'", "'\\''")}' $level")
                        if (!r.ok) Toast.makeText(context, "Couldn't change it: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
                        read()
                        changing = null
                    }
                }
            }
        }
    }
}


@Composable
private fun CategoryRow(c: Category, enabled: Boolean, busy: Boolean, levels: List<Pair<Int, String>>, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = LEVELS.firstOrNull { it.first == c.importance }?.second ?: tr("Default")
    Box {
        NavigationRow(
            c.name,
            summary = current + (if (c.conversation) tr(" · conversation") else "") + if (c.desc.isNotBlank()) "\n${c.desc}" else "",
            icon = if (c.conversation) Icons.Rounded.Forum else levelIcon(c.importance),
            enabled = enabled,
            showChevron = false,
            trailing = {
                if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                else Icon(Icons.Rounded.ArrowDropDown, null)
            },
            onClick = { if (enabled) open = true },
        )
        DropdownMenu(open, { open = false }, offset = androidx.compose.ui.unit.DpOffset(72.dp, 0.dp)) {
            levels.forEach { (level, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    leadingIcon = { Icon(levelIcon(level), null) },
                    trailingIcon = { if (level == c.importance) Icon(Icons.Rounded.Check, null) },
                    onClick = { open = false; if (level != c.importance) onPick(level) },
                )
            }
        }
    }
}
