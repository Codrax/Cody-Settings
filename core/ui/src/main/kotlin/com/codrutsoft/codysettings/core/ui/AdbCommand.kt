package com.codrutsoft.codysettings.core.ui

import com.codrutsoft.codysettings.core.logging.tr

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** The adb commands that read and change one setting, for the long-press menu; [get] is null when there's no simple way to read it. */
data class AdbCommand(val get: String?, val set: String)

/** "adb shell <cmd>", quoted for a PC shell when it holds more than words. */
fun adbShell(cmd: String): String =
    if (cmd.all { it.isLetterOrDigit() || it in " ._-:/,=+@" }) "adb shell $cmd" else "adb shell \"" + cmd.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("`", "\\`") + "\""

/** Shell commands run through adb ([get] null when there's no simple read). */
fun shellAdb(get: String?, set: String): AdbCommand = AdbCommand(get?.let(::adbShell), adbShell(set))

/** The shell part that runs Cody Settings' helper [main] (installed app's APK, found with pm path) with [args]. */
fun helperShell(main: String, args: String): String =
    "CLASSPATH=$(pm path com.codrutsoft.codysettings | head -1 | cut -d: -f2) app_process /system/bin $main $args"

/** One of Cody Settings' shell helpers, run through adb; [before] runs first (e.g. granting the shell access). */
fun helperAdb(main: Class<*>, get: String?, set: String, before: String = ""): AdbCommand {
    val pre = if (before.isEmpty()) "" else "$before; "
    return AdbCommand(get?.let { adbShell(pre + helperShell(main.name, it)) }, adbShell(pre + helperShell(main.name, set)))
}

/** A system property (setprop / getprop). */
fun propAdb(name: String, value: String?): AdbCommand =
    AdbCommand("adb shell getprop $name", "adb shell setprop $name ${value?.takeIf { it.isNotEmpty() } ?: "<value>"}")

/** A key of Android's settings tables; [value] is what "set" writes (the current one when known). */
fun settingsAdb(table: String, key: String, value: String?): AdbCommand = AdbCommand(
    get = "adb shell settings get $table $key",
    set = "adb shell settings put $table $key ${value?.takeIf { it.isNotEmpty() && it != "null" }?.let { if (' ' in it) "'$it'" else it } ?: "<value>"}",
)

/** Whether long-press shows the adb commands (a switch in the app's settings, off by default). */
@Composable
fun adbCommandsOn(): Boolean = LocalAppSettings.current.adbCommands

/** "Copy get command" and "Copy set command" items, for any long-press menu. */
@Composable
fun AdbMenuItems(cmd: AdbCommand, close: () -> Unit) {
    val context = LocalContext.current
    fun copy(text: String) {
        close()
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("adb", text))
        Toast.makeText(context, tr("Copied: %1\$s", text), Toast.LENGTH_SHORT).show()
    }
    cmd.get?.let { get -> DropdownMenuItem(text = { Text(tr("Copy adb get command")) }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, onClick = { copy(get) }) }
    DropdownMenuItem(text = { Text(tr("Copy adb set command")) }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { copy(cmd.set) })
}
