package com.kiraai.app;

import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Voz de Kira:
 *  - Neural sin internet (Piper es_MX "claude" con sherpa-onnx), se descarga una vez (~23 MB) desde el release de GitHub.
 *  - Voz del sistema como respaldo (eliges cuál, velocidad y tono).
 *  - Oído sin pitido: SpeechRecognizer dentro de la app silenciando un instante los sonidos del sistema.
 */
public final class Voice {
    public static final String MODEL_URL = "https://github.com/Alfredo829-dot/kira-ai/releases/download/v1.1.0/kira-voz-es_MX.zip";
    public interface Done { void done(); }
    public interface Progress { void at(int pct, String msg); }

    private final Context ctx; private final Prefs prefs; private final Handler h = new Handler(Looper.getMainLooper());
    private TextToSpeech tts; private boolean ttsOk;
    private static OfflineTts neural; private static boolean neuralFailed; private static final Object LOCK = new Object();
    private volatile AudioTrack track; private volatile int gen; private Thread worker;
    public volatile boolean speaking;

    public Voice(Context c) {
        ctx = c.getApplicationContext(); prefs = new Prefs(ctx);
        initTts(null);
    }
    void initTts(String engine) {
        tts = new TextToSpeech(ctx, s -> {
            if (s != TextToSpeech.SUCCESS) return;
            int r = tts.setLanguage(new Locale("es", "MX")); if (r < 0) tts.setLanguage(new Locale("es", "ES"));
            String vn = prefs.str("sys_voice", "");
            if (!vn.isEmpty()) try { for (android.speech.tts.Voice v : tts.getVoices()) if (v.getName().equals(vn)) { tts.setVoice(v); break; } } catch (Exception ignored) { }
            ttsOk = true;
        });
    }
    public void shutdown() { stop(); if (tts != null) tts.shutdown(); }

    // ---------------- modelo neural ----------------
    public static File dir(Context c) { return new File(c.getFilesDir(), "voz"); }
    public static boolean installed(Context c) { File d = dir(c); return new File(d, "es_MX-claude-high.onnx").exists() && new File(d, "tokens.txt").exists() && new File(d, "ok").exists(); }
    public static boolean libsPresent() { try { System.loadLibrary("onnxruntime"); System.loadLibrary("sherpa-onnx-jni"); return true; } catch (Throwable t) { return false; } }
    public boolean neuralOn() { return prefs.str("voice_engine", "neural").equals("neural") && installed(ctx) && !neuralFailed; }

    public static void download(Context c, Progress pr) {
        File d = dir(c), tmp = new File(c.getCacheDir(), "voz.zip");
        try {
            HttpURLConnection con = (HttpURLConnection) new URL(MODEL_URL).openConnection();
            con.setInstanceFollowRedirects(true); con.setConnectTimeout(15000); con.setReadTimeout(30000);
            int code = con.getResponseCode();
            if (code >= 300 && code < 400) { String loc = con.getHeaderField("Location"); con.disconnect(); con = (HttpURLConnection) new URL(loc).openConnection(); con.setConnectTimeout(15000); con.setReadTimeout(30000); code = con.getResponseCode(); }
            if (code != 200) { pr.at(-1, "No se pudo bajar (" + code + ")"); return; }
            long total = con.getContentLengthLong(), got = 0; int last = -1;
            try (InputStream is = con.getInputStream(); FileOutputStream fo = new FileOutputStream(tmp)) {
                byte[] b = new byte[65536]; int n;
                while ((n = is.read(b)) > 0) { fo.write(b, 0, n); got += n; int pct = total > 0 ? (int) (got * 90 / total) : 0; if (pct != last) { last = pct; pr.at(pct, "Bajando voz… " + (got >> 20) + " MB"); } }
            }
            pr.at(92, "Instalando…");
            deleteRec(d); d.mkdirs();
            try (ZipInputStream z = new ZipInputStream(new java.io.FileInputStream(tmp))) {
                ZipEntry e; byte[] b = new byte[65536];
                while ((e = z.getNextEntry()) != null) {
                    File f = new File(d, e.getName());
                    if (!f.getCanonicalPath().startsWith(d.getCanonicalPath())) continue; // zip seguro
                    if (e.isDirectory()) { f.mkdirs(); continue; }
                    f.getParentFile().mkdirs();
                    try (FileOutputStream fo = new FileOutputStream(f)) { int n; while ((n = z.read(b)) > 0) fo.write(b, 0, n); }
                }
            }
            tmp.delete();
            new File(d, "ok").createNewFile();
            neuralFailed = false;
            pr.at(100, "Voz lista ✓");
        } catch (Exception e) { pr.at(-1, "Falló la descarga: " + e.getClass().getSimpleName()); }
    }
    static void deleteRec(File f) { if (f.isDirectory()) { File[] l = f.listFiles(); if (l != null) for (File x : l) deleteRec(x); } f.delete(); }
    public static void uninstall(Context c) { synchronized (LOCK) { if (neural != null) { neural.release(); neural = null; } } deleteRec(dir(c)); }

