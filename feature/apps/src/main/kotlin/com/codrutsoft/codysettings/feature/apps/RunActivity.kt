package com.codrutsoft.codysettings.feature.apps

import com.codrutsoft.codysettings.core.logging.tr

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import com.codrutsoft.codysettings.core.apps.ActivityEntry
import com.codrutsoft.codysettings.core.apps.ActivityCatalog
import com.codrutsoft.codysettings.core.shizuku.ShizukuManager
import com.codrutsoft.codysettings.core.shizuku.ShizukuState
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Invisible trampoline used by pinned shortcuts: starts the activity through Shizuku, then closes. */
class RunActivity : Activity() {
    private val scope = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pkg = intent.getStringExtra(EXTRA_PACKAGE)
        val cls = intent.getStringExtra(EXTRA_CLASS)
        if (pkg == null || cls == null) {
            finish()
            return
        }
        val entry = ActivityEntry(pkg, pkg, cls, null, exported = false, enabled = true, permission = null)
        scope.launch {
            // Right after a cold start, Shizuku's connection can take a moment.
            ShizukuManager.refresh()
            val ready = withTimeoutOrNull(3000) { ShizukuManager.state.first { it is ShizukuState.Granted } }
            if (ready == null) {
                Toast.makeText(this@RunActivity, tr("Shizuku isn't running. Start it, then try the shortcut again."), Toast.LENGTH_LONG).show()
            } else {
                val r = ActivityCatalog.runWithShizuku(entry)
                if (!r.ok) Toast.makeText(this@RunActivity, tr("Couldn't open it: %1\$s", r.message), Toast.LENGTH_LONG).show()
            }
            finish()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PACKAGE = "package"
        const val EXTRA_CLASS = "class"
    }
}
