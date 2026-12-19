package com.codrutsoft.codysettings.feature.settings


import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RingVolume
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- settings (all verified on Android 17 / AOSP)

/** A setting read and written through the shell (most of these are hidden from apps). */
private data class Key(val table: String, val name: String)

private val DTMF = Key("system", "dtmf_tone")
private val TOUCH_SOUNDS = Key("system", "sound_effects_enabled")
private val LOCK_SOUNDS = Key("system", "lockscreen_sounds_enabled")
private val CHARGING_SOUNDS = Key("secure", "charging_sounds_enabled")
private val CHARGING_VIBRATION = Key("secure", "charging_vibration_enabled")
private val VIBRATE_ON = Key("system", "vibrate_on")
private val VIBRATE_WHEN_RINGING = Key("system", "vibrate_when_ringing")
private val RAMPING_RINGER = Key("system", "apply_ramping_ringer")
private val HAPTIC_FEEDBACK = Key("system", "haptic_feedback_enabled")
private val KEYBOARD_VIBRATION = Key("system", "keyboard_vibration_enabled")

/** Vibration intensities: 0 off, 1 low, 2 medium, 3 high. [config] holds the phone's default when the key is unset. */
private enum class Intensity(val label: String, val key: Key, val config: String, val usage: Int, val icon: ImageVector) {
    Ring(tr("Calls"), Key("system", "ring_vibration_intensity"), "config_defaultRingVibrationIntensity", 33, Icons.Rounded.Call),
    Notification(tr("Notifications"), Key("system", "notification_vibration_intensity"), "config_defaultNotificationVibrationIntensity", 49, Icons.Rounded.Notifications),
    Alarm(tr("Alarms"), Key("system", "alarm_vibration_intensity"), "config_defaultAlarmVibrationIntensity", 17, Icons.Rounded.Alarm),
    Touch(tr("Touch feedback"), Key("system", "haptic_feedback_intensity"), "config_defaultHapticFeedbackIntensity", 18, Icons.Rounded.TouchApp),
    Media(tr("Media"), Key("system", "media_vibration_intensity"), "config_defaultMediaVibrationIntensity", 19, Icons.Rounded.MusicNote),
    ;

    fun default(): Int = Resources.getSystem().getIdentifier(config, "integer", "android").takeIf { it != 0 }
        ?.let { runCatching { Resources.getSystem().getInteger(it) }.getOrNull() } ?: 2
}

private val INTENSITY_LABELS = listOf(tr("Off"), tr("Low"), tr("Medium"), tr("High"))

private val ALL_KEYS = listOf(DTMF, TOUCH_SOUNDS, LOCK_SOUNDS, CHARGING_SOUNDS, CHARGING_VIBRATION, VIBRATE_ON, VIBRATE_WHEN_RINGING, RAMPING_RINGER, HAPTIC_FEEDBACK, KEYBOARD_VIBRATION) +
    Intensity.entries.map { it.key }

/** Reads every key in one shell call; null values = unset (the phone's default). */
private suspend fun readKeys(): Map<Key, String?>? {
    val r = ShizukuShell.run(ALL_KEYS.joinToString("; ") { "echo \"${it.name}=$(settings get ${it.table} ${it.name})\"" })
    if (!r.ok) return null
    val m = r.output.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
    return ALL_KEYS.associateWith { k -> m[k.name]?.takeIf { it != "null" && it.isNotEmpty() } }
}

/** Shared by the three sound pages: the values, and a writer that re-reads afterwards. */
private class SoundState {
    var values by mutableStateOf<Map<Key, String?>?>(null)
    var loaded by mutableStateOf(false)
    fun on(k: Key, default: Boolean = true) = values?.get(k)?.let { it != "0" } ?: default
    fun intensity(i: Intensity) = values?.get(i.key)?.toIntOrNull() ?: i.default()
    fun adb(k: Key) = com.codrutsoft.codysettings.core.ui.settingsAdb(k.table, k.name, values?.get(k))
}

