#!/usr/bin/env bash
# Compila el APK debug e instala en la TV. No cambia el Home ni ningún ajuste.
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"
TV="${TV_HOST:-192.168.3.8}:5555"
APK=app/build/outputs/apk/debug/app-debug.apk

./gradlew --offline assembleDebug -q
echo "APK: $APK ($(du -h "$APK" | cut -f1))"
adb connect "$TV" >/dev/null 2>&1 || true
adb -s "$TV" install -r "$APK"
