package com.kiraai.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** v1.7.4: visión rápida. Gemini (flash-lite / flash sin thinking) y Groq Llama 4 Scout en paralelo; gana la primera respuesta válida.
 *  Timeouts cortos (conexión ~5 s, respuesta ~15 s). Recuerda la última llave y modelo que funcionaron. */
final class VisionRace {
    private VisionRace() {}
    static final int CONNECT_MS = 5000, READ_MS = 15000, TOTAL_MS = 40000;
    static final String[] GEM_FAST = {"gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-3-flash-preview", "gemini-3.8-flash"};   // 2.0.0
    static final ExecutorService POOL = Executors.newCachedThreadPool();

    interface Build { String body(boolean withThink) throws Exception; }

    static final class Job {
        final List<HttpURLConnection> open = Collections.synchronizedList(new ArrayList<HttpURLConnection>());
        volatile boolean done;
        volatile String result, prov, model, key;
        final List<String> errs = Collections.synchronizedList(new ArrayList<String>());
        boolean gem, groq;
    }

    static volatile String lastError = "";
    static void err(Job j, String prov, Exception e) {
        String m = e instanceof Ai.ProvErr ? "error " + ((Ai.ProvErr) e).status : (e instanceof java.net.SocketTimeoutException ? "tardó demasiado" : e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException ? "sin internet" : e.getClass().getSimpleName());
        String s = prov + ": " + m; if (!j.errs.contains(s)) j.errs.add(s);
    }

    static String post(Job j, String url, String keyHeader, String keyVal, String body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        j.open.add(c);
        try {
            c.setRequestMethod("POST"); c.setConnectTimeout(CONNECT_MS); c.setReadTimeout(READ_MS); c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("User-Agent", "KiraAI/1.7 (Android)");
            c.setRequestProperty(keyHeader, keyVal);
            OutputStream os = c.getOutputStream(); os.write(body.getBytes(StandardCharsets.UTF_8)); os.close();
            int s = c.getResponseCode();
            InputStream is = s >= 400 ? c.getErrorStream() : c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            if (is != null) { byte[] b = new byte[8192]; int n; while ((n = is.read(b)) > 0) bo.write(b, 0, n); is.close(); }
            if (s >= 400) throw new Ai.ProvErr("visión", s, "");
            return bo.toString("UTF-8");
        } finally { c.disconnect(); j.open.remove(c); }
    }

    static List<String> order(List<String> keys, String last) {
        List<String> l = new ArrayList<>(); List<String> cold = new ArrayList<>();   // 1.8.1: las que dieron 429 hace <60 s van al final
        long now = System.currentTimeMillis();
        for (String k : keys) { if (Ai.cooling(k, now)) cold.add(k); else l.add(k); }
        l.addAll(cold);
        if (last != null && l.remove(last)) l.add(0, last);
        return l;
    }
    static String[] models(String last) {
        List<String> l = new ArrayList<>();
        if (last != null) for (String m : GEM_FAST) if (m.equals(last)) l.add(m);
        for (String m : GEM_FAST) if (!l.contains(m)) l.add(m);
        return l.toArray(new String[0]);
    }

    static String gemText(String r) throws Exception {
        JSONArray cand = new JSONObject(r).optJSONArray("candidates"); if (cand == null || cand.length() == 0) return null;
        JSONObject ct = cand.getJSONObject(0).optJSONObject("content"); if (ct == null) return null;
        JSONArray ps = ct.optJSONArray("parts"); String t = "";
        if (ps != null) for (int i = 0; i < ps.length(); i++) if (!ps.getJSONObject(i).optBoolean("thought")) t += ps.getJSONObject(i).optString("text", "");
        return t.trim().isEmpty() ? null : t;
    }
    static String groqText(String r) throws Exception {
        String t = new JSONObject(r).getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content", "");
        return t.trim().isEmpty() ? null : t;
    }

    static void win(Job j, String t, String prov, String model, String key) {
        synchronized (j) {
            if (j.done || t == null) return;
            j.done = true; j.result = t; j.prov = prov; j.model = model; j.key = key;
            j.notifyAll();
        }
    }

