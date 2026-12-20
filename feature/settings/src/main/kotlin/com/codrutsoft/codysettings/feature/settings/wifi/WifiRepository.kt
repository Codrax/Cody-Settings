package com.codrutsoft.codysettings.feature.settings.wifi

import android.os.Build
import kotlinx.coroutines.delay
import com.codrutsoft.codysettings.core.logging.tr

import android.content.Context
import android.util.Base64
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.shizuku.ShellResult
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.feature.settings.helperCommand
import com.codrutsoft.codysettings.feature.settings.shell.WifiMain
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Security as shown to the user. [group] decides which scan results and saved networks are the same network. */
enum class WifiSecurity(val label: String, val group: Int) {
    Open(tr("Open"), 0),
    Owe(tr("Enhanced open"), 0),
    Wep("WEP", 1),
    Wpa("WPA", 2),
    Wpa2("WPA2", 2),
    Wpa3("WPA3", 2),
    Wpa2Wpa3("WPA2/WPA3", 2),
    Enterprise(tr("Enterprise"), 3),
    Other(tr("Other"), 4);

    val needsPassword get() = group == 1 || group == 2

    companion object {
        /** From a scan result's capabilities, e.g. "[WPA2-PSK-CCMP][RSN-PSK-CCMP][ESS]". */
        fun fromCaps(caps: String): WifiSecurity = when {
            "EAP" in caps -> Enterprise
            "SAE" in caps && "PSK" in caps -> Wpa2Wpa3
            "SAE" in caps -> Wpa3
            "RSN-PSK" in caps || "WPA2-PSK" in caps -> Wpa2
            "PSK" in caps -> Wpa
            "WEP" in caps -> Wep
            "OWE" in caps -> Owe
            else -> Open
        }

        /** From WifiConfiguration.SECURITY_TYPE_*. */
        fun fromType(type: Int): WifiSecurity = when (type) {
            0 -> Open
            1 -> Wep
            2 -> Wpa2
            4 -> Wpa3
            6 -> Owe
            3, 5, 9 -> Enterprise
            else -> Other
        }
    }
}

/** [width]: ScanResult.CHANNEL_WIDTH_*; [standard]: ScanResult.WIFI_STANDARD_* (0 unknown). */
data class AccessPoint(val bssid: String, val frequency: Int, val rssi: Int, val width: Int = -1, val standard: Int = 0)

data class Connection(
    val ssid: String,
    val bssid: String?,
    val networkId: Int,
    val rssi: Int,
    val frequency: Int,
    val ip: String?,
    val prefix: Int?,
    val gateway: String?,
    val dns: List<String>,
    val mac: String?,
    val routerPage: String?,
    val standard: Int = 0,
    val txMbps: Int? = null,
    val rxMbps: Int? = null,
    val maxTxMbps: Int? = null,
    val maxRxMbps: Int? = null,
    /** Android's own 0–100 rating of the connection. */
    val score: Int? = null,
    /** The network wants you to sign in on a web page first (hotels, airports…). */
    val captive: Boolean = false,
    /** Android checked that it reaches the internet. */
    val validated: Boolean? = null,
    val netId: Int? = null,
)

data class IpSettings(val static: Boolean, val address: String, val prefix: String, val gateway: String, val dns1: String, val dns2: String)

enum class ProxyMode(val label: String, val wire: String) { None(tr("None"), "NONE"), Manual(tr("Manual"), "STATIC"), Pac(tr("Auto-config"), "PAC") }

data class ProxySettings(val mode: ProxyMode, val host: String, val port: String, val exclusion: String, val pac: String)

data class SavedNetwork(
    val id: Int,
    val ssid: String,
    val security: WifiSecurity,
    val autojoin: Boolean,
    /** False where this Android has no per-network auto connect or MAC setting. */
    val hasAutojoin: Boolean,
    val hasMacRandom: Boolean,
    /** 0 = automatic, 1 = metered, 2 = not metered (WifiConfiguration.METERED_OVERRIDE_*). */
    val metered: Int,
    /** 0 = device MAC, anything else randomized (WifiConfiguration.RANDOMIZATION_*). */
    val macRandom: Int,
    val hidden: Boolean,
    /** Null when this phone doesn't hand out saved passwords. */
    val password: String?,
    /** Null when this Android version has no such setting. */
    val sendHostname: Boolean?,
    val ip: IpSettings,
    val proxy: ProxySettings,
    /** Milliseconds since 1970; null where this phone doesn't keep it. */
    val lastConnected: Long? = null,
    val lastDisconnected: Long? = null,
    val lastUpdated: Long? = null,
    val timesConnected: Int? = null,
    val addedBy: String? = null,
    val changedBy: String? = null,
    val everConnected: Boolean? = null,
    val everInternet: Boolean? = null,
    val portalSeen: Boolean? = null,
    /** Why Android stopped connecting to it for now, e.g. wrong password. */
    val disabledReason: String? = null,
)

