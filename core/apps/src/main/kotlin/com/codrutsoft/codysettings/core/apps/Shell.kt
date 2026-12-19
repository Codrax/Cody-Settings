package com.codrutsoft.codysettings.core.apps

import android.os.Process

internal object Shell {
    /** Package, permission and op names: letters, digits, dots, underscores only. */
    private val SAFE_NAME = Regex("^[A-Za-z0-9_.]+$")

    fun safe(name: String): String {
        require(SAFE_NAME.matches(name)) { "Unexpected name: $name" }
        return name
    }

    /** Single-quotes [s] for sh, so any file name is passed through literally. */
    fun quote(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    val userId: Int get() = Process.myUid() / 100_000
}
