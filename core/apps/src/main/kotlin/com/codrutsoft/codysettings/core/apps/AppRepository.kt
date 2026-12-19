package com.codrutsoft.codysettings.core.apps

import kotlinx.coroutines.withContext
import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process
import com.codrutsoft.codysettings.core.logging.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Loads the list of apps once and keeps it, so switching tabs doesn't reload it.
 * Call [refresh] after something may have changed (e.g. returning from an uninstall).
 */
object AppRepository {
    private const val TAG = "Apps"

    private lateinit var appContext: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loadJob: Job? = null

    private val _apps = MutableStateFlow<List<AppEntry>?>(null)
    /** null while the first load is running. */
    val apps: StateFlow<List<AppEntry>?> = _apps.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _permissionCatalog = MutableStateFlow<Map<String, PermissionSummary>>(emptyMap())
    /** Every interesting permission used by some app (runtime, ADB-grantable, special access). */
    val permissionCatalog: StateFlow<Map<String, PermissionSummary>> = _permissionCatalog.asStateFlow()

    private val _lastUsed = MutableStateFlow<Map<String, Long>>(emptyMap())
    /** Package → last time it was in the foreground. Empty without usage access. */
    val lastUsed: StateFlow<Map<String, Long>> = _lastUsed.asStateFlow()

    private val _sizes = MutableStateFlow<Map<String, Long>?>(null)
    /** Total size per app (app + data + cache with usage access, otherwise just the APKs); null until loaded. */
    val sizes: StateFlow<Map<String, Long>?> = _sizes.asStateFlow()

    private val _hasUsageAccess = MutableStateFlow(false)
    val hasUsageAccess: StateFlow<Boolean> = _hasUsageAccess.asStateFlow()

    private val _changes = MutableStateFlow(0)
    /** Goes up each time an app is installed, removed, updated, enabled or disabled. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
        // Installs and uninstalls (by any app, adb, Play…): keep the list and open App info pages current.
        val filter = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_PACKAGE_ADDED)
            addAction(android.content.Intent.ACTION_PACKAGE_REMOVED)
            addAction(android.content.Intent.ACTION_PACKAGE_REPLACED)
            addAction(android.content.Intent.ACTION_PACKAGE_CHANGED)
            addAction(android.content.Intent.ACTION_PACKAGE_FULLY_REMOVED)
            addDataScheme("package")
        }
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: android.content.Intent) {
                refreshIfLoaded()
                _changes.value++
            }
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("UnspecifiedRegisterReceiverFlag") appContext.registerReceiver(receiver, filter)
    }

    /** Loads the list the first time it's needed. */
    fun ensureLoaded() {
        if (_apps.value == null && loadJob?.isActive != true) refresh()
    }

    /** Reloads only if the list was loaded before (cheap to call from onResume). */
    fun refreshIfLoaded() {
        if (_apps.value != null) refresh()
    }

    fun refresh() {
        loadJob?.cancel()
        loadJob = scope.launch {
            _loading.value = true
            val start = System.currentTimeMillis()
            runCatching { loadApps() }
                .onSuccess {
                    _apps.value = it
                    AppLog.d(TAG, "Loaded ${it.size} apps in ${System.currentTimeMillis() - start} ms")
                }
                .onFailure { AppLog.e(TAG, "Couldn't load apps", it) }
            loadUsage()
            _loading.value = false
        }
    }

    /** Updates the list after a permission was granted or revoked, without reloading every app. */
    fun markPermission(packageName: String, permission: String, granted: Boolean) {
        val runtime = _permissionCatalog.value[permission]?.kind == PermissionKind.Runtime
        _apps.value = _apps.value?.map { app ->
            if (app.packageName != packageName || app.permissions[permission] == granted) app
            else app.copy(
                permissions = app.permissions + (permission to granted),
                runtimePermissionsGranted = if (runtime) app.runtimePermissionsGranted + (if (granted) 1 else -1)
                else app.runtimePermissionsGranted,
            )
        }
    }

