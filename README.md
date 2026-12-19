# Cody Settings

A settings app for Android that gets to the options the stock Settings app hides or makes hard to reach. It uses [Shizuku](https://shizuku.rikka.app/) (or root, if you have it) to read and change settings with the same access as `adb shell`.

<p>
  <img src="docs/screenshots/home-dark.png" width="200">
  <img src="docs/screenshots/settings-dark.png" width="200">
  <img src="docs/screenshots/wifi-dark.png" width="200">
  <img src="docs/screenshots/apps-dark.png" width="200">
</p>
<p>
  <img src="docs/screenshots/home-light.png" width="200">
  <img src="docs/screenshots/developer-light.png" width="200">
  <img src="docs/screenshots/other-light.png" width="200">
  <img src="docs/screenshots/apps-light.png" width="200">
</p>

## What it does

- Settings pages for Wi-Fi, mobile data, Bluetooth, NFC, hotspot, SIM cards, USB, display, sound, notifications, developer options and more, including the ones Android only exposes through adb
- An app manager: permissions (including ADB-only ones), notification categories, battery use, components, manifest viewer, debloating with ratings from UAD
- Vendor pages with shortcuts into Samsung, Xiaomi, OnePlus and other manufacturers' own settings
- A file browser that can see the whole phone through Shizuku
- Search across every setting, which opens the exact page and points at the option
- Long-press a setting to copy the adb command that reads or changes it (turn this on in the app's settings)
- Available in English, Romanian, German, Spanish, French, Russian, Hindi, Chinese and Japanese, picked from Android's per-app language setting

## Requirements

- Android 9 or newer
- Shizuku running, or root, for anything beyond the basics

## Building

Open the project in Android Studio, or:

```
./gradlew assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/`.

Some features run small helper classes from the app's own APK inside the shell process (`app_process`). If those stop working after using Android Studio's Apply Changes, reinstall the app fully.

## Built with

- Kotlin
- Jetpack Compose and Material 3
- Shizuku API
- Kotlin coroutines

The project is split into Gradle modules: `app`, `core/*` (UI, preferences, logging, Shizuku, apps) and `feature/*` (home, settings, apps, files, device, other).

## Credits

- [Shizuku](https://github.com/RikkaApps/Shizuku) for the adb-level access
- [Universal Android Debloater Next Generation](https://github.com/Universal-Debloater-Alliance/universal-android-debloater-next-generation) for the app removal ratings and descriptions

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for licenses.

## License

GPL-3.0. See [LICENSE](LICENSE).

A lot of the heavy lifting on this project was done with Claude.