@Composable
private fun rememberSoundState(): Pair<SoundState, (Key, String) -> Unit> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { SoundState() }
    LaunchedEffect(reloadKey()) { state.values = readKeys(); state.loaded = true }
    val write: (Key, String) -> Unit = { k, v ->
        scope.launch {
            val r = ShizukuShell.run("settings put ${k.table} ${k.name} $v")
            if (!r.ok) Toast.makeText(context, "Couldn't change it: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
            state.values = readKeys()
        }
    }
    return state to write
}

// ---------------------------------------------------------------- tests

private fun testVibration(context: Context, usage: Int) {
    val v = context.getSystemService(Vibrator::class.java) ?: return
    val effect = VibrationEffect.createWaveform(longArrayOf(0, 250, 150, 250), -1)
    if (Build.VERSION.SDK_INT >= 33) v.vibrate(effect, VibrationAttributes.createForUsage(usage))
    else @Suppress("DEPRECATION") v.vibrate(effect, AudioAttributes.Builder().setUsage(
        when (usage) { 33 -> AudioAttributes.USAGE_NOTIFICATION_RINGTONE; 49 -> AudioAttributes.USAGE_NOTIFICATION; 17 -> AudioAttributes.USAGE_ALARM; 19 -> AudioAttributes.USAGE_MEDIA; else -> AudioAttributes.USAGE_ASSISTANCE_SONIFICATION },
    ).build())
}

/** A short beep on [stream], at that stream's volume. */
private fun testTone(stream: Int) {
    runCatching {
        val tg = ToneGenerator(stream, ToneGenerator.MAX_VOLUME)
        tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 400)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tg.release() }, 600)
    }
}

@Composable
private fun TestButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(Icons.Rounded.PlayArrow, contentDescription = tr("Test"), tint = MaterialTheme.colorScheme.primary) }
}

// ---------------------------------------------------------------- rows

@Composable
private fun SliderRow(
    title: String, icon: ImageVector, value: Int, range: IntRange, valueLabel: String,
    enabled: Boolean = true, onChange: (Int) -> Unit, onTest: (() -> Unit)?,
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Row {
                Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(valueLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Slider(
                value = dragging ?: value.toFloat(),
                onValueChange = { dragging = it },
                onValueChangeFinished = { dragging?.let { onChange(Math.round(it)) }; dragging = null },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                steps = (range.last - range.first - 1).coerceAtLeast(0),
                enabled = enabled,
            )
        }
        if (onTest != null) TestButton(onTest) else Spacer(Modifier.size(48.dp))
    }
}

// ---------------------------------------------------------------- volumes

/** Volume streams (AudioManager / AudioSystem STREAM_*). Assistant (11) and Accessibility (10) are hidden numbers. */
private val STREAMS = listOf(
    Triple(AudioManager.STREAM_RING, tr("Ringtone"), Icons.Rounded.RingVolume),
    Triple(AudioManager.STREAM_NOTIFICATION, tr("Notifications"), Icons.Rounded.Notifications),
    Triple(AudioManager.STREAM_MUSIC, tr("Media"), Icons.Rounded.MusicNote),
    Triple(AudioManager.STREAM_ALARM, tr("Alarm"), Icons.Rounded.Alarm),
    Triple(AudioManager.STREAM_VOICE_CALL, tr("Calls"), Icons.Rounded.Call),
    Triple(AudioManager.STREAM_SYSTEM, tr("System"), Icons.Rounded.TouchApp),
    Triple(11, tr("Assistant"), Icons.AutoMirrored.Rounded.VolumeUp),
    Triple(AudioManager.STREAM_ACCESSIBILITY, tr("Accessibility"), Icons.AutoMirrored.Rounded.VolumeUp),
)

