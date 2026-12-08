package com.k2fsa.sherpa.onnx;

/** Envoltura mínima de sherpa-onnx (Apache-2.0) para voz neural Piper sin internet. */
public class OfflineTts {
    static { System.loadLibrary("sherpa-onnx-jni"); }
    private long ptr;
    public OfflineTts(OfflineTtsConfig config) {
        ptr = newFromFile(config);
        if (ptr == 0) throw new IllegalArgumentException("config de voz inválida");
    }
    public int sampleRate() { return getSampleRate(ptr); }
    public GeneratedAudio generate(String text, int sid, float speed) { return generateImpl(ptr, text, sid, speed); }
    public synchronized void release() { if (ptr != 0) { delete(ptr); ptr = 0; } }
    private native long newFromFile(OfflineTtsConfig config);
    private native void delete(long ptr);
    private native int getSampleRate(long ptr);
    private native GeneratedAudio generateImpl(long ptr, String text, int sid, float speed);
}
