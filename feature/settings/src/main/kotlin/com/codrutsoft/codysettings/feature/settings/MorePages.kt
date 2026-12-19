package com.codrutsoft.codysettings.feature.settings

import com.codrutsoft.codysettings.core.ui.shellAdb

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.ui.searchHas
import com.codrutsoft.codysettings.core.ui.searchStarts
import androidx.compose.material.icons.rounded.Event
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.clickable
import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AppRegistration
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Wallet
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.AppNavigator
import com.codrutsoft.codysettings.core.ui.NavRequest
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.TimeZone

// Every key below was checked on Android 17: it is a Settings.* constant (and most have a value on the emulator).
// Lock screen
private val LOCK_AFTER = SKey("secure", "lock_screen_lock_after_timeout")
private val AOD = SKey("secure", "doze_always_on")
private val WAKE_NOTIF = SKey("secure", "doze_enabled")
private val TAP_CHECK = SKey("secure", "doze_tap_gesture")
private val DOUBLE_TAP_CHECK = SKey("secure", "doze_double_tap_gesture")
private val LS_WALLET = SKey("secure", "lockscreen_show_wallet")
private val LS_CONTROLS = SKey("secure", "lockscreen_show_controls")
private val LS_TRIVIAL = SKey("secure", "lockscreen_allow_trivial_controls")
private val LS_QR = SKey("secure", "lock_screen_show_qr_code_scanner")
private val SCREENSAVER = SKey("secure", "screensaver_enabled")
private val CAMERA_POWER_OFF = SKey("secure", "camera_double_tap_power_gesture_disabled")
// Security
private val SHOW_PASSWORD = SKey("system", "show_password")
private val CLIPBOARD_ALERTS = SKey("secure", "clipboard_show_access_notifications")
// General
private val AUTO_TIME = SKey("global", "auto_time")
private val AUTO_ZONE = SKey("global", "auto_time_zone")
private val TIME_FORMAT = SKey("system", "time_12_24")
private val IME = SKey("secure", "default_input_method")
private val IME_HARD = SKey("secure", "show_ime_with_hard_keyboard")
private val SPELL = SKey("secure", "spell_checker_enabled")
private val POINTER_SPEED = SKey("system", "pointer_speed")
// Advanced / Developer
private val LONG_PRESS = SKey("secure", "long_press_timeout")
private val DEV_ON = SKey("global", "development_settings_enabled")
private val STAY_AWAKE = SKey("global", "stay_on_while_plugged_in")
private val SHOW_TOUCHES = SKey("system", "show_touches")
private val POINTER_LOCATION = SKey("system", "pointer_location")
private val NO_KEEP_ACTIVITIES = SKey("global", "always_finish_activities")
// About
private val DEVICE_NAME = SKey("global", "device_name")

/** A row that opens Android's own page (arrow = leaves the app). */
@Composable
internal fun SystemLink(title: String, summary: String, icon: ImageVector, vararg actions: String) {
    val context = LocalContext.current
    NavigationRow(
        title = title, summary = summary, icon = icon,
        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
        onClick = { openSystemPage(context, actions.toList(), title) },
    )
}

/** Runs a shell command, shows a toast on failure, then [after]. */
@Composable
internal fun rememberRun(after: suspend () -> Unit = {}): (String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return { cmd ->
        scope.launch {
            val r = ShizukuShell.run(cmd)
            if (!r.ok) Toast.makeText(context, "Couldn't change it: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
            after()
        }
    }
}

@Composable
private fun PageList(title: String, onBack: () -> Unit, content: LazyListScope.() -> Unit) {
    ScreenScaffold(title = title, onBack = onBack) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
            content = content,
        )
    }
}

private fun LazyListScope.needsShell(s: ShellKeys) {
    if (!s.loaded) item { ShellLoading() }
    if (s.loaded && s.values == null) item { Hint(tr("Needs Shizuku (or root) for the settings here")) }
}

/* ---------------- Lock screen ---------------- */

