@file:OptIn(ExperimentalLayoutApi::class)

package com.codrutsoft.codysettings.feature.apps

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.apps.AppEntry
import com.codrutsoft.codysettings.core.ui.Pill
import com.codrutsoft.codysettings.core.ui.permissionIcon

/** A permission group as shown in Android's own permission manager, with a color of its own. */
private class PermGroup(val label: String, val color: Color, val permissions: Set<String>) {
    val icon get() = permissionIcon(permissions.first())
}

private fun group(label: String, color: Long, vararg names: String) =
    PermGroup(label, Color(color), names.map { "android.permission.$it" }.toSet())

/** In the order they're shown. */
private val GROUPS = listOf(
    group(tr("Camera"), 0xFF1E88E5, "CAMERA"),
    group(tr("Microphone"), 0xFFE53935, "RECORD_AUDIO"),
    group(tr("Location"), 0xFF43A047, "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION"),
    group(tr("Contacts"), 0xFFFB8C00, "READ_CONTACTS", "WRITE_CONTACTS", "GET_ACCOUNTS"),
    group(tr("Calendar"), 0xFF8E24AA, "READ_CALENDAR", "WRITE_CALENDAR"),
    group(tr("Phone"), 0xFF00897B, "READ_PHONE_STATE", "READ_PHONE_NUMBERS", "CALL_PHONE", "ANSWER_PHONE_CALLS", "ADD_VOICEMAIL", "USE_SIP", "ACCEPT_HANDOVER"),
    group(tr("Call logs"), 0xFF00ACC1, "READ_CALL_LOG", "WRITE_CALL_LOG", "PROCESS_OUTGOING_CALLS"),
    group("SMS", 0xFFD81B60, "SEND_SMS", "RECEIVE_SMS", "READ_SMS", "RECEIVE_WAP_PUSH", "RECEIVE_MMS"),
    group(tr("Photos & videos"), 0xFFF4511E, "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_VISUAL_USER_SELECTED", "ACCESS_MEDIA_LOCATION"),
    group(tr("Music & audio"), 0xFFC0CA33, "READ_MEDIA_AUDIO"),
    group(tr("Files"), 0xFF8D6E63, "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE"),
    group(tr("Notifications"), 0xFF3949AB, "POST_NOTIFICATIONS"),
    group(tr("Nearby devices"), 0xFF039BE5, "BLUETOOTH_CONNECT", "BLUETOOTH_SCAN", "BLUETOOTH_ADVERTISE", "NEARBY_WIFI_DEVICES", "UWB_RANGING"),
    group(tr("Local network"), 0xFF546E7A, "ACCESS_LOCAL_NETWORK"),
    group(tr("Body sensors"), 0xFF5E35B1, "BODY_SENSORS", "BODY_SENSORS_BACKGROUND"),
    group(tr("Physical activity"), 0xFF7CB342, "ACTIVITY_RECOGNITION"),
)

/** One colored pill per permission group the app is allowed, under its name in the app list. */
@Composable
internal fun AppPermissionPills(app: AppEntry, modifier: Modifier = Modifier) {
    val allowed = remember(app.permissions) {
        GROUPS.filter { g -> g.permissions.any { app.permissions[it] == true } }
    }
    val asksAny = remember(app.permissions) { GROUPS.any { g -> g.permissions.any { it in app.permissions } } }
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when {
            allowed.isNotEmpty() -> allowed.forEach { PermissionPill(it) }
            asksAny -> Pill(tr("None allowed"))
            else -> Pill(tr("No permissions"))
        }
    }
}

@Composable
private fun PermissionPill(g: PermGroup) {
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val dark = surface.luminance() < 0.5f
    val bg = lerp(surface, g.color, if (dark) 0.35f else 0.18f)
    val fg = if (dark) lerp(g.color, Color.White, 0.45f) else lerp(g.color, Color.Black, 0.35f)
    Surface(shape = RoundedCornerShape(50), color = bg, contentColor = fg) {
        Row(
            Modifier.padding(start = 6.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            g.icon?.let { Icon(it, contentDescription = null, Modifier.size(14.dp)) }
            Text(g.label, style = MaterialTheme.typography.labelSmall)
        }
    }
}
