package com.codrutsoft.codysettings.feature.settings.shell

import android.bluetooth.BluetoothDevice
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelUuid
import android.os.Process
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Reads and changes Bluetooth devices. Like [WifiMain], Shizuku starts it in the shell process,
 * which holds BLUETOOTH_PRIVILEGED: unpairing, renaming, profile switches and device metadata have
 * no shell command and aren't open to apps.
 *
 * Usage: `CLASSPATH=<apk> app_process /system/bin <this class> <command>`
 * - `dump`: one JSON object (adapter, bonded devices with profiles, audio types, codec)
 * - `device <address>`: the same details for any device (e.g. a nearby one)
 * - `connect|disconnect|pair|unpair <address>`, `rename <address> <base64 name>`
 * - `policy <address> <profile id> on|off`: a profile switch (calls, media audio…)
 * - `category <address> <id>`: audio device type
 * - `access <address> pbap|map|sim on|off`: contacts / messages / SIM access
 * - `snoop <mode>`, `autoon on|off`, `codec <base64 json>`
 * Prints `ok` on success; errors go to stderr with exit code 1.
 */
object BluetoothMain {
    private const val PKG = "com.android.shell"
    private const val POLICY_ALLOWED = 100
    private const val POLICY_FORBIDDEN = 0
    private const val ACCESS_ALLOWED = 1
    private const val ACCESS_REJECTED = 2

    private val source: Any by lazy {
        val b = Class.forName("android.content.AttributionSource\$Builder").getConstructor(Int::class.java).newInstance(Process.myUid())
        b.javaClass.getMethod("setPackageName", String::class.java).invoke(b, PKG)
        b.javaClass.getMethod("build").invoke(b)!!
    }

