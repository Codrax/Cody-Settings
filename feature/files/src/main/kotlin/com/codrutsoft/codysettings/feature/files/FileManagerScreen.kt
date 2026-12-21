package com.codrutsoft.codysettings.feature.files

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.ui.ListLoading
import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.foundation.clickable
import com.codrutsoft.codysettings.core.ui.rememberAppIcon
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.Image
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.Context
import android.content.ClipboardManager
import android.content.ClipData
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.codrutsoft.codysettings.core.apps.AppFiles
import com.codrutsoft.codysettings.core.apps.FileDetails
import com.codrutsoft.codysettings.core.apps.FileEntry
import com.codrutsoft.codysettings.core.shizuku.ShellResult
import com.codrutsoft.codysettings.core.ui.BarAction
import com.codrutsoft.codysettings.core.ui.FloatingActionBar
import com.codrutsoft.codysettings.core.ui.GroupedItem
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import kotlinx.coroutines.launch

private enum class NewKind(val title: String) { Folder(tr("New folder")), File(tr("New file")) }

/** Items copied or cut, waiting to be pasted into another folder. */
private data class Clip(val paths: List<String>, val cut: Boolean)

private fun parentOf(path: String) = path.trimEnd('/').substringBeforeLast('/').ifEmpty { "/" }

