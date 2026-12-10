package com.kiraai.app;

import android.content.Context;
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

/** Fotos/imágenes por chat: primero el enlace de Alfredo (si hay), si falla Pollinations gratis. */
final class Img {
    static final int W = 768, H = 1152, TIMEOUT = 60_000;
    static final String LOOK = "photorealistic photo of Kira, a 23-year-old adult woman (clearly adult), long black hair with purple streaks, straight bangs, high ponytail, purple eyes, light skin, black choker, black strappy harness bikini top with rings, black shorts with white side stripes, black fingerless gloves, dragon tattoos on arms and body";
    static final int CI = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    /** "mándame foto de…", "hazme una imagen de…", "dibújame…", "una selfie", "foto tuya"… → lo que pide (o "" si es foto de ella sin detalle). */
    static final Pattern ASK = Pattern.compile("(?:^|\\s)(?:m[aá]nda(?:me|le)?|p[aá]sa(?:me)?|env[ií]a(?:me)?|ens[eé][ñn]a(?:me)?|qui[eé]ro|hazme|h[aá]z(?:me)?|t[oó]ma(?:te)?|s[aá]ca(?:te)?|gener[aá](?:me)?|crea(?:me)?|dib[uú]ja(?:me|le)?)\\s+(?:una?\\s+|otra\\s+|tu\\s+)?(?:foto(?:grafía|grafia|s)?|imagen|selfie|dibujo|pic)\\b\\s*(?:de\\s+|del\\s+|con\\s+|tuya\\s*|en\\s+)?(.{0,200})$", CI);
    static final Pattern DRAW2 = Pattern.compile("^\\s*(?:kira[,:]?\\s*)?dib[uú]ja(?:me|le)?\\s+(.{2,200})$", CI);
    static final Pattern HER = Pattern.compile("(tuya|tuyas|de ti|selfie|\\bt[uú]\\b|kira|como andas|c[oó]mo est[aá]s vestida|tu outfit|tu ropa|tus tatuajes|tu cara|tu cuerpo|cómo te ves|como te ves)", CI);
    static final Pattern NUDE = Pattern.compile("\\b(desnud\\w*|encuerad\\w*|sin ropa|porno|nudes?|pack|xxx|tetas|chichis|nalgas|pez[oó]n\\w*|vagina|pene|sexo|cogiendo)\\b", CI);

    /** null si no pide foto; si sí, {prompt en inglés/español para el modelo, "ella"|"otra"}. */
    static String[] request(String t) {
        if (t == null) return null;
        Matcher m = ASK.matcher(t); String what;
        if (m.find()) what = m.group(1); else { m = DRAW2.matcher(t); if (!m.find()) return null; what = m.group(1); }
        what = what == null ? "" : what.replaceAll("[?!.¿¡]+$", "").trim();
        boolean her = what.isEmpty() || HER.matcher(t).find();
        return new String[]{what, her ? "ella" : "otra"};
    }
    static boolean blocked(String t) { return NUDE.matcher(t).find() || Ai.SEXY.matcher(t).find() || Ai.minorSignal(t) || Ai.guard(t, false) != null; }

    static String prompt(String what, boolean her) {
        if (her) return LOOK + (what.isEmpty() ? ", casual selfie in her dim purple neon bedroom, looking at camera, playful smile" : ", " + what) + ", realistic smartphone photo, natural light, high detail, safe for work";
        return what + ", high quality, detailed";
    }

    static String userUrl(Prefs p) { String u = p.str("img_url", "").trim(); return u.isEmpty() ? Cfg.IMG_URL : u; }
    static String userToken(Prefs p) { String k = p.secret("img_token"); return k.isEmpty() ? Cfg.IMG_TOKEN : k; }

    static File file(Context c, String key) { File d = new File(c.getFilesDir(), "img"); d.mkdirs(); return new File(d, key + ".jpg"); }

    /** Baja la imagen a disco. Devuelve el archivo o null. */
    static File fetch(Context c, String prompt, long seed, String key) {
        Prefs p = new Prefs(c); File f = file(c, key);
        if (f.exists()) return f;
        try {
            String enc = URLEncoder.encode(prompt, "UTF-8").replace("+", "%20");
            String mine = userUrl(p);
            if (!mine.isEmpty()) {
                String u = mine + (mine.contains("?") ? "&" : "?") + "prompt=" + enc + "&w=" + W + "&h=" + H + "&seed=" + seed;
                if (get(u, userToken(p), f)) return f;
            }
            String pol = "https://image.pollinations.ai/prompt/" + enc + "?width=" + W + "&height=" + H + "&nologo=true&seed=" + seed;
            for (int i = 0; i < 3; i++) { if (get(pol, null, f)) return f; Thread.sleep(11_000); }
        } catch (Exception e) { android.util.Log.w("KiraImg", "falló: " + e.getClass().getSimpleName()); }
        f.delete(); return null;
    }
    private static boolean get(String url, String token, File out) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection(); c.setConnectTimeout(15_000); c.setReadTimeout(TIMEOUT);
            c.setRequestProperty("User-Agent", "KiraAI/1.5 (Android)"); c.setRequestProperty("Accept", "image/*");
            if (token != null && !token.isEmpty()) c.setRequestProperty("X-App-Token", token);
            int code = c.getResponseCode(); String ct = c.getContentType() == null ? "" : c.getContentType().toLowerCase(Locale.ROOT);
            android.util.Log.i("KiraImg", (token == null ? "pollinations " : "enlace propio ") + code + " " + ct);
            if (code != 200 || !ct.startsWith("image/")) return false;
            File tmp = new File(out.getPath() + ".part");
            try (InputStream is = c.getInputStream(); FileOutputStream fo = new FileOutputStream(tmp)) { byte[] b = new byte[16384]; int n; while ((n = is.read(b)) > 0) fo.write(b, 0, n); }
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(tmp.getPath(), o);
            if (o.outWidth <= 0) { tmp.delete(); return false; }
            return tmp.renameTo(out);
        } catch (Exception e) { return false; } finally { if (c != null) c.disconnect(); }
    }
    static Bitmap load(File f, int maxSide) {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
        int s = 1; while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options(); o2.inSampleSize = s; return BitmapFactory.decodeFile(f.getPath(), o2);
    }
}
