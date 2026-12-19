package com.codrutsoft.codysettings.core.apps

import com.codrutsoft.codysettings.core.logging.tr

/** A permission an app asks for, for the App info page. */
data class AppPermission(
    val name: String,
    val label: String,
    val granted: Boolean,
    /** Runtime ("dangerous") permissions are the ones the user allows or denies. */
    val runtime: Boolean,
    /** Permission isn't defined on this device (custom or from an uninstalled app). */
    val unknown: Boolean = false,
    /** A "development" permission: only ADB (or Shizuku) can grant it, e.g. WRITE_SECURE_SETTINGS. */
    val development: Boolean = false,
) {
    /** Can be switched on/off with `pm grant`/`pm revoke`. */
    val toggleable: Boolean get() = runtime || development
}

/** How a permission is granted, for grouping in the UI. */
enum class PermissionKind { Runtime, Development, Special }

/** A permission used by at least one installed app, for the Apps list permission filter. */
data class PermissionSummary(val name: String, val label: String, val kind: PermissionKind)

/** Where an app lives on disk and how much space it uses. */
data class AppStorage(
    val apkPath: String?,
    val splitApks: List<String>,
    val dataDir: String?,
    val nativeLibDir: String?,
    /** Sizes in bytes; null without usage access (or if Android won't say). */
    val appBytes: Long?,
    val dataBytes: Long?,
    val cacheBytes: Long?,
)

enum class ComponentType(val label: String) {
    Activity(tr("Activities")),
    Service(tr("Services")),
    Receiver(tr("Receivers")),
    Provider(tr("Providers")),
}

/** One activity/service/receiver/provider declared by an app. */
data class AppComponent(
    val type: ComponentType,
    val name: String,
    val exported: Boolean,
    val enabled: Boolean,
    /** Permission another app needs to use this component, if any. */
    val permission: String?,
)

/** Traffic over a period, in bytes, split by foreground/background use. */
data class DataUsage(
    val since: Long,
    val mobileForeground: Long,
    val mobileBackground: Long,
    val wifiForeground: Long,
    val wifiBackground: Long,
) {
    val mobileTotal: Long get() = mobileForeground + mobileBackground
    val wifiTotal: Long get() = wifiForeground + wifiBackground
}
