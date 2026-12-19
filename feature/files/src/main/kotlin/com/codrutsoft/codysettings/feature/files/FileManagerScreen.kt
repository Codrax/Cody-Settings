package com.codrutsoft.codysettings.feature.files

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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

private enum class NewKind(val title: String) { Folder("New folder"), File("New file") }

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
            val message = runCatching { block() }.getOrElse { it.message ?: "Failed" }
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
            work("Saving…") {
                val r = FileEditor.saveBack(session)
                session.discard()
                if (r.ok) "Saved ${session.originalPath.substringAfterLast('/')}" else "Couldn't save: ${r.message}"
            }
        } else {
            session.discard()
        }
    }

    val saveOne = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val entry = chosen.singleOrNull()
        if (uri != null && entry != null) work("Saving…") {
            if (FileTransfer.saveFile(context, entry, uri)) "Saved ${entry.name}" else "Couldn't save ${entry.name}"
        }
    }
    val saveMany = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        val items = chosen
        if (tree != null && items.isNotEmpty()) work("Saving…") {
            val failed = FileTransfer.saveInto(context, items, tree)
            selected = emptySet()
            if (failed == 0) "Saved" else "$failed files couldn't be saved"
        }
    }
    val upload = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) work("Uploading…") {
            val failed = FileTransfer.upload(context, uris, path, entries.orEmpty().map { it.name }.toSet())
            if (failed == 0) "Uploaded ${uris.size} ${if (uris.size == 1) "file" else "files"}" else "$failed couldn't be uploaded"
        }
    }

    // Opens a typed path: a folder directly, a file by opening its folder with it selected.
    fun goTo(typed: String) {
        val target = typed.trim().trimEnd('/').ifEmpty { "/" }
        if (target == path) return
        scope.launch {
            when {
                !target.startsWith("/") -> toast("Type a full path, starting with /")
                !inside(target) -> toast("Only folders inside $rootPath can be opened here")
                else -> when (AppFiles.kindOf(target)) {
                    AppFiles.Kind.Folder -> open(target)
                    AppFiles.Kind.File -> {
                        open(parentOf(target))
                        selected = setOf(target)
                    }
                    null -> toast("Not found, or not allowed")
                }
            }
        }
    }

    fun openFile(e: FileEntry) {
        scope.launch {
            busy = "Opening…"
            FileEditor.open(context, e.path)
                .onSuccess { editing = it }
                .onFailure { toast(it.message ?: "Couldn't open ${e.name}") }
            busy = null
        }
    }

    val barActions = if (selecting) listOf(
        BarAction("Copy", Icons.Rounded.FileCopy) {
            clip = Clip(selected.toList(), cut = false)
            selected = emptySet()
        },
        BarAction("Cut", Icons.Rounded.ContentCut) {
            clip = Clip(selected.toList(), cut = true)
            selected = emptySet()
        },
        BarAction("Save", Icons.Rounded.Save) {
            val one = chosen.singleOrNull()
            if (one != null && !one.isDirectory) saveOne.launch(one.name) else saveMany.launch(null)
        },
        BarAction("Delete", Icons.Rounded.Delete) { confirmDelete = true },
        BarAction("Info", Icons.Rounded.Info, enabled = selected.size == 1) { infoFor = selected.single() },
        BarAction("Select all", Icons.Rounded.SelectAll) { selected = entries.orEmpty().map { it.path }.toSet() },
        BarAction("Copy path", Icons.Rounded.ContentCopy, enabled = selected.size == 1) {
            copyText(context, "Path", selected.single())
            toast("Path copied")
        },
    ) else clip?.let { c ->
        val n = c.paths.size
        listOf(
            BarAction(if (c.cut) "Move here ($n)" else "Paste ($n)", Icons.Rounded.ContentPaste) {
                val target = path
                work(if (c.cut) "Moving…" else "Copying…") {
                    val (failed, error) = AppFiles.paste(c.paths, target, move = c.cut)
                    clip = null
                    when {
                        failed == 0 -> if (c.cut) "Moved" else "Copied"
                        else -> "$failed couldn't be ${if (c.cut) "moved" else "copied"}: $error"
                    }
                }
            },
            BarAction("Cancel", Icons.Rounded.Close) { clip = null },
        )
    } ?: listOf(
        BarAction("Upload", Icons.Rounded.Upload) { upload.launch(arrayOf("*/*")) },
        BarAction("New folder", Icons.Rounded.CreateNewFolder) { newKind = NewKind.Folder },
        BarAction("New file", Icons.AutoMirrored.Rounded.NoteAdd) { newKind = NewKind.File },
        BarAction("Info", Icons.Rounded.Info) { infoFor = path },
    )

    ScreenScaffold(
        title = when {
            selecting -> "${selected.size} selected"
            clip != null -> if (clip!!.cut) "Move to…" else "Paste to…"
            path == startPath -> title
            else -> path.substringAfterLast('/')
        },
        onBack = { if (selecting) selected = emptySet() else if (!goBack()) onBack() },
        modifier = modifier,
        compactTitle = true,
        actions = {
            if (homePath != null && path != homePath) {
                IconButton(onClick = { open(homePath) }) { Icon(Icons.Rounded.Home, "Home folder") }
            }
            IconButton(onClick = {
                copyText(context, "Path", path)
                toast("Path copied")
            }) { Icon(Icons.Rounded.ContentCopy, "Copy path") }
            IconButton(onClick = { reload++ }) { Icon(Icons.Rounded.Refresh, "Refresh") }
        },
        bottomBar = { FloatingActionBar(barActions) },
    ) { padding ->
        val focusManager = LocalFocusManager.current
        val listState = rememberLazyListState()
        // Scrolling the list leaves the path field too.
        LaunchedEffect(listState.isScrollInProgress) { if (listState.isScrollInProgress) focusManager.clearFocus() }
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = padding) {
            item {
                PathField(path, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { goTo(it) }
            }
            if (!atRoot && !selecting) item(key = "..") {
                GroupedItem(0, 1) {
                    ListItem(
                        modifier = Modifier.clickable { open(parentOf(path)) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Rounded.ArrowUpward, null, tint = MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text("..") },
                        supportingContent = { Text("Up to ${parentOf(path)}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
                Box(Modifier.size(8.dp))
            }
            val list = entries
            when {
                list == null -> item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                list.isEmpty() -> item {
                    Text(
                        if (unreadable) "Can't open this folder (no permission)" else "Empty folder",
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
            work("Creating…") {
                val r: ShellResult = if (kind == NewKind.Folder) AppFiles.createFolder(path, name) else AppFiles.createFile(path, name)
                if (r.ok) null else "Couldn't create it: ${r.message}"
            }
        }
    }
    if (confirmDelete) {
        val n = selected.size
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete $n ${if (n == 1) "item" else "items"}?") },
            text = { Text("Folders are deleted with everything inside. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val paths = selected.toList()
                    work("Deleting…") {
                        val r = AppFiles.delete(paths)
                        selected = emptySet()
                        if (r.ok) "Deleted" else "Couldn't delete everything: ${r.message}"
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    infoFor?.let { target -> InfoDialog(target, onDismiss = { infoFor = null }) }
}

/**
 * The current folder as an editable path. Type another and press Go (or the arrow) to open it;
 * leaving the field without going puts the current path back.
 */
@Composable
private fun PathField(path: String, modifier: Modifier = Modifier, onGo: (String) -> Unit) {
    val focus = LocalFocusManager.current
    var text by remember(path) { mutableStateOf(path) }
    var focused by remember { mutableStateOf(false) }
    // Opening another folder (tapping one, Home, back…) leaves the field.
    LaunchedEffect(path) { if (focused) focus.clearFocus() }
    fun go() {
        val typed = text // read first: losing focus puts the current path back
        focus.clearFocus()
        onGo(typed)
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged {
                if (focused && !it.isFocused) text = path
                focused = it.isFocused
            },
        singleLine = true,
        shape = RoundedCornerShape(20.dp),
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(20.dp)) },
        trailingIcon = {
            if (focused && text != path) {
                IconButton(onClick = ::go) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Go") }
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
            Icon(
                when {
                    selected -> Icons.Rounded.CheckCircle
                    e.isDirectory -> Icons.Rounded.Folder
                    else -> Icons.AutoMirrored.Rounded.InsertDriveFile
                },
                contentDescription = null,
                tint = if (selected || e.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            }
        },
        headlineContent = { Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(if (e.isDirectory) "Folder · $modified" else "${Formatter.formatShortFileSize(context, e.size)} · $modified")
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
                label = { Text("Name") },
                singleLine = true,
                isError = name.isNotEmpty() && !valid,
            )
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onCreate(name.trim()) }) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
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
                    InfoLine("Type", d.type)
                    InfoLine("Size", Formatter.formatFileSize(context, d.size) + (d.fileCount?.let { " · $it files" } ?: ""))
                    InfoLine("Path", d.path, mono = true)
                    InfoLine("Permissions", d.permissions, mono = true)
                    InfoLine("Owner", d.owner, mono = true)
                    InfoLine("Modified", DateUtils.formatDateTime(context, d.modified, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = {
            TextButton(onClick = {
                copyText(context, "Path", target)
                Toast.makeText(context, "Path copied", Toast.LENGTH_SHORT).show()
            }) { Text("Copy path") }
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
