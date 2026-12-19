package com.codrutsoft.codysettings.core.apps

import com.codrutsoft.codysettings.core.logging.tr

import android.os.Build
import android.os.Process
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell

/** Things you can do to an app through Shizuku. */
enum class AppAction(val label: String, val pastTense: String, val needsConfirm: Boolean) {
    Uninstall(tr("Uninstall"), tr("Uninstalled"), true),
    /** Re-install an app that was uninstalled for this user (system apps keep their APK). */
    Install(tr("Install"), tr("Installed"), false),
    Archive(tr("Archive"), tr("Archived"), true),
    ForceStop(tr("Force stop"), tr("Stopped"), false),
    Disable(tr("Disable"), tr("Disabled"), true),
    Enable(tr("Enable"), tr("Enabled"), false),
    UninstallUpdates(tr("Uninstall updates"), tr("Removed updates of"), true);

    /** Whether this action makes sense for [app]. */
    fun appliesTo(app: AppEntry): Boolean = when (this) {
        Uninstall -> !app.isUninstalled
        Install -> app.isUninstalled
        Archive -> Build.VERSION.SDK_INT >= 35 && !app.isSystem && !app.isUninstalled
        ForceStop -> !app.isUninstalled
        Disable -> app.isEnabled && !app.isUninstalled
        Enable -> !app.isEnabled && !app.isUninstalled
        UninstallUpdates -> app.isUpdatedSystem && !app.isUninstalled
    }
}

data class ActionResult(val app: AppEntry, val ok: Boolean, val message: String)

object AppActions {
    private const val TAG = "Actions"

    /** Package names are only letters, digits, dots and underscores; anything else never reaches the shell. */
    private val SAFE_PACKAGE = Regex("^[A-Za-z0-9_.]+$")

    private val userId: Int get() = Process.myUid() / 100_000

    /** The shell command for [action] on [app]. */
    fun commandFor(action: AppAction, app: AppEntry, systemRemover: String? = null): String {
        val pkg = app.packageName
        require(SAFE_PACKAGE.matches(pkg)) { "Unexpected package name: $pkg" }
        val u = userId
        return when (action) {
            // System apps: remove for this user only, so they can be restored with Install.
            // With "Allow removing system apps" on: the Canta way (PkgMain), which newer Android still allows.
            AppAction.Uninstall -> when {
                app.isSystem && systemRemover != null -> "$systemRemover uninstall $pkg $u"
                app.isSystem -> "pm uninstall --user $u $pkg"
                else -> "pm uninstall $pkg"
            }
            AppAction.Install -> "cmd package install-existing --user $u $pkg"
            AppAction.Archive -> "pm archive --user $u $pkg"
            AppAction.ForceStop -> "am force-stop --user $u $pkg"
            AppAction.Disable -> "pm disable-user --user $u $pkg"
            AppAction.Enable -> "pm enable --user $u $pkg"
            AppAction.UninstallUpdates -> "pm uninstall-system-updates $pkg"
        }
    }

    /** Command that runs [com.codrutsoft.codysettings.core.apps.shell.PkgMain] from this APK in the shell process. */
    fun systemRemoverCommand(context: android.content.Context): String {
        val apk = context.applicationInfo.sourceDir.replace("'", "'\\''")
        return "CLASSPATH='$apk' app_process /system/bin ${com.codrutsoft.codysettings.core.apps.shell.PkgMain::class.java.name}"
    }

    /** Plain-language versions of `pm` errors we know about. */
    private fun explain(error: String): String = when {
        // Seen on Android 17 (API 37): ADB/Shizuku can no longer remove system apps per user.
        "only root can delete system app" in error ->
            tr("Android refused the usual way. Turn on Other › Settings › Allow removing system apps to remove it for your user (it can be reinstalled later from Apps › Uninstalled), or disable it instead.")
        // app_process couldn't find the helper in the installed APK: Android Studio's "Apply Changes" updates the running
        // code but not the APK file the helper is started from.
        error.trim() == "Aborted" ->
            tr("The installed copy of Cody Settings is out of date (Android Studio's Apply Changes doesn't update it). Reinstall the app fully, then try again.")
        else -> error
    }

    /** Runs [action] on every app it applies to, one at a time, then reloads the app list. */
    /** [systemRemover]: the PkgMain command, when the user allowed removing system apps. */
    suspend fun run(action: AppAction, apps: List<AppEntry>, ownPackage: String, systemRemover: String? = null): List<ActionResult> {
        val results = apps.filter { action.appliesTo(it) }.map { app ->
            if (app.packageName == ownPackage) {
                return@map ActionResult(app, false, tr("Skipped: can't do this to Cody Settings itself"))
            }
            val r = ShizukuShell.run(commandFor(action, app, systemRemover))
            // `pm` sometimes exits 0 but prints "Failure [...]".
            val ok = r.ok && !r.output.contains("Failure", ignoreCase = true)
            ActionResult(app, ok, if (ok) "${action.pastTense} ${app.label}" else explain(r.message))
        }
        AppLog.i(TAG, "${action.label}: ${results.count { it.ok }} of ${results.size} succeeded")
        AppRepository.refresh()
        return results
    }
}
