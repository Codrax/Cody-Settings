package com.codrutsoft.codysettings.feature.settings.bluetooth

import com.codrutsoft.codysettings.core.logging.tr

import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import androidx.core.content.ContextCompat
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.shizuku.ShellResult
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.feature.settings.helperCommand
import com.codrutsoft.codysettings.feature.settings.shell.BluetoothMain
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/** A profile's switch for one device (calls, media audio…); [policy] -1 = the device doesn't use it. */
data class BtProfile(val id: Int, val name: String, val policy: Int, val state: Int) {
    val allowed get() = policy > 0
    val connected get() = state == 2 // BluetoothProfile.STATE_CONNECTED
    val label get() = PROFILE_LABELS[name] ?: name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}

private val PROFILE_LABELS = mapOf(
    "HEADSET" to tr("Calls"),
    "A2DP" to tr("Media audio"),
    "HID_HOST" to tr("Input device"),
    "PAN" to tr("Internet sharing"),
    "MAP" to tr("Text messages"),
    "HEARING_AID" to tr("Hearing aid"),
    "LE_AUDIO" to tr("LE audio"),
    "CSIP_SET_COORDINATOR" to tr("Coordinated set"),
    "VOLUME_CONTROL" to tr("Volume control"),
)

data class BtDevice(
    val address: String,
    val name: String?,
    val alias: String?,
    /** BluetoothDevice.DEVICE_TYPE_*: 1 classic, 2 LE, 3 both. */
    val type: Int,
    val cls: Int,
    /** BluetoothDevice.BOND_*: 10 none, 11 pairing, 12 paired. */
    val bond: Int,
    val connected: Boolean,
    val battery: Int?,
    val uuids: List<String> = emptyList(),
    val metadata: Map<String, String> = emptyMap(),
    val profiles: List<BtProfile> = emptyList(),
    /** Audio device type (AudioManager.AUDIO_DEVICE_CATEGORY_*); null where Android has none. */
    val category: Int? = null,
    val categoryFixed: Boolean = false,
    /** Contacts / messages / SIM access: 0 not asked yet, 1 allowed, 2 denied. */
    val pbap: Int = 0,
    val map: Int = 0,
    val sim: Int = 0,
    val bondingApp: String? = null,
) {
    val label get() = alias?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() } ?: address
    val bonded get() = bond == BluetoothDevice.BOND_BONDED
    val kind get() = DeviceKind.of(cls)
    /** The device handles audio, so an audio device type makes sense. */
    val isAudio get() = kind.audio || profiles.any { it.policy >= 0 && it.name in setOf("A2DP", "HEADSET", "LE_AUDIO", "HEARING_AID") }
}

/** Seen during discovery. */
data class NearbyDevice(val address: String, val name: String?, val rssi: Int?, val cls: Int, val seenAt: Long) {
    val label get() = name?.takeIf { it.isNotBlank() } ?: address
}

data class CodecConfig(val type: Int, val name: String, val sampleRate: Int, val bitsPerSample: Int, val channelMode: Int, val specific1: Long)

/** The device playing audio now, its codec and what else it allows. */
data class CodecState(val device: String, val current: CodecConfig, val selectable: List<CodecConfig>)

data class BtSnapshot(
    /** BluetoothAdapter.STATE_*: 10 off, 12 on, 11/13 turning on/off. */
    val state: Int,
    val name: String?,
    val address: String?,
    val snoop: Int?,
    val snoopModes: Map<String, Int>,
    /** "Turn on automatically"; null where this Android doesn't have it. */
    val autoOn: Boolean?,
    val categories: Map<String, Int>,
    val bonded: List<BtDevice>,
    val codec: CodecState?,
) {
    val on get() = state == 12
}

