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

    /** v1.7.4: guarda la imagen una sola vez, ~768 px lado largo, JPEG 70, en filesDir/img (la misma sirve de miniatura). Llamar en hilo de fondo. */
    static String save(Context c, android.net.Uri u) {
        try {
            byte[] data;
            try (java.io.InputStream in = c.getContentResolver().openInputStream(u)) { ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] buf = new byte[16384]; int n; while ((n = in.read(buf)) > 0) bo.write(buf, 0, n); data = bo.toByteArray(); }
            android.graphics.BitmapFactory.Options bo2 = new android.graphics.BitmapFactory.Options(); bo2.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length, bo2);
            int mx0 = Math.max(bo2.outWidth, bo2.outHeight), ss = 1;
            while (mx0 / (ss * 2) >= 768) ss *= 2;
            android.graphics.BitmapFactory.Options op = new android.graphics.BitmapFactory.Options(); op.inSampleSize = ss;
            Bitmap b = android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length, op); if (b == null) return null;
            try {   // respeta la orientación EXIF
                int ori = new android.media.ExifInterface(new java.io.ByteArrayInputStream(data)).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1);
                int deg = ori == 6 ? 90 : ori == 3 ? 180 : ori == 8 ? 270 : 0;
                if (deg != 0) { android.graphics.Matrix mt = new android.graphics.Matrix(); mt.postRotate(deg); b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), mt, true); }
            } catch (Throwable ignored) { }
            int mx = Math.max(b.getWidth(), b.getHeight());
            if (mx > 768) { float k = 768f / mx; b = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true); }
            String key = "u" + System.currentTimeMillis();
            try (FileOutputStream o = new FileOutputStream(Img.file(c, key))) { b.compress(Bitmap.CompressFormat.JPEG, 70, o); }
            return key;
        } catch (Throwable e) { return null; }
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
            + " Después de la NOTA, en un renglón aparte, escribe exactamente MENOR: SI o MENOR: NO. MENOR: SI solo si en la imagen sale claramente una niña, un niño o un adolescente evidente. Una persona adulta joven, una cara aniñada, maquillaje, estatura baja o un estilo kawaii o alternativo cuentan como MENOR: NO. Si hay duda, responde MENOR: NO, salvo que haya señales claras de niñez (uniforme escolar infantil, cuerpo de niño o niña, juguetes infantiles). Si no sale ninguna persona, responde MENOR: NO. Si es SI, no hagas ningún comentario sexual ni coqueto.";
        final String fsys = sys; final List<Ai.Msg> fh = history;
        final String fask = ask, fimg = img;
        String raw = VisionRace.run(c, withThink -> {   // 1.7.4: Gemini y Groq en paralelo
            JSONArray contents = gemHistory(fh);
            contents.put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", fask))
                .put(new JSONObject().put("inlineData", new JSONObject().put("mimeType", "image/jpeg").put("data", fimg)))));
            JSONObject body = new JSONObject().put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", fsys))))
                .put("contents", contents).put("generationConfig", new JSONObject().put("temperature", 0.9).put("maxOutputTokens", 1200));
            VisionRace.think(body, withThink);
            return body.toString();
        }, qb(sys, history, ask, img));
        if (raw == null) { out.fail = true; return out; }
        raw = Ai.clean(raw);
        String note = "";
        java.util.regex.Matcher nm = java.util.regex.Pattern.compile("(?im)^\\s*NOTA\\s*:\\s*(.+)$").matcher(raw);
        if (nm.find()) { note = nm.group(1).trim(); raw = (raw.substring(0, nm.start()) + raw.substring(nm.end())).trim(); }
        // 1.7.5: solo cuenta el campo estructurado MENOR: SI
        java.util.regex.Matcher mf = LookVision.MENOR_FIELD.matcher(raw);
        boolean minor = false;
        while (mf.find()) minor = mf.group(1).equalsIgnoreCase("SI") || mf.group(1).equalsIgnoreCase("SÍ");
        raw = LookVision.MENOR_FIELD.matcher(raw).replaceAll("").trim();
        out.minor = minor;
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
    static String groqBody(String sys, List<Ai.Msg> hist, String ask, String img) throws Exception {
        JSONArray msgs = new JSONArray().put(new JSONObject().put("role", "system").put("content", sys));
        for (Ai.Msg m : hist) msgs.put(new JSONObject().put("role", m.role.equals("assistant") ? "assistant" : "user").put("content", m.text == null ? "" : m.text));
        msgs.put(new JSONObject().put("role", "user").put("content", new JSONArray().put(new JSONObject().put("type", "text").put("text", ask))
            .put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject().put("url", "data:image/jpeg;base64," + img)))));
        return new JSONObject().put("model", "meta-llama/llama-4-scout-17b-16e-instruct").put("messages", msgs).put("temperature", 0.9).put("max_completion_tokens", 1200).toString();
    }
    static String qb(String sys, List<Ai.Msg> hist, String ask, String img) {
        try { return groqBody(sys, hist, ask, img); } catch (Exception e) { return null; }
    }

}