    static void geminiChain(Job j, List<String> keys, String lastModel, Build b) {
        try {
            String withT = b.body(true), noT = null;
            for (String k : keys) {
                if (j.done) return;
                boolean skipKey = false;
                for (String m : models(lastModel)) {
                    if (j.done || skipKey) break;
                    try {
                        String t = gemText(post(j, Ai.GEM + "/models/" + m + ":generateContent", "x-goog-api-key", k, withT));
                        win(j, t, "gemini", m, k);
                    } catch (Ai.ProvErr e) {
                        if (j.done) return;
                        if (e.status == 400) {   // el modelo no acepta thinkingConfig: reintenta sin él
                            try { if (noT == null) noT = b.body(false); win(j, gemText(post(j, Ai.GEM + "/models/" + m + ":generateContent", "x-goog-api-key", k, noT)), "gemini", m, k); }
                            catch (Ai.ProvErr e2) { err(j, "Gemini", e2); if (e2.status == 401 || e2.status == 403 || e2.status == 429) { Ai.cool(k); skipKey = true; } }
                            catch (Exception e3) { err(j, "Gemini", e3); }
                        } else { err(j, "Gemini", e); if (e.status == 401 || e.status == 403 || e.status == 429) { Ai.cool(k); skipKey = true; } }
                    } catch (Exception e5) { err(j, "Gemini", e5); if (j.done) return; }
                }
            }
        } catch (Exception ignored) { }
    }

    static void groqChain(Job j, List<String> keys, String body) {
        for (String k : keys) {
            if (j.done) return;
            try { win(j, groqText(post(j, Ai.GROQ + "/chat/completions", "Authorization", "Bearer " + k, body)), "groq", "qwen-vision", k); }
            catch (Ai.ProvErr e) { err(j, "Groq", e); if (e.status == 401 || e.status == 403 || e.status == 429) Ai.cool(k); }
            catch (Exception e) { err(j, "Groq", e); if (j.done) return; }
        }
    }

    /** Llamar en hilo. gem: arma el cuerpo de Gemini (con o sin thinkingConfig). */
    static String run(Context c, Build gem, String groqBody) {
        Prefs p = new Prefs(c);
        List<String> gk = p.geminiKeys(); String vk = p.secret(Voz.KEY_NAME); if (!vk.isEmpty() && !gk.contains(vk)) gk.add(vk);
        List<String> qk = p.groqKeys();
        final Job j = new Job();
        final List<String> g = order(gk, p.str("vis_gem_key", ""));
        final List<String> q = order(qk, p.str("vis_groq_key", ""));
        final String lastModel = p.str("vis_gem_model", "");
        j.gem = !g.isEmpty(); j.groq = !q.isEmpty() && groqBody != null;
        if (!g.isEmpty()) POOL.execute(() -> geminiChain(j, g, lastModel, gem));
        if (!q.isEmpty() && groqBody != null) POOL.execute(() -> groqChain(j, q, groqBody));
        long end = System.currentTimeMillis() + TOTAL_MS;
        synchronized (j) {
            while (!j.done && System.currentTimeMillis() < end) { try { j.wait(Math.max(1, end - System.currentTimeMillis())); } catch (InterruptedException e) { break; } }
            j.done = true;
        }
        synchronized (j.open) { for (HttpURLConnection o : new ArrayList<>(j.open)) try { o.disconnect(); } catch (Exception ignored) { } }
        if (j.result != null) {
            p.put("vis_prov", j.prov);
            if ("gemini".equals(j.prov)) { p.put("vis_gem_key", j.key); p.put("vis_gem_model", j.model); } else p.put("vis_groq_key", j.key);
        }
        if (j.result == null) {
            if (!j.gem && !j.groq) lastError = "no hay llaves de Gemini ni de Groq en Ajustes";
            else { String e = String.join("; ", new ArrayList<>(j.errs)); lastError = e.isEmpty() ? "ningún modelo contestó a tiempo" : e; }
        } else lastError = "";
        return j.result;
    }

    static void think(JSONObject body, boolean withThink) throws Exception {
        if (withThink) body.getJSONObject("generationConfig").put("thinkingConfig", new JSONObject().put("thinkingBudget", 0));
    }
}
