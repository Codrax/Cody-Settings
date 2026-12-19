package com.codrutsoft.codysettings.core.shizuku



import com.codrutsoft.codysettings.core.logging.AppLog
import kotlinx.coroutines.Dispatchers
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/** Output of one shell command run through Shizuku (or root). */
data class ShellResult(val exitCode: Int, val output: String, val error: String) {
    val ok: Boolean get() = exitCode == 0
    /** The most useful single line to show the user. */
    val message: String get() = (error.ifBlank { output }).trim().lines().lastOrNull { it.isNotBlank() } ?: "exit $exitCode"
}

/**
 * Runs shell commands with ADB (or root) rights through Shizuku, or through `su`
 * when the user turned on "Use root" and Shizuku isn't connected.
 * Shizuku 13 made its newProcess() private; it still works and is reached by reflection
 * (kept in release builds by consumer-rules.pro). A Shizuku UserService can replace this later.
 */
object ShizukuShell {
    private const val TAG = "Shell"

    private val newProcess by lazy {
        Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        ).apply { isAccessible = true }
    }

    val isAvailable: Boolean get() = ShizukuManager.state.value is ShizukuState.Granted

    /** True when commands run as root via `su` rather than through Shizuku. */
    val usesSu: Boolean get() = (ShizukuManager.state.value as? ShizukuState.Granted)?.viaSu == true

    private fun unavailable(command: String): ShellResult {
        AppLog.w(TAG, "No shell (Shizuku not connected, root not in use): $command")
        return ShellResult(-1, "", "No shell access")
    }

    private fun start(command: String): Process =
        if (usesSu) ProcessBuilder("su", "-c", command).start()
        else newProcess.invoke(null, arrayOf("sh", "-c", command), null, null) as Process

    suspend fun run(command: String): ShellResult = withContext(Dispatchers.IO) {
        if (!isAvailable) return@withContext unavailable(command)
        AppLog.i(TAG, "$ $command")
        val result = runCatching {
            val process = start(command)
            coroutineScope {
                val out = async { process.inputStream.bufferedReader().use { it.readText() } }
                val err = async { process.errorStream.bufferedReader().use { it.readText() } }
                val code = process.waitFor()
                ShellResult(code, out.await(), err.await())
            }
        }.getOrElse {
            AppLog.e(TAG, "Couldn't run command", it)
            ShellResult(-1, "", it.cause?.message ?: it.message ?: it.javaClass.simpleName)
        }
        if (result.ok) AppLog.d(TAG, "→ ${result.message}") else AppLog.w(TAG, "→ failed (${result.exitCode}): ${result.message}")
        result
    }

    /**
     * Runs [command] with raw byte streams: [stdin] is copied into the command's input,
     * its output is copied to [stdout]. Used to move file contents (binary-safe) in and out of
     * folders only the shell can reach, e.g. `cat -- file` or `cat > file`.
     */
    suspend fun stream(command: String, stdin: InputStream? = null, stdout: OutputStream? = null): ShellResult =
        withContext(Dispatchers.IO) {
            if (!isAvailable) return@withContext unavailable(command)
            AppLog.i(TAG, "$ $command (streaming)")
            runCatching {
                val process = start(command)
                coroutineScope {
                    val err = async { process.errorStream.bufferedReader().use { it.readText() } }
                    val writer = async {
                        process.outputStream.use { pin -> stdin?.copyTo(pin) }
                    }
                    val reader = async {
                        process.inputStream.use { pout -> if (stdout != null) pout.copyTo(stdout) else pout.readBytes() }
                    }
                    writer.await()
                    reader.await()
                    val code = process.waitFor()
                    ShellResult(code, "", err.await())
                }
            }.getOrElse {
                AppLog.e(TAG, "Streaming command failed", it)
                ShellResult(-1, "", it.cause?.message ?: it.message ?: it.javaClass.simpleName)
            }.also { if (!it.ok) AppLog.w(TAG, "→ failed (${it.exitCode}): ${it.message}") }
        }
}