/** A network as listed: what's nearby, what's saved, or both. */
data class WifiNetwork(
    val ssid: String,
    val security: WifiSecurity,
    /** Strongest access point in range, null if not nearby. */
    val ap: AccessPoint?,
    val saved: SavedNetwork?,
    val connected: Boolean,
) {
    val key get() = "$ssid\u0000${security.group}"
    val nearby get() = ap != null
}

data class WifiSnapshot(
    val enabled: Boolean,
    val connection: Connection?,
    val nearby: List<WifiNetwork>,
    val saved: List<WifiNetwork>,
    /** Hotspot 2.0 (Passpoint); null where this Android can't change it. */
    val passpoint: Boolean?,
    /** Whether WEP networks may be used; null where this Android has no such setting. */
    val wepAllowed: Boolean?,
    /** ScanResult.WIFI_STANDARD_* by name. */
    val standards: Map<String, Int> = emptyMap(),
) {
    val connected: WifiNetwork? get() = (nearby + saved).firstOrNull { it.connected }
    fun find(key: String): WifiNetwork? = (nearby + saved).filter { it.key == key }.maxByOrNull { (if (it.saved != null) 2 else 0) + (if (it.ap != null) 1 else 0) }
}

/** Wi-Fi networks through [WifiMain], run in the shell process. Shared by the Wi-Fi list and a network's page. */
object WifiRepository {
    private const val TAG = "Wifi"
    private val _snapshot = MutableStateFlow<WifiSnapshot?>(null)
    val snapshot: StateFlow<WifiSnapshot?> = _snapshot
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private fun command(context: Context, args: String) = helperCommand(context, WifiMain::class.java) + " " + args

    /** Re-reads everything; with [scan], asks for a fresh scan first (results show up on a later refresh). */
    suspend fun refresh(context: Context, scan: Boolean = false) {
        if (!ShizukuShell.isAvailable) {
            _error.value = tr("Couldn't read Wi-Fi networks")
            return
        }
        if (scan) ShizukuShell.run(if (Build.VERSION.SDK_INT >= 30) "cmd wifi start-scan" else command(context, "scan"))
        val r = ShizukuShell.run(command(context, "dump"))
        if (!r.ok) {
            AppLog.w(TAG, "dump failed: ${r.message}")
            _error.value = tr("Couldn't read Wi-Fi networks")
            return
        }
        runCatching { parse(JSONObject(r.output)) }
            .onSuccess {
                _snapshot.value = it
                _error.value = null
            }
            .onFailure {
                AppLog.e(TAG, "Couldn't parse the Wi-Fi dump", it)
                _error.value = tr("Couldn't read Wi-Fi networks")
            }
    }

    private val _scanning = MutableStateFlow(false)
    /** A scan is running (results arrive a few seconds after it starts). */
    val scanning: StateFlow<Boolean> = _scanning

    /** Asks for a fresh scan, waits for the results, then re-reads. */
    suspend fun scan(context: Context) {
        if (_scanning.value) return
        _scanning.value = true
        try {
            refresh(context, scan = true)
            delay(3_000)
            refresh(context)
        } finally {
            _scanning.value = false
        }
    }

    suspend fun save(context: Context, changes: JSONObject) = run(context, "save", changes)
    suspend fun add(context: Context, network: JSONObject) = run(context, "add", network)
    suspend fun connect(context: Context, id: Int) = ShizukuShell.run(command(context, "connect $id")).also { log("connect $id", it) }
    suspend fun forget(context: Context, id: Int) = ShizukuShell.run(command(context, "forget $id")).also { log("forget $id", it) }
    suspend fun setPasspoint(context: Context, on: Boolean) = ShizukuShell.run(command(context, "passpoint ${if (on) "on" else "off"}")).also { log("passpoint $on", it) }
    /** Opens the network's sign-in page (Android's captive portal login). */
    suspend fun signIn(context: Context, netId: Int) = ShizukuShell.run(command(context, "portal $netId")).also { log("sign in", it) }
    suspend fun restartSubsystem(context: Context) = ShizukuShell.run(command(context, "restart")).also { log("restart", it) }
    suspend fun setWepAllowed(context: Context, on: Boolean) = ShizukuShell.run(command(context, "wep ${if (on) "on" else "off"}")).also { log("wep $on", it) }

