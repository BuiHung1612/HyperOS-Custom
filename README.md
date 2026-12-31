# HyperOS Custom

A HyperOS utility by **HUNGBUI / Slowbuild**. Written in **Kotlin** with **Jetpack Compose / Material 3**. Package: `com.slowbuild.hyperoscustom`; version `1.0.10`. The interface is English only.

<img src="docs/app-icon.png" width="128" alt="HyperOS Custom icon" />

The dashboard separates selected providers, actual whitelist membership, Autostart, permissions and service status. It presents one primary action for the current state, with protected-app and Advanced options cards. Light, dark and system themes are supported. Check results and background errors appear inline; successful background checks are silent. Explicit actions such as saving configuration use a themed top toast. Advanced options groups monitoring, permission and battery guidance, history, tools, and updates. Permission screens are opened for the user to configure; the app cannot enable Autostart itself.

## Notification protection

- **Push service**: choose one or more push services: Google Play services (`com.google.android.gms`) and ReVanced microG (`app.revanced.android.gms`). Custom push providers can be selected explicitly in Advanced options. On upgrade, known providers keep their role; other existing entries stay protected until explicitly selected as push providers.
- **Protected apps**: add other apps that must stay out of background restrictions (messaging apps, CarWith, and so on). The dialog has a search box. By default it lists only apps that receive FCM push; turn on **Show all apps** to list every app with a launcher icon. The configuration is stored as a comma-separated package list.
- It only edits a list that is **readable and non-empty**: it keeps the existing packages and adds configured push providers, other protected apps and HyperOS Custom itself without duplicates. It re-reads before writing to reduce the chance of losing concurrent changes; this is not an atomic update. It never restores an old backup and never adds WeChat or Play Store on its own. Any format other than a comma-separated package list is reported as incompatible and is not written.
- A missing key, an empty list, an unrecognised format, a read error and a write error are reported separately. A missing key is not enough to conclude the ROM is unsupported: check compatibility before changing anything by hand.
- After a write it reads the value back and only reports success when the packages to protect and the original packages are still there.
- Configuration, service state and Autostart of the guard and the providers are told apart. The last check, last successful check, last successful repair and last error (with the time it happened) are saved; the error history is not cleared when a later run recovers.
- "Monitoring verified" requires a running service, write permission, a successful whitelist check, and at least one selected push provider, with the guard and selected providers verified. Other protected apps have their own warnings. It does **not** prove that notifications arrive end to end.
- **Autostart alert**: while protection is on, the guard posts a high-priority notification (its own channel) when Autostart for the guard or a configured package turns off. It does not count an alert blocked by notification settings as delivered. Each affected package has its own alert and exact App info destination; recovery removes that package’s alert. The home card also shows an **Open Autostart switch** button for every app whose Autostart reads as off (Unknown is never treated as off).
- The Autostart button opens **App info of the exact package**. On a K70 Pro / HyperOS 3 that page has the Autostart switch; the Permissions page does not.

- **Optional Greezer allowlist**: opt in on the verified Redmi K70 Pro / HyperOS 3.0.307.0.WNMCNXM build. It is a separate layer from MILLET; other ROMs are not written. The framework may not load this list at boot, so the guard touches the value once per process start (one trailing `_`, same entries). The app offers PowerKeeper and Doze settings guidance rather than claiming access to their private policies. See [Greezer and PowerKeeper investigation](docs/GREEZER_OPTIONAL.md).

## Shortcuts, backup and reports

- **Quick Settings tile** ("FCM guard"): tap turns protection on (and runs Check & repair) or off. Without the Modify system settings permission it opens the app instead. Add it from the Quick Settings edit screen.
- **Advanced options → Tools**: **Export / Import protected apps** (JSON through the system file picker; no storage permission; import only adds, never removes) and **Export report** (share sheet). The report holds the Android and ROM build, whether the key is readable, the whitelist format and entry count, and the state of each push service. It lists no installed apps or whitelist contents.
- **Receive push but not protected**: after **Scan FCM apps**, apps that declare FCM receivers and are not protected yet are suggested with a one-tap **Add**.
- **Stop history** (Checks & history): the last 10 times Android ended the guard process and why. Android 11+ only, because earlier versions do not record it.

## Resources and limits

The service watches the configured MILLET key and the optional Greezer key when enabled, using ContentObserver plus a JobScheduler content trigger. The trigger is held by the system, runs only when a watched key changes, and still works if HyperOS silently drops the app's own observer and screen receiver. The service renews those registrations at bounded intervals and checks actual membership on existing unlocked-screen polls; only missing entries trigger repair. Automatic writes are limited to one attempt per key per 30 seconds; a repair held back by that limit is retried once when it expires. PowerKeeper may regenerate MILLET, so protection is not permanent. The fallback check every 30 minutes uses a coroutine delay and **does not wake the device**. The app takes no wake locks and does no periodic app scans; Android keeps the device awake for about one second while the trigger job runs. The network is only used for the update check (see below): periodically when the app opens, and when you tap the check button. The notification updates only when its content or state changes. App scanning runs only when you ask for it.

