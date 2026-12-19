# راوتري (My Router) — Fiberhome HG6145D2 Android App

Native Android app built with Kotlin, Jetpack Compose, Material 3, and a hidden WebView bridge so the router's own JavaScript handles `fhencrypt()` login and XOR response decoding.

## Quick start in Android Studio
1. Extract this project ZIP and open the folder in Android Studio (Ladybug or newer).
2. Let Gradle sync (requires JDK 17).
3. Run unit tests: `./gradlew testDebugUnitTest`
4. Run on your phone connected to your home Wi-Fi.

## Configuring RouterMethods (Learn Mode)
The default `RouterMethods` object contains `LOGIN = "do_login"` and `DEVICE_NAME = "get_device_name"`, with `WIFI_CLIENTS`, `ACL_GET`, and `ACL_SET` ready to be filled in:
- Open **Settings → Learn Mode (Advanced)** inside the app.
- Browse to the router's **Wi-Fi Client List** and **MAC Filter / ACL** pages.
- Add and remove one test entry.
- Switch to the **Captured** tab and assign each captured `ajaxmethod` to **Clients list**, **ACL read**, **ACL add**, and **ACL delete**.
- Tap **Save overrides**. Passwords (`loginpd`, `loginpp`) are always masked.

## Building a signed release APK
1. Open **Build → Generate Signed App Bundle or APK…**
2. Select **APK**, click **Next**.
3. Click **Create new…** to create your keystore (store it safely!).
4. Choose **release** build variant and click **Create**.
5. Install `app/release/app-release.apk` on your phone.

## Security highlights
- Trust-On-First-Use (TOFU) SHA-256 certificate pinning strictly for the configured router IP.
- Credentials stored via `EncryptedSharedPreferences` (Android Keystore).
- No internet backend, no ads, no analytics.
- Blacklist-only ACL safety check (never switches router to whitelist mode).
- Automatic logout after 2 minutes in the background.
