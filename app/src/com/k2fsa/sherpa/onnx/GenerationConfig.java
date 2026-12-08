package com.k2fsa.sherpa.onnx;

/** Espejo en Java de la clase Kotlin de sherpa-onnx v1.13.8 (Apache-2.0): el JNI lee estos campos por nombre. */
public class GenerationConfig {
    public float silenceScale = 0.2f;
    public float speed = 1.0f;
    public int sid = 0;
    public float[] referenceAudio = null;
    public int referenceSampleRate = 0;
    public String referenceText = null;
    public int numSteps = 5;
    public java.util.Map<String,String> extra = null;
    public int[][] phonemeCodepoints = null;
    public String[][] tokens = null;
}