The UI updates on preference and lifecycle changes and service state; there is no polling loop every few seconds. When the UI is hidden the collection loop stops. Release builds use R8 and resource shrinking.

Autostart has no verified public change callback on HyperOS. The guard checks about every 60 seconds while the screen is on and unlocked, or every 5 seconds for two minutes after opening App info for a monitored package. It does not poll while the screen is off, so warnings can arrive after wake. Boot monitoring is requested after unlock when enabled; before-unlock operation is not supported. The persistent notification shows service errors and warnings; a background-only service has no such warning and is easier for the ROM to stop.

The app does not turn Autostart on: the Modify system settings permission is not enough to change that switch, so you switch it on yourself in App info. HyperOS can still stop the app or optimise its auto-start permission. After a repair the app asks Xiaomi's system receiver to thaw GMS, then sends `GCM_RECONNECT` and heartbeat broadcasts. These are only sent when the GMS provider is selected, and sending them does not prove that GMS reconnected; with ReVanced or any other package the app reports it as unverified and sends nothing to a Google replacement.

The app keeps `targetSdk 22` because Android rejects writes to Xiaomi's private Settings.System whitelist key from apps targeting above 22 (1.0.7 tried 24 and could not repair the whitelist on a Redmi K40S, HyperOS 1 / Android 14). `compileSdk` is 35 and `minSdk` is 24. Compose and Activity are pinned to a line compatible with SDK 35. Android 14+ refuses to install such an old target from the file manager, so install over ADB: `adb install -r --bypass-low-target-sdk-block HyperOS-Custom-<version>.apk`. Version 1.0.7 cannot be updated in place, because Android does not allow lowering the target from 24 to 22: uninstall it first, which removes its settings. The app is not distributed through Google Play.


## Updates

**Advanced options → Check for updates** asks GitHub Releases of this repository for the latest release; the app also checks automatically when it opens if its previous successful check is older than 24 hours. When a newer version exists a banner appears on the status card; choose **Download and install**. On Android 14+ the system blocks in-app installs of this app because of its `targetSdk 22`, so the dialog only links to the release notes; update over ADB as described above.

- It only downloads from `github.com` over HTTPS. A release must have an `.apk` asset with the SHA-256 that GitHub publishes (the `digest` field); the download is compared against it before installing, and a missing or wrong checksum means nothing is installed.
- Android does the install and asks you to confirm. Android only accepts an update signed with the **same key** as the installed app, so keep the release signing key fixed. If the system asks, allow "Install unknown apps" for HyperOS Custom.
- Extra permissions: `INTERNET` and `REQUEST_INSTALL_PACKAGES`. The download-and-install path has not been exercised end to end against a real published release.

## Build and test

Requires JDK 17 and Android SDK platform 35. Set `ANDROID_HOME` or `sdk.dir` in `local.properties`. The Gradle wrapper is included.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease :app:lintDebug
```

Run the Compose UI tests on a **real connected phone**, not an emulator:

```sh
ADB_COMMAND=/path/to/adb tools/test_device.sh '<device-serial>'
```

Do not run it alongside another screen-reading or instrumentation session, and do not touch the phone while the tests run. HyperOS may ask you to confirm opening the test Activity from the background. The UI tests use a separate debug-only Activity with empty callbacks so they do not change the real protection configuration. The suite covers the whitelist and health logic, UI interaction, and layout at 6 widths with 130% font size. Building and testing do not replace checking push delivery, deep sleep or durability after a reboot on a real phone.

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`. A release build without a signing key is **unsigned**. Build CI runs the unit tests, builds, lints and uploads the APK and reports. The separate Release workflow runs on a matching version tag and publishes a signed APK and checksum. CI does not boot an emulator; UI tests have to run on a connected device.

To sign your own release, create a new key and keep it fixed. Environment variables: `HYPEROS_CUSTOM_KEYSTORE_FILE`, `HYPEROS_CUSTOM_KEYSTORE_PASSWORD`, `HYPEROS_CUSTOM_KEY_ALIAS`, `HYPEROS_CUSTOM_KEY_PASSWORD` (defaults to the store password). CI uses the secrets `SIGNING_KEYSTORE_BASE64`, `SIGNING_KEYSTORE_PASSWORD`, `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD`.

If FCMGuard-HyperOS (a different app) is still installed, turn its service off so the two apps do not write the whitelist at the same time. Source: https://github.com/BuiHung1612/HyperOS-Custom.

Manual device checklist: [docs/TESTING.md](docs/TESTING.md). targetSdk 22 risks and alternatives: [docs/TARGET_SDK.md](docs/TARGET_SDK.md).

## License

MIT, see [LICENSE](LICENSE).

Platform investigation notes: https://github.com/dingwen07/hyperos-fcm-fix
