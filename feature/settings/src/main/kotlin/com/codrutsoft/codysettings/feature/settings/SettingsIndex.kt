package com.codrutsoft.codysettings.feature.settings

import android.os.Build
import com.codrutsoft.codysettings.core.logging.tr

/**
 * Every setting the app's pages offer, for Home > Search: its own name, where it is, and the page that has it.
 * [keywords] are other words people might type.
 */
data class IndexedSetting(val title: String, val path: String, val route: String, val keywords: String = "")

private fun group(path: String, route: String, vararg items: Pair<String, String>) =
    items.map { (title, words) -> IndexedSetting(title, path, route, words) }

/** Settings newer than Android 9, by the version that added them: search skips the ones this phone doesn't have. */
private val ADDED_IN = mapOf(
    tr("Snooze") to 29, tr("Notification cooldown") to 35, tr("Show silent notifications") to 29, tr("Only new notifications") to 34, tr("Compact") to 36,
    tr("Vibrate icon") to 33, tr("Bubbles") to 29, tr("Conversations") to 30, tr("Notification history") to 30, tr("Open notification history") to 30,
    tr("Tap to check phone") to 29, tr("Wallet") to 31, tr("Device controls") to 31, tr("Use device controls without unlocking") to 33, tr("QR code scanner") to 33,
    tr("Clipboard access alerts") to 31, tr("Show key presses") to 34, tr("Show touchpad input") to 36, tr("Multi-window for all apps") to 31,
    tr("Wireless debugging") to 30, tr("Current ADB port") to 30, tr("Keep ADB authorizations") to 29, tr("Vibrate first, then ring") to 29, tr("Keyboard vibration") to 35,
    tr("Opening links") to 31, tr("Colors") to 31, tr("Color style") to 31, tr("System font") to 31, tr("Use this SIM") to 30,
)

