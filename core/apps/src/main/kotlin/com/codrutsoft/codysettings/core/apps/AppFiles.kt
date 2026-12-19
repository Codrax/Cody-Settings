package com.codrutsoft.codysettings.core.apps

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.shizuku.ShellResult
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import java.io.InputStream
import java.io.OutputStream

data class AppFolder(val label: String, val path: String)

data class FileEntry(val name: String, val path: String, val isDirectory: Boolean, val size: Long, val modified: Long)

/** Details for the Info popup. [size] is the total for folders. */
data class FileDetails(
    val path: String,
    val type: String,
    val size: Long,
    val permissions: String,
    val owner: String,
    val modified: Long,
    val fileCount: Int?,
)

/** File access through Shizuku (or root): an app's Android/data, obb and media folders, or the whole file system. */
object AppFiles {
    /** The app's folders that exist right now. Its private /data/data folder needs root, so it isn't offered. */
    suspend fun foldersOf(pkg: String): List<AppFolder> {
        if (!ShizukuShell.isAvailable) return emptyList()
        val p = Shell.safe(pkg)
        val base = "/storage/emulated/${Shell.userId}/Android"
        val candidates = listOf(
            AppFolder("Android/data", "$base/data/$p"),
            AppFolder("Android/obb", "$base/obb/$p"),
            AppFolder("Android/media", "$base/media/$p"),
        )
        val script = candidates.joinToString("; ") { "[ -d ${Shell.quote(it.path)} ] && echo ${Shell.quote(it.path)}" } + "; true"
        val existing = ShizukuShell.run(script).output.lines().map { it.trim() }.toSet()
        return candidates.filter { it.path in existing }
    }

    /** Folder contents, folders first; null if it can't be read. */
    suspend fun list(path: String): List<FileEntry>? {
        val q = Shell.quote(path)
        // -L follows links, so links to folders (e.g. /sdcard, /etc) open like folders; broken links are left out.
        // Listing from inside the folder also works when the folder itself is a link (find won't follow it).
        val r = ShizukuShell.run("cd $q && find . -mindepth 1 -maxdepth 1 -exec stat -L -c '%F|%s|%Y|%n' {} +")
        if (!r.ok && r.output.isBlank()) return null
        return r.output.lines().filter { it.isNotBlank() }.mapNotNull { line ->
            val parts = line.split('|', limit = 4)
            if (parts.size < 4) return@mapNotNull null
            val name = parts[3].removePrefix("./")
            val full = if (path == "/") "/$name" else "${path.trimEnd('/')}/$name"
            FileEntry(
                name = name,
                path = full,
                isDirectory = parts[0] == "directory",
                size = parts[1].toLongOrNull() ?: 0,
                modified = (parts[2].toLongOrNull() ?: 0) * 1000,
            )
        }.sortedWith(compareByDescending<FileEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    suspend fun details(path: String): FileDetails? {
        val q = Shell.quote(path)
        // du -sk works on toybox and busybox; for a single file stat's byte size is exact.
        val r = ShizukuShell.run(
            "stat -c '%F|%s|%A|%U:%G|%Y' $q; [ -d $q ] && { du -sk $q | cut -f1; find $q -type f | wc -l; }; true",
        )
        val lines = r.output.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val parts = lines.firstOrNull()?.split('|') ?: return null
        if (parts.size < 5) return null
        val isDir = parts[0] == "directory"
        return FileDetails(
            path = path,
            type = parts[0].replaceFirstChar { it.uppercase() },
            size = if (isDir) (lines.getOrNull(1)?.toLongOrNull() ?: 0) * 1024 else parts[1].toLongOrNull() ?: 0,
            permissions = parts[2],
            owner = parts[3],
            modified = (parts[4].toLongOrNull() ?: 0) * 1000,
            fileCount = if (isDir) lines.getOrNull(2)?.toIntOrNull() else null,
        )
    }

    /** Creates a folder; fails if something with that name exists. */
    suspend fun createFolder(parent: String, name: String): ShellResult {
        val q = Shell.quote("$parent/${checkName(name)}")
        return ShizukuShell.run("[ -e $q ] && { echo 'Already exists' >&2; exit 1; }; mkdir $q")
    }

    /** Creates an empty file; fails if something with that name exists. */
    suspend fun createFile(parent: String, name: String): ShellResult {
        val q = Shell.quote("$parent/${checkName(name)}")
        return ShizukuShell.run("[ -e $q ] && { echo 'Already exists' >&2; exit 1; }; : > $q")
    }

    suspend fun delete(paths: List<String>): ShellResult =
        ShizukuShell.run("rm -rf -- " + paths.joinToString(" ") { Shell.quote(it) })

    /** Copies the file at [path] to [out]. */
    suspend fun read(path: String, out: OutputStream): ShellResult =
        ShizukuShell.stream("cat -- ${Shell.quote(path)}", stdout = out)

    /** Writes [input] to the file at [path], replacing it. */
    suspend fun write(path: String, input: InputStream): ShellResult =
        ShizukuShell.stream("cat > ${Shell.quote(path)}", stdin = input)

    /** Every file under [dir], as paths relative to it (for saving whole folders). */
    suspend fun filesUnder(dir: String): List<String> {
        val r = ShizukuShell.run("cd ${Shell.quote(dir)} && find . -type f")
        return r.output.lines().map { it.trim().removePrefix("./") }.filter { it.isNotEmpty() }
    }

    enum class Kind { Folder, File }

    /** Whether [path] is a folder or a file; null if it doesn't exist or can't be reached. */
    suspend fun kindOf(path: String): Kind? {
        val q = Shell.quote(path)
        return when (ShizukuShell.run("if [ -d $q ]; then echo d; elif [ -e $q ]; then echo f; fi").output.trim()) {
            "d" -> Kind.Folder
            "f" -> Kind.File
            else -> null
        }
    }

    /**
     * Copies (or with [move], moves) [sources] into the folder [dest]. A name already used there
     * gets a number ("photo (2).jpg") instead of being overwritten. Moving into the folder an item
     * is already in does nothing. Returns how many items failed, and the last error.
     */
    suspend fun paste(sources: List<String>, dest: String, move: Boolean): Pair<Int, String?> {
        val taken = list(dest).orEmpty().map { it.name }.toMutableSet()
        var failed = 0
        var lastError: String? = null
        for (src in sources) {
            val name = src.trimEnd('/').substringAfterLast('/')
            val parent = src.trimEnd('/').substringBeforeLast('/').ifEmpty { "/" }
            if (move && parent == dest) continue
            if (dest == src || dest.startsWith("$src/")) {
                failed++
                lastError = tr("Can't put %1\$s inside itself", name)
                continue
            }
            val target = uniqueName(name, taken).also { taken += it }
            val to = Shell.quote(if (dest == "/") "/$target" else "$dest/$target")
            val r = ShizukuShell.run(if (move) "mv -- ${Shell.quote(src)} $to" else "cp -a -- ${Shell.quote(src)} $to")
            if (!r.ok) {
                failed++
                lastError = r.message
            }
        }
        return failed to lastError
    }

    private fun uniqueName(name: String, taken: Set<String>): String {
        if (name !in taken) return name
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        val base = name.substring(0, dot)
        val ext = name.substring(dot)
        return generateSequence(2) { it + 1 }.map { "$base ($it)$ext" }.first { it !in taken }
    }

    /** File names can't be empty, ".", ".." or contain a slash. */
    fun checkName(name: String): String {
        val n = name.trim()
        require(n.isNotEmpty() && n != "." && n != ".." && '/' !in n && '\u0000' !in n) { tr("Invalid name") }
        return n
    }
}
