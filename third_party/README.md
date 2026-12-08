# third_party (no se sube a git, es pesado)

Kira 1.1 usa la voz neural **sherpa-onnx v1.13.8** (Apache-2.0, https://github.com/k2-fsa/sherpa-onnx).

Para compilar:
1. Baja `sherpa-onnx-v1.13.8-android.tar.bz2` de las releases de k2-fsa/sherpa-onnx.
2. Saca `jniLibs/<abi>/libonnxruntime.so` y `libsherpa-onnx-jni.so` a `third_party/v1138/jniLibs/<abi>/`.

La voz (`kira-voz-es_MX.zip`) es el modelo Piper `vits-piper-es_MX-claude-high-int8`
(de las releases tts-models de sherpa-onnx) re-empacado con `espeak-ng-data`.
Va como asset de la release v1.1.0 y la app lo descarga sola (~23 MB).
Revisa el MODEL_CARD dentro del zip para la licencia del modelo de voz.