    fun find(packageName: String): AppEntry? = _apps.value?.firstOrNull { it.packageName == packageName }

    /** Every permission [packageName] asks for: runtime ones first, allowed before denied. */
    fun permissionsOf(packageName: String): List<AppPermission> {
        val pm = appContext.packageManager
        val info = runCatching {
            pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS or PackageManager.MATCH_UNINSTALLED_PACKAGES)
        }.getOrNull() ?: return emptyList()
        val names = info.requestedPermissions ?: return emptyList()
        val flags = info.requestedPermissionsFlags ?: IntArray(names.size)
        return names.indices.map { i ->
            val perm = runCatching { pm.getPermissionInfo(names[i], 0) }.getOrNull()
            AppPermission(
                name = names[i],
                label = permissionLabel(perm?.loadLabel(pm)?.toString().orEmpty(), names[i]),
                granted = flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0,
                runtime = perm?.isRuntime() == true,
                unknown = perm == null,
                development = perm?.isDevelopment() == true,
            )
        }.sortedWith(
            compareByDescending<AppPermission> { it.runtime }
                .thenByDescending { it.development }
                .thenByDescending { it.granted }
                .thenBy { it.label.lowercase() },
        )
    }

    /** Paths and sizes for [packageName]. Sizes need usage access. */
    fun storageOf(packageName: String): AppStorage? {
        val pm = appContext.packageManager
        val ai = runCatching {
            pm.getApplicationInfo(packageName, PackageManager.MATCH_UNINSTALLED_PACKAGES)
        }.getOrNull() ?: return null
        val stats = if (checkUsageAccess()) {
            runCatching {
                appContext.getSystemService(StorageStatsManager::class.java)
                    .queryStatsForPackage(ai.storageUuid, packageName, Process.myUserHandle())
            }.onFailure { AppLog.w(TAG, "No storage stats for $packageName: ${it.message}") }.getOrNull()
        } else null
        return AppStorage(
            apkPath = ai.sourceDir,
            splitApks = ai.splitSourceDirs?.toList().orEmpty(),
            dataDir = ai.dataDir,
            nativeLibDir = ai.nativeLibraryDir,
            appBytes = stats?.appBytes,
            dataBytes = stats?.let { it.dataBytes - it.cacheBytes },
            cacheBytes = stats?.cacheBytes,
        )
    }

    /** Activities, services, receivers and providers declared by [packageName]. */
    fun componentsOf(packageName: String): List<AppComponent> {
        val pm = appContext.packageManager
        val base = PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.MATCH_UNINSTALLED_PACKAGES
        // Ask for each kind separately: big apps (e.g. Play services) can exceed the binder limit in one call.
        fun info(flag: Int) = runCatching { pm.getPackageInfo(packageName, base or flag) }
            .onFailure { AppLog.w(TAG, "Couldn't read components of $packageName: ${it.message}") }
            .getOrNull()

        fun enabled(name: String, default: Boolean): Boolean {
            val state = runCatching {
                pm.getComponentEnabledSetting(android.content.ComponentName(packageName, name))
            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            return when (state) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> default
                else -> false
            }
        }

        val result = ArrayList<AppComponent>()
        info(PackageManager.GET_ACTIVITIES)?.activities?.forEach {
            result += AppComponent(ComponentType.Activity, it.name, it.exported, enabled(it.name, it.enabled), it.permission)
        }
        info(PackageManager.GET_SERVICES)?.services?.forEach {
            result += AppComponent(ComponentType.Service, it.name, it.exported, enabled(it.name, it.enabled), it.permission)
        }
        info(PackageManager.GET_RECEIVERS)?.receivers?.forEach {
            result += AppComponent(ComponentType.Receiver, it.name, it.exported, enabled(it.name, it.enabled), it.permission)
        }
        info(PackageManager.GET_PROVIDERS)?.providers?.forEach {
            result += AppComponent(ComponentType.Provider, it.name, it.exported, enabled(it.name, it.enabled), it.readPermission)
        }
        return result
    }

    /** Mobile and Wi-Fi traffic of [uid] over the last 30 days. Needs usage access. */
    @Suppress("DEPRECATION") // querySummary still takes ConnectivityManager.TYPE_* values.
    fun dataUsageOf(uid: Int): DataUsage? {
        if (!checkUsageAccess()) return null
        val nsm = appContext.getSystemService(NetworkStatsManager::class.java)
        val end = System.currentTimeMillis()
        val start = end - TimeUnit.DAYS.toMillis(30)
        fun sum(type: Int): Pair<Long, Long> {
            var fg = 0L
            var bg = 0L
            runCatching {
                nsm.querySummary(type, null, start, end).use { stats ->
                    val b = NetworkStats.Bucket()
                    while (stats.hasNextBucket()) {
                        stats.getNextBucket(b)
                        if (b.uid != uid) continue
                        if (b.state == NetworkStats.Bucket.STATE_FOREGROUND) fg += b.rxBytes + b.txBytes
                        else bg += b.rxBytes + b.txBytes
                    }
                }
            }.onFailure { AppLog.w(TAG, "No network stats for type $type: ${it.message}") }
            return fg to bg
        }
        val (mobileFg, mobileBg) = sum(ConnectivityManager.TYPE_MOBILE)
        val (wifiFg, wifiBg) = sum(ConnectivityManager.TYPE_WIFI)
        return DataUsage(start, mobileFg, mobileBg, wifiFg, wifiBg)
    }

    /** Which app installed [packageName], as a readable name, if known. */
    fun installerOf(packageName: String): String? {
        val pm = appContext.packageManager
        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(packageName)
            }
        }.getOrNull() ?: return null
        return runCatching { pm.getApplicationInfo(installer, 0).loadLabel(pm).toString() }.getOrDefault(installer)
    }

    private fun loadApps(): List<AppEntry> {
        val pm = appContext.packageManager
        val debloat = DebloatList.get(appContext)
        val packages = pm.getInstalledPackages(
            PackageManager.GET_PERMISSIONS or PackageManager.MATCH_UNINSTALLED_PACKAGES or
                PackageManager.MATCH_DISABLED_COMPONENTS,
        )
        val launchable = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            PackageManager.MATCH_DISABLED_COMPONENTS,
        ).mapTo(HashSet()) { it.activityInfo.packageName }

        // Many apps ask for the same permissions; look each one up once.
        val special = SPECIAL_ACCESS.mapNotNull { it.permission }.toSet()
        val catalog = HashMap<String, PermissionSummary?>()
        fun summary(name: String): PermissionSummary? = catalog.getOrPut(name) {
            val info = runCatching { pm.getPermissionInfo(name, 0) }.getOrNull() ?: return@getOrPut null
            val kind = when {
                info.isRuntime() -> PermissionKind.Runtime
                name in special -> PermissionKind.Special
                info.isDevelopment() -> PermissionKind.Development
                else -> return@getOrPut null
            }
            PermissionSummary(name, permissionLabel(info.loadLabel(pm).toString(), name), kind)
        }
        fun isRuntime(name: String) = summary(name)?.kind == PermissionKind.Runtime

        return packages.mapNotNull { pkg ->
            val ai = pkg.applicationInfo ?: return@mapNotNull null
            val perms = pkg.requestedPermissions ?: emptyArray()
            val flags = pkg.requestedPermissionsFlags ?: IntArray(perms.size)
            var requested = 0
            var granted = 0
            val interesting = HashMap<String, Boolean>()
            perms.forEachIndexed { i, name ->
                val isGranted = flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
                if (summary(name) != null) interesting[name] = isGranted
                if (isRuntime(name)) {
                    requested++
                    if (isGranted) granted++
                }
            }
            AppEntry(
                packageName = pkg.packageName,
                label = ai.loadLabel(pm).toString(),
                versionName = pkg.versionName,
                versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkg.longVersionCode else 0,
                uid = ai.uid,
                isSystem = ai.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                isUpdatedSystem = ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0,
                isEnabled = ai.enabled,
                isUninstalled = ai.flags and ApplicationInfo.FLAG_INSTALLED == 0,
                isDebuggable = ai.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
                hasLauncher = pkg.packageName in launchable,
                targetSdk = ai.targetSdkVersion,
                minSdk = ai.minSdkVersion,
                firstInstallTime = pkg.firstInstallTime,
                lastUpdateTime = pkg.lastUpdateTime,
                sourceDir = ai.sourceDir,
                dataDir = ai.dataDir,
                runtimePermissionsRequested = requested,
                runtimePermissionsGranted = granted,
                permissions = interesting,
                debloat = debloat[pkg.packageName],
            )
        }.sortedBy { it.label.lowercase() }.also {
            _permissionCatalog.value = catalog.values.filterNotNull().associateBy { it.name }
        }
    }

    private fun loadUsage() {
        val access = checkUsageAccess()
        _hasUsageAccess.value = access
        if (!access) {
            _lastUsed.value = emptyMap()
            return
        }
        val usm = appContext.getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val stats = runCatching {
            usm.queryAndAggregateUsageStats(now - TimeUnit.DAYS.toMillis(365), now)
        }.getOrElse {
            AppLog.e(TAG, "Couldn't read usage stats", it)
            emptyMap()
        }
        _lastUsed.value = stats.mapValues { it.value.lastTimeUsed }.filterValues { it > 0 }
    }

    fun checkUsageAccess(): Boolean {
        val ops = appContext.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), appContext.packageName)
        } else {
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), appContext.packageName)
        }
        return (mode == AppOpsManager.MODE_ALLOWED).also { _hasUsageAccess.value = it }
    }

    private fun PermissionInfo.isDevelopment(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            protectionFlags and PermissionInfo.PROTECTION_FLAG_DEVELOPMENT != 0

    private fun PermissionInfo.isRuntime(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            protection == PermissionInfo.PROTECTION_DANGEROUS
        } else {
            @Suppress("DEPRECATION")
            protectionLevel and PermissionInfo.PROTECTION_MASK_BASE == PermissionInfo.PROTECTION_DANGEROUS
        }

    /** Fills [sizes]; quick (one stats call per app), done when sorting by size. */
    suspend fun loadSizes(force: Boolean = false) {
        if (_sizes.value != null && !force) return
        val list = apps.value ?: return
        val start = android.os.SystemClock.elapsedRealtime()
        val access = checkUsageAccess()
        val ssm = appContext.getSystemService(StorageStatsManager::class.java)
        val pm = appContext.packageManager
        _sizes.value = withContext(Dispatchers.IO) {
            list.associate { app ->
                val ai = runCatching { pm.getApplicationInfo(app.packageName, PackageManager.MATCH_UNINSTALLED_PACKAGES) }.getOrNull()
                val stats = if (access && ai != null) {
                    runCatching { ssm.queryStatsForPackage(ai.storageUuid, app.packageName, Process.myUserHandle()) }.getOrNull()
                } else null
                val bytes = stats?.let { it.appBytes + it.dataBytes } // dataBytes already includes the cache
                    ?: ai?.let { (listOf(it.sourceDir) + it.splitSourceDirs.orEmpty()).sumOf { f -> java.io.File(f).length() } }
                    ?: 0L
                app.packageName to bytes
            }
        }
        AppLog.i(TAG, "Sizes of ${list.size} apps in ${android.os.SystemClock.elapsedRealtime() - start} ms (usage access: $access)")
    }
}

/**
 * Many permissions have no label, so Android returns the raw name. Those become readable:
 * "android.permission.SET_PROCESS_LIMIT" → "Set process limit".
 */
internal fun permissionLabel(label: String, name: String): String {
    val raw = label.isBlank() || label.equals(name, ignoreCase = true) || (' ' !in label && '.' in label)
    val text = if (raw) name.substringAfterLast('.').replace('_', ' ').lowercase() else label
    return text.replaceFirstChar { it.uppercase() }
}
