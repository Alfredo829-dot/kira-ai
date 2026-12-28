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
    static final int W = 768, H = 1152, TIMEOUT = 60_000;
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
    static String userUrl(Prefs p) { String u = p.str("img_url", "").trim(); return u.isEmpty() ? Cfg.IMG_URL : u; }
    static String userToken(Prefs p) { String k = p.secret("img_token"); return k.isEmpty() ? Cfg.IMG_TOKEN : k; }

    static File file(Context c, String key) { File d = new File(c.getFilesDir(), "img"); d.mkdirs(); return new File(d, key + ".jpg"); }

    /** Baja la imagen a disco según el motor elegido, con respaldo entre motores. Devuelve el archivo o null. */
    static File fetch(Context c, String prompt, long seed, String key) {
        Prefs p = new Prefs(c); File f = file(c, key);
        if (f.exists()) return f;
        String engine = p.str("photo_engine", "link");
        try {
            if (engine.equals("sdxl")) {           // SDXL: en el cel no cabe (ver Ajustes); corre el mismo SDXL vía Hugging Face
                if (hf(p, prompt, seed, f, HF_SDXL)) return f;
                if (hf(p, prompt, seed, f, p.str("hf_model", HF_FLUX))) return f;
            } else if (engine.equals("hf")) {
                if (hf(p, prompt, seed, f, p.str("hf_model", HF_FLUX))) return f;
            }
            String enc = URLEncoder.encode(prompt, "UTF-8").replace("+", "%20");
            String mine = userUrl(p);
            if (!mine.isEmpty()) {
                String u = mine + (mine.contains("?") ? "&" : "?") + "prompt=" + enc + "&w=" + W + "&h=" + H + "&seed=" + seed;
                if (get(u, userToken(p), f)) return f;
            }
            if (!engine.equals("hf") && !engine.equals("sdxl") && hf(p, prompt, seed, f, p.str("hf_model", HF_FLUX))) return f;
        } catch (Exception e) { android.util.Log.w("KiraImg", "falló: " + e.getClass().getSimpleName()); }
        f.delete(); return null;
    }
    /** Hugging Face Inference API (capa gratuita): POST al router con la llave hf_ del usuario, cifrada en el cel. */
    private static boolean hf(Prefs p, String prompt, long seed, File out, String model) {
        String token = p.secret("hf_token"); if (token.isEmpty() || model == null || model.trim().isEmpty()) return false;
        for (int intento = 0; intento < 3; intento++) {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL("https://router.huggingface.co/hf-inference/models/" + model.trim()).openConnection();
                c.setRequestMethod("POST"); c.setConnectTimeout(15_000); c.setReadTimeout(120_000); c.setDoOutput(true);
                c.setRequestProperty("Authorization", "Bearer " + token);
                c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("Accept", "image/*");
                String body = "{\"inputs\":" + org.json.JSONObject.quote(prompt) + ",\"parameters\":{\"width\":" + W + ",\"height\":" + H + ",\"seed\":" + seed + ",\"negative_prompt\":\"deformed, blurry, low quality, extra fingers, distorted face\"}}";
                try (java.io.OutputStream os = c.getOutputStream()) { os.write(body.getBytes("UTF-8")); }
                int code = c.getResponseCode(); String ct = c.getContentType() == null ? "" : c.getContentType().toLowerCase(Locale.ROOT);
                android.util.Log.i("KiraImg", "huggingface " + model + " " + code + " " + ct);
                if (code == 503) { Thread.sleep(8_000); continue; }   // modelo cargando en la capa gratuita
                if (code != 200 || !ct.startsWith("image/")) return false;
                File tmp = new File(out.getPath() + ".part");
                try (InputStream is = c.getInputStream(); FileOutputStream fo = new FileOutputStream(tmp)) { byte[] b = new byte[16384]; int n; while ((n = is.read(b)) > 0) fo.write(b, 0, n); }
                BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(tmp.getPath(), o);
                if (o.outWidth <= 0) { tmp.delete(); return false; }
                return tmp.renameTo(out);
            } catch (Exception e) { android.util.Log.w("KiraImg", "hf: " + e.getClass().getSimpleName()); return false; }
            finally { if (c != null) c.disconnect(); }
        }
        return false;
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
