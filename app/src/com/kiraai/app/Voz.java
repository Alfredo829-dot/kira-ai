package com.kiraai.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 1.5.4: voz de Kira con una voz diseñada de Gemini (Voices API + TTS).
 * - La clave la pone el usuario en Ajustes (se guarda cifrada en el cel). NUNCA va en el APK ni en el repo.
 * - Voz guardada por proyecto de Google: si el ID guardado no existe para esa clave, se crea UNA vez con la misma descripción y se guarda.
 * - El audio se guarda en caché por texto: repetir un mensaje no gasta cuota otra vez.
 * - Sin voz del sistema de Android: si no se puede, avisa con un toast y ya.
 */
final class Voz {
    static final String API = "https://generativelanguage.googleapis.com/v1beta";
    static final String DEF_VOICE = "voice_61zzb41mvqgo";
    static final String MODEL = "gemini-3.8-flash-tts", ALT = "gemini-3.8-flash-lite-tts";
    static final String DESC = "Voz femenina de veintidós años, seductora y atrevida, acento mexicano neutro sin jerga pesada, con refranes y modismos propios que suenan naturales, entrega juguetona y con intención, timbre cálido y grave en las risas, habla directa y sincera. Suena como una persona real hablando, no como una locutora ni como una voz sintética, con respiraciones y pausas naturales.";
    /** Si Google marca la descripción como insegura al crear la voz, se reintenta con esta versión más suave. */
    static final String DESC_SOFT = "Voz femenina de veintidós años, juguetona y cálida, acento mexicano neutro sin jerga pesada, con refranes y modismos propios que suenan naturales, entrega con intención, timbre cálido y grave en las risas, habla directa y sincera. Suena como una persona real hablando, no como una locutora ni como una voz sintética, con respiraciones y pausas naturales.";
    static final String KEY_NAME = "voz_gem";   // Prefs.secret(...)
    static final int IDLE = 0, LOADING = 1, PLAYING = 2;

    interface Listener { void on(int state); }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService EX = Executors.newCachedThreadPool();
    private static volatile int gen = 0;            // cada petición nueva invalida a la anterior
    private static volatile boolean stopFlag;
    private static volatile String curHash = null;  // texto que se está cargando/reproduciendo
    private static volatile AudioTrack track;
    private static boolean warnedNoKey = false;

    static void log(String s) { if (Cfg.TEST) android.util.Log.i("KiraVoz", s); }
    private static void toast(Context c, String s) { log("toast: " + s); final Context a = c.getApplicationContext(); MAIN.post(() -> Toast.makeText(a, s, Toast.LENGTH_LONG).show()); }
    private static void state(Listener l, int st) { if (l != null) MAIN.post(() -> l.on(st)); }

    static String apiKey(Prefs p) { String k = p.secret(KEY_NAME); if (k.isEmpty()) k = p.geminiKey(); return k; }
    static boolean hasKey(Prefs p) { return !apiKey(p).isEmpty(); }