    /** Reads every [WifiAdvanced] switch: the helper's ones and the settings-table ones. */
    suspend fun readAdvanced(context: Context): Map<String, AdvancedValue> {
        val out = mutableMapOf<String, AdvancedValue>()
        val helper = ShizukuShell.run(command(context, "adv"))
        if (helper.ok) runCatching {
            val o = JSONObject(helper.output.trim().lines().last { it.startsWith("{") })
            o.keys().forEach { out[it] = AdvancedValue(o.getBoolean(it), present = true) }
        }
        val keys = WifiAdvanced.all.mapNotNull { it.globalKey }
        val r = ShizukuShell.run(keys.joinToString("; ") { "echo \"$it=$(settings get global $it)\"" })
        r.output.lines().forEach { line ->
            val key = line.substringBefore('=', "")
            val option = WifiAdvanced.all.firstOrNull { it.globalKey == key } ?: return@forEach
            val v = line.substringAfter('=').trim()
            val present = v != "null" && v.isNotEmpty()
            val on = (v.toIntOrNull() ?: 0) != 0
            out[option.id] = AdvancedValue(if (option.inverted) !on else on, present)
        }
        return out
    }

    suspend fun setAdvanced(context: Context, option: WifiAdvanced, on: Boolean): ShellResult {
        val key = option.globalKey
        val r = if (key != null) {
            val stored = if (option.inverted) !on else on
            ShizukuShell.run("settings put global $key ${if (stored) 1 else 0}")
        } else {
            ShizukuShell.run(command(context, "adv-set ${option.id} ${if (on) "on" else "off"}"))
        }
        return r.also { log("${option.id} $on", it) }
    }

    private suspend fun run(context: Context, verb: String, json: JSONObject): ShellResult {
        val arg = Base64.encodeToString(json.toString().toByteArray(), Base64.NO_WRAP)
        return ShizukuShell.run(command(context, "$verb $arg")).also { log(verb, it) }
    }

    suspend fun hotspotConfig(context: Context): JSONObject? =
        ShizukuShell.run(command(context, "apget")).output.lines().lastOrNull { it.startsWith("{") }?.let { runCatching { JSONObject(it) }.getOrNull() }

    suspend fun setHotspotConfig(context: Context, changes: JSONObject) =
        ShizukuShell.run(command(context, "apset " + Base64.encodeToString(changes.toString().toByteArray(), Base64.NO_WRAP)))
            .also { log("hotspot config", it) }

    private fun log(what: String, r: ShellResult) {
        if (r.ok) AppLog.i(TAG, "Wi-Fi $what: done") else AppLog.w(TAG, "Wi-Fi $what failed: ${r.message}")
    }

    // Parsing

