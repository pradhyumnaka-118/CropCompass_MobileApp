#!/bin/sh
# Connect one authorized USB device without exposing the account server on Wi-Fi.
set -eu
cd "$(dirname "$0")/.."
adb="${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb"
if [ ! -x "$adb" ]; then adb=adb; fi
"$adb" -d get-state >/dev/null || { echo 'Connect one Android phone and authorize USB debugging.' >&2; exit 1; }
"$adb" -d reverse tcp:8000 tcp:8000
# Prefer a locally configured build; the checked-in demo contains no live API key.
apk=CropCompass-debug.apk
if [ -f app/build/outputs/apk/debug/app-debug.apk ]; then
    apk=app/build/outputs/apk/debug/app-debug.apk
fi
"$adb" -d install -r "$apk"
if curl -fsS http://127.0.0.1:8000/health | grep -q '"status":"ok"'; then
    echo 'Account API already running. Keep USB connected.'
else
    cd backend
    exec npm start
fi
