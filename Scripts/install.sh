#!/bin/bash
# Build the demo and install it on a connected phone.
#
#   bash Scripts/install.sh
#
# DEVICE=SERIAL chooses one of several devices from `adb devices`.
set -euo pipefail
cd "$(dirname "$0")/.."
source Scripts/env.sh

command -v adb >/dev/null || { echo "The Android SDK is required. Run Scripts/setup.sh --check." >&2; exit 1; }
devices=$(adb devices | awk 'NR > 1 && $2 == "device" { print $1 }')
device=${DEVICE:-$devices}
if [ -z "$device" ] || [ "$(echo "$device" | wc -l)" -ne 1 ]; then
  echo "TODO  Connect exactly one phone, turn on USB debugging and allow it on the phone's screen." >&2
  echo "      With several devices set DEVICE to a serial from \`adb devices\`." >&2
  exit 1
fi

application=$(sed -n 's/^bonch\.applicationId=//p' local.properties 2>/dev/null || true)
package=${application:-org.bonchhub.community}.demo
./gradlew --quiet :app:assembleDebug -Pbonch.useMockData=true
adb -s "$device" install -r app/build/outputs/apk/debug/app-debug.apk
adb -s "$device" shell am start -n "$package/org.bonchhub.community.MainActivity" >/dev/null
echo "Installed $package."