@Composable
internal fun LockScreenScreen(onBack: () -> Unit, onOpenNotifications: () -> Unit) {
    val context = LocalContext.current
    val (s, write) = rememberShellKeys(listOf(LOCK_AFTER, AOD, WAKE_NOTIF, TAP_CHECK, DOUBLE_TAP_CHECK, LS_WALLET, LS_CONTROLS, LS_TRIVIAL, LS_QR, SCREENSAVER, CAMERA_POWER_OFF))
    fun flip(k: SKey) = { v: Boolean -> write(k, if (v) "1" else "0") }
    val secure = remember(reloadKey()) { context.getSystemService(KeyguardManager::class.java).isDeviceSecure }
    PageList(tr("Lock screen"), onBack) {
        item {
            SettingsGroup {
                SystemLink("Screen lock type", if (secure) "PIN, pattern or password is set" else "None or swipe", Icons.Rounded.Lock,
                    "android.app.action.SET_NEW_PASSWORD", Settings.ACTION_SECURITY_SETTINGS)
                NavigationRow(tr("Notifications on lock screen"), summary = tr("What notifications show while locked"), icon = Icons.Rounded.Notifications, onClick = onOpenNotifications)
            }
        }
        needsShell(s)
        if (s.values != null) {
            item {
                SectionHeader(tr("Locking"))
                SettingsGroup {
                    val options = listOf(0 to tr("Immediately"), 5_000 to "5 seconds", 15_000 to "15 seconds", 30_000 to "30 seconds", 60_000 to "1 minute",
                        120_000 to "2 minutes", 300_000 to "5 minutes", 600_000 to "10 minutes", 1_800_000 to "30 minutes")
                    ChoiceRow(tr("Lock after screen turns off"), options, s.int(LOCK_AFTER) ?: 5_000, { write(LOCK_AFTER, it.toString()) },
                        summary = if (secure) null else tr("Only with a PIN, pattern or password"), icon = Icons.Rounded.LockClock, enabled = secure, adb = s.adb(LOCK_AFTER))
                }
            }
            item {
                SectionHeader(tr("Always On Display and wake"))
                SettingsGroup {
                    SwitchRow(tr("Always On Display"), s.on(AOD, false), flip(AOD), summary = tr("Time and notifications while the screen is off"), icon = Icons.Rounded.SmartDisplay, adb = s.adb(AOD))
                    SwitchRow(tr("Wake for notifications"), s.on(WAKE_NOTIF, true), flip(WAKE_NOTIF), summary = tr("Light up the screen when a notification arrives"), icon = Icons.Rounded.Notifications, adb = s.adb(WAKE_NOTIF))
                    SwitchRow(tr("Tap to check phone"), s.on(TAP_CHECK, false), flip(TAP_CHECK), icon = Icons.Rounded.TouchApp, adb = s.adb(TAP_CHECK))
                    SwitchRow(tr("Double-tap to check phone"), s.on(DOUBLE_TAP_CHECK, false), flip(DOUBLE_TAP_CHECK), icon = Icons.Rounded.Gesture, adb = s.adb(DOUBLE_TAP_CHECK))
                    SwitchRow(tr("Open camera with power button"), !s.on(CAMERA_POWER_OFF, false), { v -> write(CAMERA_POWER_OFF, if (v) "0" else "1") },
                        summary = tr("Press the power button twice"), icon = Icons.Rounded.CameraAlt, adb = s.adb(CAMERA_POWER_OFF))
                }
            }
            item {
                SectionHeader(tr("Shortcuts on the lock screen"))
                SettingsGroup {
                    SwitchRow(tr("Wallet"), s.on(LS_WALLET, true), flip(LS_WALLET), icon = Icons.Rounded.Wallet, adb = s.adb(LS_WALLET))
                    SwitchRow(tr("Device controls"), s.on(LS_CONTROLS, false), flip(LS_CONTROLS), summary = tr("Smart home controls"), icon = Icons.Rounded.DevicesOther, adb = s.adb(LS_CONTROLS))
                    SwitchRow(tr("Use device controls without unlocking"), s.on(LS_TRIVIAL, false), flip(LS_TRIVIAL), icon = Icons.Rounded.DevicesOther, enabled = s.on(LS_CONTROLS, false), adb = s.adb(LS_TRIVIAL))
                    SwitchRow(tr("QR code scanner"), s.on(LS_QR, false), flip(LS_QR), icon = Icons.Rounded.QrCodeScanner, adb = s.adb(LS_QR))
                }
                Hint(tr("These are Android's own (Pixel-style) lock screen settings; some phones, like Samsung, use their own instead."))
            }
            item {
                SectionHeader(tr("Screen saver"))
                SettingsGroup {
                    SwitchRow(tr("Screen saver"), s.on(SCREENSAVER, false), flip(SCREENSAVER), summary = tr("While charging or docked"), icon = Icons.Rounded.Nightlight, adb = s.adb(SCREENSAVER))
                    SystemLink("Screen saver options", "Which screen saver, and when it starts", Icons.Rounded.Tune, Settings.ACTION_DREAM_SETTINGS)
                }
            }
        }
    }
}

