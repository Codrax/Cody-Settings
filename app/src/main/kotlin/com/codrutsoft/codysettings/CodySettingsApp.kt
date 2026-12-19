package com.codrutsoft.codysettings

import com.codrutsoft.codysettings.core.logging.Tr
import com.codrutsoft.codysettings.feature.other.registerOtherDestinations
import com.codrutsoft.codysettings.feature.settings.registerSettingsDestinations
import android.app.Application
import android.os.Build
import com.codrutsoft.codysettings.core.apps.AppRepository
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.shizuku.ShizukuManager

class CodySettingsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        Tr.init(this)
        AppLog.i(
            "App",
            "Started on ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        )
        ShizukuManager.init(this)
        AppRepository.init(this)
        // Pages that can be favorited or turned into shortcuts.
        registerSettingsDestinations()
        registerOtherDestinations()
    }
}