@Composable
private fun Volumes() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val am = remember { context.getSystemService(AudioManager::class.java) }
    var tick by remember { mutableStateOf(0) }
    // Volume keys, other apps: follow every change.
    DisposableEffect(Unit) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { tick++ }
        }
        val filter = android.content.IntentFilter("android.media.VOLUME_CHANGED_ACTION").apply { addAction(AudioManager.RINGER_MODE_CHANGED_ACTION) }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    val silent = rememberRingerMode().value != RingerMode.Sound
    SectionHeader(tr("Volume"))
    SettingsGroup {
        STREAMS.forEach { (stream, label, icon) ->
            val max = remember(stream) { runCatching { am.getStreamMaxVolume(stream) }.getOrDefault(0) }
            if (max <= 0) return@forEach
            val min = remember(stream) { if (Build.VERSION.SDK_INT >= 28) runCatching { am.getStreamMinVolume(stream) }.getOrDefault(0) else 0 }
            val value = remember(stream, tick) { runCatching { am.getStreamVolume(stream) }.getOrDefault(0) }
            val muted = silent && stream in listOf(AudioManager.STREAM_RING, AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_SYSTEM)
            SliderRow(
                title = label, icon = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else icon, value = value, range = min..max,
                valueLabel = if (muted) tr("Muted") else "$value / $max", enabled = !muted,
                onChange = { v ->
                    // Apps may set most streams; when Android refuses (e.g. Do not disturb), the shell can.
                    val ok = runCatching { am.setStreamVolume(stream, v, 0) }.isSuccess && am.getStreamVolume(stream) == v
                    if (!ok) scope.launch { ShizukuShell.run("cmd media_session volume --stream $stream --set $v"); tick++ } else tick++
                },
                onTest = { testTone(stream) },
            )
        }
    }
}

// ---------------------------------------------------------------- pages

