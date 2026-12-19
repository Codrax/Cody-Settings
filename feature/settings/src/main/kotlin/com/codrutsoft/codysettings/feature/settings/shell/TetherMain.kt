package com.codrutsoft.codysettings.feature.settings.shell

import android.net.IIntResultListener
import android.os.IBinder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Starts or stops the Wi-Fi hotspot. Not run inside the app: Shizuku starts it in the shell
 * process (`app_process`), which holds TETHER_PRIVILEGED, so it can talk to the tethering service
 * directly — there's no shell command for this on recent Android.
 *
 * Usage: `CLASSPATH=<apk> app_process /system/bin <this class> start|stop`
 * Prints `result=<code>` (0 = success, see TetheringManager.TETHER_ERROR_*).
 */
object TetherMain {
    private const val TETHERING_WIFI = 0
    private const val CONNECTIVITY_SCOPE_GLOBAL = 1
    private const val SHELL_PACKAGE = "com.android.shell"

    @JvmStatic
    fun main(args: Array<String>) {
        val start = when (args.firstOrNull()) {
            "start" -> true
            "stop" -> false
            else -> {
                System.err.println("usage: start|stop")
                exitProcess(2)
            }
        }
        // Tethering type: 0 Wi-Fi (default), 1 USB, 2 Bluetooth, 5 Ethernet (TetheringManager.TETHERING_*).
        type = args.getOrNull(1)?.toIntOrNull() ?: TETHERING_WIFI
        val code = try {
            run(start)
        } catch (t: Throwable) {
            System.err.println("error: ${t.cause ?: t}")
            exitProcess(1)
        }
        println("result=$code")
        exitProcess(if (code == 0) 0 else 1)
    }

    private var type = TETHERING_WIFI

    private fun run(start: Boolean): Int {
        val binder = Class.forName("android.os.ServiceManager")
            .getMethod("getService", String::class.java)
            .invoke(null, "tethering") as IBinder? ?: error("no tethering service")
        val connectorClass = Class.forName("android.net.ITetheringConnector")
        val connector = Class.forName("android.net.ITetheringConnector\$Stub")
            .getMethod("asInterface", IBinder::class.java)
            .invoke(null, binder)

        val latch = CountDownLatch(1)
        var result = -1
        val listener = object : IIntResultListener.Stub() {
            override fun onResult(resultCode: Int) {
                result = resultCode
                latch.countDown()
            }
        }

        val name = if (start) "startTethering" else "stopTethering"
        val method = connectorClass.methods.firstOrNull { it.name == name } ?: error("no $name")
        val first: Any = if (start) request() else type
        // The signature grew over Android versions: (first, callerPkg, [attributionTag,] listener).
        val callArgs: Array<Any?> = when (method.parameterCount) {
            3 -> arrayOf(first, SHELL_PACKAGE, listener)
            4 -> arrayOf(first, SHELL_PACKAGE, null, listener)
            else -> error("unexpected $name signature: ${method.parameterTypes.joinToString { it.simpleName }}")
        }
        method.invoke(connector, *callArgs)
        if (!latch.await(15, TimeUnit.SECONDS)) error("no answer from the tethering service")
        return result
    }

    /** A TetheringRequestParcel for Wi-Fi hotspot using the phone's saved hotspot settings. */
    private fun request(): Any {
        val parcel = Class.forName("android.net.TetheringRequestParcel").getConstructor().newInstance()
        fun set(field: String, value: Any?) {
            runCatching { parcel.javaClass.getField(field).set(parcel, value) }
        }
        set("tetheringType", type)
        set("exemptFromEntitlementCheck", false)
        set("showProvisioningUi", false)
        set("connectivityScope", CONNECTIVITY_SCOPE_GLOBAL)
        return parcel
    }
}
