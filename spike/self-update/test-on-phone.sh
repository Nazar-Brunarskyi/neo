#!/bin/bash
# THROWAWAY SPIKE helper: puts version 1 on the connected phone and serves version 2 to it.
# Usage: ./test-on-phone.sh   (phone connected by USB, USB debugging on). Stop with Ctrl+C.
set -euo pipefail
cd "$(dirname "$0")"

PORT=8765
PACKAGE=dev.neo.spike

if [ "$(adb get-state 2>/dev/null)" != "device" ]; then
  echo "Телефон не знайдено. Підключи його кабелем і дозволь налагодження по USB."
  exit 1
fi

echo "Телефон: $(adb shell getprop ro.product.model | tr -d '\r')," \
     "Android $(adb shell getprop ro.build.version.release | tr -d '\r')," \
     "One UI build $(adb shell getprop ro.build.version.oneui | tr -d '\r')"

# Start from a clean version 1 every time.
adb uninstall "$PACKAGE" >/dev/null 2>&1 || true
adb install dist/neo-spike-v1.apk

# The phone reaches this Mac as 127.0.0.1:$PORT through the USB cable.
adb reverse "tcp:$PORT" "tcp:$PORT"
adb shell am start -n "$PACKAGE/.MainActivity" >/dev/null

echo
echo "Версію 1 встановлено й відкрито. Роздаю версію 2 на порту $PORT (Ctrl+C — зупинити)."
exec python3 -m http.server "$PORT" --bind 127.0.0.1 --directory dist/serve
