package com.kiraai.app;

import android.content.Context;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fotos/imágenes por chat: enlace propio, app de Gemini, Hugging Face (capa gratuita) o SDXL. Chat sigue solo Gemini/Groq. */
final class Img {
    static final int W = 768, H = 1024, TIMEOUT = 60_000;
    static final String LOOK = "photorealistic photo of Kira, a 23-year-old adult woman (clearly adult), long straight reddish-brown hair with bangs, brown eyes, nose ring, thin gold necklace, light skin, black strapless crop top, black distressed denim shorts, casual sexy style";
    static final int CI = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    /** "mándame foto de…", "hazme una imagen de…", "dibújame…", "una selfie", "foto tuya"… → lo que pide (o "" si es foto de ella sin detalle). */
    static final Pattern ASK = Pattern.compile("(?:^|\\s)(?:m[aá]nda(?:me|le)?|p[aá]sa(?:me)?|env[ií]a(?:me)?|ens[eé][ñn]a(?:me)?|qui[eé]ro|hazme|h[aá]z(?:me)?|t[oó]ma(?:te)?|s[aá]ca(?:te)?|gener[aá](?:me)?|crea(?:me)?|dib[uú]ja(?:me|le)?)\\s+(?:una?\\s+|otra\\s+|tu\\s+)?(?:foto(?:grafía|grafia|s)?|imagen|selfie|dibujo|pic)\\b\\s*(?:de\\s+|del\\s+|con\\s+|tuya\\s*|en\\s+)?(.{0,200})$", CI);
    static final Pattern DRAW2 = Pattern.compile("^\\s*(?:kira[,:]?\\s*)?dib[uú]ja(?:me|le)?\\s+(.{2,200})$", CI);
    static final Pattern HER = Pattern.compile("(tuya|tuyas|de ti|selfie|\\bt[uú]\\b|kira|como andas|c[oó]mo est[aá]s vestida|tu outfit|tu ropa|tus tatuajes|tu cara|tu cuerpo|cómo te ves|como te ves)", CI);
    static final Pattern NUDE = Pattern.compile("\\b(desnud\\w*|encuerad\\w*|sin ropa|porno|nudes?|pack|xxx|tetas|chichis|nalgas|pez[oó]n\\w*|vagina|pene|sexo|cogiendo)\\b", CI);

    /** null si no pide foto; si sí, {prompt en inglés/español para el modelo, "ella"|"otra"}. */
    static final String VERB = "(?:m[aá]nd[ae]\\w*|p[aá]s[ae]\\w*|reg[aá]l[ae]\\w*|ens[eé][ñn][ae]\\w*|env[ií][ae]\\w*|qui[eé]ro|quisiera|haz(?:me)?|h[aá]zmelo|hazmelo|t[oó]ma(?:te)?|s[aá]ca(?:te)?|gener[ae]\\w*|crea(?:me)?|dib[uú]j[ae]\\w*|mu[eé]stra(?:me)?|av[ií][ée]nta(?:me)?|d[eé]jame\\s+ver)";
    static final String NOUN = "(?:fot(?:it)?[oa]\\w*|fotograf[ií]a\\w*|imagen(?:es)?|selfies?|pics?|dibujos?|retratos?)(?!\\s+de\\s+(?:perfil|portada))";
    static final Pattern VERB_NOUN = Pattern.compile("\\b" + VERB + "\\s+(?:[a-záéíóúñ]+\\s+){0,3}?" + NOUN + "\\b(.*)$", CI);
    static final Pattern NOUN_HER = Pattern.compile("\\b" + NOUN + "\\s+(?:tuya|tuyas|de\\s+ti|de\\s+tu\\s+\\w+|donde\\s+\\w+)\\b(.*)$", CI);
    static final Pattern SEE_LOOSE = Pattern.compile("\\b(?:mu[eé]stra\\w*|ens[eé][ñn]a\\w*|deja\\w*\\s+ver|d[eé]jame\\s+ver|ver|verte|veo|veas|visual)\\b.{0,40}\\b(?:c[oó]mo\\s+(?:andas|est[aá]s|te\\s+ves|luces)|tu\\s+(?:cara|carita|outfit|look|cuerpo|ropa))\\b|\\b(?:mu[eé]stra\\w*|ens[eé][ñn]a\\w*)\\s+(?:a\\s+)?ti\\b|\\balgo\\s+visual\\b", CI);
    static final Pattern SEE_HER = Pattern.compile("\\b(?:qui[eé]ro|quisiera|d[eé]jame|puedo|d[eé]jame)\\s+verte\\b(?!\\s+(?!porfa|ya|ahora|wey|hoy|por|en\\b)[a-záéíóúñ]+)|\\bc[oó]mo\\s+(?:te\\s+ves|est[aá]s\\s+vestida|andas\\s+vestida|te\\s+ves\\s+hoy)\\b|\\b(?:qui[eé]ro|d[eé]jame)\\s+ver\\s+(?:tu\\s+(?:cara|outfit|look|ropa)|c[oó]mo\\s+(?:te\\s+ves|est[aá]s\\s+vestida|andas))\\b|\\bens[eé][ñn][ae]\\w*\\s+(?:c[oó]mo\\s+te\\s+ves|tu\\s+(?:cara|outfit|look))\\b|\\bselfie\\b", CI);