/** What a device is, from its Bluetooth class; decides the icon. */
enum class DeviceKind(val label: String, val audio: Boolean = false) {
    Headphones(tr("Headphones"), true), Headset(tr("Headset"), true), Speaker(tr("Speaker"), true), Car(tr("Car kit"), true),
    Audio(tr("Audio device"), true), Phone(tr("Phone")), Computer(tr("Computer")), Watch(tr("Watch")), Keyboard(tr("Keyboard")),
    Mouse(tr("Mouse")), Gamepad(tr("Game controller")), Health(tr("Health device")), Imaging(tr("Printer or camera")), Other(tr("Device"));

    companion object {
        fun of(cls: Int): DeviceKind {
            val major = cls and 0x1F00
            val device = cls and 0x1FFC
            return when (major) {
                BluetoothClass.Device.Major.AUDIO_VIDEO -> when (device) {
                    BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES -> Headphones
                    BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET, BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE -> Headset
                    BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER, BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO,
                    BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> Speaker
                    BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO -> Car
                    else -> Audio
                }
                BluetoothClass.Device.Major.PHONE -> Phone
                BluetoothClass.Device.Major.COMPUTER -> Computer
                BluetoothClass.Device.Major.WEARABLE -> Watch
                BluetoothClass.Device.Major.PERIPHERAL -> when (cls and 0xC0) {
                    0x40 -> Keyboard // keyboard bit of the peripheral minor class
                    0x80 -> Mouse // pointing device bit
                    else -> if (cls and 0x3C == 0x08) Gamepad else Other
                }
                BluetoothClass.Device.Major.HEALTH -> Health
                BluetoothClass.Device.Major.IMAGING -> Imaging
                else -> Other
            }
        }
    }
}

/** One line of the Bluetooth on/off history (dumpsys bluetooth_manager "Enable log"). */
data class BtHistoryEntry(val time: String, val action: String, val reason: String, val app: String)

/** Bluetooth through [BluetoothMain] (shell process) plus discovery inside the app. */
object BluetoothRepository {
    private const val TAG = "Bluetooth"
    private val _snapshot = MutableStateFlow<BtSnapshot?>(null)
    val snapshot: StateFlow<BtSnapshot?> = _snapshot
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error
    private val _nearby = MutableStateFlow<Map<String, NearbyDevice>>(emptyMap())
    val nearby: StateFlow<Map<String, NearbyDevice>> = _nearby
    private val _discovering = MutableStateFlow(false)
    val discovering: StateFlow<Boolean> = _discovering

    private fun command(context: Context, args: String) = helperCommand(context, BluetoothMain::class.java) + " " + args
    private fun b64(s: String) = Base64.encodeToString(s.toByteArray(), Base64.NO_WRAP)

    suspend fun refresh(context: Context) {
        if (!ShizukuShell.isAvailable) {
            _error.value = tr("Needs Shizuku (or root) to list Bluetooth devices")
            return
        }
        val r = ShizukuShell.run(command(context, "dump"))
        if (!r.ok) {
            _error.value = r.message.ifBlank { tr("Couldn't read Bluetooth") }
            return
        }
        runCatching { parse(JSONObject(r.output.trim().lines().last { it.startsWith("{") })) }
            .onSuccess { _snapshot.value = it; _error.value = null }
            .onFailure { AppLog.e(TAG, "Couldn't parse the Bluetooth dump", it); _error.value = tr("Couldn't read Bluetooth") }
    }

    /** Full details of any device, e.g. one only seen nearby. */
    suspend fun details(context: Context, address: String): BtDevice? {
        val r = ShizukuShell.run(command(context, "device $address"))
        if (!r.ok) return null
        return runCatching { device(JSONObject(r.output.trim().lines().last { it.startsWith("{") })) }.getOrNull()
    }

