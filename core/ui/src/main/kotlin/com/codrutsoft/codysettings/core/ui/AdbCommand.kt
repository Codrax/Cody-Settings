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

/** The adb commands that read and change one setting, for the long-press menu. */
data class AdbCommand(val get: String, val set: String)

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
    DropdownMenuItem(text = { Text("Copy adb get command") }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, onClick = { copy(cmd.get) })
    DropdownMenuItem(text = { Text("Copy adb set command") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { copy(cmd.set) })
}
