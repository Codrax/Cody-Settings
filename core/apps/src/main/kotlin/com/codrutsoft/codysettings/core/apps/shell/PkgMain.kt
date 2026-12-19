package com.codrutsoft.codysettings.core.apps.shell

import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Removes an app for one user, run as the shell (Shizuku). Same way as Canta: PackageInstaller.uninstall with
 * DELETE_SYSTEM_APP, which still works where `pm uninstall --user` is refused for system apps (Android 17).
 * The APK stays on the system, so `cmd package install-existing` brings it back.
 * - `uninstall <package> <userId>`: prints "Success" or "Failure [why]".
 */
object PkgMain {
    private const val DELETE_SYSTEM_APP = 0x4
    private const val INSTALLER = "com.android.shell"

    private val pm: Any by lazy {
        val b = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "package") as IBinder
        Class.forName("android.content.pm.IPackageManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, b)!!
    }

    private fun installer(user: Int): PackageInstaller {
        val ipi = pm.javaClass.getMethod("getPackageInstaller").invoke(pm)
        val iface = Class.forName("android.content.pm.IPackageInstaller")
        return runCatching {
            PackageInstaller::class.java.getConstructor(iface, String::class.java, String::class.java, Int::class.javaPrimitiveType)
                .newInstance(ipi, INSTALLER, null, user)
        }.getOrElse {
            PackageInstaller::class.java.getConstructor(iface, String::class.java, Int::class.javaPrimitiveType).newInstance(ipi, INSTALLER, user)
        }
    }

    private fun installed(pkg: String, user: Int): Boolean =
        runCatching { pm.javaClass.getMethod("isPackageAvailable", String::class.java, Int::class.javaPrimitiveType).invoke(pm, pkg, user) as Boolean }
            .getOrDefault(true)

    /** One uninstall call; returns (status, message). The result comes back through an IntentSender we answer ourselves. */
    private fun uninstallOnce(inst: PackageInstaller, pkg: String): Pair<Int, String?> {
        val done = CountDownLatch(1)
        var result: Pair<Int, String?> = -999 to "no answer"
        val target = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                if (code == 1) runCatching {
                    data.enforceInterface("android.content.IIntentSender")
                    data.readInt() // code
                    if (data.readInt() != 0) {
                        val i = Intent.CREATOR.createFromParcel(data)
                        result = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -999) to i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    }
                }
                done.countDown()
                return true
            }
        }
        val sender = IntentSender::class.java.getConstructor(IBinder::class.java).newInstance(target)
        PackageInstaller::class.java.getMethod("uninstall", String::class.java, Int::class.javaPrimitiveType, IntentSender::class.java)
            .invoke(inst, pkg, DELETE_SYSTEM_APP, sender)
        done.await(30, TimeUnit.SECONDS)
        return result
    }

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            require(args.getOrNull(0) == "uninstall" && args.size == 3) { "usage: uninstall <package> <userId>" }
            val pkg = args[1]; val user = args[2].toInt()
            val inst = installer(user)
            var (status, msg) = uninstallOnce(inst, pkg)
            // An updated system app: the first call only removes the update; the second removes the app.
            if (status == PackageInstaller.STATUS_SUCCESS && installed(pkg, user)) uninstallOnce(inst, pkg).let { status = it.first; msg = it.second }
            if (!installed(pkg, user)) { println("Success"); exitProcess(0) }
            println("Failure [${msg ?: "status $status"}]")
            exitProcess(1)
        } catch (t: Throwable) {
            val c = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
            println("Failure [${c.javaClass.simpleName}: ${c.message}]")
            exitProcess(1)
        }
    }
}