    static OfflineTts engine(Context c) {
        synchronized (LOCK) {
            if (neural != null || neuralFailed) return neural;
            try {
                File d = dir(c); OfflineTtsConfig cfg = new OfflineTtsConfig();
                cfg.model.vits.model = new File(d, "es_MX-claude-high.onnx").getAbsolutePath();
                cfg.model.vits.tokens = new File(d, "tokens.txt").getAbsolutePath();
                cfg.model.vits.dataDir = new File(d, "espeak-ng-data").getAbsolutePath();
                cfg.model.vits.lengthScale = 1.0f; cfg.model.numThreads = 2; cfg.model.provider = "cpu";
                cfg.maxNumSentences = 1;
                neural = new OfflineTts(cfg);
            } catch (Throwable t) { neuralFailed = true; neural = null; android.util.Log.w("KiraVoz", "no cargó la voz neural: " + t); }
            return neural;
        }
    }

    static String cleanForSpeech(String text) {
        return text.replaceAll("\\[(reac|sticker):[^\\]]*\\]", "").replaceAll("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE0F}\\x{200D}]", "")
                .replaceAll("(?i)\\bjaja\\w*", "jaja").replaceAll("(?i)\\bwey\\b", "güey").replaceAll("(?i)\\bq\\b", "que").replaceAll("(?i)\\bxq\\b", "porque")
                .replaceAll("(?i)\\btmb\\b", "también").replaceAll("(?i)\\bpa\\b", "pa'").replaceAll("[*_~#>`]", "").trim();
    }
    static List<String> sentences(String t) {
        List<String> out = new ArrayList<>(); StringBuilder cur = new StringBuilder();
        for (String part : t.split("(?<=[.!?…\\n])\\s+")) { if (part.trim().isEmpty()) continue; cur.append(part).append(' '); if (cur.length() > 40) { out.add(cur.toString().trim()); cur.setLength(0); } }
        if (cur.length() > 0) out.add(cur.toString().trim());
        return out;
    }

