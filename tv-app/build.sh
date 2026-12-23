#!/bin/bash
# Builds home.apk. The page and your city are copied in from this folder's parent.
set -e
cd "$(dirname "$0")"
K="$HOME/Library/Application Support/android-build"; T="$K/build-tools/android-14"; J="$K/platforms/android-34/android.jar"
export JAVA_HOME="$K/jdk/Contents/Home"; export PATH="$JAVA_HOME/bin:$PATH"
rm -rf build && mkdir -p build/assets build/classes
cp ../index.html build/assets/; cp ../settings.json build/assets/ 2>/dev/null || echo '{}' > build/assets/settings.json
"$T/aapt2" compile --dir res -o build/res.zip
"$T/aapt2" link -o build/raw.apk -I "$J" --manifest AndroidManifest.xml --java build/gen -A build/assets build/res.zip
javac -nowarn -source 8 -target 8 -Xlint:-options -bootclasspath "$T/core-lambda-stubs.jar:$J" -d build/classes src/home/tv/*.java build/gen/home/tv/R.java
"$T/d8" --release --min-api 26 --lib "$J" --output build $(find build/classes -name '*.class')
(cd build && zip -q raw.apk classes.dex)
"$T/zipalign" -f 4 build/raw.apk build/aligned.apk
[ -f "$K/debug.keystore" ] || keytool -genkeypair -keystore "$K/debug.keystore" -storepass android -keypass android -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug" 2>/dev/null
"$T/apksigner" sign --ks "$K/debug.keystore" --ks-pass pass:android --out build/home.apk build/aligned.apk
"$T/apksigner" verify build/home.apk && ls -l build/home.apk