/* ---------------- Security ---------------- */

@Composable
internal fun SecurityScreen(onBack: () -> Unit) {
    val (s, write) = rememberShellKeys(listOf(SHOW_PASSWORD, CLIPBOARD_ALERTS))
    fun flip(k: SKey) = { v: Boolean -> write(k, if (v) "1" else "0") }
    var status by remember { mutableStateOf<Map<String, String>?>(null) }
    LaunchedEffect(Unit) {
        val r = ShizukuShell.run("echo \"crypto=$(getprop ro.crypto.state)\"; echo \"boot=$(getprop ro.boot.verifiedbootstate)\"; echo \"selinux=$(getenforce 2>/dev/null)\"")
        if (r.ok) status = r.output.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
    }
    PageList(tr("Security"), onBack) {
        item {
            SectionHeader(tr("Status"))
            SettingsGroup {
                NavigationRow(tr("Security update"), summary = Build.VERSION.SECURITY_PATCH.ifBlank { tr("Unknown") }, icon = Icons.Rounded.Update)
                status?.let { m ->
                    NavigationRow(tr("Encryption"), summary = when (m["crypto"]) { "encrypted" -> tr("Encrypted"); "unencrypted" -> tr("Not encrypted"); else -> tr("Unknown") }, icon = Icons.Rounded.EnhancedEncryption)
                    NavigationRow(tr("Verified boot"), summary = when (m["boot"]) {
                        "green" -> tr("Green · locked bootloader, official software"); "yellow" -> tr("Yellow · custom signing key")
                        "orange" -> tr("Orange · bootloader unlocked"); "red" -> tr("Red · failed verification"); else -> tr("Unknown")
                    }, icon = Icons.Rounded.Shield)
                    NavigationRow(tr("SELinux"), summary = m["selinux"]?.ifBlank { null } ?: tr("Unknown"), icon = Icons.Rounded.Policy)
                }
            }
        }
        item {
            SectionHeader(tr("Unlocking"))
            SettingsGroup {
                SystemLink("Screen lock", "PIN, pattern or password", Icons.Rounded.Lock, "android.app.action.SET_NEW_PASSWORD", Settings.ACTION_SECURITY_SETTINGS)
                SystemLink("Fingerprint and face", "Add or remove biometrics", Icons.Rounded.Fingerprint, Settings.ACTION_BIOMETRIC_ENROLL, Settings.ACTION_SECURITY_SETTINGS)
            }
        }
        needsShell(s)
        if (s.values != null) item {
            SectionHeader(tr("Privacy"))
            SettingsGroup {
                SwitchRow(tr("Show passwords"), s.on(SHOW_PASSWORD, true), flip(SHOW_PASSWORD), summary = tr("Show each character briefly as you type"), icon = Icons.Rounded.Password, adb = s.adb(SHOW_PASSWORD))
                SwitchRow(tr("Clipboard access alerts"), s.on(CLIPBOARD_ALERTS, true), flip(CLIPBOARD_ALERTS), summary = tr("A message when an app reads what you copied"), icon = Icons.Rounded.ContentPaste, adb = s.adb(CLIPBOARD_ALERTS))
            }
        }
        item {
            SectionHeader(tr("Apps"))
            SettingsGroup {
                SystemLink("Permission manager", "Which apps can use the camera, location…", Icons.Rounded.AdminPanelSettings, "android.intent.action.MANAGE_PERMISSIONS", Settings.ACTION_PRIVACY_SETTINGS)
                SystemLink("Privacy dashboard", "Which apps used permissions recently", Icons.Rounded.Policy, "android.intent.action.REVIEW_PERMISSION_USAGE", Settings.ACTION_PRIVACY_SETTINGS)
                SystemLink("Install unknown apps", "Which apps may install other apps", Icons.Rounded.AppRegistration, Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                SystemLink("More security settings", "Device admin apps, credentials, SIM lock…", Icons.Rounded.Security, Settings.ACTION_SECURITY_SETTINGS)
            }
        }
    }
}

/* ---------------- Accounts and backup ---------------- */

@Composable
internal fun AccountsScreen(onBack: () -> Unit, onOpenAccount: (String) -> Unit) {
    val context = LocalContext.current
    var accounts by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var accountsRead by remember { mutableStateOf(false) }
    var backup by remember { mutableStateOf<Pair<Boolean, List<Pair<String, Boolean>>>?>(null) } // enabled, transports (name, current)
    var autoSync by remember { mutableStateOf(runCatching { ContentResolver.getMasterSyncAutomatically() }.getOrDefault(false)) }
    suspend fun read() {
        val r = ShizukuShell.run("dumpsys account | grep 'Account {'; echo '##'; bmgr enabled; bmgr list transports")
        accountsRead = true
        if (!r.ok && r.output.isBlank()) return
        val (acc, bm) = r.output.split("##", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        // "Account {name=…, type=com.google}" — the same account can show once per user section.
        accounts = Regex("Account \\{name=(.*?), type=(.*?)\\}").findAll(acc).map { it.groupValues[1] to it.groupValues[2] }.distinct().toList()
        backup = ("enabled" in bm && "disabled" !in bm) to bm.lines().filter { it.trim().isNotEmpty() && '/' in it }
            .map { it.trim().removePrefix("*").trim() to it.trim().startsWith("*") }
        autoSync = runCatching { ContentResolver.getMasterSyncAutomatically() }.getOrDefault(autoSync)
    }
    LaunchedEffect(reloadKey()) { read() }
    val run = rememberRun { read() }
    PageList(tr("Accounts and backup"), onBack) {
        item {
            SectionHeader(tr("Accounts"))
            SettingsGroup {
                accounts?.forEach { (name, type) ->
                    NavigationRow(name, summary = accountTypeLabel(type), icon = Icons.Rounded.AccountCircle, appIcon = accountApp(context, type), onClick = { onOpenAccount("$type:$name") })
                }
                if (accounts?.isEmpty() == true) NavigationRow(tr("No accounts"), icon = Icons.Rounded.AccountCircle)
                SystemLink("Add account", "Google, email, work…", Icons.Rounded.PersonAdd, Settings.ACTION_ADD_ACCOUNT)
                SwitchRow(tr("Auto sync data"), autoSync, { v ->
                    runCatching { ContentResolver.setMasterSyncAutomatically(v); autoSync = v }
                        .onFailure { Toast.makeText(context, tr("Couldn't change it: %1\$s", it.message), Toast.LENGTH_LONG).show() }
                }, summary = tr("Apps update their data in the background"), icon = Icons.Rounded.Sync)
            }
            if (!accountsRead) ShellLoading()
            else if (accounts == null) Hint(tr("Needs Shizuku (or root) to list accounts"))
        }
        backup?.let { (enabled, transports) ->
            item {
                SectionHeader(tr("Backup"))
                SettingsGroup {
                    SwitchRow(tr("Backup"), enabled, { v -> run("bmgr enable $v") }, summary = tr("Android's app and settings backup"), icon = Icons.Rounded.Backup, adb = shellAdb("bmgr enabled", "bmgr enable $enabled"))
                    if (transports.size > 1) ChoiceRow(
                        tr("Backup service"), transports.map { it.first to transportLabel(it.first) }, transports.firstOrNull { it.second }?.first ?: "",
                        { run("bmgr transport $it") }, icon = Icons.Rounded.CloudUpload, enabled = enabled, adb = shellAdb("bmgr list transports", "bmgr transport " + (transports.firstOrNull { it.second }?.first ?: "<transport>")),
                    )
                    NavigationRow(tr("Back up now"), summary = tr("All apps; can take a few minutes"), icon = Icons.Rounded.CloudUpload, enabled = enabled, showChevron = false, onClick = {
                        Toast.makeText(context, tr("Backing up…"), Toast.LENGTH_SHORT).show()
                        run("bmgr backupnow --all >/dev/null 2>&1 &")
                    })
                    SystemLink("Backup settings", "What's backed up, and restore", Icons.Rounded.Backup,
                        "com.google.android.gms.backup.ACTION_BACKUP_SETTINGS", Settings.ACTION_PRIVACY_SETTINGS)
                }
            }
        }
    }
}

private fun accountTypeLabel(type: String) = when (type) {
    "com.google" -> tr("Google")
    "com.osp.app.signin" -> tr("Samsung account")
    "com.microsoft.workaccount", "com.microsoft.office" -> tr("Microsoft")
    "com.whatsapp" -> tr("WhatsApp")
    else -> type
}

private fun transportLabel(t: String) = when {
    "gms" in t && "BackupTransportService" in t -> tr("Google")
    "D2dTransport" in t -> tr("Google (phone to phone)")
    "LocalTransport" in t -> tr("On this phone (testing)")
    "restore" in t -> tr("Google restore")
    "samsung" in t -> tr("Samsung Cloud")
    else -> t.substringAfterLast('.')
}

/* ---------------- Advanced ---------------- */

private val SCALES = listOf(0f to tr("Off"), 0.5f to "0.5×", 1f to "1× (normal)", 1.5f to "1.5×", 2f to "2×", 5f to "5×", 10f to "10×")

@Composable
internal fun AdvancedSettingsScreen(onBack: () -> Unit) {
    val (s, write) = rememberShellKeys(listOf(LONG_PRESS))
    val (mw, writeMw) = rememberShellKeys(MULTI_WINDOW_KEYS)
    PageList(tr("Advanced"), onBack) {
        needsShell(s)
        multiWindowItems(mw, writeMw)
        if (s.values != null) {
            item {
                SectionHeader(tr("Touch"))
                SettingsGroup {
                    ChoiceRow(tr("Touch and hold delay"), listOf(400 to tr("Short"), 1000 to tr("Medium"), 1500 to tr("Long")), s.int(LONG_PRESS) ?: 400,
                        { write(LONG_PRESS, it.toString()) }, icon = Icons.Rounded.Timer, adb = s.adb(LONG_PRESS))
                }
            }
        }
        relatedLinks(RelatedLink(tr("Remove animations"), tr("Animations, in Accessibility"), "settings/Accessibility"))
    }
}

/* ---------------- General ---------------- */

@Composable
internal fun GeneralScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val (s, write) = rememberShellKeys(listOf(AUTO_TIME, AUTO_ZONE, TIME_FORMAT, IME, IME_HARD, SPELL, POINTER_SPEED))
    fun flip(k: SKey) = { v: Boolean -> write(k, if (v) "1" else "0") }
    var imes by remember { mutableStateOf<List<String>>(emptyList()) }     // turned on
    var allImes by remember { mutableStateOf<List<String>>(emptyList()) }  // installed
    suspend fun readImes() {
        val r = ShizukuShell.run("ime list -s; echo '##'; ime list -a -s")
        if (r.ok) r.output.split("##").let { parts ->
            fun ids(t: String) = t.lines().map { it.trim() }.filter { '/' in it }
            imes = ids(parts[0]); allImes = ids(parts.getOrElse(1) { "" })
        }
    }
    LaunchedEffect(reloadKey()) { readImes() }
    val run = rememberRun { s.read(); readImes() }
    // The clock shown on the rows; ticks every few seconds and after each change.
    var clock by remember { mutableStateOf(java.time.ZonedDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { clock = java.time.ZonedDateTime.now(); kotlinx.coroutines.delay(5_000) } }
    var picking by remember { mutableStateOf<String?>(null) }
    val setClock = rememberRun { kotlinx.coroutines.delay(300); clock = java.time.ZonedDateTime.now(java.util.TimeZone.getDefault().toZoneId()) }
    when (picking) {
        "date" -> DateDialog(clock.toLocalDate(), { picking = null }) { d ->
            picking = null
            setClock("cmd alarm set-time ${clock.with(d).toInstant().toEpochMilli()}")
        }
        "time" -> ClockDialog(clock.toLocalTime(), { picking = null }) { t ->
            picking = null
            setClock("cmd alarm set-time ${clock.with(t).withSecond(0).toInstant().toEpochMilli()}")
        }
        "zone" -> ZoneDialog({ picking = null }) { id ->
            picking = null
            // Java caches the default zone: reset it so the rows show the new one.
            java.util.TimeZone.setDefault(null)
            setClock("cmd alarm set-timezone $id")
        }
    }
    PageList(tr("General"), onBack) {
        item {
            SectionHeader(tr("Language"))
            SettingsGroup {
                SystemLink("Languages", Locale.getDefault().getDisplayName(Locale.getDefault()), Icons.Rounded.Language, Settings.ACTION_LOCALE_SETTINGS)
            }
        }
        needsShell(s)
        if (s.values != null) {
            item {
                SectionHeader(tr("Date and time"))
                SettingsGroup {
                    SwitchRow(tr("Set time automatically"), s.on(AUTO_TIME, true), flip(AUTO_TIME), summary = tr("From the network"), icon = Icons.Rounded.AccessTime, adb = s.adb(AUTO_TIME))
                    SwitchRow(tr("Set time zone automatically"), s.on(AUTO_ZONE, true), flip(AUTO_ZONE), summary = TimeZone.getDefault().getDisplayName(Locale.getDefault()), icon = Icons.Rounded.Public, adb = s.adb(AUTO_ZONE))
                    ChoiceRow(tr("Time format"), listOf("" to tr("Use language default"), "12" to tr("12-hour (1:00 PM)"), "24" to "24-hour (13:00)"), s.values?.get(TIME_FORMAT) ?: "",
                        { v -> if (v.isEmpty()) run("settings delete system time_12_24") else write(TIME_FORMAT, v) }, icon = Icons.Rounded.Schedule, adb = s.adb(TIME_FORMAT))
                    // Set by hand through the shell (cmd alarm), as Android's own page does; only while automatic is off.
                    val manualTime = !s.on(AUTO_TIME, true)
                    val manualZone = !s.on(AUTO_ZONE, true)
                    NavigationRow(tr("Date"), summary = clock.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.LONG)) +
                        if (manualTime) "" else tr(" · turn off automatic time to change"), icon = Icons.Rounded.Event, showChevron = false, enabled = manualTime, onClick = { picking = "date" })
                    NavigationRow(tr("Time"), summary = clock.format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)) +
                        if (manualTime) "" else tr(" · turn off automatic time to change"), icon = Icons.Rounded.AccessTime, showChevron = false, enabled = manualTime, onClick = { picking = "time" })
                    NavigationRow(tr("Time zone"), summary = zoneLabel(java.util.TimeZone.getDefault().id) +
                        if (manualZone) "" else tr(" · turn off automatic time zone to change"), icon = Icons.Rounded.Public, showChevron = false, enabled = manualZone, onClick = { picking = "zone" })
                }
            }
            item {
                SectionHeader(tr("Keyboard and input"))
                SettingsGroup {
                    val current = s.values?.get(IME).orEmpty()
                    if (imes.isNotEmpty()) ChoiceRow(tr("Keyboard"), imes.map { it to imeLabel(context, it) }, current, { run("ime set $it") }, icon = Icons.Rounded.Keyboard, optionApp = { it.substringBefore('/') }, adb = shellAdb("settings get secure default_input_method", "ime set $current"))
                    // Turn each installed keyboard on or off (ime enable/disable); the last one on can't be turned off.
                    allImes.forEach { id ->
                        val on = id in imes
                        SwitchRow(imeLabel(context, id), on, { v -> run("ime ${if (v) "enable" else "disable"} $id") },
                            summary = if (id == current) tr("In use") else if (on) tr("Turned on") else tr("Turned off"),
                            icon = Icons.Rounded.Keyboard, appIcon = id.substringBefore('/'), enabled = !(on && imes.size == 1), adb = shellAdb("ime list -s", "ime ${if (on) "enable" else "disable"} $id"))
                    }
                    SwitchRow(tr("On-screen keyboard with a physical one"), s.on(IME_HARD, false), flip(IME_HARD), icon = Icons.Rounded.Keyboard, adb = s.adb(IME_HARD))
                    SwitchRow(tr("Spell checker"), s.on(SPELL, true), flip(SPELL), icon = Icons.Rounded.Spellcheck, adb = s.adb(SPELL))
                    SystemLink("Keyboard options", "Each keyboard's own settings", Icons.Rounded.Keyboard, Settings.ACTION_INPUT_METHOD_SETTINGS)
                }
            }
            item {
                SectionHeader(tr("Mouse and touchpad"))
                SettingsGroup {
                    var speed by remember(s.values) { mutableFloatStateOf((s.int(POINTER_SPEED) ?: 0).toFloat()) }
                    NavigationRow(tr("Pointer speed"), summary = speed.toInt().let { if (it == 0) tr("Default") else if (it > 0) "+$it" else "$it" }, icon = Icons.Rounded.Mouse)
                    Slider(speed, { speed = it }, Modifier.fillMaxWidth().padding(horizontal = 20.dp), valueRange = -7f..7f, steps = 13,
                        onValueChangeFinished = { write(POINTER_SPEED, speed.toInt().toString()) })
                }
            }
        }
        item {
            SectionHeader(tr("More"))
            SettingsGroup {
                SystemLink("Autofill and passwords", "Which app fills in passwords", Icons.Rounded.Password, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                SystemLink("Reset options", "Reset Wi-Fi and Bluetooth, app preferences, or the phone", Icons.Rounded.RestartAlt, Settings.ACTION_SETTINGS)
            }
        }
    }
}