    // ---------- texto limpio para leer ----------
    static String clean(String t) {
        if (t == null) return "";
        t = t.replaceAll("\\[[^\\]]*\\]", " ").replaceAll("https?://\\S+", " ");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < t.length(); ) {
            int cp = t.codePointAt(i); i += Character.charCount(cp);
            if ((cp >= 0x1F000 && cp <= 0x1FAFF) || (cp >= 0x2190 && cp <= 0x21FF) || (cp >= 0x2300 && cp <= 0x23FF) || (cp >= 0x2460 && cp <= 0x24FF) || (cp >= 0x25A0 && cp <= 0x27BF)
                    || (cp >= 0x2900 && cp <= 0x2BFF) || (cp >= 0xFE00 && cp <= 0xFE0F) || cp == 0x200D || cp == 0x20E3 || (cp >= 0xE0000 && cp <= 0xE007F) || cp == 0x00A9 || cp == 0x00AE) continue;
            if (cp == '*' || cp == '_' || cp == '`' || cp == '~' || cp == '#' || cp == '<' || cp == '>') { sb.append(' '); continue; }
            sb.appendCodePoint(cp);
        }
        String s = sb.toString().replaceAll("\\s+", " ").trim();
        boolean any = false; for (int i = 0; i < s.length(); i++) if (Character.isLetterOrDigit(s.charAt(i))) { any = true; break; }
        if (!any) return "";
        if (s.length() > 700) { int cut = Math.max(s.lastIndexOf('.', 700), Math.max(s.lastIndexOf('!', 700), s.lastIndexOf('?', 700))); s = s.substring(0, cut > 200 ? cut + 1 : 700); }
        return s;
    }

    static boolean isActive(String raw) { String c = clean(raw); return !c.isEmpty() && sha(c).equals(curHash); }
    static void stop() { gen++; stopFlag = true; curHash = null; AudioTrack t = track; if (t != null) { try { t.pause(); t.flush(); } catch (Exception ignored) { } } }
    static void clearCache(Context c) { File[] f = cacheDir(c).listFiles(); if (f != null) for (File x : f) x.delete(); }
    private static File cacheDir(Context c) { File d = new File(c.getCacheDir(), "voz"); d.mkdirs(); return d; }
    private static String sha(String s) { try { byte[] b = MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8)); StringBuilder sb = new StringBuilder(); for (byte x : b) sb.append(String.format("%02x", x)); return sb.toString(); } catch (Exception e) { return "x" + s.hashCode(); } }

    /** Lee en voz alta. Nunca lanza: todo error sale como toast corto en español. */
    static void speak(final Context ctx, final Prefs p, final String raw, final Listener ls) {
        final String text = clean(raw);
        if (text.isEmpty()) { state(ls, IDLE); return; }
        final String key = apiKey(p);
        if (key.isEmpty()) {
            if (!warnedNoKey) { warnedNoKey = true; toast(ctx, "Pon tu clave de Gemini (voz) en ⋮ → Ajustes → 🔊 Voz de Kira"); }
            state(ls, IDLE); return;
        }
        final String h = sha(text); final int my = ++gen; stopFlag = false; curHash = h;
        state(ls, LOADING);
        EX.execute(() -> {
            try {
                String voiceNow = p.str("voz_id", DEF_VOICE); File f = new File(cacheDir(ctx), h + "-" + sha(voiceNow == null ? DEF_VOICE : voiceNow).substring(0, 8) + ".wav");   // 2.1: caché por voz, no se mezcla si cambia
                if (f.exists() && f.length() > 100) log("caché ✓ " + f.length() + " B");
                else {
                    byte[] wav = fetch(ctx, p, key, text);
                    if (wav == null) { if (my == gen) { curHash = null; state(ls, IDLE); } return; }
                    try (OutputStream o = new FileOutputStream(f)) { o.write(wav); }
                    prune(ctx);
                }
                if (my != gen) return;          // pidió otra cosa mientras bajaba
                state(ls, PLAYING);
                play(f, my);
            } catch (Throwable e) {
                log("error " + e);
                toast(ctx, "No pude reproducir la voz");
            } finally { if (my == gen) { curHash = null; state(ls, IDLE); } }
        });
    }

    private static void prune(Context c) {
        File[] fs = cacheDir(c).listFiles(); if (fs == null) return; long tot = 0; for (File f : fs) tot += f.length();
        if (tot < 30_000_000L) return;
        java.util.Arrays.sort(fs, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        for (File f : fs) { if (tot < 20_000_000L) break; tot -= f.length(); f.delete(); }
    }

    // ---------- red ----------
    private static final class R { int code; String body; String err; }
    private static R http(String method, String url, String key, String json) {
        R r = new R(); HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection(); c.setRequestMethod(method); c.setConnectTimeout(15_000); c.setReadTimeout(60_000);
            c.setRequestProperty("x-goog-api-key", key); c.setRequestProperty("Content-Type", "application/json");
            if (json != null) { c.setDoOutput(true); try (OutputStream o = c.getOutputStream()) { o.write(json.getBytes(StandardCharsets.UTF_8)); } }
            r.code = c.getResponseCode();
            InputStream in = r.code >= 400 ? c.getErrorStream() : c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream(); if (in != null) { byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) { bo.write(b, 0, n); if (bo.size() > 25_000_000) break; } in.close(); }
            r.body = bo.toString("UTF-8");
        } catch (Exception e) { r.code = -1; r.err = e.getClass().getSimpleName(); r.body = ""; }
        finally { if (c != null) c.disconnect(); }
        return r;
    }
    private static String errMsg(R r) { try { return new JSONObject(r.body).getJSONObject("error").optString("message", ""); } catch (Exception e) { return ""; } }
    private static boolean voiceProblem(R r) { return (r.code == 404 || r.code == 403 || r.code == 400) && errMsg(r).toLowerCase().contains("voice"); }
    private static boolean modelProblem(R r) { String m = errMsg(r).toLowerCase(); return r.code >= 500 || r.code == 429 || (r.code == 404 && !m.contains("voice")); }   // 429: la cuota gratis es POR MODELO, el alterno tiene la suya

    private static R tts(String key, String model, String voice, String text) {
        try {
            JSONObject req = new JSONObject()
                .put("contents", new org.json.JSONArray().put(new JSONObject().put("role", "user").put("parts", new org.json.JSONArray().put(new JSONObject().put("text", text)))))
                .put("generationConfig", new JSONObject().put("responseModalities", new org.json.JSONArray().put("AUDIO"))
                    .put("speechConfig", new JSONObject().put("voiceConfig", new JSONObject().put("voice", voice)).put("languageCode", "es-MX")));
            R r = http("POST", API + "/models/" + model + ":generateContent", key, req.toString());
            log("TTS " + model + " voz=" + voice + " → HTTP " + r.code + (r.err != null ? " " + r.err : "") + (r.code >= 400 ? " «" + errMsg(r) + "»" : ""));
            return r;
        } catch (Exception e) { R r = new R(); r.code = -1; r.err = "json"; r.body = ""; return r; }
    }

    private static long createFailAt = 0; private static String createFailKey = "";
    /** Crea la voz de Kira en el proyecto de ESTA clave (misma descripción; si la marcan por seguridad al azar, reintenta hasta 3 veces). Devuelve el ID o null. */
    static String createVoice(String key) {
        String kh = sha(key);
        if (kh.equals(createFailKey) && System.currentTimeMillis() - createFailAt < 10 * 60_000L) { log("crear voz: falló hace poco con esta clave, no insisto"); return null; }
        for (String desc : new String[]{DESC, DESC_SOFT, DESC}) {   // el filtro de seguridad de Google falla al azar: se reintenta
            try {
                JSONObject v = new JSONObject().put("model", MODEL).put("type", "prompted").put("display_name", "Kira AI").put("gender", "female").put("language_code", "es-MX")
                    .put("prompted", new JSONObject().put("input", desc));
                R r = http("POST", API + "/voices", key, new JSONObject().put("store", true).put("voice", v).toString());
                log("crear voz (" + (desc == DESC_SOFT ? "suave" : "original") + ") → HTTP " + r.code + (r.code >= 400 ? " «" + errMsg(r) + "»" : ""));
                if (r.code == 200) { String id = new JSONObject(r.body).optString("id", ""); if (!id.isEmpty()) return id; }
                String m = errMsg(r).toLowerCase();
                if (!(r.code == 400 && (m.contains("safety") || m.contains("flagged")))) break;   // solo se reintenta si fue por seguridad
            } catch (Exception e) { break; }
        }
        createFailKey = kh; createFailAt = System.currentTimeMillis(); return null;
    }

    /** Pide el audio. Devuelve un WAV completo o null (ya avisó con toast). */
    private static byte[] fetch(Context ctx, Prefs p, String key, String text) {
        String voice = p.str("voz_id", DEF_VOICE); if (voice == null || voice.isEmpty()) voice = DEF_VOICE;
        boolean created = false; R r = null;
        for (String model : new String[]{MODEL, ALT}) {
            r = tts(key, model, voice, text);
            if (r.code != 200 && voiceProblem(r) && !created && !voice.equals(DEF_VOICE)) {   // quizá la clave sí ve la voz original
                log("voz " + voice + " no sirve con esta clave → pruebo la original");
                R r0 = tts(key, model, DEF_VOICE, text);
                if (r0.code == 200) { p.put("voz_id", DEF_VOICE); voice = DEF_VOICE; r = r0; }
            }
            if (r.code != 200 && voiceProblem(r) && !created) {
                created = true;
                log("voz " + voice + " no existe para esta clave → creando una");
                String nid = createVoice(key);
                if (nid == null) { toast(ctx, "No pude crear la voz de Kira con tu clave. Revisa tu clave de Gemini (voz)."); return null; }
                p.put("voz_id", nid); voice = nid; log("voz nueva guardada: " + nid);
                r = tts(key, model, voice, text);
            }
            if (r.code == 200) break;
            if (!modelProblem(r)) break;     // solo se prueba el modelo alterno si falló el modelo
        }
        if (r.code != 200) { toast(ctx, errorToast(r)); return null; }
        try {
            JSONObject part = new JSONObject(r.body).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getJSONObject("inlineData");
            byte[] raw = Base64.decode(part.getString("data"), Base64.DEFAULT); String mime = part.optString("mimeType", "audio/wav").toLowerCase();
            log("audio recibido " + mime + " " + raw.length + " B");
            if (raw.length > 12 && raw[0] == 'R' && raw[1] == 'I' && raw[2] == 'F' && raw[3] == 'F') return raw;
            if (mime.contains("l16") || mime.contains("pcm")) { int rate = 24000; java.util.regex.Matcher m = java.util.regex.Pattern.compile("rate=(\\d+)").matcher(mime); if (m.find()) rate = Integer.parseInt(m.group(1)); return wrap(raw, rate); }
            toast(ctx, "La voz llegó en un formato que no entiendo"); return null;
        } catch (Exception e) { toast(ctx, "Kira no pudo armar la voz esta vez"); return null; }
    }
    private static String errorToast(R r) {
        if (r.code == -1) return "Sin internet para la voz de Kira";
        String m = errMsg(r).toLowerCase();
        if (r.code == 429 || m.contains("quota") || m.contains("exhausted")) return "Se acabó la cuota de la voz por ahora. Intenta en un rato";
        if (m.contains("api key") || r.code == 401 || r.code == 403) return "Tu clave de Gemini (voz) no sirve. Revísala en Ajustes";
        return "No pude generar la voz (error " + r.code + ")";
    }
    static byte[] wrap(byte[] pcm, int rate) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try {
            java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            b.put("RIFF".getBytes()).putInt(36 + pcm.length).put("WAVE".getBytes()).put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(rate).putInt(rate * 2).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(pcm.length);
            o.write(b.array()); o.write(pcm);
        } catch (Exception ignored) { }
        return o.toByteArray();
    }

    // ---------- reproducir con AudioTrack ----------
    private static void play(File f, int my) throws Exception {
        byte[] w = new byte[(int) f.length()]; try (java.io.FileInputStream in = new java.io.FileInputStream(f)) { int off = 0, n; while (off < w.length && (n = in.read(w, off, w.length - off)) > 0) off += n; }
        java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(w).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        int rate = 24000, ch = 1, bits = 16, dataOff = -1, dataLen = 0; int pos = 12;
        while (pos + 8 <= w.length) {
            String id = new String(w, pos, 4, StandardCharsets.US_ASCII); int sz = b.getInt(pos + 4);
            if (id.equals("fmt ")) { ch = b.getShort(pos + 10); rate = b.getInt(pos + 12); bits = b.getShort(pos + 22); }
            else if (id.equals("data")) { dataOff = pos + 8; dataLen = (sz < 0 || dataOff + sz > w.length) ? w.length - dataOff : sz; break; }
            if (sz < 0) break; pos += 8 + sz + (sz & 1);
        }
        if (dataOff < 0 || bits != 16) throw new IllegalStateException("wav raro");
        int chMask = ch == 2 ? AudioFormat.CHANNEL_OUT_STEREO : AudioFormat.CHANNEL_OUT_MONO;
        int min = AudioTrack.getMinBufferSize(rate, chMask, AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack t = new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(chMask).build())
            .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(Math.max(min, rate * 2)).build();
        int frames = dataLen / (2 * ch);
        log("AudioTrack " + rate + " Hz, " + ch + " canal, " + frames + " frames (" + (frames * 1000L / rate) + " ms), estado=" + t.getState());
        track = t; stopFlag = false;
        try {
            t.play(); int off = dataOff, end = dataOff + dataLen;
            while (off < end && my == gen && !stopFlag) { int n = t.write(w, off, Math.min(8192, end - off)); if (n <= 0) break; off += n; }
            long t0 = System.currentTimeMillis();
            while (my == gen && !stopFlag && t.getPlaybackHeadPosition() < frames && System.currentTimeMillis() - t0 < frames * 1000L / rate + 3000) { try { Thread.sleep(60); } catch (InterruptedException e) { break; } }
            log("AudioTrack fin: cabezal=" + t.getPlaybackHeadPosition() + "/" + frames + (my != gen || stopFlag ? " (cortado)" : ""));
        } finally { try { t.stop(); } catch (Exception ignored) { } t.release(); if (track == t) track = null; }
    }
}
