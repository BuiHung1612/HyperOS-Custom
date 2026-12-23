#!/usr/bin/env bash
# Run Compose checks on an explicitly selected, already connected physical Android phone.
set -euo pipefail
if [ "$#" -ne 1 ]; then
  echo "Usage: $0 <adb-device-serial>" >&2
  exit 2
fi
device_serial="$1"
adb_cmd="${ADB_COMMAND:-adb}"
project_dir="$(cd "$(dirname "$0")/.." && pwd)"
cd "$project_dir"
if [ "$("$adb_cmd" -s "$device_serial" shell getprop ro.kernel.qemu | tr -d '\r')" = "1" ]; then
  echo "Use a physical phone; this script never starts or tests an emulator." >&2
  exit 2
fi
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
install_flags=(-r -t)
sdk_level="$("$adb_cmd" -s "$device_serial" shell getprop ro.build.version.sdk | tr -d '\r')"
if [ "$sdk_level" -ge 34 ]; then install_flags+=(--bypass-low-target-sdk-block); fi
"$adb_cmd" -s "$device_serial" install "${install_flags[@]}" app/build/outputs/apk/debug/app-debug.apk
"$adb_cmd" -s "$device_serial" install "${install_flags[@]}" app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
mkdir -p app/build/reports
"$adb_cmd" -s "$device_serial" shell am instrument -w -r \
  com.slowbuild.hyperoscustom.test/androidx.test.runner.AndroidJUnitRunner | tee app/build/reports/device-tests.txt
rg -q '^OK \([0-9]+ tests?\)' app/build/reports/device-tests.txt
