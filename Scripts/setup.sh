#!/bin/bash
# From a fresh clone to a running app: check this computer, build the demo, open it.
# Works on macOS and Linux. On Windows open the folder in Android Studio.
#
#   bash Scripts/setup.sh           check, build and run
#   bash Scripts/setup.sh --check   only check this computer
#
# Never uses sudo. Whatever needs the owner of the computer is printed as a TODO.
# Exit codes: 0 done, 1 something is missing or failed.
set -euo pipefail
cd "$(dirname "$0")/.."

case ${1:-} in
  ""|--check) ;;
  *) echo "Unknown option: $1" >&2; exit 1 ;;
esac

source Scripts/env.sh
missing=0
ok() { echo "OK    $1"; }
todo() { echo "TODO  $1"; missing=1; }

version=$(java -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p' | head -1 || true)
if [ -z "$version" ]; then
  todo "Java was not found. Install Android Studio, it includes one."
elif [ "$version" -lt 17 ]; then
  todo "Java $version is too old. Install Android Studio, or Java 17 or newer."
else
  ok "Java $version"
fi

if [ -z "${ANDROID_HOME:-}" ] || [ ! -d "$ANDROID_HOME" ]; then
  todo "The Android SDK was not found. Install Android Studio and open it once."
elif [ ! -x "$ANDROID_HOME/platform-tools/adb" ]; then
  todo "Install Android SDK Platform-Tools: Android Studio, Settings, Android SDK, SDK Tools."
else
  ok "Android SDK in $ANDROID_HOME"
  if [ ! -d "$ANDROID_HOME/licenses" ]; then
    todo "Accept the Android SDK licences: open the project in Android Studio once."
  fi
fi
[ $missing = 0 ] || { echo "Fix the TODO items and run this script again."; exit 1; }

has_device() { adb devices | awk 'NR > 1 && $2 == "device" { found = 1 } END { exit !found }'; }
if has_device; then
  ok "Device or running emulator"
else
  avd=$(emulator -list-avds 2>/dev/null | grep -E '^[A-Za-z0-9._-]+$' | head -1 || true)
  if [ -z "$avd" ]; then
    todo "Connect a phone with USB debugging, or create an emulator: Android Studio, Device Manager. Android 10 or newer."
    echo "Fix the TODO items and run this script again."
    exit 1
  fi
  ok "Emulator $avd"
fi

if [ "${1:-}" = --check ]; then
  echo "This computer is ready."
  exit 0
fi

if ! has_device; then
  echo "Starting the emulator $avd."
  mkdir -p build
  nohup emulator -avd "$avd" >build/emulator.log 2>&1 &
  emulator=$!
  for _ in $(seq 100); do
    if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; then break; fi
    kill -0 $emulator 2>/dev/null || break
    sleep 3
  done
  if ! has_device; then
    tail -15 build/emulator.log >&2
    echo "The emulator did not start. Start it in Android Studio and run this script again." >&2
    exit 1
  fi
fi

echo "Building. The first build downloads libraries and takes several minutes."
bash Scripts/demo.sh schedule
echo "The app is running with demo data."
