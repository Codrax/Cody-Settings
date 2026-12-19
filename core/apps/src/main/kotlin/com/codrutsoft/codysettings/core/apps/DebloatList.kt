package com.codrutsoft.codysettings.core.apps

import android.content.Context
import com.codrutsoft.codysettings.core.logging.AppLog
import org.json.JSONArray
import org.json.JSONObject

/** What the bundled UAD-ng debloat list says about one package. */
data class DebloatInfo(
    val safety: RemovalSafety,
    /** Which UAD list it's in: Google, Oem, Aosp, Carrier or Misc. */
    val list: String,
    val description: String,
    /** Packages that may break or should go along with this one. */
    val dependencies: List<String>,
    /** Packages that need this one to work. */
    val neededBy: List<String>,
)

/**
 * Removal-safety ratings from Universal Android Debloater Next Generation (GPL-3.0),
 * bundled in assets/uad. Loaded once, on first use, off the main thread.
 */
internal object DebloatList {
    private const val ASSET = "uad/uad_lists.json"

    @Volatile private var entries: Map<String, DebloatInfo>? = null

    fun get(context: Context): Map<String, DebloatInfo> =
        entries ?: synchronized(this) { entries ?: load(context).also { entries = it } }

    private fun load(context: Context): Map<String, DebloatInfo> {
        val start = System.currentTimeMillis()
        return runCatching {
            val json = JSONObject(context.assets.open(ASSET).bufferedReader().use { it.readText() })
            val map = HashMap<String, DebloatInfo>(json.length() * 2)
            json.keys().forEach { pkg ->
                val o = json.getJSONObject(pkg)
                val safety = when (o.optString("removal")) {
                    "Recommended" -> RemovalSafety.Recommended
                    "Advanced" -> RemovalSafety.Advanced
                    "Expert" -> RemovalSafety.Expert
                    "Unsafe" -> RemovalSafety.Unsafe
                    else -> return@forEach
                }
                map[pkg] = DebloatInfo(
                    safety = safety,
                    list = o.optString("list"),
                    description = o.optString("description").trim(),
                    dependencies = o.optJSONArray("dependencies").toStrings(),
                    neededBy = o.optJSONArray("neededBy").toStrings(),
                )
            }
            AppLog.d("Apps", "Debloat list: ${map.size} packages in ${System.currentTimeMillis() - start} ms")
            map
        }.getOrElse {
            AppLog.e("Apps", "Couldn't read the debloat list", it)
            emptyMap()
        }
    }

    private fun JSONArray?.toStrings(): List<String> =
        if (this == null) emptyList() else List(length()) { getString(it) }
}
