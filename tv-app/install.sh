#!/bin/bash
# Installs the app on the TV and turns its Home button service on.
#   bash install.sh TV_ADDRESS              installs build/home.apk
#   bash install.sh TV_ADDRESS sahn.apk     installs an app file you downloaded
# ADB Debugging must be on.
[ -n "$1" ] || { echo "Usage: bash install.sh TV_ADDRESS [app file]"; exit 1; }
APK=build/home.apk; [ -n "$2" ] && APK="$(cd "$(dirname "$2")" && pwd)/$(basename "$2")"
cd "$(dirname "$0")"
ADB="$HOME/Library/Application Support/adb-tools/platform-tools/adb"; [ -x "$ADB" ] || ADB=adb
TV="$1:5555"; ME=home.tv/home.tv.HomeService
sh_() { "$ADB" -s "$TV" shell "$@" </dev/null | tr -d '\r'; }
[ -f "$APK" ] || { echo "No app file at $APK. Run build.sh first, or give the file you downloaded."; exit 1; }
command -v "$ADB" >/dev/null || { echo "adb not found. Install Android platform-tools first."; exit 1; }
"$ADB" connect "$TV" >/dev/null
"$ADB" -s "$TV" install -r "$APK" </dev/null || exit 1
# Android doesn't always restart the service after an update, so turn it off and on. Other services stay as they are.
others=$(sh_ settings get secure enabled_accessibility_services | tr ':' '\n' | grep -v -e '^home.tv/' -e '^null$' | paste -sd: -)
if [ -n "$others" ]; then sh_ settings put secure enabled_accessibility_services "$others"; else sh_ settings delete secure enabled_accessibility_services >/dev/null; fi
sleep 2
sh_ settings put secure enabled_accessibility_services "${others:+$others:}$ME"
sh_ settings put secure accessibility_enabled 1
sleep 4
[ -n "$(sh_ pidof home.tv)" ] && echo "Running." || { echo "Installed, but the service didn't start."; exit 1; }
