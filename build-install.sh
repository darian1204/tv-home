#!/usr/bin/env bash
# Compila el APK release (firmado con la llave debug) e instala en la TV. No cambia el Home ni ningún ajuste.
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"
TV="${TV_HOST:-192.168.3.8}:5555"
APK=app/build/outputs/apk/release/app-release.apk

./gradlew --offline assembleRelease -q
echo "APK: $APK ($(du -h "$APK" | cut -f1))"
adb connect "$TV" >/dev/null 2>&1 || true
adb -s "$TV" install -r "$APK"
# AOT: menos RAM y arranque más rápido que el JIT
adb -s "$TV" shell cmd package compile -m speed -f com.darian.tvhome >/dev/null
