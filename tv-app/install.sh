#!/bin/bash
# Installs build/home.apk on the TV and turns its Home button service on.
#   bash install.sh TV_ADDRESS        (ADB Debugging must be on)
[ -n "$1" ] || { echo "Usage: bash install.sh TV_ADDRESS"; exit 1; }
cd "$(dirname "$0")"
ADB="$HOME/Library/Application Support/adb-tools/platform-tools/adb"; [ -x "$ADB" ] || ADB=adb
TV="$1:5555"; ME=home.tv/home.tv.HomeService
sh_() { "$ADB" -s "$TV" shell "$@" </dev/null | tr -d '\r'; }
"$ADB" connect "$TV" >/dev/null
"$ADB" -s "$TV" install -r build/home.apk </dev/null || exit 1
# Android doesn't always restart the service after an update, so turn it off and on. Other services stay as they are.
others=$(sh_ settings get secure enabled_accessibility_services | tr ':' '\n' | grep -v -e '^home.tv/' -e '^null$' | paste -sd: -)
if [ -n "$others" ]; then sh_ settings put secure enabled_accessibility_services "$others"; else sh_ settings delete secure enabled_accessibility_services >/dev/null; fi
sleep 2
sh_ settings put secure enabled_accessibility_services "${others:+$others:}$ME"
sh_ settings put secure accessibility_enabled 1
sleep 4
[ -n "$(sh_ pidof home.tv)" ] && echo "Running." || { echo "Installed, but the service didn't start."; exit 1; }
