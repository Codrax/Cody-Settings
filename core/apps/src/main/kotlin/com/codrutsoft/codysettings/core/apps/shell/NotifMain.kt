package com.codrutsoft.codysettings.core.apps.shell

import android.os.Build
import android.app.NotificationChannel
import android.os.IBinder
import org.json.JSONArray
import org.json.JSONObject
import kotlin.system.exitProcess

/**
 * An app's notification categories, run as the shell (Shizuku) through INotificationManager:
 * - `list <package> <uid>`: JSON {groups: {id: name}, channels: [{id, name, desc, importance, group, conversation, blockable}]}
 * - `set <package> <uid> <channelId> <importance>`: 0 off, 1 silent and minimized, 2 silent, 3 sound, 4 sound and pop up.
 */
object NotifMain {
    private val nm: Any by lazy {
        val b = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "notification") as IBinder
        Class.forName("android.app.INotificationManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, b)!!
    }

    private fun call(name: String, vararg args: Any?): Any? {
        val m = nm.javaClass.methods.firstOrNull { it.name == name && it.parameterCount == args.size } ?: error("this Android has no $name")
        return m.invoke(nm, *args)
    }

    @Suppress("UNCHECKED_CAST")
    private fun list(result: Any?): List<Any> = result?.javaClass?.getMethod("getList")?.invoke(result) as? List<Any> ?: emptyList()

    private fun channels(pkg: String, uid: Int) =
        list(call("getNotificationChannelsForPackage", pkg, uid, false)).filterIsInstance<NotificationChannel>()

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            val pkg = args[1]; val uid = args[2].toInt()
            when (args[0]) {
                "list" -> {
                    val groups = JSONObject()
                    runCatching {
                        list(call("getNotificationChannelGroupsForPackage", pkg, uid, false)).forEach { g ->
                            val id = g.javaClass.getMethod("getId").invoke(g) as String
                            groups.put(id, g.javaClass.getMethod("getName").invoke(g)?.toString() ?: id)
                        }
                    }
                    val out = JSONArray()
                    channels(pkg, uid).forEach { c ->
                        val blockable = runCatching { c.javaClass.getMethod("isBlockable").invoke(c) as Boolean }.getOrDefault(true)
                        out.put(
                            JSONObject().put("id", c.id).put("name", c.name?.toString() ?: c.id)
                                .put("desc", c.description ?: "").put("importance", c.importance)
                                .put("group", c.group ?: "").put("conversation", Build.VERSION.SDK_INT >= 30 && c.conversationId != null)
                                .put("blockable", blockable),
                        )
                    }
                    println(JSONObject().put("groups", groups).put("channels", out))
                }
                "set" -> {
                    val channel = channels(pkg, uid).firstOrNull { it.id == args[3] } ?: error("no category ${args[3]}")
                    channel.importance = args[4].toInt()
                    // Marks the importance as the user's choice, as Android's own page does.
                    runCatching { NotificationChannel::class.java.getMethod("lockFields", Int::class.javaPrimitiveType).invoke(channel, 4) }
                    call("updateNotificationChannelForPackage", pkg, uid, channel)
                    println("ok")
                }
                else -> { System.err.println("usage: list|set"); exitProcess(2) }
            }
            exitProcess(0)
        } catch (t: Throwable) {
            val c = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
            System.err.println("error: ${c.javaClass.simpleName}: ${c.message}")
            exitProcess(1)
        }
    }
}
