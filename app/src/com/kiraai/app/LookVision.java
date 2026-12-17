package com.kiraai.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** v1.7.3: describe la foto de perfil nueva con visión gratis (Gemini flash, luego Groq Llama 4 Scout) usando las llaves de Ajustes. */
final class LookVision {
    private LookVision() {}
    static final String MINOR = "MENOR";
    static final String PROMPT = "Describe en español, en 2 a 4 frases cortas, cómo se ve la persona de esta foto: pelo, ojos si se ven, ropa, accesorios, tatuajes, estilo y vibra. "
        + "No menciones edad, etnia, raza, tono de piel, complexión ni otros rasgos sensibles. No inventes lo que no se ve. Responde solo con la descripción, sin introducciones. "
        + "Si la persona parece menor de 21 años, responde únicamente: MENOR";

    static String desc(Context c) { return new Prefs(c).str("look_desc", "").trim(); }
    static void setDesc(Context c, String t) { new Prefs(c).put("look_desc", t == null ? "" : t.trim()); }

    static String b64(Context c) {
        Bitmap b = Look.decode(Look.avatar(c), 768); if (b == null) return null;
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 88, bo);
        return Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
    }

    /** Devuelve la descripción, MINOR, o null si no se pudo (sin llaves, sin internet, error). Llamar en hilo. */
    static String analyze(Context c) {
        if (!Look.hasAvatar(c)) return null;
        String img = b64(c); if (img == null) return null;
        Prefs p = new Prefs(c);
        List<String> gk = p.geminiKeys();
        String vk = p.secret(Voz.KEY_NAME); if (!vk.isEmpty() && !gk.contains(vk)) gk.add(vk);
        for (int i = 0; i < gk.size(); i++) {
            String k = Ai.nextKey("gemini", gk); if (k == null) break;
            for (String m : Ai.GEM_PREF) {
                try { String t = gemini(k, m, img); if (t != null) return check(t); }
                catch (Ai.ProvErr e) { if (e.status == 429 || e.status == 401 || e.status == 403) { Ai.cool(k); break; } }
                catch (Exception ignored) { }
            }
        }
        List<String> qk = p.groqKeys();
        for (int i = 0; i < qk.size(); i++) {
            String k = Ai.nextKey("groq", qk); if (k == null) break;
            try { String t = groq(k, img); if (t != null) return check(t); }
            catch (Ai.ProvErr e) { if (e.status == 429 || e.status == 401 || e.status == 403) Ai.cool(k); }
            catch (Exception ignored) { }
        }
        return null;
    }
    static String check(String t) {
        t = t.replaceAll("(?s)<think>.*?</think>", "").replaceAll("^[\"“\\s]+|[\"”\\s]+$", "").trim();
        if (t.isEmpty()) return null;
        String u = t.toUpperCase();
        if (u.startsWith("MENOR") || u.contains("MENOR DE EDAD") || Ai.minorSignal(t)) return MINOR;
        return t.length() > 600 ? t.substring(0, 600) : t;
    }
    static String gemini(String key, String model, String img) throws Exception {
        JSONArray parts = new JSONArray().put(new JSONObject().put("text", PROMPT))
            .put(new JSONObject().put("inlineData", new JSONObject().put("mimeType", "image/jpeg").put("data", img)));
        JSONObject body = new JSONObject().put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", new JSONObject().put("temperature", 0.4).put("maxOutputTokens", 400));
        Map<String, String> h = new HashMap<>(); h.put("x-goog-api-key", key);
        int[] st = {0};
        String r = Ai.http(Ai.GEM + "/models/" + model + ":generateContent", "POST", h, body.toString(), 40000, st);
        if (st[0] >= 400) throw new Ai.ProvErr("gemini", st[0], "");
        JSONObject d = new JSONObject(r); JSONArray cand = d.optJSONArray("candidates");
        if (cand == null || cand.length() == 0) return null;
        JSONObject ct = cand.getJSONObject(0).optJSONObject("content"); if (ct == null) return null;
        JSONArray ps = ct.optJSONArray("parts"); String t = "";
        if (ps != null) for (int i = 0; i < ps.length(); i++) if (!ps.getJSONObject(i).optBoolean("thought")) t += ps.getJSONObject(i).optString("text", "");
        return t.trim().isEmpty() ? null : t;
    }
    static String groq(String key, String img) throws Exception {
        JSONArray content = new JSONArray().put(new JSONObject().put("type", "text").put("text", PROMPT))
            .put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject().put("url", "data:image/jpeg;base64," + img)));
        JSONObject body = new JSONObject().put("model", "meta-llama/llama-4-scout-17b-16e-instruct")
            .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", content))).put("temperature", 0.4).put("max_completion_tokens", 400);
        Map<String, String> h = new HashMap<>(); h.put("Authorization", "Bearer " + key);
        int[] st = {0};
        String r = Ai.http(Ai.GROQ + "/chat/completions", "POST", h, body.toString(), 40000, st);
        if (st[0] >= 400) throw new Ai.ProvErr("groq", st[0], "");
        String t = new JSONObject(r).getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content", "");
        return t.trim().isEmpty() ? null : t;
    }

    /** Descripción en inglés para los prompts de fotos generadas (traducción simple no; se usa tal cual, los generadores aceptan español mezclado). */
    static String forPhoto(Context c) { return desc(c); }
}