private fun imeLabel(context: Context, id: String): String {
    val pkg = id.substringBefore('/')
    val app = runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrNull() ?: pkg
    return if ("voice" in id.lowercase()) "$app (voice)" else app
}

/* ---------------- About ---------------- */

@Composable
internal fun AboutPhoneScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val (s, write) = rememberShellKeys(listOf(DEVICE_NAME))
    var props by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(Unit) {
        val r = ShizukuShell.run("echo \"baseband=$(getprop gsm.version.baseband)\"; echo \"serial=$(getprop ro.serialno)\"")
        if (r.ok) props = r.output.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
    }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000); tick++ } }
    var renaming by remember { mutableStateOf(false) }
    val mem = remember { ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) } }
    val storage = remember { StatFs(Environment.getDataDirectory().path) }
    fun copyable(label: String, value: String) = {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }
    @Composable fun InfoRow(title: String, value: String, icon: ImageVector) =
        NavigationRow(title, summary = value, icon = icon, showChevron = false, onClick = copyable(title, value))

    PageList(tr("About"), onBack) {
        item {
            SettingsGroup {
                val name = s.values?.get(DEVICE_NAME) ?: Settings.Global.getString(context.contentResolver, "device_name") ?: Build.MODEL
                NavigationRow(tr("Device name"), summary = name, icon = Icons.Rounded.Edit, showChevron = false, enabled = s.values != null, onClick = { renaming = true })
                InfoRow(tr("Model"), "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}", Icons.Rounded.Smartphone)
            }
            Hint(tr("Tap a row to copy it."))
        }
        item {
            SectionHeader(tr("Software"))
            SettingsGroup {
                InfoRow(tr("Android version"), tr("%1\$s (API %2\$s)", Build.VERSION.RELEASE, Build.VERSION.SDK_INT), Icons.Rounded.Info)
                InfoRow(tr("Security update"), Build.VERSION.SECURITY_PATCH, Icons.Rounded.Update)
                InfoRow(tr("Build number"), Build.DISPLAY, Icons.Rounded.Code)
                InfoRow(tr("Kernel"), System.getProperty("os.version").orEmpty(), Icons.Rounded.DeveloperBoard)
                props["baseband"]?.takeIf { it.isNotBlank() }?.let { InfoRow(tr("Baseband"), it, Icons.Rounded.Smartphone) }
                InfoRow(tr("Bootloader"), Build.BOOTLOADER, Icons.Rounded.DeveloperBoard)
            }
        }
        item {
            SectionHeader(tr("Hardware"))
            SettingsGroup {
                if (Build.VERSION.SDK_INT >= 31) InfoRow(tr("Processor"), "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}".trim(), Icons.Rounded.Memory)
                InfoRow(tr("Memory"), Formatter.formatShortFileSize(context, mem.totalMem) + tr(" RAM"), Icons.Rounded.Memory)
                InfoRow(tr("Storage"), "${Formatter.formatShortFileSize(context, storage.availableBytes)} free of ${Formatter.formatShortFileSize(context, storage.totalBytes)}", Icons.Rounded.Storage)
                props["serial"]?.takeIf { it.isNotBlank() }?.let { InfoRow(tr("Serial number"), it, Icons.Rounded.Info) }
                val up = remember(tick) { SystemClock.elapsedRealtime() / 60_000 }
                InfoRow(tr("Up time"), "${up / 1440}d ${up / 60 % 24}h ${up % 60}m", Icons.Rounded.BatteryChargingFull)
            }
        }
        item {
            SectionHeader(tr("More"))
            SettingsGroup {
                SystemLink("Phone status and legal", "IMEI, phone number, IP address, licences", Icons.Rounded.Info, Settings.ACTION_DEVICE_INFO_SETTINGS)
            }
        }
    }

    if (renaming) {
        var text by remember { mutableStateOf(s.values?.get(DEVICE_NAME) ?: Build.MODEL) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(tr("Device name")) },
            text = {
                Column {
                    OutlinedTextField(text, { text = it.take(60) }, singleLine = true)
                    Text(tr("Seen by other devices, e.g. on Wi-Fi Direct or hotspot. Bluetooth has its own name."), style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { renaming = false; write(DEVICE_NAME, text.trim().replace("'", "")) }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text(tr("Cancel")) } },
        )
    }
}

