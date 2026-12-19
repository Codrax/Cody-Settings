package com.codrutsoft.codysettings

import com.codrutsoft.codysettings.core.ui.NavRequest
import com.codrutsoft.codysettings.core.ui.EXTRA_ROUTE
import com.codrutsoft.codysettings.core.ui.AppNavigator
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.apps.AppRepository
import com.codrutsoft.codysettings.core.preferences.AppPreferences
import com.codrutsoft.codysettings.core.shizuku.ShizukuManager
import com.codrutsoft.codysettings.core.ui.CodySettingsTheme
import com.codrutsoft.codysettings.core.ui.isDark

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Texts are read once in many places: when the app's language changed, start over in the new one.
        val started = com.codrutsoft.codysettings.core.logging.Tr.startLocale
        val now = resources.configuration.locales[0]
        if (started != null && started != now && !intent.hasExtra(RESTARTED)) {
            startActivity(android.content.Intent.makeRestartActivityTask(componentName).putExtra(RESTARTED, true))
            Runtime.getRuntime().exit(0)
            return
        }
        com.codrutsoft.codysettings.core.logging.Tr.update(resources)
        val prefs = AppPreferences.get(this)
        if (savedInstanceState == null) openRoute(intent)
        setContent {
            val settings by prefs.settings.collectAsState()
            val dark = settings.isDark()

            // Status/nav bar icons follow the app's theme, not just the system's.
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }

            CodySettingsTheme(settings) {
                Crossfade(settings.setupDone, label = "setup") { done ->
                    if (done) MainScaffold() else SetupScreen(onFinish = { prefs.setSetupDone(true) })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openRoute(intent)
    }

    /** A shortcut to one of the app's pages carries its route. */
    private fun openRoute(intent: Intent?) {
        val route = intent?.getStringExtra(EXTRA_ROUTE) ?: return
        intent.removeExtra(EXTRA_ROUTE)
        AppNavigator.go(NavRequest.Open(route))
    }

    override fun onResume() {
        super.onResume()
        // Shizuku may have been started or stopped while we were away.
        ShizukuManager.refresh()
        // Apps may have been uninstalled or changed, or usage access granted.
        AppRepository.refreshIfLoaded()
    }

    private companion object {
        /** Set on the restart after a language change, so it can never loop. */
        const val RESTARTED = "com.codrutsoft.codysettings.LANGUAGE_RESTART"
    }
}
