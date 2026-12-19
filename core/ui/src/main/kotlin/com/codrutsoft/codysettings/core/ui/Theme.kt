package com.codrutsoft.codysettings.core.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.codrutsoft.codysettings.core.preferences.AppSettings
import com.codrutsoft.codysettings.core.preferences.ThemeMode

/** True when [settings] resolve to a dark theme right now. */
@Composable
fun AppSettings.isDark(): Boolean = when (themeMode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

/** The app's own settings, available to any composable inside [CodySettingsTheme]. */
val LocalAppSettings = staticCompositionLocalOf { AppSettings() }

/** Whether this device supports Material You wallpaper colors (Android 12+). */
val supportsDynamicColor: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun CodySettingsTheme(
    settings: AppSettings = AppSettings(),
    content: @Composable () -> Unit,
) {
    val dark = settings.isDark()
    val context = LocalContext.current
    var colors = when {
        settings.dynamicColor && supportsDynamicColor ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    if (dark && settings.pureBlack) {
        colors = colors.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0A0A0A),
            surfaceContainer = Color(0xFF111111),
        )
    }
    CompositionLocalProvider(LocalAppSettings provides settings) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}