@Composable
internal fun SoundScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val (s, write) = rememberSoundState()
    val mode by rememberRingerMode()
    val modes = remember { ringerModes(context) }
    var tones by remember { mutableStateOf(0) }
    // Extra ringtone / notification sound keys this phone has (e.g. one per SIM on Samsung). Read from the phone, never assumed.
    var extraTones by remember { mutableStateOf<List<Pair<String, String?>>>(emptyList()) }
    LaunchedEffect(reloadKey()) {
        tones++
        val r = ShizukuShell.run("settings list system")
        if (r.ok) extraTones = r.output.lines().mapNotNull { line ->
            val k = line.substringBefore('=')
            val isTone = (k.startsWith("ringtone") || k.startsWith("notification_sound")) && k != "ringtone" && k != "notification_sound" &&
                !k.contains("_set") && !k.contains("cache") && k.last().isDigit()
            if (isTone) k to line.substringAfter('=', "").takeIf { it.isNotBlank() && it != "null" } else null
        }.sortedBy { it.first }
    }

    // Ringtone / notification / alarm sound pickers. Written with Android's own call (needs "modify system settings", granted through the shell).
    var pickingType by remember { mutableStateOf(0) }
    var pickingKey by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode != android.app.Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val uri = if (Build.VERSION.SDK_INT >= 33) res.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        else @Suppress("DEPRECATION") res.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        val type = pickingType
        pickingKey?.let { key ->
            scope.launch {
                val r = ShizukuShell.run("settings put system $key '${uri?.toString() ?: ""}'")
                if (!r.ok) Toast.makeText(context, "Couldn't change it: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
                ShizukuShell.run("settings list system").takeIf { it.ok }?.let { res ->
                    extraTones = extraTones.map { (k, v) -> k to (res.output.lines().firstOrNull { it.startsWith("$k=") }?.substringAfter('=')?.takeIf { it.isNotBlank() && it != "null" } ?: v.takeIf { k != key }) }
                }
            }
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            if (!Settings.System.canWrite(context)) ShizukuShell.run("appops set ${context.packageName} WRITE_SETTINGS allow")
            val ok = runCatching { RingtoneManager.setActualDefaultRingtoneUri(context, type, uri) }.isSuccess
            if (!ok) Toast.makeText(context, tr("Couldn't change it: needs Shizuku"), Toast.LENGTH_LONG).show()
            tones++
        }
    }
    fun pick(type: Int, title: String, key: String? = null, existing: Uri? = null) {
        pickingType = type
        pickingKey = key
        picker.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, type)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, title)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, if (key != null) existing else RingtoneManager.getActualDefaultRingtoneUri(context, type)))
    }
    fun uriName(uri: Uri?): String = runCatching {
        if (uri == null) return tr("Silent")
        uri.getQueryParameter("title") ?: RingtoneManager.getRingtone(context, uri)?.getTitle(context) ?: tr("Unknown")
    }.getOrDefault(tr("Unknown"))
    fun toneName(type: Int): String = uriName(RingtoneManager.getActualDefaultRingtoneUri(context, type))

    ScreenScaffold(title = tr("Sounds and vibration"), onBack = onBack) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp)) {
            item {
                RingerSelector(modes, mode) { m -> scope.launch { runToggle(context, tr("Sound mode"), "cmd audio set-ringer-mode ${m.command}") } }
            }
            item {
                SectionHeader(tr("Sounds"))
                SettingsGroup {
                    key(tones, extraTones) {
                        val perSim = extraTones.isNotEmpty()
                        NavigationRow(title = if (perSim) tr("Ringtone · SIM 1") else tr("Ringtone"), summary = toneName(RingtoneManager.TYPE_RINGTONE), icon = Icons.Rounded.RingVolume, onClick = { pick(RingtoneManager.TYPE_RINGTONE, tr("Ringtone")) })
                        extraTones.filter { it.first.startsWith("ringtone") }.forEach { (k, v) ->
                            NavigationRow(
                                title = tr("Ringtone · SIM %1\$s", k.takeLastWhile { it.isDigit() }), summary = uriName(v?.let(Uri::parse)) + tr(" · experimental"),
                                icon = Icons.Rounded.RingVolume,
                                onClick = { pick(RingtoneManager.TYPE_RINGTONE, tr("Ringtone"), k, v?.let(Uri::parse)) },
                            )
                        }
                        NavigationRow(title = if (perSim) tr("Notification sound · SIM 1") else tr("Notification sound"), summary = toneName(RingtoneManager.TYPE_NOTIFICATION), icon = Icons.Rounded.Notifications, onClick = { pick(RingtoneManager.TYPE_NOTIFICATION, tr("Notification sound")) })
                        extraTones.filter { it.first.startsWith("notification_sound") }.forEach { (k, v) ->
                            NavigationRow(
                                title = tr("Notification sound · SIM %1\$s", k.takeLastWhile { it.isDigit() }), summary = uriName(v?.let(Uri::parse)) + tr(" · experimental"),
                                icon = Icons.Rounded.Notifications,
                                onClick = { pick(RingtoneManager.TYPE_NOTIFICATION, tr("Notification sound"), k, v?.let(Uri::parse)) },
                            )
                        }
                        NavigationRow(title = tr("Alarm sound"), summary = toneName(RingtoneManager.TYPE_ALARM), icon = Icons.Rounded.Alarm, onClick = { pick(RingtoneManager.TYPE_ALARM, tr("Alarm sound")) })
                    }
                }
                if (extraTones.isEmpty()) Hint(tr("This phone keeps one ringtone and one notification sound for all SIMs. Phones that keep one per SIM (like Samsung) show a row for each SIM here."))
            }
            item { Volumes() }
            if (!s.loaded) item { ShellLoading() }
            if (s.loaded && s.values == null) item { Hint(tr("Needs Shizuku (or root) for the settings below")) }
            if (s.values != null) {
                item {
                    SectionHeader(tr("System sounds"))
                    SettingsGroup {
                        SwitchRow(tr("Touch sounds"), s.on(TOUCH_SOUNDS), { v ->
                            write(TOUCH_SOUNDS, if (v) "1" else "0")
                            context.getSystemService(AudioManager::class.java).run { if (v) loadSoundEffects() else unloadSoundEffects() }
                        }, icon = Icons.Rounded.TouchApp, adb = s.adb(TOUCH_SOUNDS))
                        SwitchRow(tr("Dial pad tones"), s.on(DTMF), { write(DTMF, if (it) "1" else "0") }, icon = Icons.Rounded.Dialpad, adb = s.adb(DTMF))
                        SwitchRow(tr("Screen lock sound"), s.on(LOCK_SOUNDS), { write(LOCK_SOUNDS, if (it) "1" else "0") }, summary = tr("When locking and unlocking"), icon = Icons.Rounded.Lock, adb = s.adb(LOCK_SOUNDS))
                        SwitchRow(tr("Charging sound"), s.on(CHARGING_SOUNDS), { write(CHARGING_SOUNDS, if (it) "1" else "0") }, summary = tr("When a charger is connected"), icon = Icons.Rounded.BatteryChargingFull, adb = s.adb(CHARGING_SOUNDS))
                        NavigationRow(
                            title = tr("Keyboard sounds"), summary = tr("Set in your keyboard app"), icon = Icons.Rounded.Keyboard,
                            trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                            onClick = { openSystemPage(context, listOf(Settings.ACTION_INPUT_METHOD_SETTINGS), "Keyboards") },
                        )
                    }
                }
                item {
                    SectionHeader(tr("Vibration"))
                    SettingsGroup {
                        val on = s.on(VIBRATE_ON)
                        SwitchRow(tr("Vibration and haptics"), on, { write(VIBRATE_ON, if (it) "1" else "0") }, icon = Icons.Rounded.Vibration, adb = s.adb(VIBRATE_ON))
                        SwitchRow(tr("Vibrate for calls"), s.on(VIBRATE_WHEN_RINGING, false), { write(VIBRATE_WHEN_RINGING, if (it) "1" else "0") },
                            summary = tr("Vibrate while the phone rings"), icon = Icons.Rounded.Call, enabled = on, adb = s.adb(VIBRATE_WHEN_RINGING))
                        SwitchRow(tr("Vibrate first, then ring"), s.on(RAMPING_RINGER, false), { write(RAMPING_RINGER, if (it) "1" else "0") },
                            summary = tr("The ringtone gets gradually louder"), icon = Icons.Rounded.RingVolume, enabled = on, adb = s.adb(RAMPING_RINGER))
                        NavigationRow(title = tr("Notification vibration"), summary = INTENSITY_LABELS[s.intensity(Intensity.Notification)], icon = Icons.Rounded.Notifications, enabled = on, onClick = { onOpen("Sounds/notifvib") })
                        NavigationRow(title = tr("System vibration"), summary = tr("Touch, keyboard, charging"), icon = Icons.Rounded.TouchApp, enabled = on, onClick = { onOpen("Sounds/sysvib") })
                    }
                }
                item {
                    SectionHeader(tr("Vibration intensity"))
                    SettingsGroup {
                        val on = s.on(VIBRATE_ON)
                        listOf(Intensity.Ring, Intensity.Notification, Intensity.Touch, Intensity.Media, Intensity.Alarm).forEach { i ->
                            IntensityRow(s, write, i, on)
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.size(12.dp))
                SettingsGroup {
                    NavigationRow(
                        title = tr("Android's sound settings"), summary = tr("Do not disturb, spatial audio, more"),
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                        onClick = { openSystemPage(context, listOf(Settings.ACTION_SOUND_SETTINGS), "Sound") },
                    )
                }
            }
        }
    }
}

