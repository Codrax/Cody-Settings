package com.codrutsoft.codysettings.core.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.automirrored.rounded.ScreenShare
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.ui.graphics.vector.ImageVector

/** A Material icon for well-known permissions; null for the rest. */
fun permissionIcon(name: String): ImageVector? {
    val short = name.removePrefix("android.permission.")
    return when {
        short == "CAMERA" -> Icons.Rounded.PhotoCamera
        short == "RECORD_AUDIO" -> Icons.Rounded.Mic
        short.contains("LOCATION") && short != "ACCESS_MEDIA_LOCATION" -> Icons.Rounded.LocationOn
        short == "ACCESS_MEDIA_LOCATION" -> Icons.Rounded.PhotoLibrary
        short in setOf("READ_CONTACTS", "WRITE_CONTACTS", "GET_ACCOUNTS") -> Icons.Rounded.Contacts
        short.endsWith("_CALENDAR") -> Icons.Rounded.CalendarMonth
        short == "ADD_VOICEMAIL" -> Icons.Rounded.Voicemail
        short in setOf(
            "READ_PHONE_STATE", "READ_PHONE_NUMBERS", "CALL_PHONE", "ANSWER_PHONE_CALLS",
            "READ_CALL_LOG", "WRITE_CALL_LOG", "PROCESS_OUTGOING_CALLS", "USE_SIP", "ACCEPT_HANDOVER",
        ) -> Icons.Rounded.Call
        short.contains("SMS") || short.contains("MMS") || short == "RECEIVE_WAP_PUSH" -> Icons.Rounded.Sms
        short.startsWith("BODY_SENSORS") || short.startsWith("health.") -> Icons.Rounded.MonitorHeart
        short == "ACTIVITY_RECOGNITION" -> Icons.AutoMirrored.Rounded.DirectionsRun
        short in setOf("READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_VISUAL_USER_SELECTED") -> Icons.Rounded.PhotoLibrary
        short == "READ_MEDIA_AUDIO" -> Icons.Rounded.MusicNote
        short in setOf("READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE", "MANAGE_EXTERNAL_STORAGE") -> Icons.Rounded.FolderOpen
        short.startsWith("BLUETOOTH") -> Icons.Rounded.Bluetooth
        short in setOf("NEARBY_WIFI_DEVICES", "UWB_RANGING", "RANGING") -> Icons.Rounded.Devices
        short == "POST_NOTIFICATIONS" -> Icons.Rounded.Notifications
        short == "SYSTEM_ALERT_WINDOW" -> Icons.Rounded.Layers
        short == "WRITE_SETTINGS" || short == "WRITE_SECURE_SETTINGS" -> Icons.Rounded.SettingsSuggest
        short == "REQUEST_INSTALL_PACKAGES" -> Icons.Rounded.InstallMobile
        short == "SCHEDULE_EXACT_ALARM" || short == "USE_EXACT_ALARM" -> Icons.Rounded.Alarm
        short == "PACKAGE_USAGE_STATS" -> Icons.Rounded.QueryStats
        short in setOf("READ_LOGS", "DUMP") -> Icons.Rounded.Terminal
        short == "CAPTURE_VIDEO_OUTPUT" || short == "PROJECT_MEDIA" -> Icons.AutoMirrored.Rounded.ScreenShare
        else -> null
    }
}
