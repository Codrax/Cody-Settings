package com.codrutsoft.codysettings.feature.other.advanced

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.ui.searchHas
import com.codrutsoft.codysettings.core.ui.searchStarts
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import kotlinx.coroutines.launch

/**
 * Every setting the phone keeps, shown the way `adb shell` reads and writes them:
 * `settings … system|secure|global`, `setprop`, and `device_config` (per namespace).
 */
internal enum class Source(val label: String) {
    System("settings system"), Secure("settings secure"), Global("settings global"), Prop("setprop"), DeviceConfig("device_config");
}

internal data class Entry(val source: Source, val group: String, val key: String, val value: String?) {
    /** device_config keys are "namespace/name". */
    val name get() = if (source == Source.DeviceConfig) key.substringAfter('/') else key
}

private fun q(v: String) = "'" + v.replace("'", "'\\''") + "'"

internal fun putCommand(e: Entry, value: String): String = when (e.source) {
    Source.System, Source.Secure, Source.Global -> "settings put ${e.source.name.lowercase()} ${e.key} ${q(value)}"
    Source.Prop -> "setprop ${e.key} ${q(value)}"
    Source.DeviceConfig -> "device_config put ${e.key.substringBefore('/')} ${e.name} ${q(value)}"
}

/** Removing a key (null for setprop, which can only be emptied). */
internal fun deleteCommand(e: Entry): String? = when (e.source) {
    Source.System, Source.Secure, Source.Global -> "settings delete ${e.source.name.lowercase()} ${e.key}"
    Source.Prop -> null
    Source.DeviceConfig -> "device_config delete ${e.key.substringBefore('/')} ${e.name}"
}

private suspend fun readAll(): List<Entry>? {
    val r = ShizukuShell.run(
        "echo '##system'; settings list system; echo '##secure'; settings list secure; echo '##global'; settings list global; echo '##prop'; getprop; echo '##dc'; device_config list 2>/dev/null",
    )
    if (!r.ok && r.output.isBlank()) return null
    val out = ArrayList<Entry>(8000)
    var src: Source? = null
    for (line in r.output.lineSequence()) {
        when (line) {
            "##system" -> { src = Source.System; continue }
            "##secure" -> { src = Source.Secure; continue }
            "##global" -> { src = Source.Global; continue }
            "##prop" -> { src = Source.Prop; continue }
            "##dc" -> { src = Source.DeviceConfig; continue }
        }
        val s = src ?: continue
        if (line.isBlank()) continue
        when (s) {
            Source.Prop -> {
                // [key]: [value]
                val k = line.substringAfter('[').substringBefore(']')
                val v = line.substringAfter("]: [", "").removeSuffix("]")
                if (k.isNotEmpty()) out += Entry(s, s.label, k, v)
            }
            Source.DeviceConfig -> {
                if ('=' !in line || '/' !in line.substringBefore('=')) continue
                val k = line.substringBefore('=')
                out += Entry(s, "device_config ${k.substringBefore('/')}", k, line.substringAfter('=').takeIf { it != "null" })
            }
            else -> {
                if ('=' !in line) continue
                out += Entry(s, s.label, line.substringBefore('='), line.substringAfter('=').takeIf { it != "null" })
            }
        }
    }
    return out
}

private enum class Kind { Bool01, BoolWord, Int, Float, Text }

private fun kindOf(v: String?): Kind = when {
    v == null -> Kind.Text
    v == "0" || v == "1" -> Kind.Bool01
    v.equals("true", true) || v.equals("false", true) -> Kind.BoolWord
    v.toLongOrNull() != null -> Kind.Int
    v.toDoubleOrNull() != null -> Kind.Float
    else -> Kind.Text
}

/** Why [value] can't replace [old] (keeps the type: a number stays a number), or null. */
private fun problem(old: String?, value: String): String? = when (kindOf(old)) {
    Kind.Bool01, Kind.Int -> if (value.toLongOrNull() == null) tr("Must be a whole number") else null
    Kind.BoolWord -> if (!value.equals("true", true) && !value.equals("false", true)) "Must be true or false" else null
    Kind.Float -> if (value.toDoubleOrNull() == null) tr("Must be a number") else null
    Kind.Text -> null
}

