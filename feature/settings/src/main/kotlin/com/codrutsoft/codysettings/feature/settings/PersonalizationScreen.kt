package com.codrutsoft.codysettings.feature.settings

import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import com.codrutsoft.codysettings.core.ui.PageColumn
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.ui.loadFailed
import com.codrutsoft.codysettings.core.ui.loadingSkeleton
import com.codrutsoft.codysettings.core.ui.shellAdb

import com.codrutsoft.codysettings.core.logging.tr

import android.app.WallpaperManager
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/*
 * Material You colors: Settings.Secure theme_customization_overlay_packages (JSON), which SystemUI's theme
 * controller applies. Seen on Android 17: color_source "home_wallpaper" + color_index, theme_style "VIBRANT".
 * Preset colors use color_source "preset" + system_palette / accent_color (hex).
 */
private const val THEME_KEY = "theme_customization_overlay_packages"
private const val P = "android.theme.customization."

private val PRESETS = listOf(0xFF6750A4, 0xFF3E8BFF, 0xFF00897B, 0xFF43A047, 0xFFF9A825, 0xFFEF6C00, 0xFFD81B60, 0xFF8D6E63, 0xFF607D8B)
private val STYLES = listOf("TONAL_SPOT" to tr("Tonal spot (default)"), "VIBRANT" to tr("Vibrant"), "EXPRESSIVE" to tr("Expressive"), "SPRITZ" to tr("Spritz (soft)"),
    "RAINBOW" to tr("Rainbow"), "FRUIT_SALAD" to tr("Fruit salad"), "MONOCHROMATIC" to tr("Monochrome"), "NEUTRAL" to tr("Neutral"))

@Composable
internal fun PersonalizationScreen(onBack: () -> Unit, onOpenDisplay: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var theme by remember { mutableStateOf<JSONObject?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var fonts by remember { mutableStateOf<List<String>>(emptyList()) }
    var wallpaper by remember { mutableStateOf<ImageBitmap?>(null) }

    suspend fun read() {
        val r = ShizukuShell.run("settings get secure $THEME_KEY; cmd overlay list | grep -o 'com.android.theme.font.[A-Za-z0-9_.]*' || true")
        if (r.ok) {
            val lines = r.output.lines()
            theme = lines.firstOrNull()?.trim()?.takeIf { it.startsWith("{") }?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
            fonts = lines.drop(1).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        }
        loaded = true
    }
    LaunchedEffect(reloadKey()) {
        read()
        // The wallpaper is readable only with storage access; without it, no preview.
        wallpaper = withContext(Dispatchers.IO) {
            runCatching { WallpaperManager.getInstance(context).drawable?.toBitmap(360, 640)?.asImageBitmap() }.getOrNull()
        }
    }
    fun save(change: JSONObject.() -> Unit) {
        val t = JSONObject((theme ?: JSONObject()).toString()).apply(change).put("_applied_timestamp", System.currentTimeMillis())
        theme = t
        scope.launch {
            val r = ShizukuShell.run("settings put secure $THEME_KEY '${t.toString().replace("'", "")}'")
            if (!r.ok) Toast.makeText(context, tr("Couldn't change this setting"), Toast.LENGTH_LONG).show()
            read()
        }
    }
    val fromWallpaper = theme?.optString(P + "color_source")?.let { it.isEmpty() || it.contains("wallpaper") } ?: true
    val currentColor = theme?.optString(P + "system_palette")?.removePrefix("#")?.toLongOrNull(16)?.let { it or 0xFF000000 }

    ScreenScaffold(title = tr("Personalization"), onBack = onBack) { padding ->
        PageColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp)) {
            item {
                SectionHeader(tr("Wallpaper"))
                SettingsGroup {
                    wallpaper?.let { bmp ->
                        Image(
                            bmp, contentDescription = tr("Current wallpaper"), contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(200.dp).padding(12.dp).clip(RoundedCornerShape(20.dp)),
                        )
                    }
                    NavigationRow(
                        title = tr("Change wallpaper"), summary = tr("Home screen and lock screen"), icon = Icons.Rounded.Wallpaper,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                        onClick = {
                            runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                .onFailure { Toast.makeText(context, tr("This phone has no wallpaper picker"), Toast.LENGTH_SHORT).show() }
                        },
                    )
                }
            }
            // Colors and fonts came with Material You.
            val hasColors = Build.VERSION.SDK_INT >= 31
            if (hasColors && !loaded) loadingSkeleton(3, 3)
            if (hasColors && loaded && theme == null) loadFailed()
            if (hasColors) theme?.let { t ->
                item {
                    SectionHeader(tr("Colors"))
                    SettingsGroup {
                        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            item {
                                // Wallpaper colors: a split circle as the swatch.
                                Swatch(selected = fromWallpaper, colors = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)) {
                                    save { put(P + "color_source", "home_wallpaper"); remove(P + "system_palette"); remove(P + "accent_color") }
                                }
                            }
                            items(PRESETS.size) { i ->
                                val c = PRESETS[i]
                                Swatch(selected = !fromWallpaper && currentColor == c, colors = listOf(Color(c))) {
                                    val hex = String.format("%08X", c)
                                    save { put(P + "color_source", "preset"); put(P + "system_palette", hex); put(P + "accent_color", hex) }
                                }
                            }
                        }
                        ChoiceRow(
                            title = tr("Color style"),
                            options = STYLES,
                            selected = t.optString(P + "theme_style").ifEmpty { "TONAL_SPOT" },
                            icon = Icons.Rounded.Style,
                            summary = if (fromWallpaper) tr("Colors from your wallpaper") else tr("Your color"),
                            onSelect = { v -> save { put(P + "theme_style", v) } }, adb = shellAdb("settings get secure $THEME_KEY", "settings put secure $THEME_KEY '$t'"),
                        )
                    }
                }
                if (fonts.isNotEmpty()) item {
                    SectionHeader(tr("Font"))
                    SettingsGroup {
                        ChoiceRow(
                            title = tr("System font"),
                            options = listOf("" to tr("Default")) + fonts.map { it to it.removePrefix("com.android.theme.font.").replaceFirstChar { c -> c.uppercase() } },
                            selected = t.optString(P + "font"),
                            icon = Icons.Rounded.FontDownload,
                            onSelect = { v -> save { if (v.isEmpty()) remove(P + "font") else put(P + "font", v) } }, adb = shellAdb("settings get secure $THEME_KEY", "settings put secure $THEME_KEY '$t'"),
                        )
                    }
                }
            }
            item {
                SectionHeader(tr("More"))
                SettingsGroup {
                    NavigationRow(title = tr("Dark theme"), summary = tr("In Display"), icon = Icons.Rounded.DarkMode, onClick = onOpenDisplay)
                    NavigationRow(
                        title = tr("Android's wallpaper and style"), summary = tr("Themed icons, clock, app grid"), icon = Icons.Rounded.Palette,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                        onClick = { openSystemPage(context, listOf("android.settings.WALLPAPER_SETTINGS", Intent.ACTION_SET_WALLPAPER), "Wallpaper and style") },
                    )
                }
            }
        }
    }
}

@Composable
private fun Swatch(selected: Boolean, colors: List<Color>, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp).clip(CircleShape)
            .border(if (selected) 3.dp else 0.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
            .clickable(onClick = onClick).padding(5.dp).clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.fillMaxSize()) { colors.forEach { Box(Modifier.weight(1f).fillMaxSize().background(it)) } }
        if (selected) Icon(Icons.Rounded.Check, null, tint = Color.White)
    }
}