/* ---------------- Developer (extra rows) ---------------- */

/** Developer options switch, stay awake and debugging rows, shown on the Developer page. */
internal fun LazyListScope.developerExtras(s: ShellKeys, write: (SKey, String) -> Unit) {
    if (s.values == null) return
    fun flip(k: SKey) = { v: Boolean -> write(k, if (v) "1" else "0") }
    item {
        SectionHeader(tr("Developer options"))
        SettingsGroup {
            SwitchRow(tr("Developer options"), s.on(DEV_ON, false), flip(DEV_ON), summary = tr("Android's developer menu in Settings"), icon = Icons.Rounded.Code, adb = s.adb(DEV_ON))
            // 7 = AC + USB + wireless, as Android's own switch sets it.
            SwitchRow(tr("Stay awake"), (s.int(STAY_AWAKE) ?: 0) != 0, { v -> write(STAY_AWAKE, if (v) "7" else "0") }, summary = tr("Screen stays on while charging"), icon = Icons.Rounded.BatteryChargingFull, adb = s.adb(STAY_AWAKE))
        }
    }
    item {
        SectionHeader(tr("Debugging"))
        SettingsGroup {
            SwitchRow(tr("Show taps"), s.on(SHOW_TOUCHES, false), flip(SHOW_TOUCHES), summary = tr("A dot where you touch"), icon = Icons.Rounded.TouchApp, adb = s.adb(SHOW_TOUCHES))
            SwitchRow(tr("Pointer location"), s.on(POINTER_LOCATION, false), flip(POINTER_LOCATION), summary = tr("Touch coordinates at the top"), icon = Icons.Rounded.Gesture, adb = s.adb(POINTER_LOCATION))
            SwitchRow(tr("Don't keep activities"), s.on(NO_KEEP_ACTIVITIES, false), flip(NO_KEEP_ACTIVITIES), summary = tr("Close every screen as soon as you leave it"), icon = Icons.Rounded.DeleteSweep, adb = s.adb(NO_KEEP_ACTIVITIES))
        }
    }
}

