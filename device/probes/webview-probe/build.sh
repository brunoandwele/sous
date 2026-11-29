#!/bin/zsh
# Builds the probe APK without Gradle (javac + d8 + aapt2 + apksigner).
set -e
cd ${0:A:h}
SDK=~/Library/Android/sdk; BT=$SDK/build-tools/37.0.0; JAR=$SDK/platforms/android-36/android.jar
rm -rf build && mkdir -p build/classes build/dex
javac -source 8 -target 8 -nowarn -Xlint:-options -classpath $JAR -d build/classes src/dev/kitchen/probe/*.java
$BT/d8 --min-api 23 --lib $JAR --output build/dex $(find build/classes -name '*.class')
$BT/aapt2 link -I $JAR --manifest AndroidManifest.xml -o build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
$BT/zipalign -f 4 build/unsigned.apk build/aligned.apk
$BT/apksigner sign --ks ~/.android/debug.keystore --ks-pass pass:android --out build/webview-probe.apk build/aligned.apk
echo "built: $PWD/build/webview-probe.apk"
