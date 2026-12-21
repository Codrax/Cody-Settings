package com.codrutsoft.codysettings.core.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.logging.tr

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.Icon
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.logging.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One icon choice in [ShortcutDialog]; [load] makes the bitmap (off the main thread). */
class ShortcutIcon(val label: String, val load: suspend (Context) -> Bitmap?)

/** One choice of what the shortcut opens, when there's more than one. */
class ShortcutTarget(val label: String, val intent: (Context) -> Intent)

/**
 * Pins a home screen shortcut: name, icon (one of [icons], or any image), and with more than one
 * [targets], what it opens. Used for activities, apps and the app's own pages.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShortcutDialog(
    defaultName: String,
    icons: List<ShortcutIcon>,
    targets: List<ShortcutTarget>,
    idPrefix: String,
    onDismiss: () -> Unit,
    note: String? = null,
) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(defaultName) }
    var iconIndex by rememberSaveable { mutableStateOf(0) }
    var imageUri by rememberSaveable { mutableStateOf<String?>(null) }
    var targetIndex by rememberSaveable { mutableStateOf(0) }
    val customIndex = icons.size
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            imageUri = uri.toString()
            iconIndex = customIndex
        }
    }
    val icon by produceState<Bitmap?>(null, iconIndex, imageUri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (iconIndex == customIndex) imageUri?.let { loadImage(context, Uri.parse(it)) } else icons[iconIndex].load(context)
            }.onFailure { AppLog.w("Shortcuts", "Icon load failed: ${it.message}") }.getOrNull()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Create shortcut")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    icon?.let { Image(it.asImageBitmap(), contentDescription = null, Modifier.size(56.dp).clip(CircleShape)) }
                    OutlinedTextField(name, { name = it }, label = { Text(tr("Name")) }, singleLine = true)
                }
                if (targets.size > 1) {
                    Text(tr("Opens"), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        targets.forEachIndexed { i, t ->
                            FilterChip(selected = targetIndex == i, onClick = { targetIndex = i }, label = { Text(t.label) })
                        }
                    }
                }
                Text(tr("Icon"), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    icons.forEachIndexed { i, s ->
                        FilterChip(selected = iconIndex == i, onClick = { iconIndex = i }, label = { Text(s.label) })
                    }
                    FilterChip(
                        selected = iconIndex == customIndex,
                        onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        label = { Text(tr("Image...")) },
                    )
                }
                note?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && icon != null, onClick = {
                pinShortcut(context, "$idPrefix:${System.currentTimeMillis()}", name.trim(), icon!!, targets[targetIndex].intent(context))
                onDismiss()
            }) { Text(tr("Add")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

/** Shortcut icon size: the launcher scales it down as needed. */
fun shortcutIconSize(context: Context) = (108 * context.resources.displayMetrics.density).toInt().coerceAtMost(324)

private fun loadImage(context: Context, uri: Uri): Bitmap {
    val size = shortcutIconSize(context)
    val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val scale = size.toFloat() / minOf(info.size.width, info.size.height)
        if (scale < 1f) d.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
    }
    // Center-crop to a square.
    val side = minOf(bmp.width, bmp.height)
    return Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
}

private fun pinShortcut(context: Context, id: String, name: String, icon: Bitmap, intent: Intent) {
    val sm = context.getSystemService(ShortcutManager::class.java)
    if (sm == null || !sm.isRequestPinShortcutSupported) {
        Toast.makeText(context, tr("Your launcher doesn't support adding shortcuts"), Toast.LENGTH_LONG).show()
        return
    }
    val info = ShortcutInfo.Builder(context, id)
        .setShortLabel(name)
        .setLongLabel(name)
        .setIcon(Icon.createWithBitmap(icon))
        // A target that set its own flags keeps them; others start fresh in their own task.
        .setIntent(if (intent.flags != 0) intent else intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        .build()
    val ok = runCatching { sm.requestPinShortcut(info, null) }.getOrDefault(false)
    AppLog.i("Shortcuts", "Pin shortcut $id: $ok")
    if (!ok) Toast.makeText(context, tr("Couldn't add the shortcut"), Toast.LENGTH_SHORT).show()
}
