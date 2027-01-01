#!/usr/bin/env bash
# Smoke test on a running emulator or phone: install the APK, open the app, let Android's monkey tap around,
# and fail if the app crashed or froze (ANR). Needs no test code, so every app can use it as is.
# Usage: tools/device_smoke.sh <apk> <package> [events]
# Used by .github/workflows/checks.yml, and works the same against an emulator on your computer or a USB phone.
set -euo pipefail
apk="$1"; pkg="$2"; events="${3:-400}"
out="${SMOKE_OUT:-smoke}"; mkdir -p "$out"

adb wait-for-device
# Installing can hang on an emulator, for ever. So each try gets two minutes, where the computer has the timeout command.
limit() { if command -v timeout >/dev/null; then timeout 120 "$@"; else "$@"; fi; }
installed=0
for _ in 1 2 3; do limit adb install -r -g "$apk" && installed=1 && break; echo "Installing did not work, trying again."; sleep 5; done
[ "$installed" = 1 ] || { echo "::error::could not install $apk"; exit 1; }
for _ in 1 2 3 4 5; do adb logcat -c && break; sleep 1; done  # Some Android versions refuse now and then.
adb shell monkey -p "$pkg" -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 10
adb shell screencap -p /sdcard/first.png && adb pull /sdcard/first.png "$out/first-screen.png" >/dev/null || true

# Random taps, swipes and back presses; no home/power keys so the app stays in front.
set +e
adb shell monkey -p "$pkg" -s 42 --throttle 150 --pct-syskeys 0 --pct-appswitch 0 \
  --ignore-security-exceptions -v "$events" > "$out/monkey.txt" 2>&1
set -e
adb logcat -d > "$out/logcat.txt" || true

failed=0
if grep -qE "^// (CRASH|NOT RESPONDING): $pkg" "$out/monkey.txt"; then failed=1; fi
# Not grep -q here: it stops reading early, the first grep then ends with an error, and pipefail hides the crash.
if grep -A3 "FATAL EXCEPTION" "$out/logcat.txt" | grep "Process: $pkg" >/dev/null; then failed=1; fi
if grep -qE "ANR in $pkg( |$)" "$out/logcat.txt"; then failed=1; fi

if [ "$failed" = 1 ]; then
  echo "::error::$pkg crashed or froze during the smoke test. First lines of the crash:"
  # What each thread was doing when the app froze. Needs an emulator that allows root, so a phone just skips it.
  limit adb root >/dev/null 2>&1 && sleep 2 && limit adb wait-for-device && limit adb pull /data/anr "$out/anr" >/dev/null 2>&1 || true
  grep -A25 -E "FATAL EXCEPTION|ANR in $pkg|^// (CRASH|NOT RESPONDING)" "$out/logcat.txt" "$out/monkey.txt" | head -60 || true
  exit 1
fi
if ! grep -q "^// Monkey finished" "$out/monkey.txt"; then
  echo "::error::The random taps stopped early, so nothing is proven. Last lines:"; tail -15 "$out/monkey.txt"
  exit 1
fi
echo "Smoke test passed: $pkg opened and survived $events monkey events."
