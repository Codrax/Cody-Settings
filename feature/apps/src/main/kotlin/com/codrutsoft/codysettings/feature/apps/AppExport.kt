package com.codrutsoft.codysettings.feature.apps

import com.codrutsoft.codysettings.core.logging.tr

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import com.codrutsoft.codysettings.core.apps.AppRepository
import com.codrutsoft.codysettings.core.apps.AppStorage
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Copies an app's APK to [uri]. Installed APKs are readable by any app, so no Shizuku is needed.
 * Split apps are saved as one .apks zip (base.apk + splits), which SAI and similar installers accept.
 */
internal suspend fun exportApks(context: Context, storage: AppStorage?, uri: Uri, zip: Boolean) {
    val base = storage?.apkPath ?: return
    val ok = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)!!.use { out ->
                if (!zip) {
                    File(base).inputStream().use { it.copyTo(out) }
                } else {
                    ZipOutputStream(out).use { z ->
                        (listOf(base) + storage.splitApks).forEach { path ->
                            z.putNextEntry(ZipEntry(File(path).name))
                            File(path).inputStream().use { it.copyTo(z) }
                            z.closeEntry()
                        }
                    }
                }
            }
        }.onFailure { AppLog.e("Apps", "APK export failed", it) }.isSuccess
    }
    Toast.makeText(context, if (ok) tr("APK saved") else tr("Couldn't save the APK"), Toast.LENGTH_SHORT).show()
}

/** Grants Cody Settings usage access through Shizuku, or opens the settings page without it. */
internal fun grantUsageAccess(context: Context, scope: CoroutineScope) {
    if (ShizukuShell.isAvailable) {
        scope.launch {
            val r = ShizukuShell.run("cmd appops set ${context.packageName} GET_USAGE_STATS allow")
            if (r.ok) AppRepository.refresh()
            else context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
    } else {
        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }
}