@Composable
private fun IntensityRow(s: SoundState, write: (Key, String) -> Unit, i: Intensity, enabled: Boolean) {
    val context = LocalContext.current
    val v = s.intensity(i)
    val set = s.values?.get(i.key) != null
    SliderRow(
        title = i.label, icon = i.icon, value = v, range = 0..3,
        valueLabel = INTENSITY_LABELS[v.coerceIn(0, 3)] + if (set) "" else " (default)", enabled = enabled,
        onChange = { write(i.key, it.toString()) },
        onTest = { testVibration(context, i.usage) },
    )
}

@Composable
internal fun NotificationVibrationScreen(onBack: () -> Unit) {
    val (s, write) = rememberSoundState()
    ScreenScaffold(title = tr("Notification vibration"), onBack = onBack) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp)) {
            if (!s.loaded) item { ShellLoading() }
            if (s.loaded && s.values == null) item { Hint(tr("Needs Shizuku (or root)")) }
            if (s.values != null) item {
                val on = s.on(VIBRATE_ON)
                SettingsGroup {
                    SwitchRow(tr("Vibrate for notifications"), s.intensity(Intensity.Notification) > 0,
                        { write(Intensity.Notification.key, if (it) Intensity.Notification.default().coerceAtLeast(1).toString() else "0") },
                        icon = Icons.Rounded.Notifications, enabled = on, adb = s.adb(Intensity.Notification.key))
                    IntensityRow(s, write, Intensity.Notification, on)
                    IntensityRow(s, write, Intensity.Alarm, on)
                }
                Hint(tr("Android vibrates the same way for every notification; apps can pick their own pattern. Choosing a pattern is a Samsung feature: Vendor › Samsung › Sounds and vibration."))
            }
        }
    }
}