/**
 * A small file manager working through Shizuku (or root): an app's Android/data, obb or media
 * folder (normal apps can't see these since Android 11), or the whole file system from `/`.
 * Tap a folder to open it, a file to edit it in another app; long-press to select.
 * You can't go above [rootPath]. [homePath] adds a Home button; [startPath] is where it opens.
 * Back goes to the previously visited folder, like a browser, and closes the page at the start.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileManagerScreen(
    title: String,
    rootPath: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    homePath: String? = null,
    startPath: String = rootPath,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var path by rememberSaveable(rootPath) { mutableStateOf(startPath) }
    val atRoot = path == rootPath
    var history by rememberSaveable(rootPath) { mutableStateOf(emptyList<String>()) }
    fun open(p: String) {
        if (p == path) return
        history = history + path
        path = p
    }
    fun goBack(): Boolean {
        val previous = history.lastOrNull() ?: return false
        history = history.dropLast(1)
        path = previous
        return true
    }
    fun inside(p: String) = rootPath == "/" || p == rootPath || p.startsWith("$rootPath/")
    var clip by remember { mutableStateOf<Clip?>(null) }
    var selected by rememberSaveable(path) { mutableStateOf(emptySet<String>()) }
    val selecting = selected.isNotEmpty()
    var reload by remember { mutableIntStateOf(0) }

    var busy by remember { mutableStateOf<String?>(null) }
    var newKind by remember { mutableStateOf<NewKind?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var infoFor by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<EditSession?>(null) }

    // Inside a subfolder, back goes up a level; at the top, the page stack's predictive back closes the page.
    BackHandler(enabled = history.isNotEmpty() && !selecting) { goBack() }
    BackHandler(enabled = selecting) { selected = emptySet() }

    // null while loading; unreadable folders (no permission) come back as null from list().
    var unreadable by remember { mutableStateOf(false) }
    val entries by produceState<List<FileEntry>?>(null, path, reload) {
        if (reload == 0) value = null
        val list = AppFiles.list(path)
        unreadable = list == null
        value = list.orEmpty()
    }
    val chosen = entries.orEmpty().filter { it.path in selected }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    fun work(label: String, block: suspend () -> String?) {
        scope.launch {
            busy = label
            val message = runCatching { block() }.getOrElse { it.message ?: tr("Failed") }
            busy = null
            reload++
            message?.let(::toast)
        }
    }

    // Back from the editor: if the copy changed, write it over the original.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val session = editing ?: return@LifecycleEventEffect
        editing = null
        if (session.changed()) {
            work(tr("Saving...")) {
                val r = FileEditor.saveBack(session)
                session.discard()
                if (r.ok) tr("Saved %1\$s", session.originalPath.substringAfterLast('/')) else "Couldn't save: ${r.message}"
            }
        } else {
            session.discard()
        }
    }

    val saveOne = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val entry = chosen.singleOrNull()
        if (uri != null && entry != null) work(tr("Saving...")) {
            if (FileTransfer.saveFile(context, entry, uri)) tr("Saved %1\$s", entry.name) else tr("Couldn't save %1\$s", entry.name)
        }
    }
    val saveMany = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        val items = chosen
        if (tree != null && items.isNotEmpty()) work(tr("Saving...")) {
            val failed = FileTransfer.saveInto(context, items, tree)
            selected = emptySet()
            if (failed == 0) tr("Saved") else tr("%1\$s files couldn't be saved", failed)
        }
    }
    val upload = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) work(tr("Uploading...")) {
            val failed = FileTransfer.upload(context, uris, path, entries.orEmpty().map { it.name }.toSet())
            if (failed == 0) "Uploaded ${uris.size} ${if (uris.size == 1) "file" else "files"}" else tr("%1\$s couldn't be uploaded", failed)
        }
    }

    // Opens a typed path: a folder directly, a file by opening its folder with it selected.
    fun goTo(typed: String) {
        val target = typed.trim().trimEnd('/').ifEmpty { "/" }
        if (target == path) return
        scope.launch {
            when {
                !target.startsWith("/") -> toast("Type a full path, starting with /")
                !inside(target) -> toast(tr("Only folders inside %1\$s can be opened here", rootPath))
                else -> when (AppFiles.kindOf(target)) {
                    AppFiles.Kind.Folder -> open(target)
                    AppFiles.Kind.File -> {
                        open(parentOf(target))
                        selected = setOf(target)
                    }
                    null -> toast(tr("Not found, or not allowed"))
                }
            }
        }
    }

    fun openFile(e: FileEntry) {
        scope.launch {
            busy = tr("Opening...")
            FileEditor.open(context, e.path)
                .onSuccess { editing = it }
                .onFailure { toast(it.message ?: tr("Couldn't open %1\$s", e.name)) }
            busy = null
        }
    }

    val barActions = if (selecting) listOf(
        BarAction(tr("Copy"), Icons.Rounded.FileCopy) {
            clip = Clip(selected.toList(), cut = false)
            selected = emptySet()
        },
        BarAction(tr("Cut"), Icons.Rounded.ContentCut) {
            clip = Clip(selected.toList(), cut = true)
            selected = emptySet()
        },
        BarAction(tr("Save"), Icons.Rounded.Save) {
            val one = chosen.singleOrNull()
            if (one != null && !one.isDirectory) saveOne.launch(one.name) else saveMany.launch(null)
        },
        BarAction(tr("Delete"), Icons.Rounded.Delete) { confirmDelete = true },
        BarAction(tr("Info"), Icons.Rounded.Info, enabled = selected.size == 1) { infoFor = selected.single() },
        BarAction(tr("Select all"), Icons.Rounded.SelectAll) { selected = entries.orEmpty().map { it.path }.toSet() },
        BarAction(tr("Copy path"), Icons.Rounded.ContentCopy, enabled = selected.size == 1) {
            copyText(context, tr("Path"), selected.single())
            toast(tr("Path copied"))
        },
    ) else clip?.let { c ->
        val n = c.paths.size
        listOf(
            BarAction(if (c.cut) tr("Move here (%1\$s)", n) else tr("Paste (%1\$s)", n), Icons.Rounded.ContentPaste) {
                val target = path
                work(if (c.cut) tr("Moving...") else tr("Copying...")) {
                    val (failed, error) = AppFiles.paste(c.paths, target, move = c.cut)
                    clip = null
                    when {
                        failed == 0 -> if (c.cut) tr("Moved") else tr("Copied")
                        else -> "$failed couldn't be ${if (c.cut) "moved" else "copied"}: $error"
                    }
                }
            },
            BarAction(tr("Cancel"), Icons.Rounded.Close) { clip = null },
        )
    } ?: listOf(
        BarAction(tr("Upload"), Icons.Rounded.Upload) { upload.launch(arrayOf("*/*")) },
        BarAction(tr("New folder"), Icons.Rounded.CreateNewFolder) { newKind = NewKind.Folder },
        BarAction(tr("New file"), Icons.AutoMirrored.Rounded.NoteAdd) { newKind = NewKind.File },
        BarAction(tr("Info"), Icons.Rounded.Info) { infoFor = path },
    )

    ScreenScaffold(
        title = when {
            selecting -> tr("%1\$s selected", selected.size)
            clip != null -> if (clip!!.cut) tr("Move to...") else tr("Paste to...")
            path == startPath -> title
            else -> path.substringAfterLast('/')
        },
        onBack = { if (selecting) selected = emptySet() else if (!goBack()) onBack() },
        modifier = modifier,
        compactTitle = true,
        actions = {
            if (homePath != null && path != homePath) {
                IconButton(onClick = { open(homePath) }) { Icon(Icons.Rounded.Home, tr("Home folder")) }
            }
            IconButton(onClick = {
                copyText(context, tr("Path"), path)
                toast(tr("Path copied"))
            }) { Icon(Icons.Rounded.ContentCopy, tr("Copy path")) }
            IconButton(onClick = { reload++ }) { Icon(Icons.Rounded.Refresh, tr("Refresh")) }
        },
        bottomBar = { FloatingActionBar(barActions) },
    ) { padding ->
        val focusManager = LocalFocusManager.current
        val listState = rememberLazyListState()
        // Scrolling the list leaves the path field too.
        LaunchedEffect(listState.isScrollInProgress) { if (listState.isScrollInProgress) focusManager.clearFocus() }
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = padding) {
            item {
                PathField(path, ::inside, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { goTo(it) }
            }
            if (!atRoot && !selecting) item(key = "..") {
                GroupedItem(0, 1) {
                    ListItem(
                        modifier = Modifier.clickable { open(parentOf(path)) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Rounded.ArrowUpward, null, tint = MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text("..") },
                        supportingContent = { Text(tr("Up to %1\$s", parentOf(path)), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
                Box(Modifier.size(8.dp))
            }
            val list = entries
            when {
                list == null -> item { ListLoading() }
                list.isEmpty() -> item {
                    Text(
                        if (unreadable) tr("Can't open this folder (no permission)") else tr("Empty folder"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(32.dp),
                    )
                }
                else -> itemsIndexed(list, key = { _, e -> e.path }) { i, e ->
                    val isSelected = e.path in selected
                    GroupedItem(
                        i, list.size,
                        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        FileRow(
                            e, isSelected,
                            onSelect = { selected = if (isSelected) selected - e.path else selected + e.path },
                            modifier = Modifier.combinedClickable(
                                onClick = {
                                    when {
                                        selecting -> selected = if (isSelected) selected - e.path else selected + e.path
                                        e.isDirectory -> open(e.path)
                                        else -> openFile(e)
                                    }
                                },
                                onLongClick = { selected = if (isSelected) selected - e.path else selected + e.path },
                            ),
                        )
                    }
                }
            }
            item { Box(Modifier.size(96.dp)) } // room above the floating bar
        }
    }

    busy?.let {
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Text(it)
                }
            },
        )
    }
    newKind?.let { kind ->
        NameDialog(kind.title, onDismiss = { newKind = null }) { name ->
            newKind = null
            work(tr("Creating...")) {
                val r: ShellResult = if (kind == NewKind.Folder) AppFiles.createFolder(path, name) else AppFiles.createFile(path, name)
                if (r.ok) null else tr("Couldn't create it: %1\$s", r.message)
            }
        }
    }
    if (confirmDelete) {
        val n = selected.size
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete $n ${if (n == 1) "item" else "items"}?") },
            text = { Text(tr("Folders are deleted with everything inside. This can't be undone.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val paths = selected.toList()
                    work(tr("Deleting...")) {
                        val r = AppFiles.delete(paths)
                        selected = emptySet()
                        if (r.ok) tr("Deleted") else tr("Couldn't delete everything: %1\$s", r.message)
                    }
                }) { Text(tr("Delete"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Cancel")) } },
        )
    }
    infoFor?.let { target -> InfoDialog(target, onDismiss = { infoFor = null }) }
}

private const val MAX_SUGGESTIONS = 6

/** What [typed] could be completed to: names that start with its last part, then names that contain it. */
private fun suggestionsFor(typed: String, entries: List<FileEntry>): List<FileEntry> {
    val part = typed.substringAfterLast('/')
    val (starts, others) = entries.partition { it.name.startsWith(part, ignoreCase = true) }
    return (starts + others.filter { it.name.contains(part, ignoreCase = true) }).take(MAX_SUGGESTIONS)
}

/**
 * The current folder as an editable path, with suggestions while typing. Picking a folder completes
 * the path so typing can go on; picking a file goes to it. Go (or the arrow) opens the typed path;
 * leaving the field without going puts the current path back.
 */
@Composable
private fun PathField(path: String, canOpen: (String) -> Boolean, modifier: Modifier = Modifier, onGo: (String) -> Unit) {
    val focus = LocalFocusManager.current
    var field by remember(path) { mutableStateOf(TextFieldValue(path, TextRange(path.length))) }
    val text = field.text
    var focused by remember { mutableStateOf(false) }
    // Opening another folder (tapping one, Home, back...) leaves the field.
    LaunchedEffect(path) { if (focused) focus.clearFocus() }
    fun go(typed: String = field.text) {
        focus.clearFocus()
        onGo(typed)
    }

    val typing = focused && text != path
    val parent = if (typing && text.startsWith("/")) text.substringBeforeLast('/').ifEmpty { "/" } else null
    val siblings by produceState(emptyList<FileEntry>(), parent) {
        value = emptyList()
        if (parent != null && canOpen(parent)) value = AppFiles.list(parent).orEmpty()
    }
    val suggestions = if (typing) remember(text, siblings) { suggestionsFor(text, siblings) } else emptyList()

    Column(modifier) {
        OutlinedTextField(
            value = field,
            onValueChange = { field = it },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged {
                    if (focused && !it.isFocused) field = TextFieldValue(path, TextRange(path.length))
                    focused = it.isFocused
                },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(20.dp)) },
            trailingIcon = {
                if (typing) {
                    IconButton(onClick = { go() }) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, tr("Go")) }
                }
            },
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Go,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
            ),
            keyboardActions = KeyboardActions(onGo = { go() }),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = Color.Transparent,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        )
        if (suggestions.isNotEmpty()) Surface(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(Modifier.padding(vertical = 6.dp)) {
                suggestions.forEach { e ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (e.isDirectory) field = (e.path + "/").let { TextFieldValue(it, TextRange(it.length)) }
                                else go(e.path)
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        EntryIcon(e)
                        Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

private val PACKAGE_NAME = Regex("[A-Za-z]\\w*(\\.[A-Za-z]\\w*)+")

/** Folder or file icon. A folder named after an installed app has that app's icon in its corner. */
@Composable
private fun EntryIcon(e: FileEntry) {
    Box {
        Icon(
            if (e.isDirectory) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
            contentDescription = null,
            tint = if (e.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (e.isDirectory && PACKAGE_NAME.matches(e.name)) rememberAppIcon(e.name, 16.dp)?.let {
            Image(it, contentDescription = null, modifier = Modifier.align(Alignment.BottomEnd).offset(5.dp, 4.dp).size(16.dp))
        }
    }
}

private fun copyText(context: Context, label: String, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
private fun FileRow(e: FileEntry, selected: Boolean, onSelect: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val modified = DateUtils.getRelativeTimeSpanString(e.modified, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
    ListItem(
        modifier = modifier,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            // Tapping the icon selects the item (same as a long press).
            IconButton(onClick = onSelect) {
                if (selected) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                else EntryIcon(e)
            }
        },
        headlineContent = { Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(if (e.isDirectory) tr("Folder · %1\$s", modified) else "${Formatter.formatShortFileSize(context, e.size)} · $modified")
        },
    )
}

@Composable
private fun NameDialog(title: String, onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val valid = runCatching { AppFiles.checkName(name) }.isSuccess
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                name, { name = it },
                label = { Text(tr("Name")) },
                singleLine = true,
                isError = name.isNotEmpty() && !valid,
            )
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onCreate(name.trim()) }) { Text(tr("Create")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@Composable
private fun InfoDialog(target: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val details by produceState<FileDetails?>(null, target) { value = AppFiles.details(target) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(target.substringAfterLast('/')) },
        text = {
            val d = details
            if (d == null) {
                CircularProgressIndicator()
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoLine(tr("Type"), d.type)
                    InfoLine(tr("Size"), Formatter.formatFileSize(context, d.size) + (d.fileCount?.let { " · $it files" } ?: ""))
                    InfoLine(tr("Path"), d.path, mono = true)
                    InfoLine(tr("Permissions"), d.permissions, mono = true)
                    InfoLine(tr("Owner"), d.owner, mono = true)
                    InfoLine(tr("Modified"), DateUtils.formatDateTime(context, d.modified, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close")) } },
        dismissButton = {
            TextButton(onClick = {
                copyText(context, tr("Path"), target)
                Toast.makeText(context, tr("Path copied"), Toast.LENGTH_SHORT).show()
            }) { Text(tr("Copy path")) }
        },
    )
}

@Composable
private fun InfoLine(label: String, value: String, mono: Boolean = false) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontFamily = if (mono) FontFamily.Monospace else null)
    }
}
