package com.codrutsoft.codysettings.feature.settings.shell

import android.os.IBinder
import kotlin.system.exitProcess

/**
 * Developer options that have no shell command, run as the shell (Shizuku):
 * - `proclimit` / `proclimit <n>`: background process limit (-1 = standard), IActivityManager.get/setProcessLimit.
 * - `strictmode 1|0`: flash the screen when apps do long work on the main thread.
 */
object DevMain {
    private val am: Any by lazy {
        Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)!!
    }

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            when (args.getOrNull(0)) {
                "proclimit" -> {
                    args.getOrNull(1)?.toInt()?.let { n -> am.javaClass.getMethod("setProcessLimit", Int::class.javaPrimitiveType).invoke(am, n) }
                    println(am.javaClass.getMethod("getProcessLimit").invoke(am))
                }
                // Strict mode flash: the window manager sets persist.sys.strictmode.visual, which the shell itself can't.
                "strictmode" -> {
                    val b = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "window") as IBinder
                    val wm = Class.forName("android.view.IWindowManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, b)!!
                    wm.javaClass.getMethod("setStrictModeVisualIndicatorPreference", String::class.java).invoke(wm, args[1])
                    println("ok")
                }
                else -> { System.err.println("usage: proclimit [n] | strictmode 1|0"); exitProcess(2) }
            }
            exitProcess(0)
        } catch (t: Throwable) {
            val c = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
            System.err.println("error: ${c.javaClass.simpleName}: ${c.message}")
            exitProcess(1)
        }
    }
}
