# Blackout

A black screen for your AMOLED phone that shows only what you want to see: the **clock**, your **Bluetooth headphones' battery**, your **phone's battery**, and charging details (time to full, voltage, current).

## Why

I wanted to see my Bluetooth headphones' battery level at a glance, on an otherwise dark screen. I looked for an app that does that and couldn't find one (there are many clock and battery apps, but none showed headphone battery), so I built it.

On an AMOLED panel black pixels emit no light, so a black screen with a small dim label uses very little power. The label drifts a little every couple of minutes to avoid burn-in.

## Features

- Choose what to show: clock, Bluetooth battery, phone battery, charging time left, voltage, current.
- Live battery details (charging state, time to full, voltage, current) in the app itself.
- A small floating 🌙 button over any app or game: tap it to go black. Drag it anywhere; it remembers its position.
- Tap the black screen for **−** / **+** (how dark it is, from 100% black down to 50%) and an **Unlock** button.
- Hold the 🌙 button to open the app; the **Stop** button there closes the floating button (**Start** brings it back).

## Install

1. Download `kduchno_black_overlay.apk` from the [latest release](https://github.com/kduchno/black_overlay/releases/latest) and install it (allow installing from unknown sources if asked).
2. Grant the app permission to switch on its accessibility service, once, from a computer with adb:
   ```
   adb shell pm grant com.karol.blackoverlay android.permission.WRITE_SECURE_SETTINGS
   ```
   Without this step the Start button opens Accessibility settings and you enable "Blackout" there by hand.
3. Open the app, pick what to show, and press **Start**. The Bluetooth permission is requested in the app.

## Notes

- Headphone battery is read through a hidden Android API (via reflection), and the headphones must report their battery over Bluetooth. It works on my phone but may not on every device or Android version; if it can't be read, `--` is shown.
- The overlay is an accessibility overlay, which is the only way to cover the status bar. The app does not read your screen and has no internet permission, so nothing leaves your phone. See [PRIVACY.md](PRIVACY.md).
- Because of how it uses the accessibility service, it is distributed here on GitHub rather than on Google Play.

## Build

Needs JDK 17 and Gradle 8.11.1 or newer.

```
gradle :app:assembleRelease
```

Without signing variables the release APK is signed with the debug key. To sign with your own key, set `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` (or put them in a git-ignored `keystore.properties`). Pushing a tag like `v1.2` builds and publishes a signed APK through GitHub Actions.

## About

Written together with [Claude](https://claude.ai), an AI assistant made by Anthropic.

## License

Public domain ([The Unlicense](LICENSE)): copy, modify, use and distribute it however you like, no strings attached.
