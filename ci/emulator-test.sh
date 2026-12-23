#!/usr/bin/env bash
# Runs the translator over the demo shop page and saves what the screen shows.
set -euo pipefail
OUT=screens-api$1; mkdir -p "$OUT"
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
trap 'adb logcat -d > "$OUT/log.txt" || true' EXIT
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r demo/build/outputs/apk/debug/demo-debug.apk
adb shell settings put global hide_error_dialogs 1
adb logcat -c
adb shell am start -W -n ph.tundra.translate/.MainActivity
for i in $(seq 90); do adb logcat -d -s TundraTranslate | grep -q MODEL_READY && break; sleep 2; done
shot 1-setup
adb logcat -d -s TundraTranslate | grep MODEL_READY
adb shell settings put secure enabled_accessibility_services ph.tundra.translate/ph.tundra.translate.TranslateService
adb shell settings put secure accessibility_enabled 1
sleep 3
adb shell am start -W -n ph.tundra.demoshop/.ShopActivity
waitscan() { for i in $(seq 45); do [ "$(adb logcat -d -s TundraTranslate | grep -cE "labels=[1-9]" || true)" -ge "$1" ] && return 0; sleep 1; done; echo "No translation $1"; shot timeout; return 1; }
waitscan 1; sleep 2; shot 2-shop
N=$(adb logcat -d -s TundraTranslate | grep -cE "labels=[1-9]")
read -r W H < <(adb shell wm size | tail -1 | grep -oE '[0-9]+x[0-9]+' | tr x ' ')
adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/3)) 600
waitscan $((N+1)); sleep 2; shot 3-scrolled
adb shell input keyevent HOME; sleep 3; shot 4-home
adb logcat -d -s TundraTranslate
adb logcat -d -s TundraTranslate | grep -qE 'labels=[1-9]'
! adb logcat -d | grep -A3 'FATAL EXCEPTION' | grep 'ph.tundra.translate'
