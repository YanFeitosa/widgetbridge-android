#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
: "${sdk:?Configure ANDROID_HOME para o Android SDK}"
: "${WIDGETBRIDGE_KEYSTORE:?Indique um keystore externo ao repositório}"
: "${WIDGETBRIDGE_STORE_PASS:?Exporte WIDGETBRIDGE_STORE_PASS}"
export WIDGETBRIDGE_STORE_PASS
bt="$sdk/build-tools/35.0.0"
jar="$sdk/platforms/android-35/android.jar"
out="$(pwd)/build"
rm -rf "$out"/{gen,classes,dex}
mkdir -p "$out"/{gen,classes,dex}
"$bt/aapt2" compile --dir src/res -o "$out/res.zip"
"$bt/aapt2" link -I "$jar" --manifest src/AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 --version-name 0.1.0 --version-code 1 --java "$out/gen" -o "$out/unsigned.apk" "$out/res.zip"
find src/java "$out/gen" -name '*.java' -print0 | xargs -0 javac --release 17 -encoding UTF-8 -classpath "$jar" -d "$out/classes"
find "$out/classes" -name '*.class' -print0 | xargs -0 "$bt/d8" --min-api 26 --lib "$jar" --output "$out/dex"
(cd "$out/dex"; zip -q -j "$out/unsigned.apk" classes*.dex)
"$bt/zipalign" -f 4 "$out/unsigned.apk" "$out/aligned.apk"
"$bt/apksigner" sign --ks "$WIDGETBRIDGE_KEYSTORE" --ks-pass env:WIDGETBRIDGE_STORE_PASS --ks-key-alias "${WIDGETBRIDGE_KEY_ALIAS:-widgetbridge}" --v4-signing-enabled false --out "$out/WidgetBridge-Android.apk" "$out/aligned.apk"
"$bt/apksigner" verify --verbose "$out/WidgetBridge-Android.apk"
