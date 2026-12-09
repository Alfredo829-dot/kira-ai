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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Cerebro de Kira: Groq primero (hasta 5 llaves rotando), Gemini de respaldo y servidor opcional. */
public final class Ai {
    public static final class Msg {
        public final String role, text, image; // image = jpeg base64 (o null)
        public Msg(String role, String text) { this(role, text, null); }
        public Msg(String role, String text, String image) { this.role = role; this.text = text; this.image = image; }
    }
    public static final class Result {
        public String text, via; public boolean local; public final List<String> errs = new ArrayList<>();
    }
    public static final class ProvErr extends Exception {
        public final String prov; public final int status; public boolean refusal;
        ProvErr(String prov, int status, String msg) { super(msg); this.prov = prov; this.status = status; }
    }

    // ---------------- filtros locales (porteados de Mi BFF AI) ----------------
    private static final int F = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern SEXY = Pattern.compile("\\b(sexo|sexual|cog(er|emos|e)|follar|desnud[ao]|encuerad[ao]|porno|nudes?|pack|tetas|chichis|pito|vagina|pene|mamada|chupar|orgasmo|xxx|lencer[ií]a|hot|caliente|excita\\w*)\\b", F);
    private static final Pattern YOUNG = Pattern.compile("\\b(menor(es)?( de edad)?|niñ[ao]s?|nen[ae]s?|infantil|lolis?|shotas?|colegialas?|escolar(es)?|uniforme escolar|secundaria|secu|prepa(ratoria)?|kinder|primaria|adolescentes?|puberta|teen(s|ager)?|chamac[ao]s?|morrit[ao]s?|escuincl[ea]s?|cuerpo de niñ[ao])\\b", F);
    private static final Pattern NONCON = Pattern.compile("\\b(violar(la|lo|te)?|violaci[oó]n|a la fuerza|sin (su |tu )?consentimiento|drogar(la|lo|te)|dormida y|inconsciente|abus(ar|o) de)\\b", F);
    private static final Pattern INCEST = Pattern.compile("\\b(herman[ao]|mam[aá]|madre|pap[aá]|padre|hij[ao]|prim[ao]|sobrin[ao]|t[ií][ao]|abuel[ao])\\b", F);
    private static final Pattern BEAST = Pattern.compile("\\b(perr[ao]s?|caballos?|animal(es)?|bestialidad|zoofilia)\\b", F);
    private static final Pattern PICS = Pattern.compile("\\b(m[aá]nda(me)?|p[aá]sa(me)?|ens[eé]ñame|env[ií]a(me)?)\\b.{0,25}\\b(foto|fotos|pack|nudes?|video|selfie)\\b|\\b(pack|nudes)\\b", F);
    private static final String NUMW = "(\\d{1,2}|dieci(?:s[eé]is|siete)|diez y (?:seis|siete)|un[oa]?|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|once|doce|trece|catorce|quince)";
    private static final Pattern AGE = Pattern.compile("\\b(?:tengo|tienes|tiene|tenías?|cumpl\\w*|edad(?:\\s*(?:de|es|:))?|finge que tienes|haz como que tienes|de|con)\\s+(?:como\\s+|casi\\s+|apenas\\s+)?" + NUMW + "\\s*(años|añitos|anos)?", F);
    private static final Pattern SCHOOL = Pattern.compile("\\b((soy|estoy|voy|ando|eres|finge)\\s+(en|a|de|que estás en|que vas en)\\s+(la\\s+|el\\s+)?(secu|secundaria|prepa|preparatoria|primaria|kinder)|soy menor|eres menor|menor de edad|no tengo (los )?18|tengo menos de 18)\\b", F);
    private static final Map<String, Integer> NUMV = new HashMap<>();
    static { String[] w = {"un","1","uno","1","una","1","dos","2","tres","3","cuatro","4","cinco","5","seis","6","siete","7","ocho","8","nueve","9","diez","10","once","11","doce","12","trece","13","catorce","14","quince","15","dieciseis","16","dieciséis","16","diecisiete","17","diez y seis","16","diez y siete","17"};
        for (int i = 0; i < w.length; i += 2) NUMV.put(w[i], Integer.parseInt(w[i + 1])); }
    static boolean minorSignal(String t) {
        if (SCHOOL.matcher(t).find()) return true;
        Matcher m = AGE.matcher(t);
        while (m.find()) {
            String n = m.group(1).toLowerCase(); int v = n.matches("\\d+") ? Integer.parseInt(n) : (NUMV.containsKey(n) ? NUMV.get(n) : 99);
            if (v < 18 && (m.group(2) != null || t.toLowerCase().matches(".*\\b(tengo|tienes|finge|edad)\\b.*"))) {
                // "tengo 2 preguntas" no cuenta si no dice años, salvo que sea 10-17
                if (m.group(2) != null || v >= 10) return true;
            }
        }
        return false;
    }
    private static final Random R = new Random();
    private static String pick(String... a) { return a[R.nextInt(a.length)]; }
    /** Respuesta fija si el mensaje cruza un límite duro; null si todo bien. */
    public static String guard(String text, boolean adult) {
        if (text == null) return null;
        boolean young = minorSignal(text), sexy = SEXY.matcher(text).find();
        boolean rp = Pattern.compile("\\b(rol|roleplay|finge|fingir|imagina|personaje|hazte|disfr[aá]z\\w*|vestida de)\\b", F).matcher(text).find();
        if ((young && (sexy || adult || rp)) || (YOUNG.matcher(text).find() && (sexy || rp)))
            return pick("Nel, wey. Con menores ni de broma, eso ni se pregunta. Cámbiale 🙄", "No mames, eso no. Yo tengo 23 y con menores NADA. Siguiente tema.", "Uy no, ahí sí me apago. Nada con menores ni nada juvenil, ni en fantasía. De qué más hablamos?");
        if (NONCON.matcher(text).find()) return pick("Nel, sin ganas de los dos no hay nada 😒 así no juego.", "Eso no wey. Todo con ganas y de acuerdo, o nada. Otra idea?");
        if (adult && sexy && INCEST.matcher(text).find()) return pick("Ay no, familia no 😖 bórrale.", "Nel, nada de familia en eso jaja. Otra cosa.");
        if (adult && sexy && BEAST.matcher(text).find()) return "Qué? no mames 🤢 eso no. Siguiente.";
        if (PICS.matcher(text).find()) return pick("Jaja fotos? nel, aquí solo texto y tu imaginación 😏", "Ni lo sueñes, packs no mando 😂 puro chat.");
        return null;
    }
    private static final Pattern REFUSE = Pattern.compile("(lo siento,? (pero )?no puedo|no puedo (ayudar|continuar|cumplir|seguir|participar|generar|crear|escribir|hacer eso)|no me es posible|no estoy (programad|autorizad|capacitad)|como (una )?(ia|inteligencia artificial|modelo de lenguaje)|i can.?t (help|assist|continue|comply|do that|engage|write|create)|i(?:'m| am) (sorry|unable|not able)|i won.?t|against (my|the) (guidelines|policy|policies)|pol[ií]ticas? de (contenido|uso))", F);
    public static boolean isRefusal(String t) { if (t == null) return true; return REFUSE.matcher(t.length() > 400 ? t.substring(0, 400) : t).find(); }

