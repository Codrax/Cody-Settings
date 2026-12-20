package com.codrutsoft.codysettings.feature.settings

import android.os.Build
import androidx.compose.runtime.DisposableEffect
import android.os.Handler
import android.os.Looper
import com.codrutsoft.codysettings.core.ui.PageColumn
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.ui.loadFailed
import com.codrutsoft.codysettings.core.ui.loadingSkeleton
import com.codrutsoft.codysettings.core.ui.shellAdb
import com.codrutsoft.codysettings.core.ui.helperAdb

import com.codrutsoft.codysettings.core.logging.tr

import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsPaused
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.feature.settings.shell.NotifMain
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.launch
import org.json.JSONObject

private val HEADS_UP = SKey("global", "heads_up_notifications_enabled")
private val SNOOZE = SKey("secure", "show_notification_snooze", since = 29)
private val COOLDOWN = SKey("system", "notification_cooldown_enabled", since = 35)
private val LS_SHOW = SKey("secure", "lock_screen_show_notifications")
private val LS_PRIVATE = SKey("secure", "lock_screen_allow_private_notifications")
private val LS_SILENT = SKey("secure", "lock_screen_show_silent_notifications", since = 29)
private val LS_UNSEEN = SKey("secure", "lock_screen_show_only_unseen_notifications", since = 34)
private val LS_COMPACT = SKey("secure", "lock_screen_notification_minimalism", since = 36)
private val BATTERY_PERCENT = SKey("system", "status_bar_show_battery_percent")
private val VIBRATE_ICON = SKey("secure", "status_bar_show_vibrate_icon", since = 33)
private val BUBBLES = SKey("secure", "notification_bubbles", since = 29)
private val DOTS = SKey("secure", "notification_badging")
private val HISTORY = SKey("secure", "notification_history_enabled", since = 30)
private val ZEN_DURATION = SKey("global", "zen_duration")

@Composable
private fun LinkRow(title: String, summary: String, icon: ImageVector, actions: List<String>) {
    val context = LocalContext.current
    NavigationRow(
        title = title, summary = summary, icon = icon,
        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
        onClick = { openSystemPage(context, actions, title) },
    )
}

