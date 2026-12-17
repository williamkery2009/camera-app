#!/usr/bin/env bash
set -eu
python3 tests/looks.py
bt="${BT:-$ANDROID_HOME/build-tools/35.0.0}"
api="${API:-$ANDROID_HOME/platforms/android-35/android.jar}"
out=build
mkdir -p $out
rm -f build/Gate21.apk build/Gate21.apk.idsig
rm -rf build/classes build/dex
mkdir build/classes build/dex
"$bt/aapt2" compile --dir res -o build/res.zip
"$bt/aapt2" link -A assets -I "$api" --manifest AndroidManifest.xml -o build/base.apk build/res.zip
if [ -n "${ECJ:-}" ]; then
 java -jar "$ECJ" -proc:none -source 1.8 -target 1.8 -bootclasspath "$api:$bt/core-lambda-stubs.jar" -d build/classes src/*.java
else
 javac --release 11 -cp "$api" -d build/classes src/*.java
fi
"$bt/d8" --min-api 29 --lib "$api" --output build/dex build/classes/in/kery/gate/*.class
(cd build/dex && zip -q ../base.apk classes*.dex)
"$bt/zipalign" -f -P 16 4 build/base.apk build/aligned.apk
key=${DEBUG_KEY:-build/debug.jks}
if [ ! -f "$key" ]; then
 keytool -genkeypair -alias gate -keystore "$key" -storepass android -keypass android -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Gate 21 Test"
fi
"$bt/apksigner" sign --ks "$key" --ks-pass pass:android --out build/Gate21.apk build/aligned.apk
"$bt/apksigner" verify --verbose build/Gate21.apk
