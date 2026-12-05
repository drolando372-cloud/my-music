#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
if ! command -v gradle >/dev/null 2>&1; then
  echo "ERROR: Gradle no está instalado o no está en PATH."
  exit 2
fi
gradle testDebugUnitTest assembleDebug --no-daemon
APK="app/build/outputs/apk/debug/app-debug.apk"
test -s "$APK"
echo "BUILD OK: $APK"
sha256sum "$APK"