@Composable
internal fun NotificationsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val (s, write) = rememberShellKeys(listOf(HEADS_UP, SNOOZE, COOLDOWN, LS_SHOW, LS_PRIVATE, LS_SILENT, LS_UNSEEN, LS_COMPACT, BATTERY_PERCENT, VIBRATE_ICON, BUBBLES, DOTS, HISTORY))
    fun flip(k: SKey) = { v: Boolean -> write(k, if (v) "1" else "0") }
    var assistant by remember { mutableStateOf<Pair<Boolean, Boolean>?>(null) } // on, available
    suspend fun readAssistant(arg: String = "") {
        val r = ShizukuShell.run(helperCommand(context, NotifMain::class.java) + " assistant $arg")
        assistant = r.output.lines().lastOrNull { it.startsWith("{") }?.let { JSONObject(it) }?.let { it.getBoolean("on") to it.getBoolean("available") }
        if (!r.ok && arg.isNotEmpty()) Toast.makeText(context, tr("Couldn't change this setting"), Toast.LENGTH_LONG).show()
    }
    LaunchedEffect(reloadKey()) { readAssistant() }

    ScreenScaffold(title = tr("Notifications"), onBack = onBack) { padding ->
        PageColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp)) {
            item {
                SettingsGroup {
                    LinkRow(tr("App notifications"), tr("Turn notifications on or off for each app"), Icons.Rounded.Apps, listOf("android.settings.ALL_APPS_NOTIFICATION_SETTINGS", Settings.ACTION_SETTINGS))
                }
            }
            if (!s.loaded) loadingSkeleton(4, 3)
            if (s.loaded && s.values == null) loadFailed()
            if (s.values != null) {
                item {
                    SectionHeader(tr("Pop-ups and alerts"))
                    SettingsGroup {
                        SwitchRow(tr("Pop-up notifications"), s.on(HEADS_UP, true), flip(HEADS_UP), summary = tr("Show new notifications at the top of the screen"), icon = Icons.Rounded.NotificationsActive, adb = s.adb(HEADS_UP))
                        if (SNOOZE.exists) SwitchRow(tr("Snooze"), s.on(SNOOZE, false), flip(SNOOZE), summary = tr("Show a snooze button on notifications"), icon = Icons.Rounded.NotificationsPaused, adb = s.adb(SNOOZE))
                        if (COOLDOWN.exists) SwitchRow(tr("Notification cooldown"), s.on(COOLDOWN, false), flip(COOLDOWN), summary = tr("Quieter when many notifications come at once"), icon = Icons.Rounded.Vibration, adb = s.adb(COOLDOWN))
                    }
                }
                item {
                    SectionHeader(tr("Lock screen"))
                    SettingsGroup {
                        val show = s.on(LS_SHOW, true)
                        SwitchRow(tr("Show on lock screen"), show, flip(LS_SHOW), icon = Icons.Rounded.Lock, adb = s.adb(LS_SHOW))
                        SwitchRow(tr("Hide content while locked"), !s.on(LS_PRIVATE, true), { v -> write(LS_PRIVATE, if (v) "0" else "1") },
                            summary = tr("Only say which app sent it"), icon = Icons.Rounded.VisibilityOff, enabled = show, adb = s.adb(LS_PRIVATE))
                        if (LS_SILENT.exists) SwitchRow(tr("Show silent notifications"), s.on(LS_SILENT, true), flip(LS_SILENT), icon = Icons.Rounded.Visibility, enabled = show, adb = s.adb(LS_SILENT))
                        if (LS_UNSEEN.exists) SwitchRow(tr("Only new notifications"), s.on(LS_UNSEEN, false), flip(LS_UNSEEN), summary = tr("Hide ones you've already seen"), icon = Icons.Rounded.Circle, enabled = show, adb = s.adb(LS_UNSEEN))
                        if (LS_COMPACT.exists) SwitchRow(tr("Compact"), s.on(LS_COMPACT, false), flip(LS_COMPACT), summary = tr("Show only app icons, not the whole list"), icon = Icons.Rounded.ViewAgenda, enabled = show, adb = s.adb(LS_COMPACT))
                    }
                }
                item {
                    SectionHeader(tr("Status bar"))
                    SettingsGroup {
                        SwitchRow(tr("Battery percentage"), s.on(BATTERY_PERCENT, false), flip(BATTERY_PERCENT), summary = tr("Next to the battery icon"), icon = Icons.Rounded.BatteryStd, adb = s.adb(BATTERY_PERCENT))
                        if (VIBRATE_ICON.exists) SwitchRow(tr("Vibrate icon"), s.on(VIBRATE_ICON, false), flip(VIBRATE_ICON), summary = tr("Show an icon when the phone is on vibrate"), icon = Icons.Rounded.Vibration, adb = s.adb(VIBRATE_ICON))
                    }
                }
                item {
                    SectionHeader(tr("Conversations and suggestions"))
                    SettingsGroup {
                        if (Build.VERSION.SDK_INT >= 30) LinkRow(tr("Conversations"), tr("Priority and other conversations"), Icons.AutoMirrored.Rounded.Chat, listOf("android.settings.CONVERSATION_SETTINGS", Settings.ACTION_SETTINGS))
                        if (BUBBLES.exists) SwitchRow(tr("Bubbles"), s.on(BUBBLES, true), flip(BUBBLES), summary = tr("Conversations can float as bubbles"), icon = Icons.Rounded.BubbleChart, adb = s.adb(BUBBLES))
                        assistant?.let { (on, available) ->
                            if (available) SwitchRow(
                                tr("Suggested actions and replies"), on, { v -> scope.launch { readAssistant(if (v) "on" else "off") } },
                                summary = tr("Enhanced notifications: smart replies, actions and sorting"), icon = Icons.Rounded.AutoAwesome, adb = helperAdb(NotifMain::class.java, "assistant", "assistant ${if (on) "on" else "off"}"),
                            )
                        }
                        SwitchRow(tr("Notification dots"), s.on(DOTS, true), flip(DOTS), summary = tr("On app icons with notifications"), icon = Icons.Rounded.Circle, adb = s.adb(DOTS))
                    }
                }
                if (HISTORY.exists) item {
                    SectionHeader(tr("History"))
                    SettingsGroup {
                        if (HISTORY.exists) SwitchRow(tr("Notification history"), s.on(HISTORY, false), flip(HISTORY), summary = tr("Keep notifications from the last 24 hours"), icon = Icons.Rounded.History, adb = s.adb(HISTORY))
                        LinkRow(tr("Open notification history"), tr("See and reopen recent notifications"), Icons.Rounded.History, listOf("android.settings.NOTIFICATION_HISTORY", Settings.ACTION_SETTINGS))
                    }
                }
            }
            if (onSamsung) relatedLinks(samsungLink(tr("Notification pop-up style")), samsungLink(tr("Show app icons")), samsungLink(tr("Notification sorting")))
        }
    }
}

// Do not disturb

