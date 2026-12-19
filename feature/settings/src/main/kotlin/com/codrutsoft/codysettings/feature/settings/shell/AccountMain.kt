package com.codrutsoft.codysettings.feature.settings.shell

import android.accounts.Account
import android.os.Bundle
import android.os.IBinder
import org.json.JSONArray
import org.json.JSONObject
import kotlin.system.exitProcess

/**
 * Account sync, run as the shell (Shizuku), through IContentService / IAccountManager:
 * - `sync <user> <type> <name>`: JSON array {authority, auto} for each visible sync item of the account.
 * - `setsync <user> <type> <name> <authority> 1|0`
 * - `syncnow <user> <type> <name> [authority]`
 * - `remove <type> <name>`: Android allows this only to the system and the account's own app; prints why when refused.
 */
object AccountMain {
    private fun service(name: String, stub: String): Any {
        val b = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, name) as IBinder
        return Class.forName("$stub\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, b)!!
    }

    private val content by lazy { service("content", "android.content.IContentService") }

    /** Calls the overload with [args].size parameters whose name matches; fills a trailing package name if one is needed. */
    private fun call(target: Any, name: String, vararg args: Any?): Any? {
        val m = target.javaClass.methods.filter { it.name == name }.firstOrNull { it.parameterCount == args.size }
            ?: target.javaClass.methods.filter { it.name == name }.firstOrNull { it.parameterCount == args.size + 1 }
            ?: error("this Android has no $name")
        val full = if (m.parameterCount == args.size) args.toList() else args.toList() + "com.android.shell"
        return m.invoke(target, *full.toTypedArray())
    }

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            when (args.getOrNull(0)) {
                "sync" -> {
                    val user = args[1].toInt(); val account = Account(args[3], args[2])
                    val types = call(content, "getSyncAdapterTypesAsUser", user) as Array<*>
                    val out = JSONArray()
                    types.filterIsInstance<android.content.SyncAdapterType>()
                        .filter { it.accountType == account.type && it.isUserVisible }
                        .forEach { t ->
                            val syncable = (call(content, "getIsSyncableAsUser", account, t.authority, user) as Int) > 0
                            if (!syncable) return@forEach
                            val auto = call(content, "getSyncAutomaticallyAsUser", account, t.authority, user) as Boolean
                            out.put(JSONObject().put("authority", t.authority).put("auto", auto))
                        }
                    println(out)
                }
                "setsync" -> {
                    call(content, "setSyncAutomaticallyAsUser", Account(args[3], args[2]), args[4], args[5] == "1", args[1].toInt())
                    println("ok")
                }
                "syncnow" -> {
                    val account = Account(args[3], args[2])
                    val extras = Bundle().apply { putBoolean("force", true); putBoolean("expedited", true) }
                    call(content, "requestSync", account, args.getOrNull(4), extras)
                    println("ok")
                }
                "remove" -> {
                    val am = service("account", "android.accounts.IAccountManager")
                    val ok = call(am, "removeAccountExplicitly", Account(args[2], args[1])) as Boolean
                    println(if (ok) "ok" else "refused")
                    if (!ok) exitProcess(1)
                }
                else -> { System.err.println("usage: sync|setsync|syncnow|remove"); exitProcess(2) }
            }
            exitProcess(0)
        } catch (t: Throwable) {
            val c = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
            System.err.println("error: ${c.javaClass.simpleName}: ${c.message}")
            exitProcess(1)
        }
    }
}
