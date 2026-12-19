package com.codrutsoft.codysettings.core.apps

/** How safe it is to remove/disable an app, per the UAD-ng list (see [DebloatList]). */
enum class RemovalSafety { Recommended, Advanced, Expert, Unsafe }

/** One installed (or removed-for-this-user) app. */
data class AppEntry(
    val packageName: String,
    val label: String,
    val versionName: String?,
    val versionCode: Long,
    val uid: Int,
    val isSystem: Boolean,
    /** A system app that has been updated from the Play Store or similar. */
    val isUpdatedSystem: Boolean,
    val isEnabled: Boolean,
    /** Uninstalled for this user (e.g. `pm uninstall --user 0`) but still on the system image. */
    val isUninstalled: Boolean,
    val isDebuggable: Boolean,
    val hasLauncher: Boolean,
    val targetSdk: Int,
    val minSdk: Int,
    val firstInstallTime: Long,
    val lastUpdateTime: Long,
    val sourceDir: String?,
    val dataDir: String?,
    /** Runtime ("dangerous") permissions the app asks for, and how many are currently allowed. */
    val runtimePermissionsRequested: Int,
    val runtimePermissionsGranted: Int,
    /**
     * Runtime, ADB-grantable and special-access permissions the app asks for → whether allowed.
     * (Plain install-time permissions are left out; they're always granted.)
     */
    val permissions: Map<String, Boolean>,
    /** The debloat list's entry for this package; null when it isn't listed. */
    val debloat: DebloatInfo?,
) {
    val safety: RemovalSafety? get() = debloat?.safety
}