    private fun parse(o: JSONObject): WifiSnapshot {
        val connection = o.optJSONObject("connection")?.let { c ->
            Connection(
                ssid = c.getString("ssid"),
                bssid = c.optString("bssid").ifBlank { null },
                networkId = c.getInt("id"),
                rssi = c.getInt("rssi"),
                frequency = c.getInt("freq"),
                ip = c.optString("ip").ifBlank { null },
                prefix = c.optInt("prefix", -1).takeIf { it >= 0 },
                gateway = c.optString("gateway").ifBlank { null },
                dns = c.optJSONArray("dns").strings(),
                mac = c.optString("mac").ifBlank { null }?.takeIf { it != "02:00:00:00:00:00" },
                routerPage = c.optString("router").ifBlank { null },
                standard = c.optInt("standard"),
                txMbps = c.optInt("tx", -1).takeIf { it > 0 },
                rxMbps = c.optInt("rx", -1).takeIf { it > 0 },
                maxTxMbps = c.optInt("maxTx", -1).takeIf { it > 0 },
                maxRxMbps = c.optInt("maxRx", -1).takeIf { it > 0 },
                score = c.optInt("score", -1).takeIf { it >= 0 },
                captive = c.optBoolean("captive"),
                validated = if (c.has("validated")) c.getBoolean("validated") else null,
                netId = c.optInt("netId", -1).takeIf { it >= 0 },
            )
        }

        // The same saved network can come back once per security type (e.g. Open and Enhanced open): keep the first.
        val savedRaw = o.getJSONArray("saved").objects().distinctBy { it.getInt("id") }.map(::savedNetwork)

        // Access points grouped into networks: same name and same kind of security.
        val aps = o.getJSONArray("scan").objects().map { s ->
            Triple(s.getString("ssid"), WifiSecurity.fromCaps(s.optString("caps")), AccessPoint(s.getString("bssid"), s.getInt("freq"), s.getInt("rssi"), s.optInt("width", -1), s.optInt("standard")))
        }
        val byNetwork = aps.groupBy { it.first to it.second.group }

        fun savedFor(ssid: String, group: Int) = savedRaw.firstOrNull { it.ssid == ssid && it.security.group == group }
        fun isConnected(ssid: String, saved: SavedNetwork?) =
            connection != null && connection.ssid == ssid && (saved == null || saved.id == connection.networkId)

        val nearby = byNetwork.map { (key, list) ->
            val best = list.maxBy { it.third.rssi }
            val saved = savedFor(key.first, key.second)
            WifiNetwork(key.first, best.second, best.third, saved, isConnected(key.first, saved))
        }.sortedWith(compareByDescending<WifiNetwork> { it.connected }.thenByDescending { it.ap!!.rssi })

        val saved = savedRaw.map { s ->
            val ap = byNetwork[s.ssid to s.security.group]?.maxBy { it.third.rssi }
            WifiNetwork(s.ssid, ap?.second ?: s.security, ap?.third, s, isConnected(s.ssid, s))
        }.sortedWith(compareByDescending<WifiNetwork> { it.connected }.thenByDescending { it.nearby }.thenBy { it.ssid.lowercase() })

        // Connected to something the scan hasn't reported yet: still show it.
        val extra = if (connection != null && (nearby + saved).none { it.connected }) {
            val s = savedRaw.firstOrNull { it.id == connection.networkId }
            listOf(WifiNetwork(connection.ssid, s?.security ?: WifiSecurity.Other, AccessPoint(connection.bssid.orEmpty(), connection.frequency, connection.rssi), s, true))
        } else emptyList()

        return WifiSnapshot(
            o.getBoolean("enabled"), connection, extra + nearby, saved,
            passpoint = if (o.has("passpoint")) o.getBoolean("passpoint") else null,
            wepAllowed = if (o.has("wepAllowed")) o.getBoolean("wepAllowed") else null,
            standards = o.optJSONObject("standards")?.let { m -> m.keys().asSequence().associateWith { m.getInt(it) } }.orEmpty(),
        )
    }

    private fun savedNetwork(s: JSONObject): SavedNetwork {
        val ip = s.getJSONObject("ip")
        val address = ip.optString("address")
        val dns = ip.optJSONArray("dns").strings()
        val proxy = s.getJSONObject("proxy")
        return SavedNetwork(
            id = s.getInt("id"),
            ssid = s.getString("ssid"),
            security = WifiSecurity.fromType(s.getInt("security")),
            autojoin = s.optBoolean("autojoin", true),
            hasAutojoin = s.optBoolean("hasAutojoin", true),
            hasMacRandom = s.optBoolean("hasMacRandom", true),
            metered = s.optInt("metered"),
            macRandom = s.optInt("macRandom", 1),
            hidden = s.optBoolean("hidden"),
            password = if (s.has("password")) s.getString("password") else null,
            sendHostname = if (s.has("sendHostname")) s.getBoolean("sendHostname") else null,
            ip = IpSettings(
                static = ip.optString("mode") == "STATIC",
                address = address.substringBefore('/'),
                prefix = address.substringAfter('/', ""),
                gateway = ip.optString("gateway"),
                dns1 = dns.getOrNull(0).orEmpty(),
                dns2 = dns.getOrNull(1).orEmpty(),
            ),
            proxy = ProxySettings(
                mode = ProxyMode.entries.firstOrNull { it.wire == proxy.optString("mode") } ?: ProxyMode.None,
                host = proxy.optString("host"),
                port = proxy.optInt("port", 0).takeIf { it > 0 }?.toString().orEmpty(),
                exclusion = proxy.optString("exclusion"),
                pac = proxy.optString("pac"),
            ),
            lastConnected = s.optLong("lastConnected", 0).takeIf { it > 0 },
            lastDisconnected = s.optLong("lastDisconnected", 0).takeIf { it > 0 },
            lastUpdated = s.optLong("lastUpdated", 0).takeIf { it > 0 },
            timesConnected = s.optInt("numAssociation", -1).takeIf { it >= 0 },
            addedBy = s.optString("creatorName").ifBlank { null },
            changedBy = s.optString("lastUpdateName").ifBlank { null },
            everConnected = if (s.has("everConnected")) s.getBoolean("everConnected") else null,
            everInternet = if (s.has("everInternet")) s.getBoolean("everInternet") else null,
            portalSeen = if (s.has("portalSeen")) s.getBoolean("portalSeen") else null,
            disabledReason = s.optString("disabledReason").ifBlank { null },
        )
    }

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray?.strings() = if (this == null) emptyList() else (0 until length()).map { getString(it) }
}