internal val DEVELOPER_EXTRA_KEYS = listOf(DEV_ON, STAY_AWAKE, SHOW_TOUCHES, POINTER_LOCATION, NO_KEEP_ACTIVITIES)


private fun zoneLabel(id: String): String {
    val tz = java.util.TimeZone.getTimeZone(id)
    val off = tz.getOffset(System.currentTimeMillis()) / 60_000
    val sign = if (off < 0) "−" else "+"
    val gmt = "GMT$sign%d:%02d".format(kotlin.math.abs(off) / 60, kotlin.math.abs(off) % 60)
    return "${id.substringAfterLast('/').replace('_', ' ')} · $gmt · ${tz.getDisplayName(tz.inDaylightTime(java.util.Date()), java.util.TimeZone.LONG)}"
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(initial: java.time.LocalDate, onDismiss: () -> Unit, onPick: (java.time.LocalDate) -> Unit) {
    // The picker works in UTC midnight milliseconds.
    val state = androidx.compose.material3.rememberDatePickerState(initial.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli())
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate()) } ?: onDismiss()
            }) { Text(tr("Set")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    ) { androidx.compose.material3.DatePicker(state) }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ClockDialog(initial: java.time.LocalTime, onDismiss: () -> Unit, onPick: (java.time.LocalTime) -> Unit) {
    val context = LocalContext.current
    val state = androidx.compose.material3.rememberTimePickerState(initial.hour, initial.minute, android.text.format.DateFormat.is24HourFormat(context))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Time")) },
        text = { androidx.compose.material3.TimePicker(state) },
        confirmButton = { TextButton(onClick = { onPick(java.time.LocalTime.of(state.hour, state.minute)) }) { Text(tr("Set")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

/** Every time zone Android knows, searchable by city, region or GMT offset. */
@Composable
private fun ZoneDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val all = remember {
        java.util.TimeZone.getAvailableIDs().filter { '/' in it && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }
            .map { it to zoneLabel(it) }.sortedBy { java.util.TimeZone.getTimeZone(it.first).getOffset(System.currentTimeMillis()) }
    }
    val current = java.util.TimeZone.getDefault().id
    val shown = all.filter { (id, label) -> query.isBlank() || id.searchHas(query.trim()) || label.searchHas(query.trim()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Time zone")) },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text(tr("City, region or GMT+2")) }, singleLine = true)
                androidx.compose.foundation.lazy.LazyColumn(Modifier.padding(top = 8.dp).fillMaxWidth().height(380.dp)) {
                    items(shown.size) { i ->
                        val (id, label) = shown[i]
                        Column(Modifier.fillMaxWidth().clickable { onPick(id) }.padding(vertical = 10.dp)) {
                            Text(id.substringAfterLast('/').replace('_', ' '), style = MaterialTheme.typography.bodyLarge,
                                color = if (id == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            Text(label.substringAfter(" · ") + " · " + id.substringBefore('/'), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}


/** The app that owns an account type (its authenticator), for its icon. */
internal fun accountApp(context: android.content.Context, type: String): String? =
    runCatching { android.accounts.AccountManager.get(context).authenticatorTypes.firstOrNull { it.type == type }?.packageName }.getOrNull()