// A page listed both as a page and inside its own group appears once (a repeat crashed search).
val SETTINGS_INDEX: List<IndexedSetting> = buildList {
    // The pages themselves.
    SettingsCategory.entries.forEach { add(IndexedSetting(it.title, tr("Settings"), "settings/${it.name}", it.summary)) }
    addAll(group(tr("Internet"), "settings/Internet/wifi", tr("Wi-Fi") to "wifi wlan network", tr("Saved") to "saved networks forget wifi"))
    addAll(group(tr("Internet > Wi-Fi > Wi-Fi settings"), "settings/wifi:settings",
        tr("Restart Wi-Fi") to "wifi reset", tr("Hotspot 2.0") to "passpoint", tr("Allow WEP networks") to "",
        tr("Turn on Wi-Fi automatically") to "", tr("Notify about public networks") to "open", tr("Wi-Fi scanning") to "location",
        tr("Wi-Fi Direct with Wi-Fi off") to "", tr("Mobile data always active") to "", tr("Tethering hardware acceleration") to "offload",
        tr("Wi-Fi verbose logging") to "", tr("Wi-Fi scan throttling") to "", tr("Wi-Fi non-persistent MAC randomization") to "mac",
        tr("Wireless display certification") to "miracast"))
    addAll(group(tr("Internet > Mobile data"), "settings/Internet/mobile",
        tr("Mobile data") to "cellular 4g 5g", tr("Data roaming") to "roaming abroad", tr("Preferred network type") to "5g 4g lte 3g 2g",
        tr("Data saver") to "background data", tr("Mobile data always active") to "", tr("Data used") to "usage"))
    addAll(group(tr("Internet > Cable"), "settings/Internet/cable",
        tr("Ethernet") to "cable lan ip static dhcp", tr("USB tethering") to "share internet usb", tr("Ethernet tethering") to ""))
    addAll(group(tr("Internet > VPN"), "settings/Internet/vpn", "VPN" to "", tr("Always-on VPN") to "lockdown", tr("Add VPN") to "ikev2 ipsec"))
    addAll(group(tr("Internet > Private DNS"), "settings/Internet/dns", tr("Private DNS") to "dns over tls adguard cloudflare google"))
    addAll(group(tr("Bluetooth"), "settings/Bluetooth", tr("Bluetooth") to "pair devices"))
    addAll(group(tr("Bluetooth"), "settings/bt:tether", tr("Bluetooth tethering") to "share internet pan"))
    addAll(group("NFC", "settings/Nfc", "NFC" to "", tr("Contactless payments") to "wallet pay tap default", tr("Other NFC services") to ""))
    addAll(group(tr("Hotspot"), "settings/Hotspot",
        tr("Hotspot name") to "ssid", tr("Password") to "hotspot password", tr("Band") to "hotspot 2.4 5 6 ghz", tr("Security") to "hotspot wpa3 wpa2",
        tr("Hide hotspot name") to "", tr("Turn off automatically") to "hotspot", tr("Maximum connected devices") to ""))
    addAll(group(tr("Flight mode"), "settings/FlightMode", tr("Flight mode") to "airplane aeroplane", tr("Flight mode turns off") to "radios", tr("Remember Wi-Fi and Bluetooth") to ""))
    addAll(group(tr("Sounds and vibration"), "settings/Sounds",
        tr("Sound mode") to "mute vibrate silent", tr("Ringtone") to "ring sim", tr("Notification sound") to "", tr("Alarm sound") to "",
        tr("Volume") to "media ring alarm call", tr("Touch sounds") to "", tr("Dial pad tones") to "dtmf", tr("Screen lock sound") to "", tr("Charging sound") to "",
        tr("Vibration and haptics") to "", tr("Vibrate for calls") to "", tr("Vibrate first, then ring") to "ramping", tr("Vibration intensity") to "strength"))
    addAll(group(tr("Sounds and vibration > Notification vibration"), "settings/Sounds/notifvib", tr("Notification vibration") to ""))
    addAll(group(tr("Sounds and vibration > System vibration"), "settings/Sounds/sysvib",
        tr("Touch feedback") to "haptic", tr("Keyboard vibration") to "", tr("Charging vibration") to ""))
    addAll(group(tr("Notifications"), "settings/Notifications",
        tr("Pop-up notifications") to "heads up", tr("Snooze") to "", tr("Notification cooldown") to "", tr("Show on lock screen") to "",
        tr("Hide content while locked") to "private sensitive", tr("Show silent notifications") to "lock screen", tr("Battery percentage") to "status bar",
        tr("Vibrate icon") to "status bar", tr("Conversations") to "", tr("Bubbles") to "", tr("Suggested actions and replies") to "smart reply enhanced",
        tr("Notification dots") to "badge", tr("Notification history") to ""))
    addAll(group(tr("Do not disturb"), "settings/DoNotDisturb",
        tr("Do not disturb") to "dnd zen", tr("Calls") to "do not disturb dnd", tr("Messages") to "do not disturb dnd", tr("Repeat callers") to "",
        tr("Alarms") to "do not disturb dnd", tr("Duration from Quick Settings") to "do not disturb dnd"))
    addAll(group(tr("Display"), "settings/Display",
        tr("Dark theme") to "night mode light", tr("Dark theme schedule") to "sunset", tr("Brightness") to "adaptive", tr("Refresh rate") to "hz 120 90 60 smooth",
        tr("Screen zoom") to "display size density", tr("Font size and style") to "text", tr("Screen timeout") to "sleep", tr("Navigation") to "gestures buttons",
        tr("Eye comfort shield") to "night light blue light", tr("Screen mode") to "color vivid natural"))
    addAll(group(tr("Personalization"), "settings/Personalization",
        tr("Wallpaper") to "background", tr("Colors") to "material you accent theme", tr("Color style") to "", tr("System font") to ""))
    addAll(group(tr("Printing"), "settings/Printing", tr("Print services") to "printer"))
    addAll(group(tr("Developer"), "settings/Developer",
        tr("USB debugging") to "adb", tr("Wireless debugging") to "adb wifi", tr("Static ADB port") to "5555 tcpip", tr("Keep ADB authorizations") to "",
        tr("Developer options") to "", tr("Stay awake") to "screen on charging", tr("Pointer location") to "", tr("Don't keep activities") to ""))
    addAll(group(tr("Lock screen"), "settings/LockScreen",
        tr("Screen lock type") to "pin pattern password", tr("Lock after screen turns off") to "timeout", tr("Always On Display") to "aod ambient",
        tr("Wake for notifications") to "", tr("Tap to check phone") to "", tr("Double-tap to check phone") to "", tr("Open camera with power button") to "",
        tr("Wallet") to "pay", tr("Device controls") to "smart home", tr("QR code scanner") to "", tr("Screen saver") to "dream"))
    addAll(group(tr("Security"), "settings/Security",
        tr("Security update") to "patch", tr("Encryption") to "", tr("Verified boot") to "bootloader", tr("SELinux") to "", tr("Fingerprint and face") to "biometrics",
        tr("Show passwords") to "", tr("Clipboard access alerts") to "", tr("Permission manager") to "", tr("Privacy dashboard") to "", tr("Install unknown apps") to "sideload"))
    addAll(group(tr("Accounts and backup"), "settings/Accounts",
        tr("Accounts") to "google samsung", tr("Add account") to "", tr("Auto sync data") to "sync", tr("Backup") to "bmgr", tr("Back up now") to "", tr("Backup service") to "transport"))
    addAll(group(tr("Advanced"), "settings/Advanced",
        tr("Touch and hold delay") to "long press"))
    addAll(group(tr("General"), "settings/General",
        tr("Languages") to "language locale", tr("Set time automatically") to "date", tr("Date") to "day", tr("Time") to "clock", tr("Time zone") to "timezone gmt", tr("Time format") to "24-hour 12-hour",
        tr("Keyboard") to "ime input", tr("Spell checker") to "", tr("Pointer speed") to "mouse touchpad", tr("Autofill and passwords") to "", tr("Reset options") to "factory"))
    addAll(group(tr("Developer"), "settings/Developer",
        tr("Automatic system updates") to "ota", tr("WebView implementation") to "chrome",
        tr("Logger buffer size") to "logcat", tr("Show key presses") to "", tr("Show touchpad input") to "", tr("Show layout bounds") to "",
        tr("Force right-to-left layout") to "rtl", tr("Show surface updates") to "", tr("Simulate secondary display") to "overlay",
        tr("Smallest width") to "minimum width dpi density", tr("Simulate display cutout") to "notch", tr("Transparent navigation bar") to "",
        tr("Force dark mode") to "", tr("Force 4x MSAA") to "antialiasing", tr("Disable HW overlays") to "", tr("Simulate color space") to "daltonizer",
        tr("Strict mode") to "", tr("Background process limit") to "", tr("Always show crash dialog") to "", tr("Force allow apps on external") to "sd card"))
    addAll(group(tr("Display"), "settings/Display", tr("Stay awake while charging") to "screen on", tr("Show taps") to "touches"))
    addAll(group(tr("Accessibility"), "settings/Accessibility",
        tr("Remove animations") to "animation speed", tr("Window animation scale") to "animations", tr("Transition animation scale") to "animations", tr("Animator duration scale") to "animations"))
    addAll(group(tr("Advanced"), "settings/Advanced",
        tr("Force activities to be resizable") to "", tr("Multi-window for all apps") to "split screen", tr("Freeform windows") to "desktop"))
    addAll(group(tr("Default apps"), "settings/DefaultApps",
        tr("Browser") to "web", tr("Phone") to "dialer calls", "SMS" to "messages", tr("Home screen") to "launcher",
        tr("Digital assistant") to "assist", tr("Caller ID and spam") to "call screening", tr("Wallet") to "payments nfc",
        tr("Emergency app") to "", tr("Notes") to ""))
    addAll(group(tr("Opening links"), "settings/Links", tr("Open supported links") to "app links domains verified", tr("By app") to "links", tr("By link") to "links domain"))
    addAll(group("USB", "settings/Usb", tr("Use USB for") to "file transfer mtp ptp midi tethering", tr("Default USB configuration") to "usb mode",
        tr("Disable USB audio routing") to "dac headphones"))
    addAll(group(tr("Performance"), "settings/Performance", tr("Memory") to "ram usage", tr("Using the most memory") to "ram apps", tr("Running services") to "processes"))
    addAll(group(tr("About"), "settings/About",
        tr("Device name") to "rename", tr("Model") to "", tr("Android version") to "", tr("Build number") to "", tr("Kernel") to "", tr("Baseband") to "",
        tr("Processor") to "soc cpu", tr("Memory") to "ram", tr("Storage") to "", tr("Serial number") to "", tr("Up time") to "uptime"))

    // Rows that live deeper in pages (found by checking every row title against this index).
    addAll(group(tr("Internet > Wi-Fi"), "settings/Internet/wifi", tr("Add network") to "wifi join ssid"))
    addAll(group(tr("Internet > VPN"), "settings/Internet/vpn", tr("Block connections without VPN") to "lockdown kill switch"))
    addAll(group(tr("Internet > Private DNS"), "settings/Internet/dns", tr("Provider hostname") to "dns over tls"))
    addAll(group(tr("Bluetooth > Bluetooth settings"), "settings/bt:settings",
        tr("Phone name") to "device name bluetooth", tr("Turn on automatically") to "bluetooth auto on", tr("Bluetooth control history") to "",
        tr("Bluetooth HCI snoop log") to "btsnoop", tr("Codec") to "bluetooth audio codec aac ldac aptx sbc", tr("Sample rate") to "bluetooth audio khz",
        tr("Bits per sample") to "bluetooth audio", tr("Channel mode") to "bluetooth audio stereo mono",
        tr("Bluetooth stack log level") to "", tr("HCI snoop log socket") to "", tr("Show devices without names") to "bluetooth",
        tr("Disable absolute volume") to "bluetooth volume", tr("AVRCP version") to "bluetooth", tr("MAP version") to "bluetooth messages",
        tr("Maximum connected audio devices") to "bluetooth", tr("Disable A2DP hardware offload") to "bluetooth", tr("Disable LE audio hardware offload") to "bluetooth",
        tr("Bypass LE audio allowlist") to "bluetooth", tr("Dual mode audio") to "bluetooth le audio"))
    addAll(group("NFC", "settings/Nfc", tr("Default wallet app") to "payment pay tap", tr("Default payment app") to "wallet pay tap",
        tr("Pay with the default app") to "payment foreground"))
    addAll(group(tr("NFC > NFC settings"), "settings/nfc:settings",
        tr("Require device unlock for NFC") to "secure nfc", tr("Read NFC tags") to "reader", tr("NFC power saving") to "",
        tr("NFC NCI unfiltered log") to "", tr("NFC verbose vendor log") to ""))
    addAll(group(tr("Hotspot"), "settings/Hotspot", tr("Hotspot MAC address") to "randomized"))
    addAll(group("SIM", "settings/Sim", tr("Data switching") to "sim mobile data auto", tr("Use this SIM") to "sim turn off disable",
        tr("Roaming") to "sim abroad", tr("Backup calling") to "sim cross calling wifi", tr("SIM card lock") to "pin",
        tr("Add eSIM") to "esim qr code", tr("Android's SIM manager") to "sim"))
    addAll(group(tr("Sounds and vibration"), "settings/Sounds", tr("Keyboard sounds") to "", tr("System vibration") to "haptics"))
    addAll(group(tr("Sounds and vibration > Notification vibration"), "settings/Sounds/notifvib", tr("Vibrate for notifications") to ""))
    addAll(group(tr("Notifications"), "settings/Notifications", tr("App notifications") to "", tr("Only new notifications") to "lock screen unseen",
        tr("Compact") to "lock screen notifications", tr("Open notification history") to ""))
    addAll(group(tr("Do not disturb"), "settings/DoNotDisturb", tr("Media") to "dnd", tr("Reminders") to "dnd", tr("Calendar events") to "dnd",
        tr("Silenced notifications") to "dnd", tr("Schedules and modes") to "dnd bedtime", tr("Apps that can interrupt") to "dnd"))
    addAll(group(tr("Display"), "settings/Display", tr("Schedule") to "night light eye comfort", tr("Turns on at") to "night light", tr("Turns off at") to "night light"))
    addAll(group(tr("Personalization"), "settings/Personalization", tr("Change wallpaper") to "background"))
    addAll(group(tr("Developer"), "settings/Developer", tr("Current ADB port") to "adb connect wireless", tr("Verify apps over USB") to "adb"))
    addAll(group(tr("Lock screen"), "settings/LockScreen", tr("Notifications on lock screen") to "", tr("Use device controls without unlocking") to "smart home"))
    addAll(group(tr("General"), "settings/General", tr("Set time zone automatically") to "timezone", tr("On-screen keyboard with a physical one") to "ime"))
    addAll(group(tr("About"), "settings/About", tr("Bootloader") to "unlocked"))
}.filter { Build.VERSION.SDK_INT >= (ADDED_IN[it.title] ?: 28) }.distinctBy { it.route + "\u0000" + it.title }
