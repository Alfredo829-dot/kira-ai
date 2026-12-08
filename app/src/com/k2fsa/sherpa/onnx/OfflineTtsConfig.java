package com.k2fsa.sherpa.onnx;

/** Espejo en Java de la clase Kotlin de sherpa-onnx v1.13.8 (Apache-2.0): el JNI lee estos campos por nombre. */
public class OfflineTtsConfig {
    public OfflineTtsModelConfig model = new OfflineTtsModelConfig();
    public String ruleFsts = "";
    public String ruleFars = "";
    public int maxNumSentences = 1;
    public float silenceScale = 0.2f;
}