    /** null si no pide foto; si sí, {detalle de lo que pide (o ""), "ella"|"otra"}. Detección amplia en jerga MX, con o sin acentos. */
    /** Comentarios sobre fotos ya mandadas o plática normal: nunca son pedido. */
    static final Pattern NOT_REQ = Pattern.compile("\\b(?:ya\\s+)?(?:vi|viste|vimos|vio)\\s+(?:tu|la|esa|una|tus)\\s+" + NOUN + "|\\bme\\s+gust[oóa][a-záéíóúüñ\\w]*\\s+(?:mucho\\s+)?(?:tu|la|esa)\\s+" + NOUN + "|\\b(?:qu[eé]|muy)\\s+(?:bonit|lind|chul|padre|chida|hermosa)[a-záéíóúüñ\\w]*\\s+(?:tu|la|esa)?\\s*" + NOUN + "|\\b" + NOUN + "\\s+(?:tan|muy)\\s+[a-záéíóúüñ\\w]+|\\bc[oó]mo\\s+te\\s+ves\\s+de\\s+[a-záéíóúüñ\\w]+", CI);
    static final Pattern DRAW_FIG = Pattern.compile("(?i)^\\s*(?:una?\\s+)?(?:sonrisa|sonrisota|escenario|plan|idea|futuro)\\b");

    static String[] request(String t) {
        if (t == null) return null;
        t = t.trim();
        if (NOT_REQ.matcher(t).find()) return null;
        Matcher m = VERB_NOUN.matcher(t); String what = null;
        if (m.find()) what = m.group(1);
        else if ((m = NOUN_HER.matcher(t)).find()) what = m.group(1);
        else if (SEE_HER.matcher(t).find() || SEE_LOOSE.matcher(t).find()) what = "";
        else if ((m = DRAW2.matcher(t)).find() && !DRAW_FIG.matcher(m.group(1)).find()) what = m.group(1);
        if (what == null) return null;
        what = what.replaceAll("^\\s*(?:de\\s+|del\\s+|con\\s+|en\\s+|donde\\s+)?", "").replaceAll("[?!.¿¡]+$", "").trim();
        what = what.replaceAll("(?i)\\s*\\b(porfa|porfavor|por favor|plis|please|wey|güey|bb|amor)\\b\\s*$", "").trim();
        boolean her = what.isEmpty() || HER.matcher(t).find() || SEE_HER.matcher(t).find();
        what = what.replaceAll("(?i)^(?:tuya|tuyas|de ti|t[uú])\\b\\s*", "").trim();
        if (her && what.toLowerCase().startsWith("como ")) what = "";
        if (!her && what.isEmpty() && Pattern.compile("\\b(?:de\\s+)?(?:ti|kira)\\b", CI).matcher(t).find()) her = true;
        return new String[]{what, her ? "ella" : "otra"};
    }
    /** Versión floja para la 2a capa (cuando el modelo contesta "imagínate…"): ¿él quería VER algo? */
    static boolean wantsSee(String t) {
        if (t == null) return false;
        if (request(t) != null) return true;
        return SEE_LOOSE.matcher(t).find();
    }
    static boolean blocked(String t) { return NUDE.matcher(t).find() || Ai.SEXY.matcher(t).find() || Ai.minorSignal(t) || Ai.guard(t, false) != null; }