    private fun parse(o: JSONObject): BtSnapshot {
        fun map(key: String) = o.optJSONObject(key)?.let { m -> m.keys().asSequence().associateWith { m.getInt(it) } }.orEmpty()
        return BtSnapshot(
            state = o.getInt("state"),
            name = o.optString("name").ifBlank { null },
            address = o.optString("address").ifBlank { null },
            snoop = if (o.has("snoop")) o.getInt("snoop") else null,
            snoopModes = map("snoopModes"),
            autoOn = if (o.has("autoOn")) o.getBoolean("autoOn") else null,
            categories = map("categories"),
            bonded = o.optJSONArray("bonded")?.let { a -> (0 until a.length()).map { device(a.getJSONObject(it)) } }.orEmpty(),
            codec = o.optJSONObject("codec")?.let { c ->
                CodecState(
                    c.getString("device"),
                    codec(c.getJSONObject("current")),
                    c.getJSONArray("selectable").let { a -> (0 until a.length()).map { codec(a.getJSONObject(it)) } },
                )
            },
        )
    }

    private fun codec(o: JSONObject) = CodecConfig(
        o.getInt("type"), o.getString("name"), o.getInt("sampleRate"), o.getInt("bitsPerSample"), o.getInt("channelMode"), o.getLong("specific1"),
    )

    private fun device(o: JSONObject): BtDevice {
        fun str(k: String) = o.optString(k).ifBlank { null }
        fun strings(a: JSONArray?) = a?.let { (0 until it.length()).map(it::getString) }.orEmpty()
        return BtDevice(
            address = o.getString("address"),
            name = str("name"),
            alias = str("alias"),
            type = o.optInt("type"),
            cls = o.optInt("class"),
            bond = o.optInt("bond", BluetoothDevice.BOND_NONE),
            connected = o.optBoolean("connected"),
            battery = if (o.has("battery")) o.getInt("battery") else null,
            uuids = strings(o.optJSONArray("uuids")),
            metadata = o.optJSONObject("metadata")?.let { m -> m.keys().asSequence().associateWith { m.getString(it) } }.orEmpty(),
            profiles = o.optJSONArray("profiles")?.let { a ->
                (0 until a.length()).map { a.getJSONObject(it) }.map { BtProfile(it.getInt("id"), it.getString("name"), it.getInt("policy"), it.getInt("state")) }
            }.orEmpty(),
            category = if (o.has("category")) o.getInt("category") else null,
            categoryFixed = o.optBoolean("categoryFixed"),
            pbap = o.optInt("pbap"),
            map = o.optInt("map"),
            sim = o.optInt("sim"),
            bondingApp = str("bondingApp"),
        )
    }

    private suspend fun helper(context: Context, what: String, args: String) =
        ShizukuShell.run(command(context, args)).also { log(what, it) }

    suspend fun connect(context: Context, address: String) = helper(context, "connect", "connect $address")
    suspend fun disconnect(context: Context, address: String) = helper(context, "disconnect", "disconnect $address")
    suspend fun pair(context: Context, address: String): ShellResult {
        stopDiscovery(context) // pairing works better without a scan running
        return helper(context, "pair", "pair $address")
    }
    suspend fun unpair(context: Context, address: String) = helper(context, "unpair", "unpair $address")
    suspend fun rename(context: Context, address: String, name: String) = helper(context, "rename", "rename $address ${b64(name)}")
    suspend fun setPolicy(context: Context, address: String, profile: Int, on: Boolean) =
        helper(context, "profile $profile", "policy $address $profile ${if (on) "on" else "off"}")
    suspend fun setCategory(context: Context, address: String, category: Int) = helper(context, "audio type", "category $address $category")
    suspend fun setAccess(context: Context, address: String, which: String, on: Boolean) =
        helper(context, "access $which", "access $address $which ${if (on) "on" else "off"}")
    suspend fun setSnoop(context: Context, mode: Int) = helper(context, "snoop", "snoop $mode")
    suspend fun setAutoOn(context: Context, on: Boolean) = helper(context, "auto on", "autoon ${if (on) "on" else "off"}")
    suspend fun setPhoneName(context: Context, name: String) = helper(context, "name", "setname ${b64(name)}")
    suspend fun setCodec(context: Context, changes: JSONObject) = helper(context, "codec", "codec ${b64(changes.toString())}")

    /** Off, wait until it's really off, then on again. */
    suspend fun restart(): ShellResult = ShizukuShell.run(
        "cmd bluetooth_manager disable && cmd bluetooth_manager wait-for-state:STATE_OFF; cmd bluetooth_manager enable && cmd bluetooth_manager wait-for-state:STATE_ON",
    ).also { log("restart", it) }

