#!/bin/bash
# Build the demo, open a screen on a device or emulator and save a screenshot.
#
#   bash Scripts/demo.sh [ROUTE] [OUTPUT.png]
#
# Routes are listed in Documentation/Features.md. Settings:
#   DEVICE=emulator-5554   serial from `adb devices`; default is the first one
#   APPEARANCE=dark        light by default
#   WAIT=10                seconds before the screenshot, 6 by default
#   SKIP_BUILD=1           reuse the previous build
#   FRESH=1                remove the demo app and its data first
set -euo pipefail
cd "$(dirname "$0")/.."
source Scripts/env.sh

route=${1:-schedule}
output=${2:-build/screenshots/${route//\//-}-${APPEARANCE:-light}.png}
application=$(sed -n 's/^bonch\.applicationId=//p' local.properties 2>/dev/null || true)
package=${application:-org.bonchhub.community}.demo
apk=app/build/outputs/apk/debug/app-debug.apk

command -v adb >/dev/null || { echo "The Android SDK is required. Without it run Scripts/check.sh." >&2; exit 1; }
device=${DEVICE:-$(adb devices | awk 'NR > 1 && $2 == "device" { print $1; exit }')}
[ -n "$device" ] || { echo "No device. Connect a phone or start an emulator." >&2; exit 1; }
phone() { adb -s "$device" "$@" </dev/null; }

if [ -z "${SKIP_BUILD:-}" ]; then ./gradlew --quiet :app:assembleDebug -Pbonch.useMockData=true; fi
if [ -n "${FRESH:-}" ]; then phone uninstall "$package" >/dev/null 2>&1 || true; fi
if [ -z "${SKIP_BUILD:-}" ] || ! phone shell pm path "$package" >/dev/null 2>&1; then
  phone install -r "$apk" >/dev/null
fi

night=no
if [ "${APPEARANCE:-light}" = dark ]; then night=yes; fi
before=$(phone shell cmd uimode night | tr -d '\r' | awk '{ print $NF }')
phone shell cmd uimode night $night >/dev/null
bar() {
  case $device in
    emulator-*) phone shell am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null ;;
  esac
}
case $device in
  emulator-*) phone shell settings put global sysui_demo_allowed 1 ;;
esac

phone shell am force-stop "$package"
phone shell am start -W -n "$package/org.bonchhub.community.MainActivity" \
  --esa org.bonchhub.community.push.links "bonchhub://$route" >/dev/null
sleep "${WAIT:-6}"
bar enter
bar clock -e hhmm 1200
bar battery -e level 100 -e plugged false
bar network -e wifi show -e level 4 -e fully true
bar notifications -e visible false
sleep 3
mkdir -p "$(dirname "$output")"
phone exec-out screencap -p >"$output"

bar exit
case $before in yes|no|auto) phone shell cmd uimode night "$before" >/dev/null ;; esac
echo "Saved $output"