@Composable
internal fun SystemVibrationScreen(onBack: () -> Unit) {
    val (s, write) = rememberSoundState()
    ScreenScaffold(title = tr("System vibration"), onBack = onBack) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp)) {
            if (!s.loaded) item { ShellLoading() }
            if (s.loaded && s.values == null) item { Hint(tr("Needs Shizuku (or root)")) }
            if (s.values != null) item {
                val on = s.on(VIBRATE_ON)
                SettingsGroup {
                    SwitchRow(tr("Touch feedback"), s.on(HAPTIC_FEEDBACK), { write(HAPTIC_FEEDBACK, if (it) "1" else "0") },
                        summary = tr("Vibrate when tapping buttons and long-pressing"), icon = Icons.Rounded.TouchApp, enabled = on, adb = s.adb(HAPTIC_FEEDBACK))
                    IntensityRow(s, write, Intensity.Touch, on && s.on(HAPTIC_FEEDBACK))
                    SwitchRow(tr("Keyboard vibration"), s.on(KEYBOARD_VIBRATION), { write(KEYBOARD_VIBRATION, if (it) "1" else "0") },
                        summary = tr("For keyboards that follow the system setting"), icon = Icons.Rounded.Keyboard, enabled = on, adb = s.adb(KEYBOARD_VIBRATION))
                    SwitchRow(tr("Charging vibration"), s.on(CHARGING_VIBRATION), { write(CHARGING_VIBRATION, if (it) "1" else "0") },
                        summary = tr("When a charger is connected"), icon = Icons.Rounded.BatteryChargingFull, enabled = on, adb = s.adb(CHARGING_VIBRATION))
                    IntensityRow(s, write, Intensity.Media, on)
                }
            }
        }
    }
}

/** One track with a highlight that slides to the picked mode; each mode has its icon above its name. */
@Composable
private fun RingerSelector(modes: List<RingerMode>, mode: RingerMode, onPick: (RingerMode) -> Unit) {
    val index = modes.indexOf(mode).coerceAtLeast(0)
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(96.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(6.dp),
    ) {
        val w = maxWidth / modes.size
        val x by androidx.compose.animation.core.animateDpAsState(w * index, androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 500f), label = "ringer")
        Box(
            Modifier.offset(x = x).width(w).fillMaxHeight()
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
        )
        Row(Modifier.fillMaxSize()) {
            modes.forEach { m ->
                val picked = m == mode
                val color by androidx.compose.animation.animateColorAsState(
                    if (picked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant, label = "ringerColor",
                )
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp)).clickable { onPick(m) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    Icon(
                        when (m) { RingerMode.Sound -> Icons.AutoMirrored.Rounded.VolumeUp; RingerMode.Vibrate -> Icons.Rounded.Vibration; RingerMode.Mute -> Icons.AutoMirrored.Rounded.VolumeOff },
                        contentDescription = null, tint = color, modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(m.label, style = MaterialTheme.typography.labelLarge, color = color)
                }
            }
        }
    }
}
