package com.codrutsoft.codysettings.core.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.automirrored.rounded.AddToHomeScreen
import com.codrutsoft.codysettings.core.logging.tr

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.drawable.toBitmap
import com.codrutsoft.codysettings.core.preferences.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Wraps a row that opens [destination]; [content] gets a function to call on long press, which
 * shows a menu with Favorite / Unfavorite and Create shortcut.
 */
@Composable
fun DestinationMenuBox(destination: Destination, content: @Composable (openMenu: () -> Unit) -> Unit) {
    val context = LocalContext.current
    val favorite = destination.route in LocalAppSettings.current.favorites
    var menu by remember { mutableStateOf(false) }
    var shortcut by remember { mutableStateOf(false) }
    Box {
        content { menu = true }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(if (favorite) tr("Unfavorite") else tr("Favorite")) },
                leadingIcon = { Icon(if (favorite) Icons.Rounded.StarOutline else Icons.Rounded.Star, null) },
                onClick = {
                    menu = false
                    AppPreferences.get(context).setFavorite(destination.route, !favorite)
                },
            )
            DropdownMenuItem(
                text = { Text(tr("Create shortcut")) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.AddToHomeScreen, null) },
                onClick = {
                    menu = false
                    shortcut = true
                },
            )
        }
    }
    if (shortcut) PageShortcutDialog(destination, onDismiss = { shortcut = false })
}

/** Create shortcut for one of the app's own pages: the page's icon or the app's, or any image. */
@Composable
fun PageShortcutDialog(destination: Destination, onDismiss: () -> Unit) {
    val painter = rememberVectorPainter(destination.icon)
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    ShortcutDialog(
        defaultName = destination.title,
        icons = listOf(
            ShortcutIcon(tr("Page icon")) { c ->
                withContext(Dispatchers.Main) { renderRoundIcon(c, painter, destination.color, density, direction) }
            },
            ShortcutIcon(tr("App icon")) { c ->
                c.packageManager.getApplicationIcon(c.packageName).toBitmap(shortcutIconSize(c), shortcutIconSize(c))
            },
        ),
        targets = listOf(ShortcutTarget(destination.title) { routeIntent(it, destination.route) }),
        idPrefix = "page:${destination.route}",
        onDismiss = onDismiss,
    )
}

/**
 * Opens this app at [route] (a page of one of the tabs). If the app is already open, that screen
 * is brought forward and opens the page (clearing the task instead would race the old screen).
 */
fun routeIntent(context: Context, route: String): Intent =
    (context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent())
        .setPackage(context.packageName)
        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra(EXTRA_ROUTE, route)

/** A white icon on a colored circle, like the rows in the app. */
private fun renderRoundIcon(context: Context, painter: Painter, color: Color, density: Density, direction: LayoutDirection): Bitmap {
    val px = shortcutIconSize(context)
    val image = ImageBitmap(px, px)
    CanvasDrawScope().draw(density, direction, Canvas(image), Size(px.toFloat(), px.toFloat())) {
        drawCircle(color)
        val s = px * 0.5f
        translate((px - s) / 2f, (px - s) / 2f) {
            with(painter) { draw(Size(s, s), colorFilter = ColorFilter.tint(Color.White)) }
        }
    }
    return image.asAndroidBitmap()
}
