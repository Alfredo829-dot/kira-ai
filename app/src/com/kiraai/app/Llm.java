package com.kiraai.app;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Kira sin internet: modelo de lenguaje en el cel (llama.cpp, MIT). El modelo NO viene en el APK: se baja una vez desde Ajustes. */
public final class Llm {
    private Llm() {}
    static boolean NATIVE;
    static String nativeErr = "";
    static { try { System.loadLibrary("kiralm"); NATIVE = true; } catch (Throwable t) { NATIVE = false; nativeErr = String.valueOf(t.getMessage()); } }

    static native int nLoad(String path, int nctx, int threads);
    static native void nFree();
    static native void nStop();
    static native String nStats();
    static native String nInfo();
    static native String nErr();
    static native byte[] nGen(String prompt, int maxTok, float temp, float topP, int topK, float rep, Cb cb);
    public interface Cb { boolean onToken(byte[] b); }
    public interface Stream { void onText(String soFar); }

    /** id, nombre, tamaño exacto en bytes, url (Hugging Face; 1.5B Apache-2.0, 3B Qwen Research License), archivo, descripción */
    public static final String[][] MODELS = {
        {"q15", "⚡ Rápida (Qwen2.5 1.5B abliterated)", "986049088", "https://huggingface.co/mradermacher/Qwen2.5-1.5B-Instruct-abliterated-GGUF/resolve/main/Qwen2.5-1.5B-Instruct-abliterated.Q4_K_M.gguf", "kira-q15.gguf", "Pesa ~1 GB. Contesta rápido; entiende lo básico del español y la jerga."},
        {"q3", "🧠 Más lista (Qwen2.5 3B abliterated)", "1929903520", "https://huggingface.co/mradermacher/Qwen2.5-3B-Instruct-abliterated-GGUF/resolve/main/Qwen2.5-3B-Instruct-abliterated.Q4_K_M.gguf", "kira-q3.gguf", "Pesa ~1.9 GB. Más natural y coherente, pero más lenta (necesita 4 GB de RAM o más)."},
    };
    public static String[] model(String id) { for (String[] m : MODELS) if (m[0].equals(id)) return m; return MODELS[0]; }
    public static File dir(Context c) { File d = new File(c.getFilesDir(), "models"); d.mkdirs(); return d; }
    public static File file(Context c, String id) { return new File(dir(c), model(id)[4]); }
    public static boolean installed(Context c, String id) { File f = file(c, id); return f.exists() && f.length() == Long.parseLong(model(id)[2]); }
    /** Modelo que se usa: el elegido si está bajado; si no, cualquiera que esté bajado; si no, null. */
    public static String active(Context c) {
        String want = new Prefs(c).str("local_model", defaultModel(c));
        if (installed(c, want)) return want;
        for (String[] m : MODELS) if (installed(c, m[0])) return m[0];
        return null;
    }
    /** Por defecto: la 3B si el cel tiene 6 GB de RAM o más (habla mucho mejor); si no, la 1.5B. */
    public static String defaultModel(Context c) {
        if (Cfg.DEMO) return "q15";   // la 3B es de licencia NO comercial: fuera de la demo que se vende
        try { android.app.ActivityManager am = (android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo(); am.getMemoryInfo(mi);
            return mi.totalMem >= 5_200_000_000L ? "q3" : "q15"; } catch (Exception e) { return "q15"; }
    }
    public static boolean ready(Context c) { return supported() && active(c) != null; }

    /** El .so está compilado para arm64 con dotprod (casi todos los cel desde 2019) y pide Android 9+. */
    public static boolean supported() {
        if (!NATIVE || android.os.Build.VERSION.SDK_INT < 28) return false;
        String abi = android.os.Build.SUPPORTED_ABIS.length > 0 ? android.os.Build.SUPPORTED_ABIS[0] : "";
        if (abi.startsWith("arm64")) {
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader("/proc/cpuinfo"))) {
                String l; while ((l = r.readLine()) != null) if (l.startsWith("Features")) return l.contains("asimddp");
            } catch (Exception ignored) { }
            return false;
        }
        return abi.startsWith("x86_64");
    }
    public static String whyNot() {
        if (!NATIVE) return "no cargó la librería (" + nativeErr + ")";
        if (android.os.Build.VERSION.SDK_INT < 28) return "pide Android 9 o más";
        return "tu procesador no es compatible";
    }

    static String loadedId = null;
    static synchronized boolean ensureLoaded(Context c, String id) {
        if (id == null) return false;
        if (id.equals(loadedId)) return true;
        int cpus = Runtime.getRuntime().availableProcessors(); int th = cpus >= 8 ? 4 : Math.max(1, cpus - 2); // no quitarle todos los núcleos al dibujo
        int r = nLoad(file(c, id).getAbsolutePath(), 2048, th);
        loadedId = r == 0 ? id : null;
        return r == 0;
    }
    public static synchronized void unload() { nFree(); loadedId = null; }
    public static void stop() { if (NATIVE) nStop(); }
    public static String stats() { return NATIVE ? nStats() : ""; }

    // ---------- prompt (ChatML, el formato de Qwen2.5) ----------
    static String chatml(String sys, List<Ai.Msg> msgs, String hints, int histChars) {
        String shots = "";
        int mk = sys.indexOf("@@SHOTS@@"); if (mk >= 0) { shots = sys.substring(mk + 9).trim(); sys = sys.substring(0, mk).trim(); }
        StringBuilder sb = new StringBuilder("<|im_start|>system\n").append(sys).append("<|im_end|>\n");
        for (String ln : shots.split("\n")) {
            if (ln.startsWith("Él: ")) sb.append("<|im_start|>user\n").append(ln.substring(4)).append("<|im_end|>\n");
            else if (ln.startsWith("Kira: ")) sb.append("<|im_start|>assistant\n").append(ln.substring(6)).append("<|im_end|>\n");
        }
        int from = msgs.size(), used = 0;
        while (from > 0) { Ai.Msg m = msgs.get(from - 1); int n = (m.text == null ? 0 : m.text.length()) + 12; if (used + n > histChars && from < msgs.size()) break; used += n; from--; }
        while (from < msgs.size() && !msgs.get(from).role.equals("user")) from++;
        for (int i = from; i < msgs.size(); i++) {
            Ai.Msg m = msgs.get(i);
            sb.append("<|im_start|>").append(m.role.equals("assistant") ? "assistant" : "user").append('\n').append(m.text == null ? "" : m.text).append("<|im_end|>\n");
        }
        if (hints != null && !hints.isEmpty()) sb.append("<|im_start|>system\n").append(hints).append("<|im_end|>\n");
        return sb.append("<|im_start|>assistant\n").toString();
    }

    /** Genera una respuesta en el cel. Bloquea el hilo; llama a st con el texto que va saliendo. */
    public static String generate(Context c, String sys, List<Ai.Msg> msgs, String hints, int maxTok, double temp, Stream st) throws Ai.ProvErr {
        String id = active(c);
        if (!supported()) throw new Ai.ProvErr("local", 0, "modelo local: " + whyNot());
        if (id == null) throw new Ai.ProvErr("local", 404, "no hay modelo local bajado");
        synchronized (Llm.class) {
            if (!ensureLoaded(c, id)) throw new Ai.ProvErr("local", 500, "no pude cargar el modelo (poca memoria?)");
            String prompt = chatml(sys, msgs, hints, 1400);
            final ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] out = nGen(prompt, maxTok, (float) Math.min(temp, 0.85), 0.9f, 40, "q15".equals(id) ? 1.13f : 1.08f, b -> {
                all.write(b, 0, b.length);
                String so = new String(all.toByteArray(), StandardCharsets.UTF_8);
                if (st != null) st.onText(so);
                // un mensaje de WhatsApp: si se va a otro párrafo o se alarga de más, ya está
                String tr = so.trim();
                if (tr.length() > 12 && tr.contains("\n")) return false;
                if (so.length() >= 230) return false;
                // se está ciclando? (la misma frase empieza igual 2 veces) -> corta
                return Humano.unloop(tr).length() + 25 >= tr.length();
            });
            if (out == null) throw new Ai.ProvErr("local", 500, "modelo local: " + nErr());
            String res = new String(out, StandardCharsets.UTF_8);
            res = res.replace("\uFFFD", ""); // si cortó a media letra/emoji
            res = res.replaceAll("[\\u0400-\\u04FF\\u0600-\\u06FF\\u0E00-\\u0E7F\\u3040-\\u30FF\\u4E00-\\u9FFF\\uAC00-\\uD7AF]+", ""); // basura de tokens que se le escapan al modelo chico
            { String tt = res.trim(); int nl = tt.indexOf('\n'); if (nl > 0) res = tt.substring(0, nl); }
            res = Humano.unloop(res);
            if (Cfg.TEST) { android.util.Log.i("KiraLlm", "PROMPT>>" + prompt.replace("\n", "⏎") + "\nOUT>>" + res.replace("\n", "⏎") + "\n" + nStats()); }
            return res;
        }
    }

    // ---------- descarga (reanudable) ----------
    public static final class Dl {
        public volatile long done, total; public volatile String state = "idle"; // idle|run|ok|err
        public volatile String err = ""; public volatile boolean cancel; public String id; Thread t;
    }
    private static Dl dl = new Dl();
    public static Dl dl() { return dl; }
    public static synchronized void startDownload(final Context c0, final String id) {
        if ("run".equals(dl.state)) return;
        final Context c = c0.getApplicationContext(); final Dl d = new Dl(); dl = d; d.id = id; d.state = "run"; d.total = Long.parseLong(model(id)[2]);
        d.t = new Thread(() -> {
            File part = new File(file(c, id).getPath() + ".part");
            try {
                String url = model(id)[3];
                for (int attempt = 0; attempt < 6 && !d.cancel; attempt++) {
                    long before = part.exists() ? part.length() : 0;
                    try {
                        long have = part.exists() ? part.length() : 0; d.done = have;
                        if (have >= d.total) break;
                        HttpURLConnection cn = (HttpURLConnection) new URL(url).openConnection();
                        cn.setConnectTimeout(20000); cn.setReadTimeout(30000); cn.setInstanceFollowRedirects(true);
                        cn.setRequestProperty("User-Agent", "Cielo/2.1 (Android)");
                        if (have > 0) cn.setRequestProperty("Range", "bytes=" + have + "-");
                        int code = cn.getResponseCode();
                        if (code != 200 && code != 206) { cn.disconnect(); throw new java.io.IOException("HTTP " + code); }
                        boolean append = code == 206 && have > 0;
                        if (append) { String cr = cn.getHeaderField("Content-Range"); if (cr == null || !cr.contains("bytes " + have + "-")) append = false; }   // 2.1: reanudar solo si el servidor confirma el punto exacto
                        if (!append) { have = 0; d.done = 0; }
                        try (InputStream is = cn.getInputStream(); RandomAccessFile rf = new RandomAccessFile(part, "rw")) {
                            rf.seek(have); if (!append) rf.setLength(0);
                            byte[] b = new byte[64 * 1024]; int n;
                            while (!d.cancel && (n = is.read(b)) > 0) { if (d.done + n > d.total) { n = (int) Math.max(0, d.total - d.done); if (n == 0) break; } rf.write(b, 0, n); d.done += n; if (d.done >= d.total) break; }
                        } finally { cn.disconnect(); }
                        if (part.length() >= d.total) break;
                    } catch (java.io.IOException e) { d.err = "se cortó la conexión (" + e.getMessage() + ")"; if (part.length() > before) attempt--; /* si avanzó, no cuenta como intento fallido */ try { Thread.sleep(2500); } catch (InterruptedException ie) { break; } }
                }
                if (d.cancel) { d.state = "idle"; return; }
                if (part.exists() && part.length() > d.total) part.delete();   // 2.1: parcial corrupto fuera
                if (part.exists() && part.length() == d.total) {
                    try (RandomAccessFile rf = new RandomAccessFile(part, "rw")) { rf.getFD().sync(); } catch (Exception ignored) { }
                    File f = file(c, id); if (f.exists()) f.delete();
                    if (part.renameTo(f)) { d.state = "ok"; return; }
                }
                d.state = "err"; if (d.err.isEmpty()) d.err = "se cortó la descarga (puedes reanudar)";
            } catch (Throwable e) { d.state = "err"; d.err = String.valueOf(e); }
        }, "kira-dl");
        d.t.start();
    }
    public static void cancelDownload() { dl.cancel = true; }
    public static boolean delete(Context c, String id) {
        if (id.equals(loadedId)) unload();
        File f = file(c, id), p = new File(f.getPath() + ".part"); boolean r = true;
        if (f.exists()) r &= f.delete(); if (p.exists()) r &= p.delete(); return r;
    }
    public static long partial(Context c, String id) { File p = new File(file(c, id).getPath() + ".part"); return p.exists() ? p.length() : 0; }
}
