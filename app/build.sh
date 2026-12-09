#!/bin/bash
# Kira AI (com.kiraai.app): aapt2 + javac + d8 + zipalign + apksigner, sin Gradle.
set -euo pipefail
cd "$(dirname "$0")"
VER=${VER:-1.5.0}; CODE=${CODE:-6}
TC=/workspace/panel-cel/toolchain
export JAVA_HOME=$TC/jdk-17.0.20.1+1; export PATH=$JAVA_HOME/bin:$PATH
BT=$TC/sdk/build-tools/36.0.0; AJ=$TC/sdk/platforms/android-36/android.jar
OUT=apk-out
MAN=AndroidManifest.xml
if [ "${TEST:-0}" = 1 ]; then OUT=apk-out-test; sed 's/usesCleartextTraffic="false"/usesCleartextTraffic="true"/' AndroidManifest.xml > /tmp/kira-test-manifest.xml; MAN=/tmp/kira-test-manifest.xml; fi
SRC=src
if [ "${TEST:-0}" = 1 ]; then rm -rf /tmp/kira-test-src; cp -r src /tmp/kira-test-src; SRC=/tmp/kira-test-src
  sed -i 's#https://github.com/Alfredo829-dot/kira-ai/releases/download/v1.1.0/kira-voz-es_MX.zip#http://10.0.2.2:8788/kira-voz-es_MX.zip#' $SRC/com/kiraai/app/Voice.java
  sed -i 's#https://huggingface.co/mradermacher/Qwen2.5-1.5B-Instruct-abliterated-GGUF/resolve/main/Qwen2.5-1.5B-Instruct-abliterated.Q4_K_M.gguf#http://10.0.2.2:8788/q15.gguf#; s#https://huggingface.co/mradermacher/Qwen2.5-3B-Instruct-abliterated-GGUF/resolve/main/Qwen2.5-3B-Instruct-abliterated.Q4_K_M.gguf#http://10.0.2.2:8788/q3.gguf#' $SRC/com/kiraai/app/Llm.java
  sed -i 's/public static boolean DEMO = false;/public static boolean DEMO = true;/' $SRC/com/kiraai/app/Stage.java; fi
rm -rf "$OUT"; mkdir -p "$OUT/cls" "$OUT/compiled" "$OUT/gen" "$OUT/dex"
"$BT/aapt2" compile --dir res -o "$OUT/compiled"
"$BT/aapt2" link -I "$AJ" --manifest "$MAN" --min-sdk-version 26 --target-sdk-version 34 \
  --version-code "$CODE" --version-name "$VER" --java "$OUT/gen" -A assets -0 glb -o "$OUT/base.apk" "$OUT/compiled"/*.flat
javac -encoding UTF-8 --release 11 -Xlint:-options -Xlint:-deprecation -cp "$AJ" -d "$OUT/cls" $(find $SRC "$OUT/gen" -name '*.java')
"$BT/d8" --release --min-api 26 --lib "$AJ" --output "$OUT/dex" $(find "$OUT/cls" -name '*.class')
cp "$OUT/base.apk" "$OUT/unsigned.apk"
python3 -c "import zipfile,glob,os,sys; z=zipfile.ZipFile(sys.argv[1],'a',zipfile.ZIP_DEFLATED); [z.write(f,os.path.basename(f)) for f in sorted(glob.glob(sys.argv[2]+'/*.dex'))]; z.close()" "$OUT/unsigned.apk" "$OUT/dex"
# librerías nativas de la voz neural (sherpa-onnx, Apache-2.0). ABIS=arm64-v8a por defecto (Galaxy A17); x86_64 pa emulador.
ABIS=${ABIS:-arm64-v8a}
python3 - "$OUT/unsigned.apk" "$ABIS" <<'PY'
import zipfile,sys,os
z=zipfile.ZipFile(sys.argv[1],'a',zipfile.ZIP_DEFLATED)
for abi in sys.argv[2].split(','):
    d='../third_party/v1138/jniLibs/'+abi
    for f in ('libonnxruntime.so','libsherpa-onnx-jni.so'):
        z.write(os.path.join(d,f),'lib/%s/%s'%(abi,f))
    k=('../third_party/kiralm/'+abi+'/libkiralm.so') if abi=='arm64-v8a' else ('../native/out/'+abi+'/libkiralm.so')
    if os.path.exists(k): z.write(k,'lib/%s/libkiralm.so'%abi)
z.close()
PY
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
APK="KiraAI-$VER.apk"; [ "${TEST:-0}" = 1 ] && APK="/tmp/KiraAI-test-solo-emulador.apk"
"$BT/apksigner" sign --min-sdk-version 26 --ks "$HOME/.keystores/alfredo-release.jks" --ks-key-alias alfredo \
  --ks-pass "file:$HOME/.keystores/alfredo-release.pass" --out "$APK" "$OUT/aligned.apk"
rm -f "$APK.idsig"
"$BT/apksigner" verify "$APK" && echo "firma OK"
"$BT/aapt2" dump badging "$APK" | grep -E "package:|sdkVersion|targetSdk|application-label"
ls -la "$APK"; echo "BUILD_OK $APK"