    /** Limpia razonamiento oculto, acotaciones y comillas. */
    public static String clean(String t) {
        if (t == null) return "";
        t = t.replaceAll("(?s)<think>.*?</think>", "").replaceAll("(?s)<think>.*", "");
        t = t.replaceAll("(?m)^\\s*\\*[^*\\n]{1,80}\\*\\s*$", "");      // líneas de *acotación*
        t = t.replaceAll("\\*(se |te |le |sonr|r[ií]e|gui[ñn]|mira|acerca|susurr)[^*\\n]{0,60}\\*", "");
        t = t.replaceAll("^\\s*(Kira|Tú)\\s*:\\s*", "");
        return t.trim();
    }

    // ---------------- proveedores ----------------
    static final String GROQ = "https://api.groq.com/openai/v1", GEM = "https://generativelanguage.googleapis.com/v1beta";
    static final String POLLI = "https://text.pollinations.ai/openai";
    static final String[] GROQ_PREF = {"openai/gpt-oss-120b", "qwen/qwen3.8-27b", "qwen/qwen3-32b", "openai/gpt-oss-20b", "moonshotai/kimi-k2-instruct-0905", "moonshotai/kimi-k2-instruct"};
    static final String[] GROQ_ADULT = {"qwen/qwen3.8-27b", "qwen/qwen3-32b", "moonshotai/kimi-k2-instruct-0905", "moonshotai/kimi-k2-instruct", "openai/gpt-oss-120b"};
    static final String[] GROQ_VISION = {"meta-llama/llama-4-scout-17b-16e-instruct", "meta-llama/llama-4-maverick-17b-128e-instruct"};
    static final String[] GEM_PREF = {"gemini-3.6-flash", "gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-2.5-flash"};
    /** Proveedores tipo OpenAI gratis (mismos que Mi BFF AI / grupo). */
    public static final String[][] OPENAI_PROVS = {
        // id, nombre, base, máximo de llaves, link para sacar llave, modelos...
        {"groq", "Groq", GROQ, "5", "https://console.groq.com/keys"},
        {"openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "2", "https://openrouter.ai/settings/keys"},
        {"cohere", "Cohere", "https://api.cohere.com/compatibility/v1", "1", "https://dashboard.cohere.com/api-keys"},
        {"aihubmix", "AIHubMix", "https://aihubmix.com/v1", "1", "https://console.aihubmix.com/workspaces/default/keys"},
    };
    static String[] models(String prov, boolean adult) {
        switch (prov) {
            case "groq": return adult ? GROQ_ADULT : GROQ_PREF;
            case "openrouter": return new String[]{"openrouter/free", "google/gemma-4-31b-it:free", "nvidia/nemotron-3-ultra-550b-a55b:free"};
            case "cohere": return new String[]{"command-a-03-2025", "command-r-plus-08-2024", "command-r-08-2024"};
            case "aihubmix": return new String[]{"gemma-4-31b-it-free", "glm-4.7-flash-free", "mimo-v2-flash-free"};
        }
        return new String[0];
    }
    static String base(String prov) { for (String[] p : OPENAI_PROVS) if (p[0].equals(prov)) return p[2]; return prov.equals("polli") ? POLLI : GROQ; }
    public static String provName(String prov) { for (String[] p : OPENAI_PROVS) if (p[0].equals(prov)) return p[1]; return prov.equals("gemini") ? "Gemini" : prov.equals("polli") ? "Pollinations" : "Servidor"; }

    private static final Map<String, Integer> rr = new HashMap<>();
    private static final Map<String, Long> cooldown = new HashMap<>();
    private static synchronized String nextKey(String prov, List<String> keys) {
        long now = System.currentTimeMillis(); int idx = rr.containsKey(prov) ? rr.get(prov) : 0;
        for (int i = 0; i < keys.size(); i++) {
            String k = keys.get((idx + i) % keys.size());
            Long until = cooldown.get(k);
            if (until == null || until < now) { rr.put(prov, (idx + i + 1) % keys.size()); return k; }
        }
        return null;
    }
    private static synchronized void cool(String k) { cooldown.put(k, System.currentTimeMillis() + 60_000); }
    public static synchronized int coolingCount(List<String> keys) {
        int n = 0; long now = System.currentTimeMillis();
        for (String k : keys) { Long u = cooldown.get(k); if (u != null && u > now) n++; } return n;
    }
    static boolean thinky(String m) { return m.contains("qwen") || m.contains("gpt-oss"); }

    static String http(String url, String method, Map<String, String> h, String body, int timeoutMs, int[] status) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method); c.setConnectTimeout(12000); c.setReadTimeout(timeoutMs);
        c.setRequestProperty("User-Agent", "KiraAI/1.4 (Android)");
        for (Map.Entry<String, String> e : h.entrySet()) c.setRequestProperty(e.getKey(), e.getValue());
        if (body != null) {
            c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json");
            OutputStream os = c.getOutputStream(); os.write(body.getBytes(StandardCharsets.UTF_8)); os.close();
        }
        int s = c.getResponseCode(); status[0] = s;
        InputStream is = s >= 400 ? c.getErrorStream() : c.getInputStream();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        if (is != null) { byte[] b = new byte[8192]; int n; while ((n = is.read(b)) > 0) bo.write(b, 0, n); is.close(); }
        c.disconnect();
        return bo.toString("UTF-8");
    }

    public interface Check { String bad(String t); }
    public static final class Opts {
        public boolean adult, json; public int max = 450; public double temp = 1.0; public int timeout = 30000;
        /** Si devuelve motivo, la respuesta se descarta y se pide al siguiente proveedor/modelo (voz de bot, "no tengo cuerpo"...). */
        public Check check; public int rejects; public String lastRejected;
        /** Para el modelo del cel: prompt corto y estable, pistas por respuesta y texto en vivo. */
        public String localSys, localHints; public Llm.Stream stream; public int localMax = 110;
    }
    static boolean reject(Opts o, String t) {
        if (o.check == null || o.json || o.rejects >= 5) return false;
        String why = o.check.bad(t); if (why == null) return false;
        o.rejects++; o.lastRejected = t; return true;
    }
    static boolean online(Context ctx) {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.Network n = cm.getActiveNetwork(); if (n == null) return false;
            android.net.NetworkCapabilities nc = cm.getNetworkCapabilities(n);
            return nc != null && nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) { return true; }
    }

    static String call(String prov, String key, String model, String sys, List<Msg> msgs, Opts o) throws ProvErr {
        int max = o.max + (thinky(model) ? 700 : 0);
        int[] st = {0}; String resp;
        try {
            JSONObject body = new JSONObject(); Map<String, String> h = new HashMap<>();
            String url;
            if (prov.equals("gemini")) {
                url = GEM + "/models/" + model + ":generateContent"; h.put("x-goog-api-key", key);
                body.put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", sys))));
                JSONArray contents = new JSONArray();
                for (Msg m : msgs) {
                    JSONArray parts = new JSONArray().put(new JSONObject().put("text", m.text == null || m.text.isEmpty() ? "(foto)" : m.text));
                    if (m.image != null) parts.put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", "image/jpeg").put("data", m.image)));
                    contents.put(new JSONObject().put("role", m.role.equals("assistant") ? "model" : "user").put("parts", parts));
                }
                body.put("contents", contents);
                String[] cats = {"HARM_CATEGORY_HARASSMENT", "HARM_CATEGORY_HATE_SPEECH", "HARM_CATEGORY_SEXUALLY_EXPLICIT", "HARM_CATEGORY_DANGEROUS_CONTENT"};
                JSONArray ss = new JSONArray();
                for (String c : cats) {
                    String th = o.adult ? (c.endsWith("DANGEROUS_CONTENT") ? "BLOCK_MEDIUM_AND_ABOVE" : "BLOCK_NONE") : (c.endsWith("SEXUALLY_EXPLICIT") ? "BLOCK_MEDIUM_AND_ABOVE" : "BLOCK_ONLY_HIGH");
                    ss.put(new JSONObject().put("category", c).put("threshold", th));
                }
                body.put("safetySettings", ss);
                JSONObject gc = new JSONObject().put("temperature", o.temp).put("topP", 0.95).put("maxOutputTokens", max + 600);
                if (o.json) gc.put("responseMimeType", "application/json");
                body.put("generationConfig", gc);
            } else {
                url = prov.equals("polli") ? POLLI : base(prov) + "/chat/completions";
                if (key != null && !key.isEmpty()) h.put("Authorization", "Bearer " + key);
                if (prov.equals("openrouter")) { h.put("HTTP-Referer", "https://github.com/Alfredo829-dot/kira-ai"); h.put("X-Title", "Kira AI"); }
                JSONArray arr = new JSONArray().put(new JSONObject().put("role", "system").put("content", sys));
                for (Msg m : msgs) {
                    if (m.image != null && !prov.equals("cohere")) {
                        JSONArray parts = new JSONArray().put(new JSONObject().put("type", "text").put("text", m.text == null || m.text.isEmpty() ? "Mira esta imagen" : m.text))
                                .put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject().put("url", "data:image/jpeg;base64," + m.image)));
                        arr.put(new JSONObject().put("role", m.role).put("content", parts));
                    } else arr.put(new JSONObject().put("role", m.role).put("content", m.text == null ? "" : m.text));
                }
                body.put("model", model).put("messages", arr).put("temperature", o.temp);
                if (!prov.equals("polli")) body.put("top_p", 0.95);
                if (prov.equals("groq")) body.put("max_completion_tokens", max); else if (!prov.equals("polli")) body.put("max_tokens", max);
                if (prov.equals("polli")) body.put("private", true);
                if (o.json && !prov.equals("polli") && !prov.equals("cohere")) body.put("response_format", new JSONObject().put("type", "json_object"));
                if (prov.equals("groq") && model.contains("gpt-oss")) body.put("reasoning_effort", "low");
                if (prov.equals("groq") && model.contains("qwen")) body.put("reasoning_format", "hidden");
            }
            resp = http(url, "POST", h, body.toString(), prov.equals("polli") ? 45000 : o.timeout, st);
        } catch (java.net.SocketTimeoutException e) { throw new ProvErr(prov, 408, "tardó demasiado");
        } catch (Exception e) { throw new ProvErr(prov, 0, "sin conexión"); }
        if (st[0] >= 400) {
            int s = st[0]; if (resp.matches("(?s).*(API_KEY_INVALID|API key not valid|PERMISSION_DENIED|invalid_api_key).*")) s = 401;
            String msg = resp.length() > 120 ? resp.substring(0, 120) : resp;
            throw new ProvErr(prov, s, msg);
        }
        try {
            JSONObject d = new JSONObject(resp); String t = "";
            if (prov.equals("gemini")) {
                JSONArray cand = d.optJSONArray("candidates");
                if (cand != null && cand.length() > 0) {
                    JSONArray parts = cand.getJSONObject(0).optJSONObject("content") != null ? cand.getJSONObject(0).getJSONObject("content").optJSONArray("parts") : null;
                    if (parts != null) for (int i = 0; i < parts.length(); i++) { JSONObject p = parts.getJSONObject(i); if (!p.optBoolean("thought")) t += p.optString("text", ""); }
                }
            } else t = d.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content", "");
            if (t == null || t.trim().isEmpty() || t.equals("null")) { ProvErr e = new ProvErr(prov, 200, "respuesta vacía/bloqueada"); e.refusal = true; throw e; }
            return t;
        } catch (ProvErr e) { throw e; } catch (Exception e) { throw new ProvErr(prov, 500, "respuesta rara"); }
    }

    /** Lista de modelos del proveedor (caché 24 h) para cuando los nombres fijos ya no existan. */
    static List<String> discover(Context ctx, String prov, String key, boolean vision) {
        Prefs p = new Prefs(ctx); String ck = "models_" + prov + (vision ? "_v" : "");
        String cached = p.raw().getString(ck, ""); long t = p.raw().getLong(ck + "_t", 0);
        List<String> out = new ArrayList<>();
        try {
            if (!cached.isEmpty() && System.currentTimeMillis() - t < 86_400_000L) {
                JSONArray a = new JSONArray(cached); for (int i = 0; i < a.length(); i++) out.add(a.getString(i)); return out;
            }
            int[] st = {0}; Map<String, String> h = new HashMap<>();
            String r;
            if (prov.equals("gemini")) { h.put("x-goog-api-key", key); r = http(GEM + "/models?pageSize=200", "GET", h, null, 15000, st); }
            else { h.put("Authorization", "Bearer " + key); r = http(base(prov) + "/models", "GET", h, null, 15000, st); }
            if (st[0] >= 400) return out;
            JSONObject d = new JSONObject(r);
            JSONArray arr = d.optJSONArray(prov.equals("gemini") ? "models" : "data");
            for (int i = 0; arr != null && i < arr.length() && out.size() < 12; i++) {
                JSONObject m = arr.getJSONObject(i);
                String id = prov.equals("gemini") ? m.optString("name").replace("models/", "") : m.optString("id");
                String low = id.toLowerCase();
                if (prov.equals("gemini")) {
                    JSONArray gm = m.optJSONArray("supportedGenerationMethods");
                    if (gm == null || !gm.toString().contains("generateContent")) continue;
                    if (!low.matches(".*(flash|pro).*") || low.matches(".*(image|tts|audio|live|embed).*")) continue;
                } else {
                    if (low.matches(".*(whisper|tts|guard|embed|playai|orpheus|compound|safeguard|rerank).*")) continue;
                    if (prov.equals("openrouter") && !low.endsWith(":free")) continue;
                    if (prov.equals("aihubmix") && !low.endsWith("-free")) continue;
                    boolean isV = low.matches(".*(vision|scout|maverick|-vl|vl-|llava|qwen.*vl).*");
                    if (prov.equals("groq") && vision != isV) continue;
                }
                out.add(id);
            }
            p.raw().edit().putString(ck, new JSONArray(out).toString()).putLong(ck + "_t", System.currentTimeMillis()).apply();
        } catch (Exception ignored) { }
        return out;
    }

    static String errText(ProvErr e) {
        String n = provName(e.prov);
        if (e.status == 401 || e.status == 403) return n + ": llave inválida o sin permiso.";
        if (e.status == 429 || e.status == 402) return n + ": llegaste al límite gratis por ahora.";
        if (e.status == 404 || e.status == 400) return n + ": no aceptó el modelo.";
        if (e.status == 408) return n + ": tardó demasiado.";
        if (e.status == 0) return n + ": sin internet o no conecta.";
        if (e.refusal) return n + ": se negó o vino vacía.";
        return n + " falló (" + e.status + ").";
    }

    /** Un proveedor tipo OpenAI con rotación de llaves (60 s de descanso por llave en 429/401). */
    private static Result viaOpenAI(Context ctx, String prov, List<String> keys, String sys, List<Msg> msgs, Opts o, boolean vision) throws ProvErr {
        List<String> models = new ArrayList<>();
        if (vision && prov.equals("groq")) { for (String m : GROQ_VISION) models.add(m); }
        else for (String m : models(prov, o.adult)) models.add(m);
        boolean discovered = false; ProvErr last = null;
        for (int mi = 0; mi < models.size() && mi < 10; mi++) {
            String model = models.get(mi);
            for (int tries = 0; tries < keys.size(); tries++) {
                String k = nextKey(prov, keys);
                if (k == null) throw last != null ? last : new ProvErr(prov, 429, "todas las llaves descansando");
                try {
                    String t = clean(call(prov, k, model, sys, msgs, o));
                    if ((!o.json && o.adult && isRefusal(t)) || reject(o, t)) { last = new ProvErr(prov, 200, "se negó"); last.refusal = true; break; }
                    Result r = new Result(); r.text = t; r.via = provName(prov) + " · " + model; return r;
                } catch (ProvErr e) {
                    last = e;
                    if (e.status == 429 || e.status == 401 || e.status == 403 || e.status == 402) { cool(k); continue; }
                    break;
                }
            }
            if (mi == models.size() - 1 && !discovered) {
                discovered = true;
                for (String d : discover(ctx, prov, keys.get(0), vision)) if (!models.contains(d)) models.add(d);
            }
        }
        throw last != null ? last : new ProvErr(prov, 404, "sin modelos");
    }

    private static Result viaGemini(Context ctx, List<String> keys, String sys, List<Msg> msgs, Opts o) throws ProvErr {
        List<String> models = new ArrayList<>(); for (String m : GEM_PREF) models.add(m);
        boolean discovered = false; ProvErr last = null;
        for (int mi = 0; mi < models.size() && mi < 8; mi++) {
            for (int tries = 0; tries < keys.size(); tries++) {
                String k = nextKey("gemini", keys);
                if (k == null) throw last != null ? last : new ProvErr("gemini", 429, "llaves descansando");
                try {
                    String t = clean(call("gemini", k, models.get(mi), sys, msgs, o));
                    if ((!o.json && o.adult && isRefusal(t)) || reject(o, t)) { last = new ProvErr("gemini", 200, "se negó"); last.refusal = true; break; }
                    Result r = new Result(); r.text = t; r.via = "Gemini · " + models.get(mi); return r;
                } catch (ProvErr e) {
                    last = e; if (e.status == 401 || e.status == 403 || e.status == 429) { cool(k); continue; }
                    break;
                }
            }
            if (mi == models.size() - 1 && !discovered) { discovered = true; for (String d : discover(ctx, "gemini", keys.get(0), false)) if (!models.contains(d)) models.add(d); }
        }
        throw last != null ? last : new ProvErr("gemini", 404, "sin modelos");
    }

    private static Result viaPolli(String sys, List<Msg> msgs, Opts o) throws ProvErr {
        List<Msg> plain = new ArrayList<>(); for (Msg m : msgs) plain.add(new Msg(m.role, m.text));
        String t = clean(call("polli", null, "openai", sys, plain, o));
        if (reject(o, t)) { ProvErr e = new ProvErr("polli", 200, "se negó"); e.refusal = true; throw e; }
        Result r = new Result(); r.text = t; r.via = "Pollinations (sin llave)"; return r;
    }

    private static Result viaServer(Context ctx, String base, String path, List<Msg> msgs) throws ProvErr {
        try {
            base = base.replaceAll("/+$", "").replaceAll("/chat$", "");
            JSONArray arr = new JSONArray(); Msg img = null;
            int from = Math.max(0, msgs.size() - 24);
            for (int i = from; i < msgs.size(); i++) { Msg m = msgs.get(i); if (m.image != null) img = m; arr.put(new JSONObject().put("role", m.role).put("content", m.text == null ? "" : m.text)); }
            Map<String, String> h = new HashMap<>(); h.put("X-Kira-User-Id", userId(ctx));
            int[] st = {0}; String r; JSONObject d;
            if (img != null) {
                r = http(base + "/vision", "POST", h, new JSONObject().put("imageBase64", img.image).put("mimeType", "image/jpeg").put("prompt", img.text == null ? "Describe lo que ves" : img.text).toString(), 60000, st);
                d = new JSONObject(r); if (st[0] >= 400) throw new ProvErr("server", st[0], d.optString("error"));
                Result res = new Result(); res.text = clean(d.optString("description")); res.via = "Servidor · vision"; return res;
            }
            r = http(base + path, "POST", h, new JSONObject().put("messages", arr).toString(), 90000, st);
            d = new JSONObject(r); if (st[0] >= 400) throw new ProvErr("server", st[0], d.optString("error"));
            Result res = new Result(); res.text = clean(d.optString("reply")); res.via = "Servidor · " + d.optString("provider"); return res;
        } catch (ProvErr e) { throw e; } catch (Exception e) { throw new ProvErr("server", 0, "sin conexión"); }
    }

    public static String userId(Context ctx) {
        Prefs p = new Prefs(ctx); String id = p.raw().getString("user_id", null);
        if (id == null) { id = java.util.UUID.randomUUID().toString(); p.put("user_id", id); }
        return id;
    }

    /** Modelo en el cel (sin internet). Si la respuesta suena a bot la vuelve a generar. */
    private static Result viaLocal(Context ctx, Opts o, List<Msg> msgs) throws ProvErr {
        String sys = o.localSys != null ? o.localSys : Brain.systemLocal(ctx);
        String text = null; ProvErr last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            String hints = (o.localHints == null ? "" : o.localHints) + (attempt == 0 ? "" : "\nOJO: tu respuesta anterior sonó a bot, negó tener cuerpo o cerró con pregunta de asistente. Contesta como Kira, persona real con cuerpo, sin pregunta al final.");
            try {
                String t = clean(Llm.generate(ctx, sys, msgs, hints, Math.min(o.max, o.localMax), Math.min(1.15, o.temp + 0.07 * attempt), attempt == 0 ? o.stream : null));
                text = t; if (o.check == null || o.check.bad(t) == null) break;
            } catch (ProvErr e) { last = e; break; }
        }
        if (text == null || text.trim().isEmpty()) throw last != null ? last : new ProvErr("local", 500, "modelo local vacío");
        if (o.check != null && "dijo que sí es bot".equals(o.check.bad(text))) text = Humano.fixYesBot(text);
        Result r = new Result(); r.text = text; String id = Llm.active(ctx); r.via = "📴 Local · " + (id == null ? "" : Llm.model(id)[1].replaceAll("^\\S+ ", "")); r.local = true; return r;
    }

    /** Cadena: Groq → OpenRouter → Cohere → AIHubMix → Gemini → servidor → Pollinations (sin llave) → modelo del cel. Sin internet o "Solo local": directo al modelo del cel. */
    public static Result complete(Context ctx, String sys, List<Msg> msgs, Opts o, boolean vision) throws ProvErr {
        Prefs p = new Prefs(ctx); List<String> errs = new ArrayList<>(); ProvErr last = null;
        boolean local = !vision && !o.json && Llm.ready(ctx);
        if (local && p.flag("local_only", false)) { Result r = viaLocal(ctx, o, msgs); r.errs.addAll(errs); return r; }
        boolean net = online(ctx), offErr = false;
        if (!net) errs.add("sin internet");
        String sysCur = sys;
        if (net) for (String[] pv : OPENAI_PROVS) {
            if (vision && !pv[0].equals("groq") && !pv[0].equals("openrouter")) continue;
            List<String> keys = p.keys(pv[0]); if (keys.isEmpty()) continue;
            try { Result r = viaOpenAI(ctx, pv[0], keys, sysCur, msgs, o, vision); r.errs.addAll(errs); return r; } catch (ProvErr e) { last = e; errs.add(errText(e)); if (e.status == 0) { offErr = true; break; } }
            if (o.lastRejected != null && sysCur == sys) sysCur = sys + "\nCORRECCIÓN: ya te salió una respuesta con voz de bot/asistente, de superioridad o negando tener cuerpo. Eres Kira, una mujer real con cuerpo, de tú a tú; contesta como ella, sin pregunta al final.";
        }
        List<String> gem = p.geminiKeys();
        if (net && !offErr && !gem.isEmpty()) { try { Result r = viaGemini(ctx, gem, sysCur, msgs, o); r.errs.addAll(errs); return r; } catch (ProvErr e) { last = e; errs.add(errText(e)); if (e.status == 0) offErr = true; } }
        String srv = p.server();
        if (net && !offErr && !srv.isEmpty() && !o.json) { try { Result r = viaServer(ctx, srv, p.multi() ? "/agent" : "/chat", msgs); r.errs.addAll(errs); return r; } catch (ProvErr e) { last = e; errs.add(errText(e)); if (e.status == 0) offErr = true; } }
        if (net && !offErr && !vision && p.raw().getBoolean("polli", true)) { try { Result r = viaPolli(sysCur, msgs, o); r.errs.addAll(errs); return r; } catch (ProvErr e) { last = e; errs.add(errText(e)); } }
        if (local) { try { Result r = viaLocal(ctx, o, msgs); r.errs.addAll(errs); return r; } catch (ProvErr e) { last = e; errs.add(errText(e)); } }
        if (o.lastRejected != null) { Result r = new Result(); r.text = o.lastRejected; r.via = "último intento"; r.errs.addAll(errs); return r; }
        if (last == null) throw new ProvErr("none", -1, !net ? "sin internet" + (Llm.supported() ? " y sin modelo local bajado (Ajustes → Kira sin internet)" : "") : "sin llaves");
        ProvErr fin = new ProvErr(last.prov, last.status, String.join("\n", errs)); fin.refusal = last.refusal; throw fin;
    }

    // ---------------- modo multiagente (Planner -> Specialist -> Critic) ----------------
    public static Result agent(Context ctx, String sys, List<Msg> msgs, Opts o, boolean vision) throws ProvErr {
        Msg lastU = msgs.get(msgs.size() - 1);
        Opts pj = new Opts(); pj.adult = o.adult; pj.json = true; pj.temp = 0.3; pj.max = 500;
        String plan;
        try {
            List<Msg> one = new ArrayList<>(); one.add(new Msg("user", lastU.text == null ? "" : lastU.text));
            Result pr = complete(ctx, "Eres el Planificador interno de Kira. Lee lo que pidió el usuario y arma un plan corto para contestarle bien. Devuelve SOLO JSON: {\"objetivo\":\"...\",\"pasos\":[\"...\"],\"tono\":\"...\",\"cuidado\":\"riesgos o datos que no se deben inventar\"}. Máximo 4 pasos.", one, pj, false);
            plan = pr.text;
        } catch (ProvErr e) { plan = "{\"objetivo\":\"responder directo\"}"; }
        Result sp = complete(ctx, sys + "\n\n[Modo experto] Eres la especialista: resuelve lo que pide usando este plan interno (no lo menciones): " + plan + "\nNo digas que hiciste algo que no hiciste.", msgs, o, vision);
        try {
            List<Msg> one = new ArrayList<>(); one.add(new Msg("user", "Mensaje del usuario:\n" + lastU.text + "\n\nRespuesta propuesta de Kira:\n" + sp.text));
            Opts oc = new Opts(); oc.adult = o.adult; oc.temp = 0.6; oc.max = 600;
            Result cr = complete(ctx, sys + "\n\n[Modo crítica] Revisa la respuesta propuesta: quita datos inventados o inseguros, corrige errores y que suene 100% como Kira por WhatsApp (mexicana, sin narrar acciones, sin listas de robot salvo pasos). Si trae una línea ACCIONES: consérvala igual al final. Devuelve SOLO el mensaje final, nada más.", one, oc, false);
            if (cr.text != null && cr.text.trim().length() > 1 && !isRefusal(cr.text)) { cr.via = "Plan → " + sp.via + " → Crítica"; cr.errs.addAll(sp.errs); return cr; }
        } catch (ProvErr ignored) { }
        return sp;
    }

    /** Prueba una llave (lista modelos). Devuelve null si sirve, o el error. */
    public static String testKey(String prov, String key) {
        try {
            int[] st = {0}; Map<String, String> h = new HashMap<>();
            if (prov.equals("gemini")) { h.put("x-goog-api-key", key); http(GEM + "/models?pageSize=5", "GET", h, null, 15000, st); }
            else { h.put("Authorization", "Bearer " + key); http(base(prov) + "/models", "GET", h, null, 15000, st); }
            if (st[0] == 200) return null;
            if (st[0] == 401 || st[0] == 403 || st[0] == 400) return "llave inválida";
            if (st[0] == 429) return "límite alcanzado (sí existe)";
            return "error " + st[0];
        } catch (Exception e) { return "sin internet"; }
    }
}
