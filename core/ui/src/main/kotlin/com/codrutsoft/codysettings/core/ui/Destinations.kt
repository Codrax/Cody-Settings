package com.codrutsoft.codysettings.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * A page that can be favorited or turned into a home screen shortcut.
 * [route] starts with the tab ("settings/...", "other/...") and is what favorites and shortcuts store.
 */
data class Destination(
    val route: String,
    val title: String,
    val summary: String?,
    val icon: ImageVector,
    val color: Color,
)

/** Every page the tabs offer, registered by each feature at startup, so Home can show favorites. */
object Destinations {
    private val all = linkedMapOf<String, Destination>()

    fun register(list: List<Destination>) {
        list.forEach { all[it.route] = it }
    }

    operator fun get(route: String): Destination? = all[route]
}

/** Intent extra holding the route a shortcut opens. */
const val EXTRA_ROUTE = "com.codrutsoft.codysettings.ROUTE"
