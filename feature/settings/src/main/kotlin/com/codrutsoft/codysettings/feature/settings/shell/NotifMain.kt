package com.codrutsoft.codysettings.feature.settings.shell

import android.app.NotificationManager
import android.os.IBinder
import org.json.JSONObject
import kotlin.system.exitProcess

/**
 * Do not disturb through the notification service, run as the shell (Shizuku).
 * - `get`: JSON with the global DND policy (what may interrupt).
 * - `set <categories> <callSenders> <messageSenders> <suppressedEffects> <conversationSenders>`: NotificationManager.Policy numbers.
 * The shell needs DND access first: `cmd notification allow_dnd com.android.shell`.
 */
object NotifMain {
    private const val PKG = "com.android.shell"

    private val nm: Any by lazy {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "notification") as IBinder
        Class.forName("android.app.INotificationManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    private fun call(name: String, vararg args: Any?): Any? {
        val m = nm.javaClass.methods.firstOrNull { it.name == name && it.parameterCount == args.size } ?: error("this Android has no $name")
        return m.invoke(nm, *args)
    }

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            when (args.getOrNull(0)) {
                "get" -> {
                    val p = (runCatching { call("getConsolidatedNotificationPolicy") }.getOrNull() ?: call("getNotificationPolicy", PKG)) as NotificationManager.Policy
                    // The manual (global) policy, which "what can interrupt" edits.
                    val manual = call("getNotificationPolicy", PKG) as NotificationManager.Policy
                    println(JSONObject()
                        .put("categories", manual.priorityCategories)
                        .put("calls", manual.priorityCallSenders)
                        .put("messages", manual.priorityMessageSenders)
                        .put("effects", manual.suppressedVisualEffects)
                        .put("conversations", manual.priorityConversationSenders)
                        .put("activeCategories", p.priorityCategories))
                }
                "set" -> {
                    val n = args.drop(1).map { it.toInt() }
                    val policy = NotificationManager.Policy(n[0], n[1], n[2], n[3], n[4])
                    call("setNotificationPolicy", PKG, policy, true)
                    println("ok")
                }
                // Enhanced notifications (suggested actions and replies) come from the notification assistant.
                "assistant" -> {
                    val approved = call("getAllowedNotificationAssistant") as android.content.ComponentName?
                    val def = call("getDefaultNotificationAssistant") as android.content.ComponentName?
                    when (args.getOrNull(1)) {
                        "on" -> call("setNotificationAssistantAccessGranted", def ?: error("this phone has no notification assistant"), true)
                        "off" -> approved?.let { call("setNotificationAssistantAccessGranted", it, false) }
                    }
                    val now = call("getAllowedNotificationAssistant") as android.content.ComponentName?
                    println(JSONObject().put("on", now != null).put("available", def != null))
                }
                else -> error("usage: get | set … | assistant [on|off]")
            }
        } catch (t: Throwable) {
            val cause = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
            System.err.println("error: " + (cause.message ?: cause.javaClass.simpleName))
            exitProcess(1)
        }
        exitProcess(0)
    }
}
