#!/bin/bash
# Builds the TV app.
#   bash build.sh           build/home.apk, with your settings.json inside
#   bash build.sh public    build/sahn.apk, with no settings inside, safe to share
# Needs a JDK (17 or newer) and the Android SDK with build-tools 34 and platform 34. Set ANDROID_HOME and JAVA_HOME if they aren't found.
set -e
cd "$(dirname "$0")"
OUT=home; [ "$1" = public ] && OUT=sahn
K="$HOME/Library/Application Support/android-build"   # a small SDK kept here is used first
if [ -d "$K/build-tools" ]; then SDK="$K"; [ -d "$K/jdk/Contents/Home" ] && export JAVA_HOME="$K/jdk/Contents/Home"
else SDK="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"; for d in "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do [ -z "$SDK" ] && [ -d "$d" ] && SDK="$d"; done; K="$HOME/.android"; fi
T=$(ls -d "$SDK"/build-tools/34.* "$SDK"/build-tools/android-14 2>/dev/null | tail -1 || true); J="$SDK/platforms/android-34/android.jar"
[ -n "$JAVA_HOME" ] && export PATH="$JAVA_HOME/bin:$PATH"
[ -x "$T/aapt2" ] && [ -f "$J" ] || { echo "Android SDK not found. Install build-tools 34.0.0 and platform android-34, then set ANDROID_HOME."; exit 1; }
command -v javac >/dev/null || { echo "Java not found. Install a JDK, then set JAVA_HOME."; exit 1; }
rm -rf build && mkdir -p build/assets build/classes
cp ../index.html build/assets/; echo '{}' > build/assets/settings.json
[ $OUT = home ] && [ -f ../settings.json ] && cp ../settings.json build/assets/
"$T/aapt2" compile --dir res -o build/res.zip
"$T/aapt2" link -o build/raw.apk -I "$J" --manifest AndroidManifest.xml --java build/gen -A build/assets build/res.zip
javac -nowarn -source 8 -target 8 -Xlint:-options -bootclasspath "$T/core-lambda-stubs.jar:$J" -d build/classes src/home/tv/*.java build/gen/home/tv/R.java
"$T/d8" --release --min-api 26 --lib "$J" --output build $(find build/classes -name '*.class')
(cd build && zip -q raw.apk classes.dex)
"$T/zipalign" -f 4 build/raw.apk build/aligned.apk
mkdir -p "$K"; [ -f "$K/debug.keystore" ] || keytool -genkeypair -keystore "$K/debug.keystore" -storepass android -keypass android -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug" 2>/dev/null
"$T/apksigner" sign --ks "$K/debug.keystore" --ks-pass pass:android --out build/$OUT.apk build/aligned.apk
"$T/apksigner" verify build/$OUT.apk && ls -l build/$OUT.apk