    /** Who turned Bluetooth on or off, newest first. */
    suspend fun history(): List<BtHistoryEntry>? {
        val r = ShizukuShell.run("dumpsys bluetooth_manager")
        if (!r.ok) return null
        val lines = r.output.lines()
        val start = lines.indexOfFirst { it.trim().startsWith("Enable log") }
        if (start < 0) return emptyList()
        return lines.drop(start + 1)
            .dropWhile { it.isBlank() || it.trim().startsWith("TIMESTAMP") || it.trim().startsWith("---") }
            .takeWhile { it.isNotBlank() }
            .mapNotNull { line ->
                val p = line.trim().split(Regex("\\s+"), limit = 5)
                if (p.size < 4) null else BtHistoryEntry("${p[0]} ${p[1]}", p[2], p[3], p.getOrElse(4) { "" }.trim())
            }
            .reversed()
    }

    // ---------------------------------------------------------------- discovery (inside the app)

    private var receiver: BroadcastReceiver? = null

    /** Lets the app scan and read names; given through Shizuku, no prompt. */
    private suspend fun ensurePermissions(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val needed = listOf("android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT")
            .filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        needed.forEach { ShizukuShell.run("pm grant ${context.packageName} $it") }
        return needed.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }

    @SuppressLint("MissingPermission")
    suspend fun startDiscovery(context: Context) {
        if (!ensurePermissions(context)) {
            _error.value = tr("Couldn't get permission to scan for devices")
            return
        }
        val app = context.applicationContext
        if (receiver == null) {
            val r = object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    when (intent.action) {
                        BluetoothDevice.ACTION_FOUND -> {
                            val d = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                            else @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                            d ?: return
                            val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt().takeIf { it != Short.MIN_VALUE.toInt() }
                            val name = intent.getStringExtra(BluetoothDevice.EXTRA_NAME) ?: runCatching { d.name }.getOrNull()
                            // BluetoothClass.hashCode() is the raw class number.
                            val cls = runCatching { d.bluetoothClass?.hashCode() ?: 0 }.getOrDefault(0)
                            _nearby.update { it + (d.address to NearbyDevice(d.address, name, rssi, cls, System.currentTimeMillis())) }
                        }
                        android.bluetooth.BluetoothAdapter.ACTION_DISCOVERY_STARTED -> _discovering.value = true
                        android.bluetooth.BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> _discovering.value = false
                    }
                }
            }
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(android.bluetooth.BluetoothAdapter.ACTION_DISCOVERY_STARTED)
                addAction(android.bluetooth.BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            }
            // Sent by the Bluetooth app, not the system, so the receiver has to be exported.
            ContextCompat.registerReceiver(app, r, filter, ContextCompat.RECEIVER_EXPORTED)
            receiver = r
        }
        // Drop devices not heard from in a while.
        val cutoff = System.currentTimeMillis() - 60_000
        _nearby.update { m -> m.filterValues { it.seenAt >= cutoff } }
        val adapter = app.getSystemService(BluetoothManager::class.java)?.adapter ?: return
        runCatching { if (!adapter.isDiscovering) adapter.startDiscovery() }.onFailure { AppLog.w(TAG, "Discovery failed: ${it.message}") }
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery(context: Context) {
        runCatching { context.getSystemService(BluetoothManager::class.java)?.adapter?.cancelDiscovery() }
    }

    fun clearNearby() = _nearby.update { emptyMap() }

    private fun log(what: String, r: ShellResult) {
        if (r.ok) AppLog.i(TAG, "Bluetooth $what: done") else AppLog.w(TAG, "Bluetooth $what failed: ${r.message}")
    }
}

