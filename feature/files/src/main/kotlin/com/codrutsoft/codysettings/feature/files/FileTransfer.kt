package com.codrutsoft.codysettings.feature.files

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.codrutsoft.codysettings.core.apps.AppFiles
import com.codrutsoft.codysettings.core.apps.FileEntry
import com.codrutsoft.codysettings.core.logging.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Moves files between shell-only folders and places the user picks with the system file picker. */
internal object FileTransfer {
    private const val TAG = "Files"

    /** Saves one file to a document the user just created. */
    suspend fun saveFile(context: Context, entry: FileEntry, target: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(target)!!.use { out -> AppFiles.read(entry.path, out).ok }
        }.onFailure { AppLog.e(TAG, "Save failed", it) }.getOrDefault(false)
    }

    /** Saves files and folders (with everything inside) into a folder the user picked. Returns how many files failed. */
    suspend fun saveInto(context: Context, entries: List<FileEntry>, tree: Uri): Int = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        var failed = 0

        fun create(parent: Uri, mime: String, name: String): Uri? =
            runCatching { DocumentsContract.createDocument(resolver, parent, mime, name) }.getOrNull()

        suspend fun copyFile(path: String, parent: Uri, name: String) {
            val doc = create(parent, "application/octet-stream", name)
            val ok = doc != null && runCatching {
                resolver.openOutputStream(doc)!!.use { AppFiles.read(path, it).ok }
            }.getOrDefault(false)
            if (!ok) failed++
        }

        for (e in entries) {
            if (!e.isDirectory) {
                copyFile(e.path, root, e.name)
                continue
            }
            val top = create(root, DocumentsContract.Document.MIME_TYPE_DIR, e.name) ?: run { failed++; continue }
            val dirs = HashMap<String, Uri>().apply { put("", top) }
            fun dirFor(rel: String): Uri? {
                dirs[rel]?.let { return it }
                val parent = dirFor(rel.substringBeforeLast('/', "")) ?: return null
                return create(parent, DocumentsContract.Document.MIME_TYPE_DIR, rel.substringAfterLast('/'))
                    ?.also { dirs[rel] = it }
            }
            for (rel in AppFiles.filesUnder(e.path)) {
                val parent = dirFor(rel.substringBeforeLast('/', "")) ?: run { failed++; null } ?: continue
                copyFile("${e.path}/$rel", parent, rel.substringAfterLast('/'))
            }
        }
        AppLog.i(TAG, "Saved ${entries.size} items, $failed failed")
        failed
    }

    /** Copies picked documents into [folder]; names that exist get " (1)", " (2)"... Returns how many failed. */
    suspend fun upload(context: Context, uris: List<Uri>, folder: String, existing: Set<String>): Int = withContext(Dispatchers.IO) {
        val taken = existing.toMutableSet()
        var failed = 0
        for (uri in uris) {
            val name = unique(displayName(context, uri) ?: "file", taken)
            taken += name
            val ok = runCatching {
                context.contentResolver.openInputStream(uri)!!.use { AppFiles.write("$folder/$name", it).ok }
            }.onFailure { AppLog.e(TAG, "Upload failed", it) }.getOrDefault(false)
            if (!ok) failed++
        }
        failed
    }

    private fun displayName(context: Context, uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }?.replace('/', '_')

    private fun unique(name: String, taken: Set<String>): String {
        if (name !in taken) return name
        val base = name.substringBeforeLast('.', name)
        val ext = if ('.' in name) "." + name.substringAfterLast('.') else ""
        var i = 1
        while ("$base ($i)$ext" in taken) i++
        return "$base ($i)$ext"
    }
}