/** Settings.Global zen_mode: 0 off, 1 priority only, 2 total silence, 3 alarms only. */
@Composable
private fun rememberZenMode(): Int {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(Settings.Global.getInt(context.contentResolver, "zen_mode", 0)) }
    DisposableEffect(Unit) {
        val cr = context.contentResolver
        val o = object : android.database.ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { mode = Settings.Global.getInt(cr, "zen_mode", 0) }
        }
        cr.registerContentObserver(Settings.Global.getUriFor("zen_mode"), false, o)
        onDispose { cr.unregisterContentObserver(o) }
    }
    return mode
}

/** Lets the shell read and change Do not disturb. */
private const val SHELL_DND = "cmd notification allow_dnd com.android.shell"

/** NotificationManager.Policy, as numbers. */
private data class DndPolicy(val categories: Int, val calls: Int, val messages: Int, val effects: Int,
    /** Null before Android 11, which had no conversations. */
    val conversations: Int?)

// Policy.PRIORITY_CATEGORY_* and SUPPRESSED_EFFECT_* (public API).
private const val C_REMINDERS = 1; private const val C_EVENTS = 2; private const val C_MESSAGES = 4; private const val C_CALLS = 8
private const val C_REPEAT = 16; private const val C_ALARMS = 32; private const val C_MEDIA = 64; private const val C_SYSTEM = 128; private const val C_CONV = 256
private const val HIDE_SOME = 4 or 8 or 16 or 128           // full screen, lights, pop-ups, always-on display
private const val HIDE_ALL = HIDE_SOME or 32 or 64 or 256   // + status bar icons, dots, notification list

