package com.codrutsoft.codysettings.core.shizuku

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.codrutsoft.codysettings.core.logging.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku
import com.codrutsoft.codysettings.core.preferences.AppPreferences
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Where we are in getting ADB-level access: through Shizuku, or through root (`su`)
 * when the user turned on "Use root" and Shizuku isn't connected.
 */
sealed interface ShizukuState {
    /** The Shizuku app is not installed. */
    data object NotInstalled : ShizukuState

    /** Installed but the service isn't running (usual after a reboot without root). */
    data object NotRunning : ShizukuState

    /** Running, but a Shizuku older than v11 that this app doesn't support. */
    data object Unsupported : ShizukuState

    /** Running; Cody Settings hasn't been granted access yet. */
    data object PermissionNeeded : ShizukuState

    /** The user denied access and chose not to be asked again; fix it in the Shizuku app. */
    data object Denied : ShizukuState

    /**
     * Access granted. [uid] is 2000 when Shizuku runs via ADB, 0 when via root.
     * [viaSu]: no Shizuku at all, commands go through the phone's `su` (version is 0 then).
     */
    data class Granted(val uid: Int, val version: Int, val viaSu: Boolean = false) : ShizukuState {
        val viaRoot: Boolean get() = uid == 0
    }
}

/** Whether root (`su`) can be used, when "Use root" is on. */
enum class RootStatus { Off, Checking, Works, Failed }

private object RootHolder {
    @Volatile var enabled = false
    @Volatile var works: Boolean? = null
}

object ShizukuManager {
    private const val TAG = "Shizuku"
    private const val REQUEST_CODE = 1001
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

    private lateinit var appContext: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _rootStatus = MutableStateFlow(RootStatus.Off)
    val rootStatus: StateFlow<RootStatus> = _rootStatus.asStateFlow()
    private val _state = MutableStateFlow<ShizukuState>(ShizukuState.NotRunning)
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    private val binderReceived = Shizuku.OnBinderReceivedListener {
        AppLog.i(TAG, "Service connected")
        refresh()
    }
    private val binderDead = Shizuku.OnBinderDeadListener {
        AppLog.w(TAG, "Service stopped")
        refresh()
    }
    private val permissionResult = Shizuku.OnRequestPermissionResultListener { code, result ->
        if (code == REQUEST_CODE) {
            val granted = result == PackageManager.PERMISSION_GRANTED
            AppLog.i(TAG, if (granted) "Permission granted" else "Permission denied")
            refresh()
        }
    }

    /** Call once from Application.onCreate. */
    fun init(context: Context) {
        appContext = context.applicationContext
        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permissionResult)
        refresh()
        // Follow the "Use root" setting.
        val prefs = AppPreferences.get(appContext)
        scope.launch {
            prefs.settings.map { it.useRoot }.distinctUntilChanged().collect { setRootEnabled(it) }
        }
    }

    /** Turns the root fallback on/off; turning it on asks `su` once (the root app may show a prompt). */
    private suspend fun setRootEnabled(enabled: Boolean) {
        RootHolder.enabled = enabled
        if (!enabled) {
            _rootStatus.value = RootStatus.Off
            refresh()
            return
        }
        _rootStatus.value = RootStatus.Checking
        val works = checkRoot()
        RootHolder.works = works
        _rootStatus.value = if (works) RootStatus.Works else RootStatus.Failed
        AppLog.i(TAG, if (works) "Root works" else "Root not available")
        refresh()
    }

    /** Checks root again (e.g. after granting it in the root manager). */
    fun retryRoot() {
        scope.launch { setRootEnabled(RootHolder.enabled) }
    }

    private suspend fun checkRoot(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val p = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
            // Leave time for the root manager's "allow?" dialog.
            val done = p.waitFor(30, TimeUnit.SECONDS)
            val out = if (done) p.inputStream.bufferedReader().readText() else ""
            if (!done) p.destroy()
            "uid=0(" in out
        }.getOrElse {
            AppLog.w(TAG, "su not found: ${it.message}")
            false
        }
    }

    /** Re-reads the state; also call when the app returns to the foreground. */
    fun refresh() {
        val new = runCatching { computeState() }.getOrElse {
            AppLog.e(TAG, "Couldn't read Shizuku state", it)
            ShizukuState.NotRunning
        }
        if (new != _state.value) AppLog.d(TAG, "State: $new")
        _state.value = new
    }

    /** Shows Shizuku's permission dialog, if asking is still possible. */
    fun requestPermission() {
        if (_state.value == ShizukuState.PermissionNeeded) {
            AppLog.i(TAG, "Requesting permission")
            Shizuku.requestPermission(REQUEST_CODE)
        }
    }

    /** Opens the Shizuku app, or its store page if it isn't installed. */
    fun openShizukuApp(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        val intent = launch ?: Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$SHIZUKU_PACKAGE"),
        )
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun computeState(): ShizukuState {
        val shizuku = computeShizukuState()
        if (shizuku is ShizukuState.Granted) return shizuku
        // No Shizuku: fall back to root if the user turned it on and it works.
        if (RootHolder.enabled && RootHolder.works == true) return ShizukuState.Granted(uid = 0, version = 0, viaSu = true)
        return shizuku
    }

    private fun computeShizukuState(): ShizukuState {
        // Sui (Shizuku via Magisk) provides the binder without the app, so check the binder first.
        if (!Shizuku.pingBinder()) {
            return if (isShizukuInstalled()) ShizukuState.NotRunning else ShizukuState.NotInstalled
        }
        if (Shizuku.isPreV11()) return ShizukuState.Unsupported
        return when {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED ->
                ShizukuState.Granted(uid = Shizuku.getUid(), version = Shizuku.getVersion())
            Shizuku.shouldShowRequestPermissionRationale() -> ShizukuState.Denied
            else -> ShizukuState.PermissionNeeded
        }
    }

    private fun isShizukuInstalled(): Boolean = try {
        appContext.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}
