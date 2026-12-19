package com.codrutsoft.codysettings.feature.settings

import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.SimCard
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The categories on the Settings tab, in order. Each card on the screen is one [group].
 * [systemAction] set: the row opens that stock Settings page instead of a page of ours
 * (SIM and eSIM stay in the stock app on purpose).
 */
internal enum class SettingsCategory(
    val title: String,
    val summary: String,
    val icon: ImageVector,
    val color: Color,
    val group: Int,
    val systemAction: String? = null,
    /** Tried when [systemAction] doesn't exist on this phone (closest page). */
    val fallbackAction: String? = null,
    /** On/off switch shown at the end of the row. */
    val toggle: QuickToggle? = null,
) {
    Internet(tr("Internet"), tr("Wi-Fi • Mobile data • Cable • VPN"), Icons.Rounded.Wifi, Color(0xFF3E8BFF), 0),
    Bluetooth(tr("Bluetooth"), tr("Paired devices • Visibility"), Icons.Rounded.Bluetooth, Color(0xFF3E8BFF), 0, toggle = QuickToggle.Bluetooth),
    Nfc("NFC", tr("NFC • Contactless payments"), Icons.Rounded.Nfc, Color(0xFF22A89A), 0, toggle = QuickToggle.Nfc),
    Hotspot(tr("Hotspot"), tr("Mobile hotspot • Tethering"), Icons.Rounded.WifiTethering, Color(0xFF1E9E8F), 0, toggle = QuickToggle.Hotspot),
    FlightMode(tr("Flight mode"), tr("Turn off calls, messages and data"), Icons.Rounded.AirplanemodeActive, Color(0xFF5C6BC0), 0, toggle = QuickToggle.FlightMode),
    Usb("USB", tr("USB mode • Default USB configuration • USB debugging"), Icons.Rounded.Usb, Color(0xFF607D8B), 0),
    Sim(
        "SIM", tr("SIM cards • Preferred SIM • Roaming"), Icons.Rounded.SimCard, Color(0xFF43A85B), 0,
    ),
    Printing(
        tr("Printing"), tr("Print services • Printers"), Icons.Rounded.Print, Color(0xFF6D7BD8), 0,
    ),

    Sounds(tr("Sounds and vibration"), tr("Ringtone • Volume • Vibration"), Icons.AutoMirrored.Rounded.VolumeUp, Color(0xFF9A63E0), 1),
    Notifications(tr("Notifications"), tr("Pop-ups • Lock screen • History"), Icons.Rounded.Notifications, Color(0xFFFF7043), 1),
    DoNotDisturb(tr("Do not disturb"), tr("What can interrupt • Duration"), Icons.Rounded.DoNotDisturbOn, Color(0xFF5C6BC0), 1),

    Display(tr("Display"), tr("Brightness • Dark mode • Refresh rate"), Icons.Rounded.WbSunny, Color(0xFF4CAF50), 2),
    Personalization(tr("Personalization"), tr("Wallpaper • Colors • Themes • Icons"), Icons.Rounded.Palette, Color(0xFFE8578F), 2),

    LockScreen(tr("Lock screen"), tr("Screen lock type • Always On Display"), Icons.Rounded.Lock, Color(0xFF1FA2B5), 3),
    Security(tr("Security"), tr("Biometrics • Encryption • App permissions"), Icons.Rounded.Security, Color(0xFF3B73E0), 3),

    DefaultApps(tr("Default apps"), tr("Browser • Phone • SMS • Opening links"), Icons.Rounded.Apps, Color(0xFF7E57C2), 4),
    Accounts(tr("Accounts and backup"), tr("Accounts • Backup • Restore"), Icons.Rounded.Sync, Color(0xFF00A5BD), 4),

    Advanced(tr("Advanced"), tr("Hidden settings • ADB-only tweaks"), Icons.Rounded.AutoAwesome, Color(0xFFF59E0B), 5),
    General(tr("General"), tr("Language • Date and time • Keyboard • Reset"), Icons.Rounded.Tune, Color(0xFF6F8796), 5),
    Accessibility(tr("Accessibility"), tr("Animations • TalkBack • Vision • Hearing"), Icons.Rounded.Accessibility, Color(0xFF3FA046), 5),
    Performance(tr("Performance"), tr("Memory • Running services"), Icons.Rounded.Speed, Color(0xFFE53935), 5),

    About(tr("About"), tr("Device • Software • Status"), Icons.Rounded.Info, Color(0xFF8A8F94), 6),
    Developer(tr("Developer"), tr("Developer options • Animations • USB debugging"), Icons.Rounded.Code, Color(0xFF5F7280), 6),
}

/** A row on a category's own page (e.g. Wi-Fi inside Internet). */
internal data class SubItem(
    val id: String,
    val title: String,
    val summary: String,
    val icon: ImageVector,
    val color: Color,
    val toggle: QuickToggle? = null,
)

/** What each category page lists; categories without an entry show a placeholder for now. */
internal val SUB_ITEMS: Map<SettingsCategory, List<SubItem>> = mapOf(
    SettingsCategory.Internet to listOf(
        SubItem("wifi", tr("Wi-Fi"), tr("Networks • Saved networks"), Icons.Rounded.Wifi, Color(0xFF3E8BFF), QuickToggle.Wifi),
        SubItem("mobile", tr("Mobile data"), tr("Data usage • Roaming • Network mode"), Icons.Rounded.SignalCellularAlt, Color(0xFF43A85B), QuickToggle.MobileData),
        SubItem("cable", tr("Cable"), tr("Ethernet • USB tethering"), Icons.Rounded.SettingsEthernet, Color(0xFF6F8796)),
        SubItem("vpn", "VPN", tr("VPN profiles • Always-on VPN"), Icons.Rounded.VpnKey, Color(0xFF9A63E0)),
        SubItem("dns", tr("Private DNS"), tr("Off • Automatic • Custom provider"), Icons.Rounded.Dns, Color(0xFF1FA2B5)),
    ),
)
