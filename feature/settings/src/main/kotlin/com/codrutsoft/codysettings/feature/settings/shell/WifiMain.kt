package com.codrutsoft.codysettings.feature.settings.shell

import android.os.Build
import android.annotation.SuppressLint
import android.net.Network
import android.net.NetworkCapabilities
import android.net.ProxyInfo
import android.net.DhcpInfo
import android.net.Uri
import android.net.wifi.IActionListener
import android.net.wifi.IBooleanListener
import android.net.wifi.ScanResult
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiInfo
import android.os.Bundle
import android.os.IBinder
import android.os.Parcelable
import android.os.Process
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Reads and changes Wi-Fi networks. Not run inside the app: Shizuku starts it in the shell process
 * (`app_process`), which holds NETWORK_SETTINGS and READ_WIFI_CREDENTIAL, so it can talk to the
 * Wi-Fi service directly (saved networks, their passwords and settings have no shell command).
 *
 * Usage: `CLASSPATH=<apk> app_process /system/bin <this class> <command>`
 * - `dump`: prints one JSON object (enabled, connection, scan, saved)
 * - `save <base64 json>`: changes a saved network (`id` plus the fields to change)
 * - `add <base64 json>`: adds a network (`ssid`, `security`, `password`, `hidden`, `connect`)
 * - `connect <id>`, `forget <id>`, `scan`
 * - `passpoint on|off`, `wep on|off`: Hotspot 2.0 and allowing WEP networks (newer Android only)
 * Prints `ok` on success; errors go to stderr with exit code 1.
 */
object WifiMain {
    private const val PKG = "com.android.shell"

    // WifiConfiguration.SECURITY_TYPE_*
    private const val SEC_OPEN = 0
    private const val SEC_WEP = 1
    private const val SEC_PSK = 2
    private const val SEC_EAP = 3
    private const val SEC_SAE = 4
    private const val SEC_OWE = 6