    static String prompt(Context c, String what, boolean her) {
        String d = LookVision.desc(c);
        if (her && !d.isEmpty() && Look.hasAvatar(c))   // 1.7.3: fotos generadas con el look nuevo
            return "photorealistic photo of Kira, a 23-year-old adult (clearly adult). Current look: " + d + (what.isEmpty() ? ", casual selfie looking at camera, playful smile" : ", " + what) + ", realistic smartphone photo, natural light, high detail, safe for work";
        return prompt(what, her);
    }
    static String prompt(String what, boolean her) {
        if (her) return LOOK + (what.isEmpty() ? ", casual selfie in her dim purple neon bedroom, looking at camera, playful smile" : ", " + what) + ", realistic smartphone photo, natural light, high detail, safe for work";
        return what + ", high quality, detailed";
    }

    static final String HF_FLUX = "black-forest-labs/FLUX.1-schnell";
    static final String HF_SDXL = "stabilityai/stable-diffusion-xl-base-1.0";
    static final String HF_SD3 = "stabilityai/stable-diffusion-3-medium-diffusers";
    private static volatile String lastError = "";
    static String lastError() { return lastError; }
    static String userUrl(Prefs p) { String u = p.str("img_url", "").trim(); return u.isEmpty() ? Cfg.IMG_URL : u; }
    static String userToken(Prefs p) { String k = p.secret("img_token"); return k.isEmpty() ? Cfg.IMG_TOKEN : k; }

    static File file(Context c, String key) { File d = new File(c.getFilesDir(), "img"); d.mkdirs(); return new File(d, key + ".jpg"); }

    /** Baja la imagen a disco según el motor elegido, con respaldo entre motores. Devuelve el archivo o null (motivo en lastError). */
    static File fetch(Context c, String prompt, long seed, String key) {
        Prefs p = new Prefs(c); File f = file(c, key);
        if (f.exists()) return f;
        lastError = "";
        String engine = p.str("photo_engine", "link");
        try {
            if (engine.equals("sdxl")) {           // SDXL vía Hugging Face (proveedor fal-ai), con respaldo FLUX y SD3
                if (hfChain(p, prompt, seed, f, W, H, true)) return f;
            } else if (engine.equals("hf")) {
                if (hfChain(p, prompt, seed, f, W, H, false)) return f;
            }
            String enc = URLEncoder.encode(prompt, "UTF-8").replace("+", "%20");
            String mine = userUrl(p);
            if (!mine.isEmpty()) {
                String u = mine + (mine.contains("?") ? "&" : "?") + "prompt=" + enc + "&w=" + W + "&h=" + H + "&seed=" + seed;
                if (get(u, userToken(p), f)) return f;
                if (lastError.isEmpty()) lastError = "tu enlace de imágenes no respondió con una imagen";
            }
            if (!engine.equals("hf") && !engine.equals("sdxl") && hfChain(p, prompt, seed, f, W, H, false)) return f;
        } catch (Exception e) { android.util.Log.w("KiraImg", "falló: " + e.getClass().getSimpleName()); if (lastError.isEmpty()) lastError = "error inesperado: " + e.getClass().getSimpleName(); }
        if (lastError.isEmpty()) lastError = "ningún motor de imágenes respondió (revisa Ajustes → 📸 Fotos por chat)";
        f.delete(); return null;
    }

