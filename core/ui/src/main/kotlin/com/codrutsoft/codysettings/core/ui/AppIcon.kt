package com.codrutsoft.codysettings.core.ui

import android.content.pm.PackageManager
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val iconCache = LruCache<String, ImageBitmap>(400)

private val grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** The icon of [packageName], loaded off the main thread and cached; null while loading or when there's no such app. */
@Composable
fun rememberAppIcon(packageName: String, size: Dp): ImageBitmap? {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val cacheKey = "$packageName@$px"
    return key(cacheKey) {
        val bitmap by produceState(iconCache.get(cacheKey)) {
            if (value == null) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val pm = context.packageManager
                        pm.getApplicationInfo(packageName, PackageManager.MATCH_UNINSTALLED_PACKAGES)
                            .loadIcon(pm)
                            .toBitmap(px, px)
                            .asImageBitmap()
                    }.getOrNull()
                }?.also { iconCache.put(cacheKey, it) }
            }
        }
        bitmap
    }
}

/** An app's icon. Greyed out when [dimmed]. */
@Composable
fun AppIcon(packageName: String, size: Dp, modifier: Modifier = Modifier, dimmed: Boolean = false) {
    val image = rememberAppIcon(packageName, size)
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = null,
            modifier = modifier.size(size),
            colorFilter = if (dimmed) grayscale else null,
            alpha = if (dimmed) 0.6f else 1f,
        )
    } else {
        Box(
            modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
    }
}
