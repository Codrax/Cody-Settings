package com.codrutsoft.codysettings.feature.settings.shell

import android.os.IBinder
import org.json.JSONArray
import org.json.JSONObject
import kotlin.system.exitProcess

/**
 * SIM cards, run as the shell (Shizuku) through ISub, which the shell may use (MODIFY_PHONE_STATE):
 * - `list`: JSON {data, voice, sms, sims: [{id, slot, name, carrier, color, embedded, active, on, roaming}]}
 * - `data|voice|sms <subId>`: the SIM used by default.
 * - `name <subId> <name>`, `roaming <subId> 0|1`, `power <subId> 0|1` (SIM on or off).
 * - `autodata <subId> 0|1`: switch mobile data to this SIM when it's better (MOBILE_DATA_POLICY_AUTO_DATA_SWITCH).
 * - `backupcall <subId> 0|1`: calls over the other SIM's data (cross-SIM calling, "Backup calling").
 * Phone numbers and card IDs are never read.
 */
object SimMain {
    /** TelephonyManager.MOBILE_DATA_POLICY_AUTO_DATA_SWITCH. */
    private const val AUTO_DATA = 3

    private val sub: Any by lazy {
        val b = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "isub") as IBinder
        Class.forName("com.android.internal.telephony.ISub\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, b)!!
    }

    private val phone: Any by lazy {
        val b = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "phone") as IBinder
        Class.forName("com.android.internal.telephony.ITelephony\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, b)!!
    }

    /** An ITelephony call whose arguments are given exactly. */
    private fun tel(name: String, vararg args: Any): Any? {
        val m = phone.javaClass.methods.firstOrNull { it.name == name && it.parameterCount == args.size } ?: error("this Android has no $name")
        return m.invoke(phone, *args)
    }

    /** Calls [name], filling the caller's package, feature (null) and "all profiles" (true) where this Android asks for them. */
    private fun call(name: String, vararg given: Any?): Any? {
        val methods = sub.javaClass.methods.filter { it.name == name }.sortedBy { it.parameterCount }
        val m = methods.firstOrNull { it.parameterCount == given.size } ?: methods.firstOrNull() ?: error("this Android has no $name")
        var g = 0; var strings = 0
        val args = m.parameterTypes.map { t ->
            when {
                g < given.size && given[g] != null && (t.isInstance(given[g]) || t.isPrimitive) -> given[g++]
                t == String::class.java -> if (strings++ == 0) "com.android.shell" else null
                t == Boolean::class.javaPrimitiveType -> true
                t == Int::class.javaPrimitiveType -> 0
                else -> null
            }
        }
        return m.invoke(sub, *args.toTypedArray())
    }

    private fun Any.get(getter: String): Any? = runCatching { javaClass.getMethod(getter).invoke(this) }.getOrNull()

    @Suppress("UNCHECKED_CAST")
    private fun subs(name: String) = (runCatching { call(name) }.getOrNull() as? List<Any>).orEmpty()

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            when (args.getOrNull(0)) {
                "list" -> {
                    val active = subs("getActiveSubscriptionInfoList").map { it.get("getSubscriptionId") as Int }.toSet()
                    val all = subs("getAllSubInfoList").ifEmpty { subs("getActiveSubscriptionInfoList") }
                    val sims = JSONArray()
                    all.distinctBy { it.get("getSubscriptionId") }.forEach { s ->
                        val id = s.get("getSubscriptionId") as Int
                        sims.put(
                            JSONObject().put("id", id).put("slot", s.get("getSimSlotIndex") as? Int ?: -1)
                                .put("name", s.get("getDisplayName")?.toString().orEmpty())
                                .put("carrier", s.get("getCarrierName")?.toString().orEmpty())
                                .put("color", s.get("getIconTint") as? Int ?: 0)
                                .put("embedded", s.get("isEmbedded") == true)
                                .put("active", id in active)
                                .put("on", s.get("areUiccApplicationsEnabled") != false)
                                .put("canTurnOff", sub.javaClass.methods.any { it.name == "setUiccApplicationsEnabled" })
                                .put("roaming", (s.get("getDataRoaming") as? Int ?: 0) == 1)
                                .put("autoData", if (id in active) runCatching { tel("isMobileDataPolicyEnabled", id, AUTO_DATA) }.getOrNull() else null)
                                .put("backupCall", if (id in active) runCatching { tel("isCrossSimCallingEnabledByUser", id) }.getOrNull() else null)
                                .put("pinLock", if (id in active) runCatching { tel("isIccLockEnabled", id) }.getOrNull() else null),
                        )
                    }
                    println(
                        JSONObject().put("data", call("getDefaultDataSubId")).put("voice", call("getDefaultVoiceSubId"))
                            .put("sms", call("getDefaultSmsSubId")).put("sims", sims),
                    )
                }
                "data" -> call("setDefaultDataSubId", args[1].toInt())
                "voice" -> call("setDefaultVoiceSubId", args[1].toInt())
                "sms" -> call("setDefaultSmsSubId", args[1].toInt())
                // 2 = the user's own name (SubscriptionManager.NAME_SOURCE_USER_INPUT).
                "name" -> call("setDisplayNameUsingSrc", args.drop(2).joinToString(" "), args[1].toInt(), 2)
                "roaming" -> call("setDataRoaming", args[2].toInt(), args[1].toInt())
                "power" -> call("setUiccApplicationsEnabled", args[2] == "1", args[1].toInt())
                "autodata" -> tel("setMobileDataPolicyEnabled", args[1].toInt(), AUTO_DATA, args[2] == "1")
                "backupcall" -> tel("setCrossSimCallingEnabled", args[1].toInt(), args[2] == "1")
                else -> error("usage: list | data|voice|sms <subId> | name <subId> <name> | roaming|power <subId> 0|1")
            }
            if (args[0] != "list") println("ok")
            exitProcess(0)
        } catch (t: Throwable) {
            val c = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
            System.err.println("${c.javaClass.simpleName}: ${c.message}")
            exitProcess(1)
        }
    }
}
