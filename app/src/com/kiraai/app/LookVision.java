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
        + "Al final, en un renglón aparte, escribe exactamente MENOR: SI o MENOR: NO. MENOR: SI solo si en la imagen sale claramente una niña, un niño o un adolescente evidente. Una persona adulta joven, una cara aniñada, maquillaje, estatura baja o un estilo kawaii o alternativo cuentan como MENOR: NO. Si hay duda, responde MENOR: NO, salvo que haya señales claras de niñez (uniforme escolar infantil, cuerpo de niño o niña, juguetes infantiles). Si no sale ninguna persona, responde MENOR: NO.";

    static final java.util.regex.Pattern MENOR_FIELD = java.util.regex.Pattern.compile("(?im)\\**\\s*MENOR\\s*:\\s*\\**\\s*(S[IÍ]|NO)\\b");
    static String desc(Context c) { return new Prefs(c).str("look_desc", "").trim(); }
    static void setDesc(Context c, String t) { new Prefs(c).put("look_desc", t == null ? "" : t.trim()); }

    static String b64(Context c) {
        Bitmap b = Look.decode(Look.avatar(c), 768); if (b == null) return null;
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 70, bo);   // 1.7.4
        return Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
    }

    /** Devuelve la descripción, MINOR, o null si no se pudo (sin llaves, sin internet, error). Llamar en hilo. */
    static String analyze(Context c) {
        if (!Look.hasAvatar(c)) return null;
        String img = b64(c); if (img == null) return null;
        final String fimg = img;
        String t = VisionRace.run(c, withThink -> {   // 1.7.4: Gemini y Groq en paralelo
            JSONArray parts = new JSONArray().put(new JSONObject().put("text", PROMPT))
                .put(new JSONObject().put("inlineData", new JSONObject().put("mimeType", "image/jpeg").put("data", fimg)));
            JSONObject body = new JSONObject().put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", parts)))
                .put("generationConfig", new JSONObject().put("temperature", 0.4).put("maxOutputTokens", 400));
            VisionRace.think(body, withThink);
            return body.toString();
        }, qb(img));
        return t == null ? null : check(t);
    }
    static String groqBody(String img) throws Exception {
        JSONArray content = new JSONArray().put(new JSONObject().put("type", "text").put("text", PROMPT))
            .put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject().put("url", "data:image/jpeg;base64," + img)));
        return new JSONObject().put("model", "meta-llama/llama-4-scout-17b-16e-instruct")
            .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", content))).put("temperature", 0.4).put("max_completion_tokens", 400).toString();
    }
    static String check(String t) {
        t = t.replaceAll("(?s)<think>.*?</think>", "").replaceAll("^[\"“\\s]+|[\"”\\s]+$", "").trim();
        if (t.isEmpty()) return null;
        String u = t.toUpperCase();
        // 1.7.5: solo cuenta el campo estructurado MENOR: SI; nunca se buscan palabras en la descripción libre
        java.util.regex.Matcher mm = MENOR_FIELD.matcher(t);
        boolean minor = false, found = false;
        while (mm.find()) { found = true; minor = mm.group(1).equalsIgnoreCase("SI") || mm.group(1).equalsIgnoreCase("SÍ"); }
        if (found) t = MENOR_FIELD.matcher(t).replaceAll("").trim();
        if (minor) return MINOR;
        if (t.isEmpty()) return null;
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
    static String qb(String img) {
        try { return groqBody(img); } catch (Exception e) { return null; }
    }


    /** 1.7.4: motivo del último fallo del análisis. */
    static String lastError() { return VisionRace.lastError; }

    static final String LOOK_VIA = "look";
    /** Aviso que se mete al historial del chat (se muestra como mensaje de sistema y se le manda al modelo). */
    static void noteChange(Context c, String text) {
        try {
            Prefs p = new Prefs(c);
            org.json.JSONArray a = new org.json.JSONArray(p.raw().getString("chat", "[]"));
            a.put(new org.json.JSONObject().put("r", "system").put("x", text).put("v", LOOK_VIA).put("t", System.currentTimeMillis()));
            p.raw().edit().putString("chat", a.toString()).putInt("chat_ver", p.raw().getInt("chat_ver", 0) + 1).commit();
        } catch (Exception ignored) { }
    }
    static boolean isLookNote(MainActivity.Item it) { return it != null && "system".equals(it.role) && LOOK_VIA.equals(it.via); }

    static final java.util.regex.Pattern APPEAR = java.util.regex.Pattern.compile("(?i)(mechones|cabello|pelo |mi pelo|fleco|coleta|ojos morad|tatuaj|choker|guantes|arnés|top negro|short negro|rayitas|look|apariencia|me veo|se ve|foto de perfil|vestid|ropa)");
    /** Quita de un texto las líneas o frases que describen su apariencia (para que no contradigan el look nuevo). */
    static String stripLook(String t) {
        if (t == null || t.isEmpty()) return t;
        StringBuilder o = new StringBuilder();
        for (String line : t.split("\n", -1)) {
            if (!APPEAR.matcher(line).find()) { o.append(line).append("\n"); continue; }
            StringBuilder keep = new StringBuilder();
            for (String sent : line.split("(?<=[.!?])\\s+")) if (!APPEAR.matcher(sent).find()) keep.append(sent).append(" ");
            String k = keep.toString().trim();
            if (!k.isEmpty() && !k.matches("^[•\\-*\\s]*(\\p{L}+:)?$")) o.append(k).append("\n");
        }
        String r = o.toString();
        return r.endsWith("\n") ? r.substring(0, r.length() - 1) : r;
    }
    /** Al cambiar de look: limpia la apariencia vieja de la memoria "Lo que recuerdo de ti". */
    static void cleanMemory(Context c) {
        try { String m = Recall.get(c); if (m == null || m.isEmpty()) return; String n = stripLook(m); if (!n.equals(m)) Recall.set(c, n); } catch (Throwable ignored) { }
    }
    /** true si hay look nuevo activo. */
    static boolean active(Context c) { return !desc(c).isEmpty() && Look.hasAvatar(c); }
}
