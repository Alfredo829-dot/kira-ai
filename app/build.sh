#!/bin/bash
# Kira AI 1.5.x (puro chat): aapt2 + javac + d8 + zipalign + apksigner, sin Gradle.
#   ./build.sh                         → KiraAI-2.6.1.apk        (com.kiraai.app)
#   DEMO=1 ./build.sh                  → KiraAI-Demo-2.6.1.apk   (com.kiraai.demo, se apaga a los 30 min de uso)
#   DEMO=1 DEMO_MIN=45 ./build.sh      → demo de 45 minutos
#   TEST=1 ABIS=x86_64 ./build.sh      → APK solo pa emulador (ganchos adb, NO subir)
set -euo pipefail
cd "$(dirname "$0")"
VER=${VER:-2.6.1}; CODE=${CODE:-32}
TC=${TC:-/workspace/panel-cel/toolchain}
if [ -d "$TC/jdk" ]; then export JAVA_HOME=$TC/jdk; else export JAVA_HOME=$TC/jdk-17.0.20.1+1; fi; export PATH=$JAVA_HOME/bin:$PATH
BT=$TC/sdk/build-tools/36.0.0; AJ=$TC/sdk/platforms/android-36/android.jar
OUT=apk-out; [ "${DEMO:-0}" = 1 ] && OUT=apk-out-demo; [ "${TEST:-0}" = 1 ] && OUT=$OUT-test
SRC=/tmp/kira-src-$$; rm -rf $SRC; cp -r src $SRC; trap 'rm -rf $SRC' EXIT
CFG=$SRC/com/kiraai/app/Cfg.java
# secretos de build (NO van en el repo): sal de la demo y enlace/clave de imágenes por defecto
[ -f "$HOME/.keystores/kira-demo-salt" ] && sed -i "s#static String DEMO_SALT = \".*\";#static String DEMO_SALT = \"$(cat $HOME/.keystores/kira-demo-salt)\";#" $CFG
[ -f "$HOME/.keystores/kira-img-url" ] && sed -i "s#static String IMG_URL = \".*\";#static String IMG_URL = \"$(cat $HOME/.keystores/kira-img-url)\";#" $CFG
[ -f "$HOME/.keystores/kira-img-token" ] && sed -i "s#static String IMG_TOKEN = \".*\";#static String IMG_TOKEN = \"$(cat $HOME/.keystores/kira-img-token)\";#" $CFG
LINKX=(); RESDEMO=()
if [ "${DEMO:-0}" = 1 ]; then
  sed -i "s/static boolean DEMO = false;/static boolean DEMO = true;/; s/static long DEMO_MIN = [0-9]*;/static long DEMO_MIN = ${DEMO_MIN:-30};/" $CFG
  LINKX=(--rename-manifest-package com.kiraai.demo); APK="KiraAI-Demo-$VER.apk"
else APK="KiraAI-$VER.apk"; fi
if [ "${TEST:-0}" = 1 ]; then sed -i 's/static boolean TEST = false;/static boolean TEST = true;/' $CFG; APK="/tmp/${APK%.apk}-test-solo-emulador.apk"; fi
MAN=AndroidManifest.xml
if [ "${DEMO:-0}" = 1 ]; then M2=/tmp/kira-man-demo-$$.xml; sed 's#android:authorities="com.kiraai.app.share"#android:authorities="com.kiraai.demo.share"#; s#android:authorities="com.kiraai.app.shizuku"#android:authorities="com.kiraai.demo.shizuku"#' "$MAN" > $M2; MAN=$M2; fi
if [ "${TEST:-0}" = 1 ]; then MT=/tmp/kira-man-$$.xml; sed 's#usesCleartextTraffic="false"#usesCleartextTraffic="true"#' "$MAN" > $MT; MAN=$MT; fi
rm -rf "$OUT"; mkdir -p "$OUT/cls" "$OUT/compiled" "$OUT/compiled-demo" "$OUT/gen" "$OUT/dex"
"$BT/aapt2" compile --dir res -o "$OUT/compiled"
OVER=()
if [ "${DEMO:-0}" = 1 ]; then "$BT/aapt2" compile --dir res-demo -o "$OUT/compiled-demo"; for f in "$OUT/compiled-demo"/*.flat; do OVER+=(-R "$f"); done; fi
"$BT/aapt2" link -I "$AJ" --manifest "$MAN" --min-sdk-version 26 --target-sdk-version 34 \
  --version-code "$CODE" --version-name "$VER" --java "$OUT/gen" -A assets -0 mp4 "${LINKX[@]}" -o "$OUT/base.apk" "$OUT/compiled"/*.flat "${OVER[@]}"
# Shizuku API oficial 13.1.5 (Maven Central, AAR -> classes.jar en libs/): modo privilegiado opcional 2.6.0
LIBS=(); CP="$AJ"; for j in libs/*.jar; do [ -f "$j" ] && { LIBS+=("$j"); CP="$CP:$j"; }; done
javac -encoding UTF-8 --release 11 -Xlint:-options -Xlint:-deprecation -cp "$CP" -d "$OUT/cls" $(find $SRC "$OUT/gen" -name '*.java')
"$BT/d8" --release --min-api 26 --lib "$AJ" --output "$OUT/dex" $(find "$OUT/cls" -name '*.class') "${LIBS[@]}"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
python3 -c "import zipfile,glob,os,sys; z=zipfile.ZipFile(sys.argv[1],'a',zipfile.ZIP_DEFLATED); [z.write(f,os.path.basename(f)) for f in sorted(glob.glob(sys.argv[2]+'/*.dex'))]; z.close()" "$OUT/unsigned.apk" "$OUT/dex"
# Kira sin internet (llama.cpp). ABIS=arm64-v8a por defecto (Galaxy A17); en emulador x86_64 no hay lib → solo nube.
ABIS=${ABIS:-arm64-v8a}
python3 - "$OUT/unsigned.apk" "$ABIS" <<'PY'
import zipfile,sys,os
z=zipfile.ZipFile(sys.argv[1],'a',zipfile.ZIP_DEFLATED)
for abi in sys.argv[2].split(','):
    k=('../third_party/kiralm/'+abi+'/libkiralm.so') if abi=='arm64-v8a' else ('../native/out/'+abi+'/libkiralm.so')
    if os.path.exists(k): z.write(k,'lib/%s/libkiralm.so'%abi)
z.close()
PY
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --min-sdk-version 26 --ks "${KS:-$HOME/.keystores/alfredo-release.jks}" --ks-key-alias "${KS_ALIAS:-alfredo}" \
  --ks-pass "file:${KS_PASS_FILE:-$HOME/.keystores/alfredo-release.pass}" --out "$APK" "$OUT/aligned.apk"
rm -f "$APK.idsig"
"$BT/apksigner" verify "$APK" && echo "firma OK"
"$BT/aapt2" dump badging "$APK" | grep -E "package:|sdkVersion|targetSdk|application-label:|uses-permission"
ls -la "$APK"; echo "BUILD_OK $APK"