    private fun service(name: String): IBinder =
        Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, name) as IBinder?
            ?: error("no $name service")

    private fun asInterface(cls: String, binder: IBinder): Any =
        Class.forName("$cls\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!

    private val manager: Any by lazy { asInterface("android.bluetooth.IBluetoothManager", service("bluetooth_manager")) }

    /** The adapter service; it only exists while Bluetooth is on. */
    private val bluetooth: Any by lazy {
        val callback = asInterface("android.bluetooth.IBluetoothManagerCallback", Binder())
        val binder = call(manager, "registerAdapter", callback) as IBinder? ?: error("Bluetooth is off")
        asInterface("android.bluetooth.IBluetooth", binder)
    }

    private val audio: Any? by lazy { runCatching { asInterface("android.media.IAudioService", service("audio")) }.getOrNull() }

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            when (args.getOrNull(0)) {
                "dump" -> println(dump())
                "device" -> println(deviceJson(device(args[1]), full = true))
                "connect" -> call(bluetooth, "connectAllEnabledProfiles", device(args[1]), source).also { println("ok") }
                "disconnect" -> call(bluetooth, "disconnectAllEnabledProfiles", device(args[1]), source).also { println("ok") }
                "pair" -> check(call(bluetooth, "createBond", device(args[1]), 0, source) == true) { "pairing didn't start" }.also { println("ok") }
                "unpair" -> check(call(bluetooth, "removeBond", device(args[1]), source) == true) { "couldn't unpair" }.also { println("ok") }
                "rename" -> call(bluetooth, "setRemoteAlias", device(args[1]), String(Base64.decode(args[2], Base64.DEFAULT)), source).also { println("ok") }
                "policy" -> setPolicy(device(args[1]), args[2].toInt(), args[3] == "on").also { println("ok") }
                "category" -> check(call(audio ?: error("no audio service"), "setBluetoothAudioDeviceCategory", args[1], args[2].toInt()) == true) {
                    "Android didn't accept it"
                }.also { println("ok") }
                "access" -> setAccess(device(args[1]), args[2], args[3] == "on").also { println("ok") }
                "snoop" -> call(manager, "setBtHciSnoopLogMode", args[1].toInt()).also { println("ok") }
                "setname" -> call(manager, "setName", String(Base64.decode(args[1], Base64.DEFAULT)), source).also { println("ok") }
                "autoon" -> call(manager, "setAutoOnEnabled", args[1] == "on").also { println("ok") }
                "codec" -> setCodec(JSONObject(String(Base64.decode(args[1], Base64.DEFAULT)))).also { println("ok") }
                "pan" -> {
                    // Bluetooth tethering (PAN = profile 5): on/off and the devices using it.
                    val pan = profile(5) ?: error("This phone has no Bluetooth tethering")
                    val o = JSONObject().put("on", call(pan, "isTetheringOn", source) == true)
                    val devices = JSONArray()
                    @Suppress("UNCHECKED_CAST")
                    (runCatching { call(pan, "getConnectedDevices", source) as List<BluetoothDevice> }.getOrDefault(emptyList())).forEach { d ->
                        devices.put(JSONObject().put("address", d.address).put("name", runCatching { call(bluetooth, "getRemoteName", d, source) }.getOrNull()?.toString().orEmpty()))
                    }
                    println(o.put("devices", devices))
                }
                "methods" -> {
                    val cls = Class.forName(args[1])
                    cls.methods.filter { args.size < 3 || Regex(args[2], RegexOption.IGNORE_CASE).containsMatchIn(it.name) }
                        .forEach { m -> println("${m.name}(${m.parameterTypes.joinToString { it.simpleName }}): ${m.returnType.simpleName}") }
                }
                else -> {
                    System.err.println("usage: dump | device <address> | connect|disconnect|pair|unpair <address> | …")
                    exitProcess(2)
                }
            }
        } catch (t: Throwable) {
            val cause = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
            System.err.println("error: ${cause.message ?: cause}")
            exitProcess(1)
        }
        exitProcess(0)
    }

    private fun call(target: Any, name: String, vararg args: Any?): Any? {
        val m = target.javaClass.methods.firstOrNull { it.name == name && it.parameterCount == args.size }
            ?: error("this Android has no $name(${args.size})")
        return m.invoke(target, *args)
    }

    private fun device(address: String): BluetoothDevice {
        val c = BluetoothDevice::class.java.getDeclaredConstructor(String::class.java)
        c.isAccessible = true
        return c.newInstance(address.uppercase())
    }

    // ---------------------------------------------------------------- reading

    private fun dump(): JSONObject {
        val out = JSONObject()
        val state = call(manager, "getState") as Int
        out.put("state", state)
        runCatching { out.put("name", call(manager, "getName", source)) }
        runCatching { out.put("address", call(manager, "getAddress", source)) }
        runCatching { out.put("snoop", call(manager, "getBtHciSnoopLogMode")) }
        runCatching {
            if (call(manager, "isAutoOnSupported") == true) out.put("autoOn", call(manager, "isAutoOnEnabled"))
        }
        out.put("categories", categories())
        // BluetoothAdapter.BT_SNOOP_LOG_MODE_*, as this Android numbers them.
        out.put("snoopModes", JSONObject().apply {
            Class.forName("android.bluetooth.BluetoothAdapter").declaredFields
                .filter { it.name.startsWith("BT_SNOOP_LOG_MODE_") && it.type == Int::class.javaPrimitiveType }
                .forEach { f -> f.isAccessible = true; put(f.name.removePrefix("BT_SNOOP_LOG_MODE_"), f.getInt(null)) }
        })
        if (state != STATE_ON) return out
        runCatching { out.put("discovering", call(bluetooth, "isDiscovering", source)) }
        val bonded = JSONArray()
        @Suppress("UNCHECKED_CAST")
        (call(bluetooth, "getBondedDevices", source) as List<BluetoothDevice>).forEach { bonded.put(deviceJson(it, full = true)) }
        out.put("bonded", bonded)
        runCatching { codecJson()?.let { out.put("codec", it) } }
        return out
    }

    private fun deviceJson(d: BluetoothDevice, full: Boolean): JSONObject {
        val o = JSONObject().put("address", d.address)
        fun put(key: String, read: () -> Any?) = runCatching { read()?.let { o.put(key, it) } }
        put("name") { call(bluetooth, "getRemoteName", d, source) }
        put("alias") { call(bluetooth, "getRemoteAlias", d, source) }
        put("type") { call(bluetooth, "getRemoteType", d, source) }
        put("class") { call(bluetooth, "getRemoteClass", d, source) }
        put("bond") { call(bluetooth, "getBondState", d, source) }
        put("connected") { (call(bluetooth, "getConnectionState", d, source) as Int) != 0 }
        put("battery") { (call(bluetooth, "getBatteryLevel", d, source) as Int).takeIf { it >= 0 } }
        if (!full) return o
        put("uuids") {
            @Suppress("UNCHECKED_CAST")
            JSONArray((call(bluetooth, "getRemoteUuids", d, source) as List<ParcelUuid>?).orEmpty().map { it.toString() })
        }
        put("metadata") { metadata(d) }
        put("profiles") { profiles(d) }
        put("category") { audio?.let { a -> call(a, "getBluetoothAudioDeviceCategory", d.address) } }
        put("categoryFixed") { audio?.let { a -> call(a, "isBluetoothAudioDeviceCategoryFixed", d.address) } }
        put("pbap") { call(bluetooth, "getPhonebookAccessPermission", d, source) }
        put("map") { call(bluetooth, "getMessageAccessPermission", d, source) }
        put("sim") { call(bluetooth, "getSimAccessPermission", d, source) }
        put("bondingApp") { call(bluetooth, "getPackageNameOfBondingApplication", d, source) }
        return o
    }

    /** Every METADATA_* key this Android defines that the device has a value for, by name. */
    private fun metadata(d: BluetoothDevice): JSONObject {
        val o = JSONObject()
        BluetoothDevice::class.java.fields
            .filter { it.name.startsWith("METADATA_") && it.type == Int::class.javaPrimitiveType && it.name != "METADATA_MAX_LENGTH" }
            .forEach { f ->
                runCatching {
                    val bytes = call(bluetooth, "getMetadata", d, f.getInt(null), source) as ByteArray?
                    if (bytes != null && bytes.isNotEmpty()) o.put(f.name.removePrefix("METADATA_"), String(bytes))
                }
            }
        return o
    }

    /** The profiles this phone supports, each with its switch and state for [d]. */
    private fun profiles(d: BluetoothDevice): JSONArray {
        val out = JSONArray()
        val ids = call(bluetooth, "getSupportedProfiles", source) as IntArray
        loadProfiles(ids)
        for (id in ids) {
            val service = profile(id) ?: continue
            runCatching {
                val policy = call(service, "getConnectionPolicy", d, source) as Int
                val state = call(service, "getConnectionState", d, source) as Int
                out.put(JSONObject().put("id", id).put("name", profileName(id)).put("policy", policy).put("state", state))
            }
        }
        return out
    }

    private val profileCache = HashMap<Int, Any?>()

    /** The service behind profile [id] (A2DP, headset…), or null when it isn't running. */
    private fun profile(id: Int): Any? {
        if (id !in profileCache) loadProfiles(intArrayOf(id))
        return profileCache[id]
    }

    /**
     * Asks for all [ids] at once and waits up to [timeoutMs] in total: profiles that aren't running
     * never answer, so waiting for each in turn would take seconds.
     */
    private fun loadProfiles(ids: IntArray, timeoutMs: Long = 1_500) {
        val wanted = ids.filter { it !in profileCache }
        if (wanted.isEmpty()) return
        val latch = CountDownLatch(wanted.size)
        val replies = java.util.concurrent.ConcurrentHashMap<Int, IBinder>()
        wanted.forEach { id ->
            val callback = object : Binder() {
                override fun onTransact(code: Int, data: Parcel, replyParcel: Parcel?, flags: Int): Boolean {
                    if (code != FIRST_CALL_TRANSACTION) return super.onTransact(code, data, replyParcel, flags)
                    data.enforceInterface("android.bluetooth.IBluetoothProfileCallback")
                    data.readStrongBinder()?.let { replies[id] = it }
                    latch.countDown()
                    return true
                }
            }
            runCatching { call(bluetooth, "getProfileOneway", id, asInterface("android.bluetooth.IBluetoothProfileCallback", callback)) }
                .onFailure { latch.countDown() }
        }
        latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        wanted.forEach { id ->
            profileCache[id] = replies[id]?.let { b -> runCatching { asInterface(b.interfaceDescriptor!!, b) }.getOrNull() }
        }
    }

    private fun profileName(id: Int): String = runCatching {
        Class.forName("android.bluetooth.BluetoothProfile").getMethod("getProfileName", Int::class.java).invoke(null, id) as String
    }.getOrDefault("PROFILE_$id")

    /** AudioManager.AUDIO_DEVICE_CATEGORY_* as this Android names them. */
    private fun categories(): JSONObject {
        val o = JSONObject()
        Class.forName("android.media.AudioManager").fields
            .filter { it.name.startsWith("AUDIO_DEVICE_CATEGORY_") && it.type == Int::class.javaPrimitiveType }
            .forEach { o.put(it.name.removePrefix("AUDIO_DEVICE_CATEGORY_"), it.getInt(null)) }
        return o
    }

    // ---------------------------------------------------------------- codec (the active A2DP device)

    private val a2dp: Any? get() = profile(A2DP)

    private fun codecJson(): JSONObject? {
        val a = a2dp ?: return null
        val active = call(a, "getActiveDevice", source) as BluetoothDevice? ?: return null
        val status = call(a, "getCodecStatus", active, source) ?: return null
        val current = status.javaClass.getMethod("getCodecConfig").invoke(status) ?: return null
        @Suppress("UNCHECKED_CAST")
        val selectable = status.javaClass.getMethod("getCodecsSelectableCapabilities").invoke(status) as List<Any>
        return JSONObject()
            .put("device", active.address)
            .put("current", configJson(current))
            .put("selectable", JSONArray(selectable.map(::configJson)))
    }

    private fun configJson(c: Any): JSONObject {
        fun get(name: String) = c.javaClass.getMethod(name).invoke(c)
        val type = get("getCodecType") as Int
        val name = runCatching {
            c.javaClass.getMethod("getCodecName", Int::class.java).invoke(null, type) as String
        }.getOrElse { runCatching { get("getCodecName") as String }.getOrDefault("Codec $type") }
        return JSONObject()
            .put("type", type)
            .put("name", name)
            .put("sampleRate", get("getSampleRate"))
            .put("bitsPerSample", get("getBitsPerSample"))
            .put("channelMode", get("getChannelMode"))
            .put("specific1", get("getCodecSpecific1"))
    }

    /** Asks for a codec setup (any field left out keeps the current value). */
    private fun setCodec(o: JSONObject) {
        val a = a2dp ?: error("no A2DP")
        val active = call(a, "getActiveDevice", source) as BluetoothDevice? ?: error("no audio device is playing")
        val cur = codecJson()?.getJSONObject("current") ?: error("no codec info")
        val b = Class.forName("android.bluetooth.BluetoothCodecConfig\$Builder").getConstructor().newInstance()
        fun set(name: String, type: Class<*>, value: Any) = b.javaClass.getMethod(name, type).invoke(b, value)
        set("setCodecType", Int::class.javaPrimitiveType!!, o.optInt("type", cur.getInt("type")))
        set("setCodecPriority", Int::class.javaPrimitiveType!!, CODEC_PRIORITY_HIGHEST)
        set("setSampleRate", Int::class.javaPrimitiveType!!, o.optInt("sampleRate", cur.getInt("sampleRate")))
        set("setBitsPerSample", Int::class.javaPrimitiveType!!, o.optInt("bitsPerSample", cur.getInt("bitsPerSample")))
        set("setChannelMode", Int::class.javaPrimitiveType!!, o.optInt("channelMode", cur.getInt("channelMode")))
        set("setCodecSpecific1", Long::class.javaPrimitiveType!!, o.optLong("specific1", cur.getLong("specific1")))
        val config = b.javaClass.getMethod("build").invoke(b)
        call(a, "setCodecConfigPreference", active, config, source)
    }

    // ---------------------------------------------------------------- changes

    private fun setPolicy(d: BluetoothDevice, id: Int, on: Boolean) {
        val service = profile(id) ?: error("${profileName(id)} isn't running")
        check(call(service, "setConnectionPolicy", d, if (on) POLICY_ALLOWED else POLICY_FORBIDDEN, source) == true) {
            "Android didn't accept it"
        }
    }

    private fun setAccess(d: BluetoothDevice, which: String, on: Boolean) {
        val method = when (which) {
            "pbap" -> "setPhonebookAccessPermission"
            "map" -> "setMessageAccessPermission"
            "sim" -> "setSimAccessPermission"
            else -> error("unknown access $which")
        }
        check(call(bluetooth, method, d, if (on) ACCESS_ALLOWED else ACCESS_REJECTED, source) == true) { "Android didn't accept it" }
    }

    private const val STATE_ON = 12 // BluetoothAdapter.STATE_ON
    private const val A2DP = 2 // BluetoothProfile.A2DP
    private const val CODEC_PRIORITY_HIGHEST = 1000 * 1000 // BluetoothCodecConfig.CODEC_PRIORITY_HIGHEST
}