    /** Prueba de imágenes HF para Ajustes: genera una imagen chica y dice exactamente qué pasó. */
    static String testHf(Context c) {
        Prefs p = new Prefs(c);
        String token = p.secret("hf_token");
        if (token.isEmpty()) return "❌ No hay token de Hugging Face guardado. Pega tu token hf_… arriba y vuelve a probar.";
        if (!token.startsWith("hf_")) return "❌ Lo guardado no parece un token de Hugging Face (debe empezar con hf_). Claves tipo AWS no sirven para esto: crea un token en huggingface.co → Settings → Access Tokens, con permiso «Make calls to Inference Providers».";
        File out = new File(c.getCacheDir(), "hf-test.jpg"); out.delete();
        long t0 = System.currentTimeMillis();
        boolean ok = hfChain(p, "a cute purple robot cat, digital art, vibrant colors", 42, out, 512, 512, false);
        long secs = (System.currentTimeMillis() - t0) / 1000;
        if (!ok) return "❌ Hugging Face no generó la imagen de prueba.\nMotivo: " + lastError;
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(out.getPath(), o);
        return "✅ ¡Sirve! Imagen de prueba generada en " + secs + " s (" + o.outWidth + "×" + o.outHeight + ", " + (out.length() / 1024) + " KB).\n" + lastError;
    }

    // ---------- Hugging Face Inference Providers (2.6.1) ----------
    // OJO (verificado 2027-01-01 contra la API de modelos de HF): la ruta hf-inference ya NO sirve
    // FLUX.1-schnell ni SDXL (solo stabilityai/stable-diffusion-3-medium-diffusers). FLUX y SDXL van
    // por el proveedor fal-ai vía el mismo router y el mismo token hf_. Por eso la cadena de respaldo:
    // fal-ai FLUX.1-schnell -> hf-inference SD3-medium -> fal-ai SDXL (o SDXL primero si engine=sdxl).
    private static boolean hfChain(Prefs p, String prompt, long seed, File out, int w, int h, boolean sdxlFirst) {
        String token = p.secret("hf_token");
        if (token.isEmpty()) { lastError = "falta tu token de Hugging Face (Ajustes → 📸 Fotos por chat)"; return false; }
        if (!token.startsWith("hf_")) { lastError = "tu token guardado no empieza con hf_: no es un token de Hugging Face válido para imágenes"; return false; }
        String custom = p.str("hf_model", "").trim();
        java.util.List<String[]> tries = new java.util.ArrayList<>();   // {proveedor, modelo, etiqueta}
        if (sdxlFirst) tries.add(new String[]{"fal", "fal-ai/fast-sdxl", "SDXL (fal-ai)"});
        if (!custom.isEmpty() && !custom.equals(HF_FLUX) && !custom.equals(HF_SDXL) && !custom.equals(HF_SD3))
            tries.add(new String[]{"hfi", custom, custom + " (hf-inference)"});
        tries.add(new String[]{"fal", "fal-ai/flux/schnell", "FLUX.1-schnell (fal-ai)"});
        tries.add(new String[]{"hfi", HF_SD3, "SD3-medium (hf-inference)"});
        if (!sdxlFirst) tries.add(new String[]{"fal", "fal-ai/fast-sdxl", "SDXL (fal-ai)"});
        StringBuilder errs = new StringBuilder();
        for (String[] t : tries) {
            String r = t[0].equals("fal") ? hfFal(token, prompt, seed, out, w, h, t[1]) : hfInference(token, prompt, seed, out, w, h, t[1]);
            if (r == null) { lastError = "Modelo que respondió: " + t[2] + (errs.length() > 0 ? "\nAntes falló: " + errs : ""); return true; }
            if (errs.length() > 0) errs.append(" · ");
            errs.append(t[2]).append(": ").append(r);
            if (r.startsWith("401") || r.startsWith("402")) break;   // token/créditos: los demás proveedores darán lo mismo
        }
        lastError = "Hugging Face: " + errs;
        return false;
    }