    /** Habla. done() se llama al terminar (o al cancelar). */
    public void speak(String text, Done done) {
        stop(); if (text == null) { if (done != null) done.done(); return; }
        final String clean = cleanForSpeech(text); if (clean.isEmpty()) { if (done != null) done.done(); return; }
        final float rate = prefs.num("voice_rate", 100) / 100f, pitch = prefs.num("voice_pitch", 100) / 100f;
        final int my = ++gen; speaking = true;
        if (neuralOn()) {
            worker = new Thread(() -> {
                OfflineTts e = engine(ctx);
                if (e == null) { h.post(() -> { if (my == gen) systemSpeak(clean, rate, pitch, done); }); return; }
                try {
                    int sr = e.sampleRate();
                    AudioTrack at = new AudioTrack.Builder()
                            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                            .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(sr).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                            .setBufferSizeInBytes(Math.max(AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT), sr * 4))
                            .setTransferMode(AudioTrack.MODE_STREAM).build();
                    track = at; at.play();
                    for (String s : sentences(clean)) {
                        if (my != gen) break;
                        long t0 = System.currentTimeMillis();
                        GeneratedAudio a = e.generate(s, 0, rate);
                        android.util.Log.i("KiraVoz", "neural: " + a.samples.length + " muestras @" + a.sampleRate + " Hz en " + (System.currentTimeMillis() - t0) + " ms");
                        if (my != gen) break;
                        at.write(a.samples, 0, a.samples.length, AudioTrack.WRITE_BLOCKING);
                    }
                    if (my == gen) { at.stop(); }
                    at.release(); if (track == at) track = null;
                } catch (Throwable t) { neuralFailed = true; h.post(() -> { if (my == gen) systemSpeak(clean, rate, pitch, done); }); return; }
                h.post(() -> { if (my == gen) { speaking = false; if (done != null) done.done(); } });
            }, "kira-voz");
            worker.start();
        } else systemSpeak(clean, rate, pitch, done);
    }
    private void systemSpeak(String clean, float rate, float pitch, Done done) {
        if (!ttsOk) { speaking = false; if (done != null) done.done(); return; }
        final int my = gen;
        tts.setSpeechRate(rate); tts.setPitch(pitch);
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { h.post(() -> { if (my == gen) { speaking = false; if (done != null) done.done(); } }); }
            @Override public void onError(String id) { onDone(id); }
        });
        tts.speak(clean, TextToSpeech.QUEUE_FLUSH, new Bundle(), "kira" + System.currentTimeMillis());
    }
    public void stop() {
        gen++; speaking = false;
        AudioTrack t = track; if (t != null) try { t.pause(); t.flush(); } catch (Exception ignored) { }
        if (tts != null && ttsOk) tts.stop();
    }
    /** Voces del sistema en español: nombre visible y nombre interno. */
    public List<String[]> systemVoices() {
        List<String[]> l = new ArrayList<>();
        try { for (android.speech.tts.Voice v : tts.getVoices()) {
            if (!v.getLocale().getLanguage().equals("es")) continue;
            String q = v.getQuality() >= android.speech.tts.Voice.QUALITY_HIGH ? "★ " : "";
            l.add(new String[]{q + v.getLocale().getDisplayCountry(new Locale("es")) + " · " + v.getName() + (v.isNetworkConnectionRequired() ? " (internet)" : ""), v.getName()});
        } } catch (Exception ignored) { }
        java.util.Collections.sort(l, (a, b) -> a[0].compareTo(b[0]));
        return l;
    }
    public void setSystemVoice(String name) {
        prefs.put("sys_voice", name);
        try { for (android.speech.tts.Voice v : tts.getVoices()) if (v.getName().equals(name)) { tts.setVoice(v); break; } } catch (Exception ignored) { }
    }

    // ---------------- oído sin pitido ----------------
    public interface Heard { void partial(String t); void result(String t); void error(String why); }
    private SpeechRecognizer sr; private final int[] muted = {AudioManager.STREAM_MUSIC, AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_SYSTEM};
    private final boolean[] wasMuted = new boolean[3], didMute = new boolean[3];
    public static boolean recognizerAvailable(Context c) { return SpeechRecognizer.isRecognitionAvailable(c); }
    private void mute(boolean on) {
        if (!prefs.flag("no_beep", true)) return;
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        for (int i = 0; i < muted.length; i++) try {
            if (on) { wasMuted[i] = am.isStreamMute(muted[i]); if (!wasMuted[i]) am.adjustStreamVolume(muted[i], AudioManager.ADJUST_MUTE, 0); didMute[i] = !wasMuted[i]; }
            else if (didMute[i]) { am.adjustStreamVolume(muted[i], AudioManager.ADJUST_UNMUTE, 0); didMute[i] = false; }
        } catch (Exception ignored) { }
    }
    public void listen(Heard cb) {
        stop(); cancelListen();
        sr = SpeechRecognizer.createSpeechRecognizer(ctx);
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX").putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L);
        sr.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle b) { }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float v) { }
            @Override public void onBufferReceived(byte[] b) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onError(int e) { h.postDelayed(() -> mute(false), 400); cb.error(e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ? "no te oí" : e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ? "sin permiso de micrófono" : "error " + e); }
            @Override public void onResults(Bundle b) {
                h.postDelayed(() -> mute(false), 400);
                ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (r != null && !r.isEmpty()) cb.result(r.get(0)); else cb.error("no te oí");
            }
            @Override public void onPartialResults(Bundle b) { ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); if (r != null && !r.isEmpty()) cb.partial(r.get(0)); }
            @Override public void onEvent(int t, Bundle b) { }
        });
        mute(true);
        sr.startListening(i);
    }
    public void cancelListen() { if (sr != null) { try { sr.cancel(); sr.destroy(); } catch (Exception ignored) { } sr = null; mute(false); } }
}