@Composable
internal fun DoNotDisturbScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val zen = rememberZenMode()
    val (s, write) = rememberShellKeys(listOf(ZEN_DURATION))
    var policy by remember { mutableStateOf<DndPolicy?>(null) }
    var loaded by remember { mutableStateOf(false) }
    val helper = helperCommand(context, NotifMain::class.java)
    suspend fun read() {
        // The shell needs DND access to read and change what can interrupt.
        val r = ShizukuShell.run("$SHELL_DND >/dev/null 2>&1; $helper get")
        policy = r.output.lines().lastOrNull { it.startsWith("{") }?.let { JSONObject(it) }?.let {
            DndPolicy(it.getInt("categories"), it.getInt("calls"), it.getInt("messages"), it.getInt("effects"),
                if (it.has("conversations")) it.getInt("conversations") else null)
        }
        loaded = true
    }
    LaunchedEffect(reloadKey()) { read() }
    fun apply(p: DndPolicy) {
        policy = p
        scope.launch {
            val r = ShizukuShell.run("$helper set ${p.categories} ${p.calls} ${p.messages} ${p.effects} ${p.conversations ?: ""}")
            if (!r.ok) Toast.makeText(context, tr("Couldn't change this setting"), Toast.LENGTH_LONG).show()
            read()
        }
    }

    ScreenScaffold(title = tr("Do not disturb"), onBack = onBack) { padding ->
        PageColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp)) {
            item {
                SettingsGroup {
                    SwitchRow(
                        tr("Do not disturb"), zen != 0,
                        { v -> scope.launch { runToggle(context, tr("Do not disturb"),
                            if (Build.VERSION.SDK_INT >= 30) "cmd notification set_dnd ${if (v) "priority" else "off"}"
                            else "$SHELL_DND; $helper dnd ${if (v) "on" else "off"}") } },
                        summary = when (zen) { 1 -> tr("On · only what's allowed below"); 2 -> tr("On · total silence"); 3 -> tr("On · alarms only"); else -> tr("Off") },
                        icon = Icons.Rounded.DoNotDisturbOn, adb = if (Build.VERSION.SDK_INT >= 30) shellAdb("settings get global zen_mode", "cmd notification set_dnd ${if (zen != 0) "priority" else "off"}")
                            else helperAdb(NotifMain::class.java, null, "dnd ${if (zen != 0) "on" else "off"}", before = SHELL_DND),
                    )
                }
            }
            if (s.values != null) item {
                SettingsGroup {
                    val d = s.int(ZEN_DURATION) ?: 0
                    val opts = listOf(0 to tr("Until you turn it off"), -1 to tr("Ask every time"), 60 to "1 hour", 120 to "2 hours", 240 to "4 hours", 480 to "8 hours")
                    ChoiceRow(
                        title = tr("Duration from Quick Settings"), options = (opts + listOfNotNull((d to "$d minutes").takeIf { o -> opts.none { it.first == d } })),
                        selected = d, icon = Icons.Rounded.AccessTime, onSelect = { write(ZEN_DURATION, it.toString()) }, adb = s.adb(ZEN_DURATION))
                }
            }
            if (!loaded) loadingSkeleton(5)
            if (loaded && policy == null) loadFailed()
            policy?.let { p ->
                fun has(c: Int) = p.categories and c != 0
                fun with(c: Int, on: Boolean) = p.copy(categories = if (on) p.categories or c else p.categories and c.inv())
                val senders = listOf(0 to tr("Anyone"), 1 to tr("Contacts"), 2 to tr("Starred contacts"), -1 to tr("No one"))
                item {
                    SectionHeader(tr("People"))
                    SettingsGroup {
                        ChoiceRow(tr("Calls"), senders, if (has(C_CALLS)) p.calls else -1, { v ->
                            apply(if (v == -1) with(C_CALLS, false) else with(C_CALLS, true).copy(calls = v))
                        }, icon = Icons.Rounded.Call, adb = dndAdb(p))
                        ChoiceRow(tr("Messages"), senders, if (has(C_MESSAGES)) p.messages else -1, { v ->
                            apply(if (v == -1) with(C_MESSAGES, false) else with(C_MESSAGES, true).copy(messages = v))
                        }, icon = Icons.AutoMirrored.Rounded.Chat, adb = dndAdb(p))
                        if (p.conversations != null) ChoiceRow(tr("Conversations"), listOf(1 to tr("All conversations"), 2 to tr("Priority conversations"), 3 to tr("None")),
                            if (has(C_CONV)) p.conversations else 3, { v ->
                                apply(if (v == 3) with(C_CONV, false).copy(conversations = 3) else with(C_CONV, true).copy(conversations = v))
                            }, icon = Icons.AutoMirrored.Rounded.Chat, adb = dndAdb(p))
                        SwitchRow(tr("Repeat callers"), has(C_REPEAT), { apply(with(C_REPEAT, it)) }, summary = tr("Someone who calls twice within 15 minutes"), icon = Icons.Rounded.Repeat, adb = dndAdb(p))
                    }
                }
                item {
                    SectionHeader(tr("Sounds that can interrupt"))
                    SettingsGroup {
                        SwitchRow(tr("Alarms"), has(C_ALARMS), { apply(with(C_ALARMS, it)) }, icon = Icons.Rounded.Alarm, adb = dndAdb(p))
                        SwitchRow(tr("Media"), has(C_MEDIA), { apply(with(C_MEDIA, it)) }, summary = tr("Videos, games and music"), icon = Icons.Rounded.MusicNote, adb = dndAdb(p))
                        SwitchRow(tr("Touch sounds"), has(C_SYSTEM), { apply(with(C_SYSTEM, it)) }, icon = Icons.Rounded.TouchApp, adb = dndAdb(p))
                        SwitchRow(tr("Reminders"), has(C_REMINDERS), { apply(with(C_REMINDERS, it)) }, icon = Icons.Rounded.Schedule, adb = dndAdb(p))
                        SwitchRow(tr("Calendar events"), has(C_EVENTS), { apply(with(C_EVENTS, it)) }, icon = Icons.Rounded.Event, adb = dndAdb(p))
                    }
                }
                item {
                    SectionHeader(tr("Display"))
                    SettingsGroup {
                        val now = when { p.effects and HIDE_ALL == HIDE_ALL -> 2; p.effects and HIDE_SOME == HIDE_SOME -> 1; else -> 0 }
                        ChoiceRow(
                            tr("Silenced notifications"), listOf(0 to tr("Show them, without sound"), 1 to tr("Hide pop-ups, keep in the list"), 2 to tr("Hide them completely")), now,
                            { v -> apply(p.copy(effects = (p.effects and (HIDE_ALL or 3).inv()) or when (v) { 1 -> HIDE_SOME; 2 -> HIDE_ALL; else -> 0 })) },
                            icon = Icons.Rounded.VisibilityOff, adb = dndAdb(p),
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.size(12.dp))
                SettingsGroup {
                    LinkRow(tr("Schedules and modes"), tr("Bedtime, driving, custom schedules"), Icons.Rounded.Bedtime, listOf("android.settings.ZEN_MODE_SETTINGS", Settings.ACTION_SOUND_SETTINGS))
                    LinkRow(tr("Apps that can interrupt"), tr("In Android's Do not disturb settings"), Icons.Rounded.Apps, listOf("android.settings.ZEN_MODE_SETTINGS", Settings.ACTION_SOUND_SETTINGS))
                }
            }
        }
    }
}

/** What can interrupt Do not disturb, through the helper (the shell needs DND access first). */
private fun dndAdb(p: DndPolicy) = helperAdb(NotifMain::class.java, "get", "set ${p.categories} ${p.calls} ${p.messages} ${p.effects} ${p.conversations ?: ""}".trim(),
    before = SHELL_DND)