    /** Ruta hf-inference (SD3-medium y modelos propios): POST router/hf-inference/models/<modelo>, respuesta = bytes de imagen. */
    private static String hfInference(String token, String prompt, long seed, File out, int w, int h, String model) {
        boolean flux = model.toLowerCase(Locale.ROOT).contains("flux");
        for (int intento = 0; intento < 3; intento++) {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL("https://router.huggingface.co/hf-inference/models/" + model).openConnection();
                c.setRequestMethod("POST"); c.setConnectTimeout(15_000); c.setReadTimeout(180_000); c.setDoOutput(true);
                c.setRequestProperty("Authorization", "Bearer " + token);
                c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("Accept", "image/png");
                org.json.JSONObject par = new org.json.JSONObject();
                par.put("width", w); par.put("height", h); par.put("seed", seed);
                if (flux) { par.put("num_inference_steps", 4); }   // FLUX schnell: sin negative_prompt ni guidance
                else { par.put("num_inference_steps", 28); par.put("guidance_scale", 7.0);
                       par.put("negative_prompt", "deformed, blurry, low quality, extra fingers, distorted face"); }
                org.json.JSONObject body = new org.json.JSONObject();
                body.put("inputs", prompt); body.put("parameters", par);
                body.put("options", new org.json.JSONObject().put("wait_for_model", true));
                try (java.io.OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }
                int code = c.getResponseCode(); String ct = c.getContentType() == null ? "" : c.getContentType().toLowerCase(Locale.ROOT);
                android.util.Log.i("KiraImg", "hf-inference " + model + " " + code + " " + ct);
                if (code == 200 && ct.startsWith("image/")) return saveImage(c.getInputStream(), out) ? null : "200 pero la respuesta no era una imagen válida";
                String err = readErr(c);
                if (code == 503 && intento < 2) { Thread.sleep(waitMs(err)); continue; }
                return explain(code, err);
            } catch (Exception e) { return "sin conexión con Hugging Face (" + e.getClass().getSimpleName() + ")"; }
            finally { if (c != null) c.disconnect(); }
        }
        return "503 el modelo siguió cargando";
    }

    /** Proveedor fal-ai vía router de HF: cola asíncrona (submit -> poll status -> response), mismo token hf_. */
    private static String hfFal(String token, String prompt, long seed, File out, int w, int h, String providerId) {
        boolean flux = providerId.contains("flux");
        try {
            org.json.JSONObject body = new org.json.JSONObject();
            body.put("prompt", prompt);
            body.put("image_size", new org.json.JSONObject().put("width", w).put("height", h));
            body.put("num_images", 1); body.put("seed", seed); body.put("output_format", "jpeg");
            if (flux) body.put("num_inference_steps", 4);   // FLUX schnell: sin negative_prompt
            else { body.put("num_inference_steps", 25); body.put("guidance_scale", 7.5);
                   body.put("negative_prompt", "deformed, blurry, low quality, extra fingers, distorted face"); }
            String[] r = httpJson("POST", "https://router.huggingface.co/fal-ai/" + providerId + "?_subdomain=queue", token, body.toString());
            int code = Integer.parseInt(r[0]);
            if (code == 503) { Thread.sleep(waitMs(r[1])); r = httpJson("POST", "https://router.huggingface.co/fal-ai/" + providerId + "?_subdomain=queue", token, body.toString()); code = Integer.parseInt(r[0]); }
            if (code < 200 || code >= 300) return explain(code, r[1]);
            org.json.JSONObject j = new org.json.JSONObject(r[1]);
            String direct = imageUrl(j);
            if (direct != null) return download(direct, out);
            String statusUrl = j.optString("status_url", ""), responseUrl = j.optString("response_url", "");
            if (statusUrl.isEmpty() || responseUrl.isEmpty()) return "respuesta inesperada del proveedor fal-ai: " + snippet(r[1]);
            long deadline = System.currentTimeMillis() + 180_000;
            while (System.currentTimeMillis() < deadline) {
                Thread.sleep(2500);
                String[] st = httpJson("GET", statusUrl, token, null);
                if (!st[0].equals("200")) return explain(Integer.parseInt(st[0]), st[1]);
                String status = new org.json.JSONObject(st[1]).optString("status", "");
                if (status.equals("COMPLETED")) break;
                if (status.equals("FAILED") || status.equals("ERROR")) return "el proveedor fal-ai marcó la generación como fallida";
            }
            String[] resp = httpJson("GET", responseUrl, token, null);
            if (!resp[0].equals("200")) return explain(Integer.parseInt(resp[0]), resp[1]);
            String url = imageUrl(new org.json.JSONObject(resp[1]));
            if (url == null) return "fal-ai terminó pero no devolvió imagen: " + snippet(resp[1]);
            return download(url, out);
        } catch (Exception e) { return "sin conexión con Hugging Face (" + e.getClass().getSimpleName() + ")"; }
    }

    private static String imageUrl(org.json.JSONObject j) {
        try {
            org.json.JSONArray imgs = j.optJSONArray("images");
            if (imgs != null && imgs.length() > 0) { String u = imgs.getJSONObject(0).optString("url", ""); if (!u.isEmpty()) return u; }
            org.json.JSONObject img = j.optJSONObject("image");
            if (img != null && !img.optString("url", "").isEmpty()) return img.optString("url");
        } catch (Exception ignored) { }
        return null;
    }
    private static String download(String url, File out) {
        if (url.startsWith("data:")) {
            try { int comma = url.indexOf(','); byte[] b = android.util.Base64.decode(url.substring(comma + 1), android.util.Base64.DEFAULT);
                  File tmp = new File(out.getPath() + ".part");
                  try (FileOutputStream fo = new FileOutputStream(tmp)) { fo.write(b); }
                  return validImage(tmp, out) ? null : "la imagen recibida no era válida";
            } catch (Exception e) { return "no se pudo leer la imagen recibida"; }
        }
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection(); c.setConnectTimeout(15_000); c.setReadTimeout(60_000);
            if (c.getResponseCode() != 200) return "no se pudo bajar la imagen generada (" + c.getResponseCode() + ")";
            return saveImage(c.getInputStream(), out) ? null : "la imagen bajada no era válida";
        } catch (Exception e) { return "no se pudo bajar la imagen generada (" + e.getClass().getSimpleName() + ")"; }
        finally { if (c != null) c.disconnect(); }
    }
    private static boolean saveImage(InputStream is, File out) throws Exception {
        File tmp = new File(out.getPath() + ".part");
        try (FileOutputStream fo = new FileOutputStream(tmp)) { byte[] b = new byte[16384]; int n; while ((n = is.read(b)) > 0) fo.write(b, 0, n); }
        return validImage(tmp, out);
    }
    private static boolean validImage(File tmp, File out) {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(tmp.getPath(), o);
        if (o.outWidth <= 0) { tmp.delete(); return false; }
        out.delete(); return tmp.renameTo(out);
    }
    private static String[] httpJson(String method, String url, String token, String body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setRequestMethod(method); c.setConnectTimeout(15_000); c.setReadTimeout(60_000);
            c.setRequestProperty("Authorization", "Bearer " + token);
            c.setRequestProperty("Accept", "application/json");
            if (body != null) { c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json");
                try (java.io.OutputStream os = c.getOutputStream()) { os.write(body.getBytes("UTF-8")); } }
            int code = c.getResponseCode();
            InputStream is = code < 400 ? c.getInputStream() : c.getErrorStream();
            String text = is == null ? "" : new String(readAll(is), "UTF-8");
            android.util.Log.i("KiraImg", "fal-ai " + method + " " + code);
            return new String[]{String.valueOf(code), text};
        } finally { c.disconnect(); }
    }
    private static byte[] readAll(InputStream is) throws Exception {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream(); byte[] b = new byte[8192]; int n;
        while ((n = is.read(b)) > 0 && bo.size() < 1_000_000) bo.write(b, 0, n);
        return bo.toByteArray();
    }
    private static String readErr(HttpURLConnection c) {
        try { InputStream is = c.getErrorStream(); if (is == null) is = c.getInputStream();
              return is == null ? "" : new String(readAll(is), "UTF-8"); } catch (Exception e) { return ""; }
    }
    private static long waitMs(String errBody) {
        try { double est = new org.json.JSONObject(errBody).optDouble("estimated_time", 10);
              return Math.max(3000, Math.min(30_000, (long) (est * 1000))); } catch (Exception e) { return 10_000; }
    }
    private static String snippet(String s) {
        if (s == null) return "";
        String t = s.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
        return t.length() > 180 ? t.substring(0, 180) + "…" : t;
    }
    /** Código HTTP de HF -> explicación clara en español (con el mensaje del servidor si vino). */
    private static String explain(int code, String errBody) {
        String detail = "";
        try { org.json.JSONObject j = new org.json.JSONObject(errBody);
              detail = j.optString("error", j.optString("message", j.optString("detail", "")));
              if (detail.isEmpty() && j.optJSONArray("detail") != null) detail = snippet(j.optJSONArray("detail").toString());
        } catch (Exception e) { detail = snippet(errBody); }
        String base;
        switch (code) {
            case 401: base = "401 token inválido o sin permiso de inferencia (crea un token fine-grained con «Make calls to Inference Providers» en huggingface.co → Settings → Access Tokens)"; break;
            case 402: base = "402 sin créditos de Inference Providers en tu cuenta de Hugging Face (la cuota gratis del mes se acabó o hay que recargar)"; break;
            case 403: base = "403 sin acceso a ese modelo (puede ser gated: acepta su licencia en su página de huggingface.co, o tu token no tiene permiso)"; break;
            case 404: base = "404 ese modelo no está disponible con ese proveedor en Inference Providers"; break;
            case 422: base = "422 parámetros rechazados por el modelo"; break;
            case 429: base = "429 límite de peticiones/cuota alcanzado, espera un rato"; break;
            case 503: base = "503 el modelo está cargando o el proveedor está saturado"; break;
            default: base = code + " error de Hugging Face"; break;
        }
        return detail.isEmpty() ? base : base + " — HF dice: " + snippet(detail);
    }
    private static boolean get(String url, String token, File out) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection(); c.setConnectTimeout(15_000); c.setReadTimeout(TIMEOUT);
            c.setRequestProperty("User-Agent", "Cielo/2.2 (Android)"); c.setRequestProperty("Accept", "image/*");
            if (token != null && !token.isEmpty()) c.setRequestProperty("X-App-Token", token);
            int code = c.getResponseCode(); String ct = c.getContentType() == null ? "" : c.getContentType().toLowerCase(Locale.ROOT);
            android.util.Log.i("KiraImg", "enlace propio " + code + " " + ct);
            if (code != 200 || !ct.startsWith("image/")) return false;
            File tmp = new File(out.getPath() + ".part");
            try (InputStream is = c.getInputStream(); FileOutputStream fo = new FileOutputStream(tmp)) { byte[] b = new byte[16384]; int n; while ((n = is.read(b)) > 0) fo.write(b, 0, n); }
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(tmp.getPath(), o);
            if (o.outWidth <= 0) { tmp.delete(); return false; }
            return tmp.renameTo(out);
        } catch (Exception e) { return false; } finally { if (c != null) c.disconnect(); }
    }
    /** Guarda una imagen compartida (Gemini, galería…) como jpg en filesDir/img. Devuelve la llave o null. */
    static String importUri(Context c, Uri u) {
        String key = "g" + System.currentTimeMillis() + (int) (Math.random() * 1000);
        File out = file(c, key), tmp = new File(out.getPath() + ".tmp");
        try (InputStream in = c.getContentResolver().openInputStream(u); FileOutputStream fo = new FileOutputStream(tmp)) {
            if (in == null) return null; byte[] b = new byte[16384]; int n; long tot = 0;
            while ((n = in.read(b)) > 0) { fo.write(b, 0, n); tot += n; if (tot > 40_000_000L) break; }
        } catch (Exception e) { android.util.Log.w("KiraImg", "compartida: no se pudo leer " + e.getClass().getSimpleName()); tmp.delete(); return null; }
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(tmp.getPath(), o);
        if (o.outWidth <= 0) { android.util.Log.w("KiraImg", "compartida: no es imagen (" + tmp.length() + " bytes)"); tmp.delete(); return null; }
        String mime = o.outMimeType == null ? "" : o.outMimeType;
        if (mime.equals("image/png") || mime.equals("image/webp")) {   // recomprimir a jpg (más ligero) y respetar tamaño
            Bitmap bm = load(tmp, 1600);
            try (FileOutputStream fo = new FileOutputStream(out)) { bm.compress(Bitmap.CompressFormat.JPEG, 92, fo); } catch (Exception e) { tmp.delete(); return null; }
            tmp.delete();
        } else if (!tmp.renameTo(out)) return null;
        return key;
    }

    static Bitmap load(File f, int maxSide) {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
        int s = 1; while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options(); o2.inSampleSize = s; return BitmapFactory.decodeFile(f.getPath(), o2);
    }
}
