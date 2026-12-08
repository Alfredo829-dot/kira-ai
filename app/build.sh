#!/bin/bash
# Kira AI (com.kiraai.app): aapt2 + javac + d8 + zipalign + apksigner, sin Gradle.
set -euo pipefail
cd "$(dirname "$0")"
VER=${VER:-1.0.0}; CODE=${CODE:-1}
TC=/workspace/panel-cel/toolchain
export JAVA_HOME=$TC/jdk-17.0.20.1+1; export PATH=$JAVA_HOME/bin:$PATH
BT=$TC/sdk/build-tools/36.0.0; AJ=$TC/sdk/platforms/android-36/android.jar
OUT=apk-out
MAN=AndroidManifest.xml
if [ "${TEST:-0}" = 1 ]; then OUT=apk-out-test; sed 's/usesCleartextTraffic="false"/usesCleartextTraffic="true"/' AndroidManifest.xml > /tmp/kira-test-manifest.xml; MAN=/tmp/kira-test-manifest.xml; fi
rm -rf "$OUT"; mkdir -p "$OUT/cls" "$OUT/compiled" "$OUT/gen" "$OUT/dex"
"$BT/aapt2" compile --dir res -o "$OUT/compiled"
"$BT/aapt2" link -I "$AJ" --manifest "$MAN" --min-sdk-version 26 --target-sdk-version 34 \
  --version-code "$CODE" --version-name "$VER" --java "$OUT/gen" -o "$OUT/base.apk" "$OUT/compiled"/*.flat
javac -encoding UTF-8 --release 11 -Xlint:-options -Xlint:-deprecation -cp "$AJ" -d "$OUT/cls" $(find src "$OUT/gen" -name '*.java')
"$BT/d8" --release --min-api 26 --lib "$AJ" --output "$OUT/dex" $(find "$OUT/cls" -name '*.class')
cp "$OUT/base.apk" "$OUT/unsigned.apk"
python3 -c "import zipfile,glob,os,sys; z=zipfile.ZipFile(sys.argv[1],'a',zipfile.ZIP_DEFLATED); [z.write(f,os.path.basename(f)) for f in sorted(glob.glob(sys.argv[2]+'/*.dex'))]; z.close()" "$OUT/unsigned.apk" "$OUT/dex"
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
APK="KiraAI-$VER.apk"; [ "${TEST:-0}" = 1 ] && APK="/tmp/KiraAI-test-solo-emulador.apk"
"$BT/apksigner" sign --min-sdk-version 26 --ks "$HOME/.keystores/alfredo-release.jks" --ks-key-alias alfredo \
  --ks-pass "file:$HOME/.keystores/alfredo-release.pass" --out "$APK" "$OUT/aligned.apk"
rm -f "$APK.idsig"
"$BT/apksigner" verify "$APK" && echo "firma OK"
"$BT/aapt2" dump badging "$APK" | grep -E "package:|sdkVersion|targetSdk|application-label"
ls -la "$APK"; echo "BUILD_OK $APK"
