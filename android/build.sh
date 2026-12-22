#!/bin/sh
# Builds My-checklists.apk with plain SDK tools (aapt, javac, dx, apksigner).
set -e
cd "$(dirname "$0")"; J=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf out && mkdir -p out/gen out/cls out/assets && cp -r ../www out/assets/
aapt package -f -m -J out/gen -M AndroidManifest.xml -S res -A out/assets -I $J -F out/a.apk
javac -nowarn -source 8 -target 8 -bootclasspath $J -cp $J -d out/cls $(find src out/gen -name '*.java') 2>&1 | grep -v "^warning\|^[0-9] warn" || true
dalvik-exchange --dex --min-sdk-version=26 --output=out/classes.dex out/cls
(cd out && aapt add a.apk classes.dex >/dev/null)
zipalign -f 4 out/a.apk out/b.apk
[ -f ../signing.jks ] || keytool -genkeypair -keystore ../signing.jks -storepass:env CHECKLISTS_KEY_PASS -keypass:env CHECKLISTS_KEY_PASS -alias app -keyalg RSA -keysize 2048 -validity 20000 -dname "CN=My checklists" >/dev/null 2>&1
apksigner sign --ks ../signing.jks --ks-pass env:CHECKLISTS_KEY_PASS --out ../My-checklists.apk out/b.apk
