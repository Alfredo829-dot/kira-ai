package com.kiraai.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** v1.7.3: él manda una imagen en el chat; Kira la ve con visión gratis (Gemini flash, luego Groq Llama 4 Scout). */
final class ChatVision {
    private ChatVision() {}
    static final String TAG = "imguser:";
    static boolean isUserImg(MainActivity.Item it) { return it != null && it.img != null && it.via != null && it.via.startsWith(TAG); }
    static String note(MainActivity.Item it) { return isUserImg(it) ? it.via.substring(TAG.length()) : ""; }
    static void setNote(MainActivity.Item it, String n) { it.via = TAG + (n == null ? "" : n.replace("\n", " ").trim()); }

    /** Guarda la imagen comprimida (~1024 px) en filesDir/img y devuelve la llave, o null. */
    static String save(Context c, android.net.Uri u) {
        try (java.io.InputStream in = c.getContentResolver().openInputStream(u)) {
            Bitmap b = android.graphics.BitmapFactory.decodeStream(in); if (b == null) return null;
            int mx = Math.max(b.getWidth(), b.getHeight());
            if (mx > 1024) { float k = 1024f / mx; b = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true); }
            String key = "u" + System.currentTimeMillis();
            try (FileOutputStream o = new FileOutputStream(Img.file(c, key))) { b.compress(Bitmap.CompressFormat.JPEG, 86, o); }
            return key;
        } catch (Exception e) { return null; }
    }
    static String b64(Context c, String key) {
        try { File f = Img.file(c, key); byte[] all = java.nio.file.Files.readAllBytes(f.toPath()); return Base64.encodeToString(all, Base64.NO_WRAP); }
        catch (Throwable e) { return null; }
    }

    static final class Out { String text, note; boolean minor, fail; }

    /** Contesta sobre la imagen. Llamar en hilo. */
    static Out reply(Context c, String sys, List<Ai.Msg> history, String key, String caption, boolean adult) {
        Out out = new Out();
        String img = b64(c, key); if (img == null) { out.fail = true; return out; }
        String ask = "Él te mandó esta imagen" + (caption == null || caption.isEmpty() ? "." : " y escribió: \"" + caption + "\"")
            + " Mírala y contesta como tú, sobre lo que se ve, con tu personalidad. Al final, en un renglón aparte, escribe NOTA: y una descripción muy corta (máx. 12 palabras) de lo que hay en la imagen, para acordarte después."
            + " Si en la imagen parece salir una persona menor de edad, empieza tu respuesta con MENORENIMAGEN y no hagas ningún comentario sexual ni coqueto.";
        Prefs p = new Prefs(c);
        List<String> gk = p.geminiKeys(); String vk = p.secret(Voz.KEY_NAME); if (!vk.isEmpty() && !gk.contains(vk)) gk.add(vk);
        String raw = null;
        for (int i = 0; i < gk.size() && raw == null; i++) {
            String k = Ai.nextKey("gemini", gk); if (k == null) break;
            for (String m : Ai.GEM_PREF) {
                try { raw = gemini(k, m, sys, history, ask, img); if (raw != null) break; }
                catch (Ai.ProvErr e) { if (e.status == 429 || e.status == 401 || e.status == 403) { Ai.cool(k); break; } }
                catch (Exception ignored) { }
            }
        }
        List<String> qk = p.groqKeys();
        for (int i = 0; i < qk.size() && raw == null; i++) {
            String k = Ai.nextKey("groq", qk); if (k == null) break;
            try { raw = groq(k, sys, history, ask, img); }
            catch (Ai.ProvErr e) { if (e.status == 429 || e.status == 401 || e.status == 403) Ai.cool(k); }
            catch (Exception ignored) { }
        }
        if (raw == null) { out.fail = true; return out; }
        raw = Ai.clean(raw);
        String note = "";
        java.util.regex.Matcher nm = java.util.regex.Pattern.compile("(?im)^\\s*NOTA\\s*:\\s*(.+)$").matcher(raw);
        if (nm.find()) { note = nm.group(1).trim(); raw = (raw.substring(0, nm.start()) + raw.substring(nm.end())).trim(); }
        out.minor = raw.toUpperCase().contains("MENORENIMAGEN") || Ai.minorSignal(note);
        raw = raw.replaceAll("(?i)MENORENIMAGEN[:\\s]*", "").trim();
        out.text = raw; out.note = note;
        return out;
    }

    static JSONArray gemHistory(List<Ai.Msg> h) throws Exception {
        JSONArray a = new JSONArray();
        for (Ai.Msg m : h) a.put(new JSONObject().put("role", m.role.equals("assistant") ? "model" : "user").put("parts", new JSONArray().put(new JSONObject().put("text", m.text == null || m.text.isEmpty() ? "…" : m.text))));
        return a;
    }
    static String gemini(String key, String model, String sys, List<Ai.Msg> hist, String ask, String img) throws Exception {
        JSONArray contents = gemHistory(hist);
        contents.put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", ask))
            .put(new JSONObject().put("inlineData", new JSONObject().put("mimeType", "image/jpeg").put("data", img)))));
        JSONObject body = new JSONObject().put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", sys))))
            .put("contents", contents).put("generationConfig", new JSONObject().put("temperature", 0.9).put("maxOutputTokens", 1200));
        Map<String, String> h = new HashMap<>(); h.put("x-goog-api-key", key); int[] st = {0};
        String r = Ai.http(Ai.GEM + "/models/" + model + ":generateContent", "POST", h, body.toString(), 45000, st);
        if (st[0] >= 400) throw new Ai.ProvErr("gemini", st[0], "");
        JSONArray cand = new JSONObject(r).optJSONArray("candidates"); if (cand == null || cand.length() == 0) return null;
        JSONObject ct = cand.getJSONObject(0).optJSONObject("content"); if (ct == null) return null;
        JSONArray ps = ct.optJSONArray("parts"); String t = "";
        if (ps != null) for (int i = 0; i < ps.length(); i++) if (!ps.getJSONObject(i).optBoolean("thought")) t += ps.getJSONObject(i).optString("text", "");
        return t.trim().isEmpty() ? null : t;
    }
    static String groq(String key, String sys, List<Ai.Msg> hist, String ask, String img) throws Exception {
        JSONArray msgs = new JSONArray().put(new JSONObject().put("role", "system").put("content", sys));
        for (Ai.Msg m : hist) msgs.put(new JSONObject().put("role", m.role.equals("assistant") ? "assistant" : "user").put("content", m.text == null ? "" : m.text));
        msgs.put(new JSONObject().put("role", "user").put("content", new JSONArray().put(new JSONObject().put("type", "text").put("text", ask))
            .put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject().put("url", "data:image/jpeg;base64," + img)))));
        JSONObject body = new JSONObject().put("model", "meta-llama/llama-4-scout-17b-16e-instruct").put("messages", msgs).put("temperature", 0.9).put("max_completion_tokens", 1200);
        Map<String, String> h = new HashMap<>(); h.put("Authorization", "Bearer " + key); int[] st = {0};
        String r = Ai.http(Ai.GROQ + "/chat/completions", "POST", h, body.toString(), 45000, st);
        if (st[0] >= 400) throw new Ai.ProvErr("groq", st[0], "");
        String t = new JSONObject(r).getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content", "");
        return t.trim().isEmpty() ? null : t;
    }
}