    private val wifi: Any by lazy {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "wifi") as IBinder? ?: error("no Wi-Fi service")
        Class.forName("android.net.wifi.IWifiManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    private val connectivity: Any by lazy {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "connectivity") as IBinder? ?: error("no connectivity service")
        Class.forName("android.net.IConnectivityManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    private fun network(netId: Int): Network =
        Network::class.java.getDeclaredConstructor(Int::class.java).apply { isAccessible = true }.newInstance(netId)

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            when (args.getOrNull(0)) {
                "dump" -> println(dump())
                "save" -> save(decode(args[1])).also { println("ok") }
                "add" -> add(decode(args[1])).also { println("ok") }
                "connect" -> connect(args[1].toInt()).also { println("ok") }
                "scan" -> call("startScan", PKG, null).also { println("ok") }
                "forget" -> forget(args[1].toInt()).also { println("ok") }
                "passpoint" -> call("setWifiPasspointEnabled", args[1] == "on").also { println("ok") }
                "wep" -> call("setWepAllowed", args[1] == "on").also { println("ok") }
                "portal" -> callOn(connectivity, "startCaptivePortalApp", network(args[1].toInt())).also { println("ok") }
                "restart" -> call("restartWifiSubsystem").also { println("ok") }
                "roam" -> callOn(phone, "setDataRoamingEnabled", args[1].toInt(), args[2] == "on").also { println("ok") }
                "roamget" -> println(callOn(phone, "isDataRoamingEnabled", args[1].toInt()))
                "vpn" -> println(vpnDump(args[1].toInt()))
                "vpnlist" -> println(vpnList())
                "vpnadd" -> println(vpnAdd(JSONObject(String(Base64.decode(args[1], Base64.DEFAULT)))))
                "vpndel" -> check(callOn(vpn, "removeFromVpnProfileStore", "VPN_" + args[1]) == true) { "couldn't delete it" }.also { println("ok") }
                "vpnstart" -> {
                    // Built-in profiles start like Settings does: decode, then startLegacyVpn.
                    val bytes = callOn(vpn, "getFromVpnProfileStore", "VPN_" + args[1]) as ByteArray? ?: error("no such VPN")
                    callOn(vpn, "startLegacyVpn", decodeProfile(args[1], bytes)); println("ok")
                }
                "vpnalways" -> check(callOn(vpn, "setAlwaysOnVpnPackage", args[1].toInt(), args[2].takeIf { it != "none" }, args[3] == "on", null) == true) {
                    "Android didn't accept it (the app may not support always-on)"
                }.also { println("ok") }
                "ethget" -> println(ethGet())
                "ethset" -> ethSet(args[1], JSONObject(String(Base64.decode(args[2], Base64.DEFAULT)))).also { println("ok") }
                "apget" -> println(apGet())
                "apset" -> apSet(JSONObject(String(Base64.decode(args[1], Base64.DEFAULT)))).also { println("ok") }
                "adv" -> println(advanced())
                "adv-set" -> setAdvanced(args[1], args[2] == "on").also { println("ok") }
                "methods" -> wifi.javaClass.methods.filter { Regex(args[1], RegexOption.IGNORE_CASE).containsMatchIn(it.name) }
                    .forEach { m -> println("${m.name}(${m.parameterTypes.joinToString { it.simpleName }}): ${m.returnType.simpleName}") }
                "fields" -> Class.forName(args[1]).let { c -> (c.fields + c.declaredFields).distinctBy { it.name } }
                    .filter { Regex(args[2], RegexOption.IGNORE_CASE).containsMatchIn(it.name) }
                    .forEach { f ->
                        // Static values too (e.g. the real key behind a Settings constant).
                        val v = runCatching { if (java.lang.reflect.Modifier.isStatic(f.modifiers)) { f.isAccessible = true; f.get(null) } else null }.getOrNull()
                        println("${f.name}: ${f.type.simpleName}" + (v?.let { " = $it" } ?: ""))
                    }
                "cmethods" -> Class.forName(args[1]).methods.filter { Regex(args[2], RegexOption.IGNORE_CASE).containsMatchIn(it.name) }
                    .forEach { m -> println("${m.name}(${m.parameterTypes.joinToString { it.simpleName }}): ${m.returnType.simpleName}") }
                "get" -> println(callFilled(args[1], emptyList()))
                "set" -> callFilled(args[1], listOf(args[2])).also { println("ok") }
                else -> {
                    System.err.println("usage: dump | save <json> | add <json> | connect <id> | forget <id>")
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

/**
     * Calls [name] with [values] (booleans or ints, as text) as its first arguments; the rest get
     * the caller's package, the attribution extras or null.
     */
    private fun callFilled(name: String, values: List<String>): Any? {
        val m = wifi.javaClass.methods.filter { it.name == name && it.parameterCount >= values.size }.minByOrNull { it.parameterCount }
            ?: error("this Android has no $name")
        val params = m.parameterTypes.mapIndexed { i, t ->
            val v = values.getOrNull(i)
            when {
                v != null && (t == Boolean::class.javaPrimitiveType) -> v == "on" || v == "true" || v == "1"
                v != null && (t == Int::class.javaPrimitiveType) -> v.toInt()
                t == String::class.java -> PKG
                t == Bundle::class.java -> extras()
                else -> null
            }
        }
        return m.invoke(wifi, *params.toTypedArray())
    }

/** Advanced switches this Android has, by id (a missing one is left out). */
    private fun advanced(): JSONObject {
        val out = JSONObject()
        fun put(id: String, read: () -> Boolean) = runCatching(read).onSuccess { out.put(id, it) }
        put("verbose") { (call("getVerboseLoggingLevel") as Int) > 0 }
        put("throttle") { call("isScanThrottleEnabled") as Boolean }
        put("wakeup") { call("isAutoWakeupEnabled") as Boolean }
        put("scanAlways") { call("isScanAlwaysAvailable") as Boolean }
        put("openNotifier") { queryBool("isOpenNetworkNotifierEnabled") }
        put("d2d") { queryBool("queryD2dAllowedWhenInfraStaDisabled") }
        return out
    }

    private fun setAdvanced(id: String, on: Boolean) {
        when (id) {
            "verbose" -> call("enableVerboseLogging", if (on) 1 else 0)
            "throttle" -> call("setScanThrottleEnabled", on)
            "wakeup" -> call("setAutoWakeupEnabled", on)
            "scanAlways" -> call("setScanAlwaysAvailable", on, PKG)
            "openNotifier" -> call("setOpenNetworkNotifierEnabled", on)
            "d2d" -> call("setD2dAllowedWhenInfraStaDisabled", on)
            else -> error("unknown setting $id")
        }
    }

    private fun decode(arg: String) = JSONObject(String(Base64.decode(arg, Base64.DEFAULT)))

    private fun callOn(target: Any, name: String, vararg args: Any?): Any? {
        val m = target.javaClass.methods.firstOrNull { it.name == name && it.parameterCount == args.size }
            ?: error("this Android has no $name(${args.size})")
        return m.invoke(target, *args)
    }

    private val vpn: Any by lazy {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "vpn_management") as IBinder? ?: error("no VPN service")
        Class.forName("android.net.IVpnManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    /** Always-on VPN app, lockdown, and the VPN that's connected now. */
    private fun vpnDump(user: Int): JSONObject {
        val o = JSONObject()
        runCatching { o.put("alwaysOn", callOn(vpn, "getAlwaysOnVpnPackage", user) ?: "") }.onFailure { o.put("alwaysOnError", it.cause?.message ?: it.message) }
        runCatching { o.put("lockdown", callOn(vpn, "isVpnLockdownEnabled", user)) }
        runCatching {
            callOn(vpn, "getVpnConfig", user)?.let { c ->
                fun f(n: String) = runCatching { c.javaClass.getField(n).get(c) }.getOrNull()
                o.put("active", JSONObject().put("user", f("user")?.toString().orEmpty()).put("session", f("session")?.toString().orEmpty())
                    .put("interface", f("interfaze")?.toString().orEmpty()))
            }
        }
        return o
    }

    private val phone: Any by lazy {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "phone") as IBinder? ?: error("this phone has no mobile network")
        Class.forName("com.android.internal.telephony.ITelephony\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    private val profileClass by lazy { Class.forName("com.android.internal.net.VpnProfile") }
    private fun decodeProfile(key: String, bytes: ByteArray): Any =
        profileClass.getMethod("decode", String::class.java, ByteArray::class.java).invoke(null, key, bytes) ?: error("unreadable VPN profile")

    /** Built-in VPN profiles (the ones Android's VPN settings add), as Settings stores them: "VPN_<key>". */
    private fun vpnList(): JSONObject {
        val types = JSONObject()
        profileClass.fields.filter { it.name.startsWith("TYPE_") && it.type == Int::class.javaPrimitiveType }.forEach { types.put(it.name.removePrefix("TYPE_"), it.getInt(null)) }
        val list = JSONArray()
        (callOn(vpn, "listFromVpnProfileStore", "VPN_") as Array<*>? ?: emptyArray<Any>()).forEach { k ->
            val key = k.toString()
            val p = runCatching { decodeProfile(key, callOn(vpn, "getFromVpnProfileStore", "VPN_$key") as ByteArray) }.getOrNull() ?: return@forEach
            fun f(n: String) = runCatching { profileClass.getField(n).get(p) }.getOrNull()
            list.put(JSONObject().put("key", key).put("name", f("name")).put("type", f("type")).put("server", f("server")).put("username", f("username")))
        }
        return JSONObject().put("profiles", list).put("types", types)
    }

    private fun vpnAdd(j: JSONObject): String {
        val key = j.optString("key").ifBlank { System.currentTimeMillis().toString() }
        val p = profileClass.getConstructor(String::class.java).newInstance(key)
        fun set(n: String, v: Any?) { profileClass.getField(n).set(p, v) }
        set("name", j.getString("name"))
        set("type", j.getInt("type"))
        set("server", j.getString("server"))
        for (n in listOf("username", "password", "ipsecIdentifier", "ipsecSecret", "dnsServers", "searchDomains", "routes")) {
            if (j.has(n)) set(n, j.getString(n))
        }
        if (j.has("saveLogin")) set("saveLogin", j.getBoolean("saveLogin"))
        val bytes = profileClass.getMethod("encode").invoke(p) as ByteArray
        check(callOn(vpn, "putIntoVpnProfileStore", "VPN_$key", bytes) == true) { "Android didn't save it" }
        return key
    }

    /** Hotspot settings (SoftApConfiguration, a system API: reached by reflection). */
    private fun apGet(): JSONObject {
        val c = call("getSoftApConfiguration")!!
        fun g(m: String) = runCatching { c.javaClass.getMethod(m).invoke(c) }.getOrNull()
        val o = JSONObject()
            .put("ssid", g("getSsid")?.toString().orEmpty())
            .put("password", g("getPassphrase")?.toString().orEmpty())
            .put("security", g("getSecurityType"))
            .put("band", g("getBand"))
            .put("hidden", g("isHiddenSsid"))
            .put("autoShutdown", g("isAutoShutdownEnabled"))
            .put("maxClients", g("getMaxNumberOfClients"))
        g("getMacRandomizationSetting")?.let { o.put("macRandom", it) }
        runCatching { o.put("supported6", call("is6GHzBandSupported")) }
        runCatching { o.put("supported5", call("is5GHzBandSupported")) }
        return o
    }

    private fun apSet(j: JSONObject) {
        val current = call("getSoftApConfiguration")!!
        val bc = Class.forName("android.net.wifi.SoftApConfiguration\$Builder")
        val b = bc.getConstructor(current.javaClass).newInstance(current)
        fun set(m: String, vararg a: Any?) {
            val method = bc.methods.first { it.name == m && it.parameterCount == a.size }
            method.invoke(b, *a)
        }
        if (j.has("ssid")) set("setSsid", j.getString("ssid"))
        if (j.has("security")) {
            val sec = j.getInt("security")
            set("setPassphrase", if (sec == 0) null else j.optString("password"), sec)
        }
        if (j.has("band")) set("setBand", j.getInt("band"))
        if (j.has("hidden")) set("setHiddenSsid", j.getBoolean("hidden"))
        if (j.has("autoShutdown")) set("setAutoShutdownEnabled", j.getBoolean("autoShutdown"))
        if (j.has("maxClients")) set("setMaxNumberOfClients", j.getInt("maxClients"))
        if (j.has("macRandom")) set("setMacRandomizationSetting", j.getInt("macRandom"))
        val config = bc.getMethod("build").invoke(b)
        check(call("setSoftApConfiguration", config, PKG) == true) { "Android didn't accept these settings" }
    }

    private fun call(name: String, vararg args: Any?): Any? {
        // Older Androids leave out the last arguments (the caller's package, the attribution).
        val m = wifi.javaClass.methods.filter { it.name == name && it.parameterCount <= args.size }.maxByOrNull { it.parameterCount }
            ?: error("this Android has no $name(${args.size})")
        return m.invoke(wifi, *args.take(m.parameterCount).toTypedArray())
    }

    /** Extras some calls need: who is asking (AttributionSource, Android 12+). */
    private fun extras(): Bundle = Bundle().apply {
        runCatching {
            val key = Class.forName("android.net.wifi.WifiManager").getField("EXTRA_PARAM_KEY_ATTRIBUTION_SOURCE").get(null) as String
            val builder = Class.forName("android.content.AttributionSource\$Builder").getConstructor(Int::class.java).newInstance(Process.myUid())
            builder.javaClass.getMethod("setPackageName", String::class.java).invoke(builder, PKG)
            putParcelable(key, builder.javaClass.getMethod("build").invoke(builder) as Parcelable)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> slice(result: Any?): List<T> =
        (result as? List<T>) ?: result?.javaClass?.getMethod("getList")?.invoke(result) as? List<T> ?: emptyList()

    private fun savedNetworks(): List<WifiConfiguration> =
        runCatching { slice<WifiConfiguration>(call("getPrivilegedConfiguredNetworks", PKG, null, extras())) }
            // The shell can't read passwords before Android 10: the same list without them.
            .getOrElse { slice(call("getConfiguredNetworks", PKG, null)) }

    // Dump

    @SuppressLint("NewApi") // what this Android lacks is caught and left out
    private fun dump(): JSONObject {
        val out = JSONObject()
        val state = call("getWifiEnabledState") as Int
        out.put("enabled", state == 3 || state == 2) // WIFI_STATE_ENABLED / ENABLING

        val info = call("getConnectionInfo", PKG, null) as WifiInfo?
        if (info != null && info.networkId != -1 && info.supplicantState.name == "COMPLETED") {
            out.put("connection", connection(info))
        }

        val scan = JSONArray()
        slice<ScanResult>(call("getScanResults", PKG, null)).forEach { r ->
            @Suppress("DEPRECATION")
            val ssid = r.SSID.orEmpty()
            if (ssid.isEmpty()) return@forEach
            val o = JSONObject().put("ssid", ssid).put("bssid", r.BSSID).put("freq", r.frequency).put("rssi", r.level).put("caps", r.capabilities)
                .put("width", r.channelWidth)
            runCatching { o.put("standard", r.wifiStandard) }
            scan.put(o)
        }
        out.put("scan", scan)

        val saved = JSONArray()
        savedNetworks().forEach { saved.put(savedJson(it)) }
        out.put("saved", saved)

        // Left out where this Android doesn't have them.
        runCatching { call("isWifiPasspointEnabled") as Boolean }.onSuccess { out.put("passpoint", it) }
        // ScanResult.WIFI_STANDARD_* by name, so the app can label them without guessing numbers.
        out.put("standards", JSONObject().apply {
            ScanResult::class.java.fields.filter { it.name.startsWith("WIFI_STANDARD_") && it.type == Int::class.javaPrimitiveType }
                .forEach { put(it.name.removePrefix("WIFI_STANDARD_"), it.getInt(null)) }
        })
        runCatching { wepAllowed() }.onSuccess { out.put("wepAllowed", it) }
        return out
    }

    @SuppressLint("NewApi") // what this Android lacks is caught and left out
    @Suppress("DEPRECATION")
    private fun connection(info: WifiInfo): JSONObject {
        val o = JSONObject()
            .put("ssid", unquote(info.ssid))
            .put("bssid", info.bssid)
            .put("id", info.networkId)
            .put("rssi", info.rssi)
            .put("freq", info.frequency)
            .put("mac", info.macAddress)
            .put("linkSpeed", info.linkSpeed)
        val dhcp = runCatching { call("getDhcpInfo", PKG) as DhcpInfo? }.getOrNull()
        val ip = dhcp?.ipAddress?.takeIf { it != 0 } ?: info.ipAddress
        if (ip != 0) o.put("ip", ipv4(ip))
        // The prefix and gateway: DhcpInfo leaves them empty on some versions, the kernel always knows.
        val addr = sh("ip -4 -o addr show wlan0").let { Regex("inet (\\d+\\.\\d+\\.\\d+\\.\\d+)/(\\d+)").find(it) }
        addr?.let { o.put("ip", it.groupValues[1]).put("prefix", it.groupValues[2].toInt()) }
        val gateway = dhcp?.gateway?.takeIf { it != 0 }?.let(::ipv4)
            ?: Regex("default via (\\d+\\.\\d+\\.\\d+\\.\\d+) dev wlan0").find(sh("ip route show table all"))?.groupValues?.get(1)
        gateway?.let {
            o.put("gateway", it)
            routerPage(it)?.let { url -> o.put("router", url) }
        }
        val dns = JSONArray()
        listOfNotNull(dhcp?.dns1, dhcp?.dns2).filter { it != 0 }.forEach { dns.put(ipv4(it)) }
        o.put("dns", dns)
        runCatching { o.put("standard", info.wifiStandard) }
        runCatching { o.put("tx", info.txLinkSpeedMbps).put("rx", info.rxLinkSpeedMbps) }
        runCatching { o.put("maxTx", info.maxSupportedTxLinkSpeedMbps).put("maxRx", info.maxSupportedRxLinkSpeedMbps) }
        runCatching { o.put("score", info.javaClass.getMethod("getScore").invoke(info)) }
        runCatching { wifiNetworkState(o) }
        return o
    }

    /** Whether the Wi-Fi network has internet, or wants a sign-in page first (captive portal). */
    private fun wifiNetworkState(o: JSONObject) {
        @Suppress("UNCHECKED_CAST")
        val networks = callOn(connectivity, "getAllNetworks") as Array<android.net.Network>
        for (n in networks) {
            val caps = connectivity.javaClass.methods.first { it.name == "getNetworkCapabilities" }
                .let { m -> m.invoke(connectivity, *arrayOf<Any?>(n, PKG, null).copyOf(m.parameterCount)) } as NetworkCapabilities? ?: continue
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue
            o.put("netId", n.toString().toIntOrNull() ?: continue)
            o.put("captive", caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL))
            o.put("validated", caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
            return
        }
    }

    /** The router's web page, if it answers on port 80 or 443. */
    private fun routerPage(gateway: String): String? {
        for ((port, scheme) in listOf(80 to "http", 443 to "https")) {
            val open = runCatching { Socket().use { it.connect(InetSocketAddress(gateway, port), 500) } }.isSuccess
            if (open) return "$scheme://$gateway"
        }
        return null
    }

    private fun savedJson(c: WifiConfiguration): JSONObject {
        val o = JSONObject()
            .put("id", c.networkId)
            .put("ssid", unquote(c.SSID))
            .put("security", securityType(c))
            .put("autojoin", field(c, "allowAutojoin") as? Boolean ?: true)
            .put("hasAutojoin", field(c, "allowAutojoin") != null)
            .put("hasMacRandom", field(c, "macRandomizationSetting") != null)
            .put("metered", field(c, "meteredOverride") as? Int ?: 0)
            .put("macRandom", field(c, "macRandomizationSetting") as? Int ?: 1)
            .put("hidden", c.hiddenSSID)
        password(c)?.let { o.put("password", it) }
        // History: when it was last used, how often, who added or changed it.
        for (f in listOf("lastConnected", "lastDisconnected", "lastUpdated", "numAssociation")) {
            (field(c, f) as? Number)?.takeIf { it.toLong() > 0 }?.let { o.put(f, it.toLong()) }
        }
        for (f in listOf("creatorName", "lastUpdateName")) (field(c, f) as? String)?.takeIf { it.isNotBlank() }?.let { o.put(f, it) }
        runCatching {
            val st = c.javaClass.getMethod("getNetworkSelectionStatus").invoke(c)!!
            fun b(m: String) = st.javaClass.getMethod(m).invoke(st) as Boolean
            o.put("everConnected", b("hasEverConnected"))
            o.put("everInternet", b("hasEverValidatedInternetAccess"))
            o.put("portalSeen", !b("hasNeverDetectedCaptivePortal"))
            if (b("isNetworkTemporaryDisabled") || b("isNetworkPermanentlyDisabled")) {
                o.put("disabledReason", st.javaClass.getMethod("getNetworkSelectionDisableReasonString").invoke(st))
            }
        }
        runCatching { c.javaClass.getMethod("isSendDhcpHostnameEnabled").invoke(c) as Boolean }.getOrNull()?.let { o.put("sendHostname", it) }

        val ipc = c.javaClass.getMethod("getIpConfiguration").invoke(c)!!
        val (ip, proxy) = ipJson(ipc)
        o.put("ip", ip)
        o.put("proxy", proxy)
        return o
    }

    /** IP and proxy settings of an IpConfiguration (Wi-Fi network or Ethernet port). */
    private fun ipJson(ipc: Any): Pair<JSONObject, JSONObject> {
        val ip = JSONObject().put("mode", (ipc.javaClass.getMethod("getIpAssignment").invoke(ipc) as Enum<*>).name)
        (ipc.javaClass.getMethod("getStaticIpConfiguration").invoke(ipc))?.let { st ->
            staticIp(st, "getIpAddress", "ipAddress")?.let { ip.put("address", it.toString()) }
            (staticIp(st, "getGateway", "gateway") as InetAddress?)?.let { ip.put("gateway", it.hostAddress) }
            val dns = JSONArray()
            (staticIp(st, "getDnsServers", "dnsServers") as List<*>).forEach { dns.put((it as InetAddress).hostAddress) }
            ip.put("dns", dns)
        }

        val proxy = JSONObject().put("mode", (ipc.javaClass.getMethod("getProxySettings").invoke(ipc) as Enum<*>).name)
        (ipc.javaClass.getMethod("getHttpProxy").invoke(ipc) as ProxyInfo?)?.let { p ->
            proxy.put("host", p.host.orEmpty()).put("port", p.port).put("exclusion", p.exclusionList.orEmpty().joinToString(", "))
            if (p.pacFileUrl != Uri.EMPTY) proxy.put("pac", p.pacFileUrl.toString())
        }
        return ip to proxy
    }

    /** A StaticIpConfiguration value: a getter, or the field on older Androids. */
    private fun staticIp(st: Any, getter: String, field: String): Any? =
        runCatching { st.javaClass.getMethod(getter) }.getOrNull()?.invoke(st) ?: field(st, field)

    private fun securityType(c: WifiConfiguration): Int = runCatching {
        val p = c.javaClass.getMethod("getDefaultSecurityParams").invoke(c)
        p.javaClass.getMethod("getSecurityType").invoke(p) as Int
    }.getOrElse {
        @Suppress("DEPRECATION")
        when {
            c.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.WPA_PSK) -> SEC_PSK
            c.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.WPA_EAP) -> SEC_EAP
            c.wepKeys?.firstOrNull() != null -> SEC_WEP
            else -> SEC_OPEN
        }
    }

    /** The password as typed, or null if this phone doesn't hand it out. */
    @Suppress("DEPRECATION")
    private fun password(c: WifiConfiguration): String? {
        val raw = c.preSharedKey?.takeIf { it != "*" } ?: c.wepKeys?.getOrNull(c.wepTxKeyIndex)?.takeIf { it != "*" } ?: return null
        return if (raw.length >= 2 && raw.startsWith('"') && raw.endsWith('"')) raw.substring(1, raw.length - 1) else raw
    }

    private fun wepAllowed(): Boolean = queryBool("queryWepAllowed")

    /** Asks a method that answers through an IBooleanListener. */
    private fun queryBool(name: String): Boolean {
        val latch = CountDownLatch(1)
        var value = false
        call(name, object : IBooleanListener.Stub() {
            override fun onResult(v: Boolean) {
                value = v
                latch.countDown()
            }
        })
        if (!latch.await(5, TimeUnit.SECONDS)) error("no answer")
        return value
    }

    // Changes

    private fun save(changes: JSONObject) {
        val id = changes.getInt("id")
        val c = savedNetworks().firstOrNull { it.networkId == id } ?: error("network $id isn't saved")
        if (changes.has("password")) setPassword(c, securityType(c), changes.getString("password"))
        if (changes.has("metered")) setField(c, "meteredOverride", changes.getInt("metered"))
        if (changes.has("macRandom")) setField(c, "macRandomizationSetting", changes.getInt("macRandom"))
        if (changes.has("autojoin")) setField(c, "allowAutojoin", changes.getBoolean("autojoin"))
        if (changes.has("sendHostname")) {
            c.javaClass.getMethod("setSendDhcpHostnameEnabled", Boolean::class.java).invoke(c, changes.getBoolean("sendHostname"))
        }
        if (changes.has("ip") || changes.has("proxy")) setIpConfiguration(c, changes.optJSONObject("ip"), changes.optJSONObject("proxy"))
        if (!hasListeners) { saveDirectly(c); return }
        await { call("save", c, it, PKG) }
        // Saving doesn't always apply auto-connect; this does.
        if (changes.has("autojoin")) call("allowAutojoin", id, changes.getBoolean("autojoin"))
    }

    private fun add(o: JSONObject) {
        val c = WifiConfiguration()
        c.SSID = "\"" + o.getString("ssid") + "\""
        c.hiddenSSID = o.optBoolean("hidden")
        val type = when (o.getString("security")) {
            "owe" -> SEC_OWE
            "wep" -> SEC_WEP
            "wpa2" -> SEC_PSK
            "wpa3" -> SEC_SAE
            else -> SEC_OPEN
        }
        setSecurity(c, type)
        if (o.has("password")) setPassword(c, type, o.getString("password"))
        if (!hasListeners) {
            val id = saveDirectly(c)
            if (o.optBoolean("connect")) connect(id) else call("enableNetwork", id, false, PKG)
            return
        }
        if (o.optBoolean("connect")) await { call("connect", c, -1, it, PKG, extras()) }
        else await { call("save", c, it, PKG) }
    }

    private fun connect(id: Int) {
        if (hasListeners) return await { call("connect", null, id, it, PKG, extras()) }
        check(call("enableNetwork", id, true, PKG) == true) { "the Wi-Fi service refused" }
        call("reconnect", PKG)
    }

    private fun forget(id: Int) {
        if (hasListeners) return await { call("forget", id, it) }
        check(call("removeNetwork", id, PKG) == true) { "the Wi-Fi service refused" }
    }

    /** Whether the service answers connect, save and forget through a listener (newer Android). */
    private val hasListeners by lazy {
        wifi.javaClass.methods.any { it.name == "connect" && it.parameterTypes.getOrNull(2) == IActionListener::class.java }
    }

    private fun saveDirectly(c: WifiConfiguration): Int =
        (call("addOrUpdateNetwork", c, PKG) as Int).also { check(it != -1) { "the Wi-Fi service refused" } }

    @Suppress("DEPRECATION")
    private fun setSecurity(c: WifiConfiguration, type: Int) {
        runCatching { c.javaClass.getMethod("setSecurityParams", Int::class.java) }.getOrNull()?.let { it.invoke(c, type); return }
        when (type) {
            SEC_PSK -> c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
            SEC_OPEN, SEC_WEP -> {
                c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE)
                if (type == SEC_WEP) c.allowedAuthAlgorithms.set(WifiConfiguration.AuthAlgorithm.SHARED)
            }
            else -> error("this Android doesn't support this security type")
        }
    }

    @Suppress("DEPRECATION")
    private fun setPassword(c: WifiConfiguration, type: Int, password: String) {
        // 64 hex digits is a raw key, anything else a passphrase (quoted).
        val value = if (password.length == 64 && password.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) password else "\"$password\""
        when (type) {
            SEC_WEP -> {
                c.wepKeys[0] = if (password.length in setOf(10, 26, 58) && password.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) password else "\"$password\""
                c.wepTxKeyIndex = 0
            }
            SEC_PSK, SEC_SAE -> c.preSharedKey = value
        }
    }

    private fun setIpConfiguration(c: WifiConfiguration, ip: JSONObject?, proxy: JSONObject?) {
        val ipc = c.javaClass.getMethod("getIpConfiguration").invoke(c)!!
        applyIp(ipc, ip, proxy)
        c.javaClass.getMethod("setIpConfiguration", ipc.javaClass).invoke(c, ipc)
    }

    private fun applyIp(ipc: Any, ip: JSONObject?, proxy: JSONObject?) {
        val k = ipc.javaClass
        if (ip != null) {
            val assignment = Class.forName("android.net.IpConfiguration\$IpAssignment")
            val static = ip.getString("mode") == "STATIC"
            k.getMethod("setIpAssignment", assignment).invoke(ipc, enumValue(assignment, if (static) "STATIC" else "DHCP"))
            val config = if (static && Build.VERSION.SDK_INT < 29) legacyStaticIp(ip) else if (static) {
                val b = Class.forName("android.net.StaticIpConfiguration\$Builder").getConstructor().newInstance()
                val linkAddress = Class.forName("android.net.LinkAddress").getConstructor(String::class.java).newInstance(ip.getString("address"))
                b.javaClass.getMethod("setIpAddress", linkAddress.javaClass).invoke(b, linkAddress)
                ip.optString("gateway").takeIf { it.isNotBlank() }?.let {
                    b.javaClass.getMethod("setGateway", InetAddress::class.java).invoke(b, InetAddress.getByName(it))
                }
                val dns = ip.optJSONArray("dns")?.let { a -> (0 until a.length()).map { InetAddress.getByName(a.getString(it)) } }.orEmpty()
                b.javaClass.getMethod("setDnsServers", Iterable::class.java).invoke(b, dns)
                b.javaClass.getMethod("build").invoke(b)
            } else null
            k.getMethod("setStaticIpConfiguration", Class.forName("android.net.StaticIpConfiguration")).invoke(ipc, config)
        }
        if (proxy != null) {
            val settings = Class.forName("android.net.IpConfiguration\$ProxySettings")
            val mode = proxy.getString("mode")
            val info = when (mode) {
                "STATIC" -> ProxyInfo.buildDirectProxy(
                    proxy.getString("host"),
                    proxy.getInt("port"),
                    proxy.optString("exclusion").split(',').map { it.trim() }.filter { it.isNotEmpty() },
                )
                "PAC" -> ProxyInfo.buildPacProxy(Uri.parse(proxy.getString("pac")))
                else -> null
            }
            k.getMethod("setProxySettings", settings).invoke(ipc, enumValue(settings, if (info == null) "NONE" else mode))
            k.getMethod("setHttpProxy", ProxyInfo::class.java).invoke(ipc, info)
        }
    }

    /** Android 9 has no StaticIpConfiguration.Builder; its fields are public. */
    private fun legacyStaticIp(ip: JSONObject): Any {
        val st = Class.forName("android.net.StaticIpConfiguration").getConstructor().newInstance()
        setField(st, "ipAddress", Class.forName("android.net.LinkAddress").getConstructor(String::class.java).newInstance(ip.getString("address")))
        ip.optString("gateway").takeIf { it.isNotBlank() }?.let { setField(st, "gateway", InetAddress.getByName(it)) }
        @Suppress("UNCHECKED_CAST")
        val dns = field(st, "dnsServers") as MutableList<InetAddress>
        ip.optJSONArray("dns")?.let { a -> (0 until a.length()).forEach { dns += InetAddress.getByName(a.getString(it)) } }
        return st
    }

    // Ethernet

    private val ethernet: Any by lazy {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "ethernet") as IBinder? ?: error("This phone has no Ethernet support")
        Class.forName("android.net.IEthernetManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    /** Each Ethernet port Android manages, with its IP and proxy settings. */
    private fun ethGet(): JSONObject {
        val list = JSONArray()
        (callOn(ethernet, "getAvailableInterfaces") as Array<*>).forEach { name ->
            val ipc = callOn(ethernet, "getConfiguration", name) ?: return@forEach
            val (ip, proxy) = ipJson(ipc)
            list.put(JSONObject().put("name", name).put("ip", ip).put("proxy", proxy))
        }
        return JSONObject().put("ports", list)
    }

    private fun ethSet(name: String, j: JSONObject) {
        val ipc = callOn(ethernet, "getConfiguration", name) ?: error("no such port $name")
        applyIp(ipc, j.optJSONObject("ip"), j.optJSONObject("proxy"))
        if (ethernet.javaClass.methods.any { it.name == "updateConfiguration" }) {
            val b = Class.forName("android.net.EthernetNetworkUpdateRequest\$Builder").getConstructor().newInstance()
            b.javaClass.getMethod("setIpConfiguration", ipc.javaClass).invoke(b, ipc)
            callOn(ethernet, "updateConfiguration", name, b.javaClass.getMethod("build").invoke(b), null)
        } else {
            callOn(ethernet, "setConfiguration", name, ipc)
        }
    }

    // Helpers

    private fun await(start: (IActionListener) -> Unit) {
        val latch = CountDownLatch(1)
        var failure: Int? = null
        val listener = object : IActionListener.Stub() {
            override fun onSuccess() = latch.countDown()
            override fun onFailure(reason: Int) {
                failure = reason
                latch.countDown()
            }
        }
        start(listener)
        if (!latch.await(15, TimeUnit.SECONDS)) error("no answer from the Wi-Fi service")
        failure?.let { error("the Wi-Fi service refused (reason $it)") }
    }

    private fun field(o: Any, name: String): Any? = runCatching { o.javaClass.getField(name).get(o) }.getOrNull()

    private fun setField(o: Any, name: String, value: Any) {
        o.javaClass.getField(name).set(o, value)
    }

    @Suppress("UNCHECKED_CAST")
    private fun enumValue(type: Class<*>, name: String): Any =
        java.lang.Enum.valueOf(type as Class<out Enum<*>>, name)

    private fun unquote(s: String?): String =
        s.orEmpty().let { if (it.length >= 2 && it.startsWith('"') && it.endsWith('"')) it.substring(1, it.length - 1) else it }

    private fun ipv4(i: Int) = "${i and 0xff}.${i shr 8 and 0xff}.${i shr 16 and 0xff}.${i shr 24 and 0xff}"

    private fun sh(cmd: String): String = runCatching {
        val p = ProcessBuilder("sh", "-c", cmd).redirectErrorStream(true).start()
        p.inputStream.bufferedReader().readText().also { p.waitFor() }
    }.getOrDefault("")
}