/** One change, to undo it: [old] null = the key didn't exist, so undo deletes it. */
private data class Change(val entry: Entry, val old: String?)

private const val PREFS = "advanced"
private const val WARNED = "warned"

@Composable
internal fun AdvancedScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var warned by remember { mutableStateOf(prefs.getBoolean(WARNED, false)) }
    var all by remember { mutableStateOf<List<Entry>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf<Source?>(null) }
    val open = remember { mutableStateListOf<String>() }
    val history = remember { mutableStateListOf<Change>() }
    var editing by remember { mutableStateOf<Entry?>(null) }
    var adding by remember { mutableStateOf(false) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    suspend fun reload() { loading = true; all = readAll(); loading = false }
    LaunchedEffect(warned) { if (warned) reload() }

    fun run(e: Entry, newValue: String?, record: Boolean = true) {
        val cmd = if (newValue == null) deleteCommand(e) ?: putCommand(e, "") else putCommand(e, newValue)
        scope.launch {
            val r = ShizukuShell.run(cmd)
            if (!r.ok) Toast.makeText(context, "Failed: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
            else {
                if (record) history += Change(e, e.value)
                // Update just this row; a full re-read is slow.
                val now = ShizukuShell.run(
                    when (e.source) {
                        Source.Prop -> "getprop ${e.key}"
                        Source.DeviceConfig -> "device_config get ${e.key.substringBefore('/')} ${e.name}"
                        else -> "settings get ${e.source.name.lowercase()} ${e.key}"
                    },
                ).output.trim().takeIf { it != "null" && !(it.isEmpty() && e.source != Source.Prop) }
                val list = all.orEmpty()
                val updated = e.copy(value = now)
                all = if (list.any { it.source == e.source && it.key == e.key }) {
                    if (now == null && e.source != Source.Prop) list.filterNot { it.source == e.source && it.key == e.key }
                    else list.map { if (it.source == e.source && it.key == e.key) updated else it }
                } else list + updated
            }
        }
    }

    if (!warned) {
        AlertDialog(
            onDismissRequest = onBack,
            icon = { Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(tr("Advanced users only")) },
            text = {
                Text(
                    tr("This page shows every setting on the phone, raw, and lets you change any of them.\n\nA wrong value can break features, make the phone unstable, or keep it from starting. Nothing here is checked beyond the value's type.\n\nChanges are made at once. Undo at the top reverses the ones made while this page is open."),
                )
            },
            confirmButton = {
                TextButton(onClick = { prefs.edit().putBoolean(WARNED, true).apply(); warned = true }) {
                    Text(tr("I understand"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = onBack) { Text(tr("Go back")) } },
        )
        ScreenScaffold(title = tr("Advanced"), onBack = onBack) { }
        return
    }

    val shown = remember(all, query, filter) {
        val q = query.trim()
        all.orEmpty().filter { (filter == null || it.source == filter) && (q.isEmpty() || it.key.searchHas(q) || it.value?.searchHas(q) == true) }
            .groupBy { it.group }
    }

    ScreenScaffold(
        title = tr("Advanced"),
        onBack = onBack,
        actions = {
            IconButton(onClick = {
                // Scrolled down: go back up to the search box (and open it if closed).
                if (listState.firstVisibleItemIndex > 0 && searching) scope.launch { listState.animateScrollToItem(0) }
                else { searching = !searching; if (!searching) query = "" else scope.launch { listState.scrollToItem(0) } }
            }) { Icon(Icons.Rounded.Search, tr("Search")) }
            IconButton(onClick = { adding = true }) { Icon(Icons.Rounded.Add, tr("Add a setting")) }
            IconButton(enabled = history.isNotEmpty(), onClick = {
                val last = history.removeAt(history.lastIndex)
                run(last.entry, last.old, record = false)
            }) { Icon(Icons.AutoMirrored.Rounded.Undo, tr("Undo")) }
        },
    ) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 32.dp)) {
            if (searching) item {
                val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).focusRequester(focus),
                    placeholder = { Text(tr("Key or value")) }, singleLine = true,
                )
            }
            item {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(filter == null, { filter = null }, label = { Text(tr("All")) })
                    listOf(Source.System to "system", Source.Secure to "secure", Source.Global to "global", Source.Prop to "props", Source.DeviceConfig to "config").forEach { (s, l) ->
                        FilterChip(filter == s, { filter = if (filter == s) null else s }, label = { Text(l) })
                    }
                }
            }
            if (loading && all == null) item {
                Row(Modifier.fillMaxWidth().padding(32.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
            }
            if (!loading && all == null) item {
                Text(tr("Needs Shizuku (or root)"), Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            shown.forEach { (group, entries) ->
                // Searching opens every group; otherwise tap a header to open it.
                val expanded = query.isNotBlank() || group in open
                item(key = "h:$group") {
                    Row(
                        Modifier.fillMaxWidth().clickable { if (group in open) open.remove(group) else open.add(group) }.padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(group, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                        Text("${entries.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                    }
                }
                if (expanded) items(entries, key = { "${it.source}:${it.key}" }) { e -> EntryRow(e, onEdit = { editing = e }, onToggle = { v -> run(e, v) }) }
                item(key = "d:$group") { HorizontalDivider() }
            }
        }
    }

    editing?.let { e ->
        EditDialog(e, onDismiss = { editing = null }, onSave = { v -> editing = null; run(e, v) }, onDelete = { editing = null; run(e, null) })
    }
    if (adding) AddDialog(all.orEmpty(), onDismiss = { adding = false }) { e, v -> adding = false; run(e, v) }
}

@Composable
private fun EntryRow(e: Entry, onEdit: () -> Unit, onToggle: (String) -> Unit) {
    val kind = kindOf(e.value)
    Row(Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(e.name, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
            Text(
                e.value ?: "null", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        when (kind) {
            Kind.Bool01 -> Switch(e.value == "1", { onToggle(if (it) "1" else "0") })
            Kind.BoolWord -> Switch(e.value.equals("true", true), { onToggle(if (it) "true" else "false") })
            else -> {}
        }
    }
}

@Composable
private fun CommandPreview(cmd: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(10.dp)) {
        Text("$ $cmd", Modifier.padding(10.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun EditDialog(e: Entry, onDismiss: () -> Unit, onSave: (String) -> Unit, onDelete: () -> Unit) {
    var value by remember { mutableStateOf(e.value.orEmpty()) }
    val err = problem(e.value, value)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(e.name, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Now: ${e.value ?: "null"}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value, { value = it }, label = { Text(tr("Value")) }, isError = err != null, supportingText = err?.let { { Text(it) } })
                CommandPreview(putCommand(e, value))
                if (e.source == Source.Prop && !e.key.startsWith("debug.") && !e.key.startsWith("log.")) {
                    Text(tr("Most properties can only be changed with root; persist.* ones survive a restart."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(enabled = err == null && value != e.value, onClick = { onSave(value) }) { Text(tr("Run")) } },
        dismissButton = {
            Row {
                if (deleteCommand(e) != null) TextButton(onClick = onDelete) { Text(tr("Delete"), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text(tr("Cancel")) }
            }
        },
    )
}

@Composable
private fun AddDialog(all: List<Entry>, onDismiss: () -> Unit, onAdd: (Entry, String) -> Unit) {
    var source by remember { mutableStateOf(Source.Global) }
    var key by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    val valid = key.isNotBlank() && !key.contains(' ') && (source != Source.DeviceConfig || key.contains('/'))
    val existing = all.firstOrNull { it.source == source && it.key == key.trim() }
    val entry = Entry(source, source.label, key.trim(), existing?.value)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Add or set a value")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Source.System to "system", Source.Secure to "secure", Source.Global to "global", Source.Prop to "prop", Source.DeviceConfig to "config").forEach { (s, l) ->
                        FilterChip(source == s, { source = s }, label = { Text(l) })
                    }
                }
                OutlinedTextField(key, { key = it }, label = { Text(if (source == Source.DeviceConfig) "namespace/key" else tr("Key")) }, singleLine = true)
                OutlinedTextField(value, { value = it }, label = { Text(tr("Value")) }, singleLine = true)
                if (valid) {
                    CommandPreview(putCommand(entry, value))
                    if (existing == null) Text(
                        tr("This key doesn't exist on this phone yet. Android may ignore it, or a feature may read it in a way you don't expect. Undo deletes it again."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onAdd(entry, value) }) { Text(tr("Run")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}
