package com.codrutsoft.codysettings.feature.settings.shell

import android.content.ComponentName
import android.os.IBinder
import org.json.JSONArray
import org.json.JSONObject
import kotlin.system.exitProcess

/**
 * Reads and changes NFC. Shizuku starts it in the shell process, which holds NFC and
 * WRITE_SECURE_SETTINGS: turning NFC on/off, "require unlock", other-services switches and tag-app
 * switches go through the NFC service directly (no `svc nfc`, which some phones kill).
 *
 * Usage: `CLASSPATH=<apk> app_process /system/bin <this class> <command>`
 * - `dump <user>`: one JSON object
 * - `enable` | `disable`
 * - `secure|powersave|reader on|off`
 * - `other <user> <component> on|off`: an "other" (non-payment) NFC service
 * - `tagapp <user> <package> on|off`: may this app open when a tag is read
 * - `payment <user> <component>`: default payment service (before Android 15's wallet role)
 * Prints `ok` on success; errors go to stderr with exit code 1.
 */
object NfcMain {
    private const val PKG = "com.android.shell"

    private val adapter: Any by lazy {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "nfc") as IBinder? ?: error("This phone has no NFC")
        Class.forName("android.nfc.INfcAdapter\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }
    private val cards: Any by lazy { call(adapter, "getNfcCardEmulationInterface") ?: error("no card emulation") }

    /** Calls the method with this many arguments; older Androids have fewer (e.g. no package name). */
    private fun call(target: Any, name: String, vararg args: Any?): Any? {
        val m = target.javaClass.methods.firstOrNull { it.name == name && it.parameterCount == args.size }
            ?: error("this Android has no $name(${args.size})")
        return m.invoke(target, *args)
    }

    /** First of the given argument lists this Android accepts. */
    private fun callAny(target: Any, name: String, vararg variants: Array<Any?>): Any? {
        for (a in variants) {
            if (target.javaClass.methods.any { it.name == name && it.parameterCount == a.size }) return call(target, name, *a)
        }
        error("this Android has no $name")
    }

    private fun flag(name: String): Boolean? = runCatching { call(adapter, name) as Boolean }.getOrNull()

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            when (args.getOrNull(0)) {
                "dump" -> println(dump(args[1].toInt()))
                "enable" -> check(callAny(adapter, "enable", arrayOf(PKG), arrayOf()) == true) { "NFC didn't turn on" }.also { waitFor(3); println("ok") }
                "disable" -> check(callAny(adapter, "disable", arrayOf(true, PKG), arrayOf(true)) == true) { "NFC didn't turn off" }.also { waitFor(1); println("ok") }
                "secure" -> check(call(adapter, "setNfcSecure", args[1] == "on") == true) { "Android didn't accept it" }.also { println("ok") }
                "powersave" -> call(adapter, "setPowerSavingMode", args[1] == "on").also { println("ok") }
                "reader" -> check(callAny(adapter, "enableReaderOption", arrayOf(args[1] == "on", PKG), arrayOf(args[1] == "on")) == true) {
                    "Android didn't accept it"
                }.also { println("ok") }
                "other" -> {
                    val r = call(cards, "setServiceEnabledForCategoryOther", args[1].toInt(), component(args[2]), args[3] == "on")
                    // SET_SERVICE_ENABLED_STATUS_OK = 0 (Boolean true on the first versions).
                    check(r == 0 || r == true) { "Android refused (code $r)" }
                    println("ok")
                }
                "tagapp" -> {
                    val r = call(adapter, "setTagIntentAppPreferenceForUser", args[1].toInt(), args[2], args[3] == "on")
                    check(r == 0) { "Android refused (code $r)" } // TAG_INTENT_APP_PREF_RESULT_SUCCESS
                    println("ok")
                }
                "payment" -> check(call(cards, "setDefaultServiceForCategory", args[1].toInt(), component(args[2]), "payment") == true) {
                    "Android didn't accept it"
                }.also { println("ok") }
                else -> {
                    System.err.println("usage: dump <user> | enable | disable | secure|powersave|reader on|off | other|tagapp ... | payment ...")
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

    private fun component(s: String): ComponentName? = if (s == "none") null else ComponentName.unflattenFromString(s) ?: error("bad component $s")

    private fun dump(user: Int): JSONObject {
        val o = JSONObject()
        o.put("state", call(adapter, "getState") as Int) // NfcAdapter.STATE_*: 1 off, 2 turning on, 3 on, 4 turning off
        if (flag("deviceSupportsNfcSecure") == true) flag("isNfcSecureEnabled")?.let { o.put("secure", it) }
        if (flag("isPowerSavingModeSupported") == true) flag("isPowerSavingModeEnabled")?.let { o.put("powerSave", it) }
        if (flag("isReaderOptionSupported") == true) flag("isReaderOptionEnabled")?.let { o.put("reader", it) }

        if (flag("isTagIntentAppPreferenceSupported") == true) {
            runCatching {
                val apps = JSONObject()
                (call(adapter, "getTagIntentAppPreferenceForUser", user) as Map<*, *>).forEach { (k, v) -> apps.put(k.toString(), v == true) }
                o.put("tagApps", apps)
            }
        }
        runCatching { o.put("payment", services(user, "payment")) }
        runCatching { o.put("other", services(user, "other")) }
        return o
    }

    private fun services(user: Int, category: String): JSONArray {
        val out = JSONArray()
        (call(cards, "getServices", user, category) as List<*>).forEach { s ->
            s ?: return@forEach
            fun m(name: String) = runCatching { s.javaClass.getMethod(name).invoke(s) }.getOrNull()
            val j = JSONObject()
                .put("component", (m("getComponent") as ComponentName).flattenToString())
                .put("description", m("getDescription")?.toString().orEmpty())
                .put("onHost", m("isOnHost") == true)
            (m("isCategoryOtherServiceEnabled") as? Boolean)?.let { j.put("enabled", it) }
            (m("getSettingsActivityName") as? String)?.takeIf { it.isNotBlank() }?.let { j.put("settings", it) }
            out.put(j)
        }
        return out
    }

    /** enable/disable only start the change: wait (up to 10 s) until NFC is fully on (3) or off (1), so the app reads the new state. */
    private fun waitFor(state: Int) {
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end && call(adapter, "getState") as Int != state) Thread.sleep(150)
    }
}
