#!/usr/bin/env bash
# Tries the in-app update without GitHub: the Mac serves update.json and the APK, the phone reads
# them through `adb reverse`.
#
#   scripts/local-update-test.sh install            install the current version, pointed at the Mac
#   scripts/local-update-test.sh serve 2 0.1.1      build version 2 and serve it until Ctrl+C
#   scripts/local-update-test.sh serve 2 0.1.1 bad  the same, with a wrong checksum in update.json
#
# Afterwards put the normal build back with: ./gradlew :app:assembleDebug && adb install -r <apk>
set -euo pipefail

cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"

PORT=8765
FEED="http://127.0.0.1:${PORT}/update.json"
APK="app/build/outputs/apk/debug/app-debug.apk"
SERVE_DIR="build/local-update"

case "${1:-}" in
  install)
    ./gradlew -q :app:assembleDebug "-Pneo.updateFeedUrl=${FEED}"
    adb install -r "$APK"
    ;;
  serve)
    code="${2:?version code, for example 2}"
    name="${3:?version name, for example 0.1.1}"
    ./gradlew -q :app:assembleDebug "-Pneo.updateFeedUrl=${FEED}" "-Pneo.versionCode=${code}" "-Pneo.versionName=${name}"
    mkdir -p "$SERVE_DIR"
    cp "$APK" "$SERVE_DIR/neo.apk"
    sha="$(shasum -a 256 "$SERVE_DIR/neo.apk" | cut -d' ' -f1)"
    if [ "${4:-}" = "bad" ]; then sha="$(printf '0%.0s' {1..64})"; fi
    printf '{"versionCode":%s,"versionName":"%s","apk":"neo.apk","sha256":"%s","notes":"Local test build"}\n' \
      "$code" "$name" "$sha" > "$SERVE_DIR/update.json"
    adb reverse "tcp:${PORT}" "tcp:${PORT}"
    trap 'adb reverse --remove "tcp:${PORT}" || true' EXIT
    echo "Serving version ${name} (${code}) on ${FEED}. Ctrl+C stops."
    python3 -m http.server "$PORT" --bind 127.0.0.1 --directory "$SERVE_DIR"
    ;;
  *)
    sed -n '2,10p' "$0"
    exit 1
    ;;
esac
