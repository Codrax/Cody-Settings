package com.codrutsoft.codysettings.feature.settings

/**
 * Every setting the app's pages offer, for Home › Search: its own name, where it is, and the page that has it.
 * [keywords] are other words people might type.
 */
data class IndexedSetting(val title: String, val path: String, val route: String, val keywords: String = "")

private fun group(path: String, route: String, vararg items: Pair<String, String>) =
    items.map { (title, words) -> IndexedSetting(title, path, route, words) }

// A page listed both as a page and inside its own group appears once (a repeat crashed search).
val SETTINGS_INDEX: List<IndexedSetting> = buildList {
    // The pages themselves.
    SettingsCategory.entries.forEach { add(IndexedSetting(it.title, "Settings", "settings/${it.name}", it.summary)) }
    addAll(group("Internet", "settings/Internet/wifi", "Wi-Fi" to "wifi wlan network", "Saved" to "saved networks forget wifi"))
    addAll(group("Internet › Wi-Fi › Wi-Fi settings", "settings/wifi:settings",
        "Restart Wi-Fi" to "wifi reset", "Hotspot 2.0" to "passpoint", "Allow WEP networks" to "",
        "Turn on Wi-Fi automatically" to "", "Notify about public networks" to "open", "Wi-Fi scanning" to "location",
        "Wi-Fi Direct with Wi-Fi off" to "", "Mobile data always active" to "", "Tethering hardware acceleration" to "offload",
        "Wi-Fi verbose logging" to "", "Wi-Fi scan throttling" to "", "Wi-Fi non-persistent MAC randomization" to "mac",
        "Wireless display certification" to "miracast"))
    addAll(group("Internet › Mobile data", "settings/Internet/mobile",
        "Mobile data" to "cellular 4g 5g", "Data roaming" to "roaming abroad", "Preferred network type" to "5g 4g lte 3g 2g",
        "Data saver" to "background data", "Mobile data always active" to "", "Data used" to "usage"))
    addAll(group("Internet › Cable", "settings/Internet/cable",
        "Ethernet" to "cable lan ip static dhcp", "USB tethering" to "share internet usb", "Ethernet tethering" to ""))
    addAll(group("Internet › VPN", "settings/Internet/vpn", "VPN" to "", "Always-on VPN" to "lockdown", "Add VPN" to "ikev2 ipsec"))
    addAll(group("Internet › Private DNS", "settings/Internet/dns", "Private DNS" to "dns over tls adguard cloudflare google"))
    addAll(group("Bluetooth", "settings/Bluetooth", "Bluetooth" to "pair devices", "Bluetooth tethering" to "share internet pan"))
    addAll(group("NFC", "settings/Nfc", "NFC" to "", "Contactless payments" to "wallet pay tap default", "Other NFC services" to ""))
    addAll(group("Hotspot", "settings/Hotspot",
        "Hotspot name" to "ssid", "Password" to "hotspot password", "Band" to "hotspot 2.4 5 6 ghz", "Security" to "hotspot wpa3 wpa2",
        "Hide hotspot name" to "", "Turn off automatically" to "hotspot", "Maximum connected devices" to ""))
    addAll(group("Flight mode", "settings/FlightMode", "Flight mode" to "airplane aeroplane", "Flight mode turns off" to "radios", "Remember Wi-Fi and Bluetooth" to ""))
    addAll(group("Sounds and vibration", "settings/Sounds",
        "Sound mode" to "mute vibrate silent", "Ringtone" to "ring sim", "Notification sound" to "", "Alarm sound" to "",
        "Volume" to "media ring alarm call", "Touch sounds" to "", "Dial pad tones" to "dtmf", "Screen lock sound" to "", "Charging sound" to "",
        "Vibration and haptics" to "", "Vibrate for calls" to "", "Vibrate first, then ring" to "ramping", "Vibration intensity" to "strength"))
    addAll(group("Sounds and vibration › Notification vibration", "settings/Sounds/notifvib", "Notification vibration" to ""))
    addAll(group("Sounds and vibration › System vibration", "settings/Sounds/sysvib",
        "Touch feedback" to "haptic", "Keyboard vibration" to "", "Charging vibration" to ""))
    addAll(group("Notifications", "settings/Notifications",
        "Pop-up notifications" to "heads up", "Snooze" to "", "Notification cooldown" to "", "Show on lock screen" to "",
        "Hide content while locked" to "private sensitive", "Show silent notifications" to "lock screen", "Battery percentage" to "status bar",
        "Vibrate icon" to "status bar", "Conversations" to "", "Bubbles" to "", "Suggested actions and replies" to "smart reply enhanced",
        "Notification dots" to "badge", "Notification history" to ""))
    addAll(group("Do not disturb", "settings/DoNotDisturb",
        "Do not disturb" to "dnd zen", "Calls" to "do not disturb dnd", "Messages" to "do not disturb dnd", "Repeat callers" to "",
        "Alarms" to "do not disturb dnd", "Duration from Quick Settings" to "do not disturb dnd"))
    addAll(group("Display", "settings/Display",
        "Dark theme" to "night mode light", "Dark theme schedule" to "sunset", "Brightness" to "adaptive", "Refresh rate" to "hz 120 90 60 smooth",
        "Screen zoom" to "display size density", "Font size and style" to "text", "Screen timeout" to "sleep", "Navigation" to "gestures buttons",
        "Eye comfort shield" to "night light blue light", "Screen mode" to "color vivid natural"))
    addAll(group("Personalization", "settings/Personalization",
        "Wallpaper" to "background", "Colors" to "material you accent theme", "Color style" to "", "System font" to ""))
    addAll(group("Printing", "settings/Printing", "Print services" to "printer"))
    addAll(group("Developer", "settings/Developer",
        "USB debugging" to "adb", "Wireless debugging" to "adb wifi", "Static ADB port" to "5555 tcpip", "Keep ADB authorizations" to "",
        "Developer options" to "", "Stay awake" to "screen on charging", "Pointer location" to "", "Don't keep activities" to ""))
    addAll(group("Lock screen", "settings/LockScreen",
        "Screen lock type" to "pin pattern password", "Lock after screen turns off" to "timeout", "Always On Display" to "aod ambient",
        "Wake for notifications" to "", "Tap to check phone" to "", "Double-tap to check phone" to "", "Open camera with power button" to "",
        "Wallet" to "pay", "Device controls" to "smart home", "QR code scanner" to "", "Screen saver" to "dream"))
    addAll(group("Security", "settings/Security",
        "Security update" to "patch", "Encryption" to "", "Verified boot" to "bootloader", "SELinux" to "", "Fingerprint and face" to "biometrics",
        "Show passwords" to "", "Clipboard access alerts" to "", "Permission manager" to "", "Privacy dashboard" to "", "Install unknown apps" to "sideload"))
    addAll(group("Accounts and backup", "settings/Accounts",
        "Accounts" to "google samsung", "Add account" to "", "Auto sync data" to "sync", "Backup" to "bmgr", "Back up now" to "", "Backup service" to "transport"))
    addAll(group("Advanced", "settings/Advanced",
        "Touch and hold delay" to "long press"))
    addAll(group("General", "settings/General",
        "Languages" to "language locale", "Set time automatically" to "date", "Date" to "day", "Time" to "clock", "Time zone" to "timezone gmt", "Time format" to "24-hour 12-hour",
        "Keyboard" to "ime input", "Spell checker" to "", "Pointer speed" to "mouse touchpad", "Autofill and passwords" to "", "Reset options" to "factory"))
    addAll(group("Developer", "settings/Developer",
        "Automatic system updates" to "ota", "WebView implementation" to "chrome",
        "Logger buffer size" to "logcat", "Show key presses" to "", "Show touchpad input" to "", "Show layout bounds" to "",
        "Force right-to-left layout" to "rtl", "Show surface updates" to "", "Simulate secondary display" to "overlay",
        "Smallest width" to "minimum width dpi density", "Simulate display cutout" to "notch", "Transparent navigation bar" to "",
        "Force dark mode" to "", "Force 4x MSAA" to "antialiasing", "Disable HW overlays" to "", "Simulate color space" to "daltonizer",
        "Strict mode" to "", "Background process limit" to "", "Always show crash dialog" to "", "Force allow apps on external" to "sd card"))
    addAll(group("Display", "settings/Display", "Stay awake while charging" to "screen on", "Show taps" to "touches"))
    addAll(group("Accessibility", "settings/Accessibility",
        "Remove animations" to "animation speed", "Window animation scale" to "animations", "Transition animation scale" to "animations", "Animator duration scale" to "animations"))
    addAll(group("Advanced", "settings/Advanced",
        "Force activities to be resizable" to "", "Multi-window for all apps" to "split screen", "Freeform windows" to "desktop"))
    addAll(group("Default apps", "settings/DefaultApps",
        "Browser" to "web", "Phone" to "dialer calls", "SMS" to "messages", "Home screen" to "launcher",
        "Digital assistant" to "assist", "Caller ID and spam" to "call screening", "Wallet" to "payments nfc",
        "Emergency app" to "", "Notes" to ""))
    addAll(group("Opening links", "settings/Links", "Open supported links" to "app links domains verified", "By app" to "links", "By link" to "links domain"))
    addAll(group("USB", "settings/Usb", "Use USB for" to "file transfer mtp ptp midi tethering", "Default USB configuration" to "usb mode",
        "USB debugging" to "adb", "Disable USB audio routing" to "dac headphones"))
    addAll(group("Performance", "settings/Performance", "Memory" to "ram usage", "Using the most memory" to "ram apps", "Running services" to "processes"))
    addAll(group("About", "settings/About",
        "Device name" to "rename", "Model" to "", "Android version" to "", "Build number" to "", "Kernel" to "", "Baseband" to "",
        "Processor" to "soc cpu", "Memory" to "ram", "Storage" to "", "Serial number" to "", "Up time" to "uptime"))
}.distinctBy { it.route + "\u0000" + it.title }
