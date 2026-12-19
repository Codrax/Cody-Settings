package com.codrutsoft.codysettings.feature.files

import com.codrutsoft.codysettings.core.logging.tr

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.codrutsoft.codysettings.core.apps.AppFiles
import com.codrutsoft.codysettings.core.logging.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * A file opened in another app. Other apps can't reach most of these folders, so they get
 * a copy in our cache; when the user comes back and the copy changed, it's written over the original.
 */
internal class EditSession(val originalPath: String, val copy: File, private val hash: String) {
    fun changed(): Boolean = copy.exists() && sha256(copy) != hash
    fun discard() {
        copy.parentFile?.deleteRecursively()
    }
}

internal object FileEditor {
    private const val TAG = "Files"

    /** Copies the file to our cache and shows the "Open with" dialog for it. Fails with a reason. */
    suspend fun open(context: Context, path: String): Result<EditSession> = runCatching {
        val name = path.substringAfterLast('/')
        val dir = File(context.cacheDir, "edit/${System.nanoTime()}").apply { mkdirs() }
        val copy = File(dir, name)
        val r = withContext(Dispatchers.IO) { copy.outputStream().use { AppFiles.read(path, it) } }
        check(r.ok) { tr("Couldn't read the file: %1\$s", r.message) }
        val session = EditSession(path, copy, withContext(Dispatchers.IO) { sha256(copy) })

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", copy)
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        fun intent(action: String, type: String) = Intent(action).setDataAndType(uri, type).addFlags(flags).apply {
            clipData = ClipData.newRawUri(name, uri)
        }
        // "Open with": every app that can open this type. Unknown types (e.g. config files with
        // no extension) are offered as text, so they can be edited and saved back.
        val type = if (mime == "*/*") "text/plain" else mime
        val chooser = Intent.createChooser(intent(Intent.ACTION_VIEW, type), tr("Open %1\$s with", name)).addFlags(flags)
        context.startActivity(chooser)
        AppLog.i(TAG, "Opening $path ($mime)")
        session
    }.onFailure { AppLog.e(TAG, "Couldn't open $path for editing", it) }

    /** Writes the edited copy back over the original. */
    suspend fun saveBack(session: EditSession) = withContext(Dispatchers.IO) {
        session.copy.inputStream().use { AppFiles.write(session.originalPath, it) }
    }
}

private fun sha256(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}
