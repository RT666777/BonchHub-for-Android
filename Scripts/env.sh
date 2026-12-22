# Find Java and the Android SDK. Sourced by the other scripts.
if ! java -version >/dev/null 2>&1; then
  for home in "/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
    "$HOME/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
    /opt/android-studio/jbr "$HOME/android-studio/jbr" /snap/android-studio/current/jbr; do
    if [ -x "$home/bin/java" ]; then
      export JAVA_HOME="$home" PATH="$home/bin:$PATH"
      break
    fi
  done
fi

sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
if [ -z "$sdk" ] && [ -f local.properties ]; then
  sdk=$(sed -n 's/^sdk\.dir=//p' local.properties | sed 's/\\//g' | head -1)
fi
if [ -z "$sdk" ]; then
  for folder in "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do
    if [ -d "$folder" ]; then sdk=$folder; break; fi
  done
fi
if [ -n "$sdk" ]; then
  export ANDROID_HOME="$sdk" PATH="$sdk/platform-tools:$sdk/emulator:$PATH"
fi