/** Developer-option properties, with the values this Android's own Settings app uses. */
enum class BtProperty(
    val key: String,
    val title: String,
    val summary: String,
    /** (value, label) choices; null = an on/off switch stored as "true"/"false". */
    val choices: List<Pair<String, String>>? = null,
    /** Only shown when this read-only property is "true" (hardware support). */
    val onlyIf: String? = null,
) {
    StackLog(
        "persist.log.tag.bluetooth", tr("Bluetooth stack log level"), tr("How much the Bluetooth stack writes to the log"),
        listOf("" to tr("Default"), "verbose" to tr("Verbose"), "debug" to tr("Debug"), "info" to tr("Info"), "warn" to tr("Warn"), "error" to tr("Error")),
    ),
    SnoopSocket("persist.bluetooth.btsnoopsocket.enabled", tr("HCI snoop log socket"), tr("Stream the HCI snoop log over a socket (for live capture tools)")),
    ShowNoName("persist.bluetooth.showdeviceswithoutnames", tr("Show devices without names"), tr("List nearby devices that only have an address")),
    DisableAbsVol("persist.bluetooth.disableabsvol", tr("Disable absolute volume"), tr("Phone and device keep separate volumes; helps with too loud/quiet devices")),
    Avrcp(
        "persist.bluetooth.avrcpversion", tr("AVRCP version"), tr("Remote control protocol version"),
        listOf("" to tr("Default (1.5)"), "avrcp13" to tr("AVRCP 1.3"), "avrcp14" to tr("AVRCP 1.4"), "avrcp15" to tr("AVRCP 1.5"), "avrcp16" to tr("AVRCP 1.6")),
    ),
    Map(
        "persist.bluetooth.mapversion", tr("MAP version"), tr("Message access protocol version"),
        listOf("" to tr("Default (1.4)"), "map12" to tr("MAP 1.2"), "map13" to tr("MAP 1.3"), "map14" to tr("MAP 1.4")),
    ),
    MaxAudio(
        "persist.bluetooth.maxconnectedaudiodevices", tr("Maximum connected audio devices"), tr("How many audio devices can be connected at once"),
        listOf("" to tr("Default")) + (1..5).map { "$it" to "$it" },
    ),
    A2dpOffload(
        "persist.bluetooth.a2dp_offload.disabled", tr("Disable A2DP hardware offload"), tr("Encode audio on the CPU instead of the Bluetooth chip"),
        onlyIf = "bluetooth.a2dp_offload.supported",
    ),
    LeAudioOffload(
        "persist.bluetooth.leaudio_offload.disabled", tr("Disable LE audio hardware offload"), tr("Encode LE audio on the CPU instead of the Bluetooth chip"),
        onlyIf = "bluetooth.leaudio_offload.supported",
    ),
    LeAudioAllowList("persist.bluetooth.leaudio.bypass_allow_list", tr("Bypass LE audio allowlist"), tr("Use LE audio even with devices not on Google's list")),
    DualMode("persist.bluetooth.enable_dual_mode_audio", tr("Dual mode audio"), tr("Use classic and LE audio together on devices that support both")),
    ;

    companion object {
        /** Current values of every property (missing = ""), plus the [onlyIf] ones. */
        suspend fun read(): kotlin.collections.Map<String, String> {
            val keys = entries.map { it.key } + entries.mapNotNull { it.onlyIf }
            val r = ShizukuShell.run(keys.joinToString("; ") { "echo \"$it=$(getprop $it)\"" })
            return r.output.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
        }

        /** Sets [value] and reads it back: plain shell may not be allowed to change persist.bluetooth.*. */
        suspend fun write(p: BtProperty, value: String): ShellResult {
            val quoted = "'" + value.replace("'", "") + "'"
            val extra = if (p == StackLog) "; setprop log.tag.bluetooth $quoted" else "" // Settings sets both
            val r = ShizukuShell.run("setprop ${p.key} $quoted$extra; getprop ${p.key}")
            val now = r.output.trim().lines().lastOrNull().orEmpty()
            return if (now == value) ShellResult(0, "ok", "")
            else ShellResult(1, "", if (ShizukuShell.usesSu) r.message else tr("Android only lets root (or its Settings app) change this"))
        }
    }
}
