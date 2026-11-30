# HyperOS Custom 0.1.0 verification

Validated on 2026-11-30 using the connected Redmi K70 Pro (23117RK66C), HyperOS 3 / Android 16. No emulator was used for the completed checks.

## Automated checks

- Kotlin unit tests: **15 passed**. Missing/empty/incompatible whitelist values, package preservation, duplicates, denied permissions, read/write/read-back failures, guard + provider in one write, service health and unknown vendor AppOps.
- Compose instrumentation: **9 passed on K70 Pro**. Six logical widths (320, 360, 393, 411, 430, 480 dp) with 130% font scale, including light/dark cases; ReVanced selection, collapsed technical history and scan only after an explicit action. Test callbacks do not mutate real guard preferences.
- Debug APK, test APK and optimized release APK built successfully. Gradle wrapper exercised locally.
- Lint: **0 errors, 16 warnings**. Warnings include intentionally pinned SDK-35-compatible dependencies, legacy-target compatibility, APK locale/bundle advice and a Compose text lint registry requiring a newer lint API. Not every upstream custom lint rule is available with AGP 8.6.1.
- `git diff --check` and shell syntax validation passed.

## Real-device behavior

- The phone started with 25 existing whitelist packages. Enabling protection added only `app.revanced.android.gms` and `com.slowbuild.hyperoscustom`; all 25 originals remained.
- Removing only the guard package triggered the observer. The service restored it in **0.72 seconds in one observed run**, preserving the 27-entry list. This is a functional observation, not a latency benchmark.
- The real App info page showed Autostart disabled for MicroG RE and the guard. Autostart was enabled through the system UI; app read-back changed accordingly. Both are enabled in the final device state.
- App info was confirmed to expose the per-app Autostart switch. The former Permissions editor path did not, so the deep link now prefers App info.
- The final optimized app displayed **Running / Monitoring verified**, with MicroG RE selected. “Monitoring verified” covers the service, whitelist and readable Autostart checks; it does not establish successful push delivery.
- Manual reconnect with ReVanced displayed “Reconnect is unverified … no broadcast sent.”
- [Final overview screenshot](screenshots/overview.png).

## Resource observations

An optimized release build was signed with the local Android debug key for installation and testing.

- Cold service after package replacement, before opening UI: **19,096 KiB PSS (18.6 MiB)**, foreground service confirmed.
- Two `top` samples three seconds apart: **0.0% CPU**; cumulative CPU time stayed at 0.19 seconds in those samples.
- After UI use: **69,896 KiB PSS while UI was open** and **73,852 KiB shortly after going Home**. Cold-service memory is not the app's permanent memory footprint; Android may retain UI/runtime caches in the shared process.
- No wake lock, alarm or periodic app scan is used. Whitelist events and the non-waking 30-minute fallback drive background checks. UI refresh is event-based, not a repeating poll.

These short observations do not measure battery drain, deep sleep, long-duration survival, reboot recovery or end-to-end notification delivery. HyperOS may still stop the service or change Autostart policy. This file describes the 0.1.0 test build. Optional Shizuku Autostart repair was added later and is not covered here.

## Delivery

`artifacts/HyperOS-Custom-0.1.0-test.apk`: optimized release build, **2,843,943 bytes**, signed with the local Android debug key. This is a test artifact, not an official production signing identity. SHA-256: `0d8a4913c3d1a7f52019e012cb46f0fdf42bc2e7ebbe2f99192abeb23db5a93f`.

Detailed build, unit-test, instrumentation and resource outputs are under the ignored `app/build/reports/` directory. The test companion APK was removed from the phone after verification. The optimized app remains installed with monitoring enabled.

The new remote repository and official release have not been created. MIT attribution remains in LICENSE, alongside HUNGBUI / Slowbuild's fork attribution.