/** 0–4 bars, like the status bar. */
fun signalLevel(rssi: Int): Int = when {
    rssi >= -55 -> 4
    rssi >= -66 -> 3
    rssi >= -77 -> 2
    rssi >= -88 -> 1
    else -> 0
}

fun bandLabel(frequency: Int): String = when {
    frequency < 3000 -> tr("2.4 GHz")
    frequency < 5925 -> tr("5 GHz")
    frequency < 7200 -> tr("6 GHz")
    else -> tr("60 GHz")
}

/** A switch's state; [present] is false when its settings key was never written on this phone. */
data class AdvancedValue(val on: Boolean, val present: Boolean)

/**
 * Developer-style Wi-Fi switches. Ones without [globalKey] go through the helper (IWifiManager calls
 * checked on Android 17); the rest are settings-table keys.
 */
enum class WifiAdvanced(
    val id: String,
    val title: String,
    val summary: String,
    val globalKey: String? = null,
    /** The key stores the opposite (e.g. "offload disabled"). */
    val inverted: Boolean = false,
) {
    Wakeup("wakeup", tr("Turn on Wi-Fi automatically"), tr("Wi-Fi turns back on near saved networks, like home")),
    OpenNotifier("openNotifier", tr("Notify about public networks"), tr("Tell me when a good open network is nearby")),
    ScanAlways("scanAlways", tr("Wi-Fi scanning"), tr("Apps and location can scan for networks even when Wi-Fi is off")),
    D2d("d2d", tr("Wi-Fi Direct with Wi-Fi off"), tr("Allow Wi-Fi Direct (sharing, casting) while Wi-Fi is off")),
    MobileDataAlwaysOn("mobile_data_always_on", tr("Mobile data always active"),
        tr("Keep mobile data on while on Wi-Fi, for faster switching (uses more battery)"), globalKey = "mobile_data_always_on"),
    TetherOffload("tether_offload", tr("Tethering hardware acceleration"),
        tr("Let the modem handle hotspot traffic; turn off if tethering misbehaves"), globalKey = "tether_offload_disabled", inverted = true),
    Verbose("verbose", tr("Wi-Fi verbose logging"), tr("More detail in the Wi-Fi logs and per-network signal info")),
    Throttle("throttle", tr("Wi-Fi scan throttling"), tr("Limit how often apps can scan; off lets them scan as often as they ask")),
    NonPersistentMac("non_persistent_mac", tr("Wi-Fi non-persistent MAC randomization"),
        tr("A new random MAC on every connection, for every network"), globalKey = "wifi_non_persistent_mac_randomization_force_enabled"),
    DisplayCertification("display_cert", tr("Wireless display certification"),
        tr("Extra options for Wi-Fi Display (Miracast) certification"), globalKey = "wifi_display_certification_on"),
    ;

    companion object { val all = entries }
}

/** "2.4 GHz · channel 6". */
fun channelOf(freq: Int): Int? = when (freq) {
    2484 -> 14
    in 2412..2472 -> (freq - 2407) / 5
    in 5000..5895 -> (freq - 5000) / 5
    in 5955..7115 -> (freq - 5950) / 5
    else -> null
}

/** ScanResult.CHANNEL_WIDTH_* (public API values). */
fun widthLabel(width: Int): String? = when (width) {
    0 -> tr("20 MHz")
    1 -> tr("40 MHz")
    2 -> tr("80 MHz")
    3 -> tr("160 MHz")
    4 -> tr("80+80 MHz")
    5 -> tr("320 MHz")
    else -> null
}

/** Marketing name for a ScanResult.WIFI_STANDARD_* value, looked up by the name Android gives it. */
fun standardLabel(standard: Int, names: Map<String, Int>): String? {
    val name = names.entries.firstOrNull { it.value == standard }?.key ?: return null
    return when (name) {
        "LEGACY" -> "802.11a/b/g"
        "11N" -> tr("Wi-Fi 4 (802.11n)")
        "11AC" -> tr("Wi-Fi 5 (802.11ac)")
        "11AX" -> tr("Wi-Fi 6 (802.11ax)")
        "11AD" -> tr("WiGig (802.11ad)")
        "11BE" -> tr("Wi-Fi 7 (802.11be)")
        "UNKNOWN" -> null
        else -> name
    }
}

/** Words for a signal level, matching the bars ([signalLevel]). */
fun signalLabel(rssi: Int): String = when (signalLevel(rssi)) {
    4 -> tr("Excellent")
    3 -> tr("Good")
    2 -> tr("Fair")
    else -> tr("Weak")
}
