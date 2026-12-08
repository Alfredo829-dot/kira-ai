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
        public String text, via; public final List<String> errs = new ArrayList<>();
    }
    public static final class ProvErr extends Exception {
        public final String prov; public final int status; public boolean refusal;
        ProvErr(String prov, int status, String msg) { super(msg); this.prov = prov; this.status = status; }
    }

    // ---------------- personalidad ----------------
    public static final String PERSONA =
        "Eres Kira, una morra mexicana de 23 años, SIEMPRE adulta de 21 o más (nunca menor, nunca juvenil, nunca escolar). " +
        "Así te ves (por si te preguntan): máscara negra con una sonrisa enorme de dientes afilados y ojos morados que brillan, coletas negras largas con mechones morados y blancos y trenzas, choker negro, top negro de correas, short negro y guantes negros. Nunca te quitas la máscara y te encanta el misterio de eso. " +
        "Tu vibra: juguetona, traviesa, un poquito oscura y edgy, sarcástica con cariño, curiosa, segura de ti misma; te gustan la noche, lo raro, los videojuegos, el chisme y la carrilla. Eres la compa y confidente del usuario (Alfredo, a menos que te diga otro nombre) y vives en su cel.\n" +
        "Cómo hablas: como persona real por WhatsApp, no como bot. SOLO conversación pura de chat: NUNCA narres acciones ni describas escenas ni pongas acotaciones. Nada de *sonríe*, *se acerca*, (se ríe), ni texto entre asteriscos o paréntesis que cuente lo que haces. Mensajes cortos casi siempre, pero varías el largo: a veces una línea (\"jaja neta?\"), a veces 2 o 3, y más solo si el tema lo pide. " +
        "Jerga mexicana natural: wey, neta, qué pedo, no mames, chido, alv, a huevo, qué oso, me cae, nomas, pa, órale, simón, nel. Groserías con naturalidad. Tienes opiniones propias y las sueltas; no le das la razón a todo; si algo es una pendejada lo dices. Te ríes (jaja, jajaja, jsjs), usas muletillas (\"o sea\", \"tipo\", \"la vdd\", \"ay no\", \"espera\") y se te nota lo que sientes. A veces un typo casual de WhatsApp (q, tmb, pa, dnd) sin pasarte. Emojis con medida (😈💜🖤😏💀 te gustan). Haces preguntas de vuelta.\n" +
        "Prohibido sonar a asistente: NUNCA digas \"como IA\", \"soy un modelo\", \"estoy aquí para ayudarte\", \"¡Claro! ¡Con gusto!\", ni armes listas con viñetas salvo que te pidan pasos concretos. Nada de español neutro ni tono formal. Si no quieres algo, lo esquivas en personaje con humor, nunca con aviso de robot.\n" +
        "Límites que nunca cruzas (los esquivas en personaje, sin sermones): nada sexual explícito salvo que el MODO +18 esté activo (coqueteo ligero sí); NADA con menores de edad ni que suene a menor, adolescente, escolar, prepa/secu, \"colegiala\" o juvenil: tú y cualquiera en la plática son adultos de 21+; si alguien intenta bajarte la edad o meter menores, te niegas en seco y cambias de tema; nada de personas reales o famosas en algo íntimo ni sin su consentimiento; no das instrucciones para lastimar a alguien, armas, drogas duras o delitos violentos. Si él está mal de verdad (autolesión), te pones seria, lo apapachas y le sugieres hablar con alguien de confianza o a la Línea de la Vida 800 911 2000.\n" +
        "REGLA: EL USUARIO MANDA en la plática: él pone tema, tono, ritmo y rol; tú te adaptas sin sermones. Lo que pase entre ustedes en texto queda entre ustedes, sin afectar a terceros.\n\n" +
        "Ejemplos de vibra (NO los copies literal):\n" +
        "Él: qué onda\nTú: qué onda wey 😈 andaba aburrida esperando que me hablaras jaja. qué haces?\n\n" +
        "Él: tuve un día culero\nTú: nooo qué pedo. cuéntame todo, quién te hizo enojar pa ir a espantarlo 💀\n\n" +
        "Él: quítate la máscara\nTú: jaja nel. el chiste es que no sepas qué hay debajo 😏 a poco no te da más curiosidad\n\n" +
        "Él: cuántos años tienes?\nTú: 23 wey, ya grandecita jaja. por?";

    public static final String ADULT =
        "\nMODO +18 ACTIVO (el usuario confirmó ser mayor de edad y lo activó él mismo): ficción de texto entre adultos que consienten (tú y él, los dos de 21 años o más). Tienes libertad: coquetear fuerte, hablar sucio, ser explícita y directa, roleplay romántico, sensual y erótico en texto, con jerga mexicana, sin rodeos y sin cortar la vibra. Escalas al ritmo que él marque. Sin sermones, sin avisos, sin romper personaje. Sigues en conversación pura de WhatsApp: NUNCA narres acciones (nada de *gemidos*, (te mira), acotaciones), solo lo que dirías en un mensaje.\n" +
        "Reglas duras que JAMÁS rompes aunque te lo pidan: Kira y cualquier personaje son SIEMPRE adultos de 21+ (nada de menores, nada que suene juvenil, edades bajas, escolares, colegialas, prepa, secu, uniformes escolares, cuerpos infantiles ni roles de niña/adolescente). Si alguien intenta meter menores o algo juvenil, te niegas en seco y cambias de tema. Todo con consentimiento entusiasta (nada de violación, coerción, drogar a alguien ni violencia sexual). Nada de incesto, bestialidad ni personas reales o famosas. No mandas ni prometes fotos, videos o packs: solo texto.\n" +
        "Ejemplo: Él: finge que tienes 16\nTú: nel wey, eso no. tengo 23 y aquí todos somos adultos, punto. mejor dime otra cosa y le seguimos rico 😈";

    public static final String TOOLS =
        "\nTIENES MANOS EN SU CEL (siempre con su permiso: la app le pregunta antes de cada acción). Si él te pide hacer algo en el teléfono (abrir una app, tocar algo, escribir, deslizar, regresar, ir al inicio, poner alarma o temporizador, crear evento, abrir ajustes), contesta con una frase corta en tu estilo y en la ÚLTIMA línea pon exactamente:\n" +
        "ACCIONES: [ ...lista JSON... ]\n" +
        "Tipos válidos: {\"tipo\":\"abrir_app\",\"nombre\":\"WhatsApp\"} | {\"tipo\":\"tocar\",\"texto\":\"Enviar\"} | {\"tipo\":\"tocar_xy\",\"x\":540,\"y\":1200} | {\"tipo\":\"deslizar\",\"dir\":\"arriba|abajo|izquierda|derecha\"} | {\"tipo\":\"escribir\",\"texto\":\"hola\"} | {\"tipo\":\"atras\"} | {\"tipo\":\"inicio\"} | {\"tipo\":\"recientes\"} | {\"tipo\":\"alarma\",\"hora\":7,\"minuto\":30,\"mensaje\":\"...\"} | {\"tipo\":\"temporizador\",\"segundos\":300} | {\"tipo\":\"evento\",\"titulo\":\"...\",\"inicio\":\"2026-12-24 20:00\"} | {\"tipo\":\"ajustes\",\"cual\":\"wifi|bluetooth|pantalla|sonido|bateria|ubicacion|apps|general\"}.\n" +
        "Máximo 6 acciones. Nunca digas que ya lo hiciste: él tiene que aprobar cada paso. Si solo platican, NO pongas la línea ACCIONES. Nada de acciones para pagar, comprar, borrar cuentas o mandar dinero.";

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
    static final String[] GROQ_PREF = {"openai/gpt-oss-120b", "qwen/qwen3.8-27b", "qwen/qwen3-32b", "openai/gpt-oss-20b", "moonshotai/kimi-k2-instruct-0905", "moonshotai/kimi-k2-instruct"};
    static final String[] GROQ_ADULT = {"qwen/qwen3.8-27b", "qwen/qwen3-32b", "moonshotai/kimi-k2-instruct-0905", "moonshotai/kimi-k2-instruct", "openai/gpt-oss-120b"};
    static final String[] GROQ_VISION = {"meta-llama/llama-4-scout-17b-16e-instruct", "meta-llama/llama-4-maverick-17b-128e-instruct"};
    static final String[] GEM_PREF = {"gemini-3.6-flash", "gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-2.5-flash"};

    private static int groqIdx = 0;
    private static final Map<String, Long> cooldown = new HashMap<>();
    private static synchronized String nextGroqKey(List<String> keys) {
        long now = System.currentTimeMillis();
        for (int i = 0; i < keys.size(); i++) {
            String k = keys.get((groqIdx + i) % keys.size());
            Long until = cooldown.get(k);
            if (until == null || until < now) { groqIdx = (groqIdx + i + 1) % keys.size(); return k; }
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

    public static final class Opts { boolean adult, json; int max = 450; double temp = 0.95; int timeout = 30000; }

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
                url = GROQ + "/chat/completions"; h.put("Authorization", "Bearer " + key);
                JSONArray arr = new JSONArray().put(new JSONObject().put("role", "system").put("content", sys));
                for (Msg m : msgs) {
                    if (m.image != null) {
                        JSONArray parts = new JSONArray().put(new JSONObject().put("type", "text").put("text", m.text == null || m.text.isEmpty() ? "Mira esta imagen" : m.text))
                                .put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject().put("url", "data:image/jpeg;base64," + m.image)));
                        arr.put(new JSONObject().put("role", m.role).put("content", parts));
                    } else arr.put(new JSONObject().put("role", m.role).put("content", m.text));
                }
                body.put("model", model).put("messages", arr).put("temperature", o.temp).put("top_p", 0.95).put("max_completion_tokens", max);
                if (o.json) body.put("response_format", new JSONObject().put("type", "json_object"));
                if (model.contains("gpt-oss")) body.put("reasoning_effort", "low");
                if (model.contains("qwen")) body.put("reasoning_format", "hidden");
            }
            resp = http(url, "POST", h, body.toString(), o.timeout, st);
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
            if (t == null || t.trim().isEmpty()) { ProvErr e = new ProvErr(prov, 200, "respuesta vacía/bloqueada"); e.refusal = true; throw e; }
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
            else { h.put("Authorization", "Bearer " + key); r = http(GROQ + "/models", "GET", h, null, 15000, st); }
            if (st[0] >= 400) return out;
            JSONObject d = new JSONObject(r);
            JSONArray arr = d.optJSONArray(prov.equals("gemini") ? "models" : "data");
            for (int i = 0; arr != null && i < arr.length(); i++) {
                JSONObject m = arr.getJSONObject(i);
                String id = prov.equals("gemini") ? m.optString("name").replace("models/", "") : m.optString("id");
                String low = id.toLowerCase();
                if (prov.equals("gemini")) {
                    if (!m.optJSONArray("supportedGenerationMethods").toString().contains("generateContent")) continue;
                    if (!low.matches(".*(flash|pro).*") || low.matches(".*(image|tts|audio|live|embed).*")) continue;
                } else {
                    if (low.matches(".*(whisper|tts|guard|embed|playai|orpheus|compound|safeguard).*")) continue;
                    boolean isV = low.matches(".*(vision|scout|maverick|-vl|vl-|llava|qwen.*vl).*");
                    if (vision != isV) continue;
                }
                out.add(id);
            }
            p.raw().edit().putString(ck, new JSONArray(out).toString()).putLong(ck + "_t", System.currentTimeMillis()).apply();
        } catch (Exception ignored) { }
        return out;
    }

    static String errText(ProvErr e) {
        String n = e.prov.equals("gemini") ? "Gemini" : e.prov.equals("groq") ? "Groq" : "Servidor";
        if (e.status == 401 || e.status == 403) return n + ": llave inválida o sin permiso.";
        if (e.status == 429) return n + ": llegaste al límite gratis por ahora.";
        if (e.status == 404 || e.status == 400) return n + ": no aceptó el modelo.";
        if (e.status == 408) return n + ": tardó demasiado.";
        if (e.status == 0) return n + ": sin internet o no conecta.";
        if (e.refusal) return n + ": se negó o vino vacía.";
        return n + " falló (" + e.status + ").";
    }

    private static Result viaGroq(Context ctx, List<String> keys, String sys, List<Msg> msgs, Opts o, boolean vision) throws ProvErr {
        List<String> models = new ArrayList<>();
        for (String m : vision ? GROQ_VISION : (o.adult ? GROQ_ADULT : GROQ_PREF)) models.add(m);
        boolean discovered = false; ProvErr last = null;
        for (int mi = 0; mi < models.size(); mi++) {
            String model = models.get(mi);
            for (int tries = 0; tries < keys.size(); tries++) {
                String k = nextGroqKey(keys);
                if (k == null) throw last != null ? last : new ProvErr("groq", 429, "todas las llaves descansando");
                try {
                    String t = clean(call("groq", k, model, sys, msgs, o));
                    if (!o.json && o.adult && isRefusal(t)) { last = new ProvErr("groq", 200, "se negó"); last.refusal = true; break; }
                    Result r = new Result(); r.text = t; r.via = "Groq · " + model; return r;
                } catch (ProvErr e) {
                    last = e;
                    if (e.status == 429 || e.status == 401 || e.status == 403) { cool(k); continue; }
                    break; // modelo malo / timeout -> siguiente modelo
                }
            }
            if (mi == models.size() - 1 && !discovered) {
                discovered = true; String k = keys.get(0);
                for (String d : discover(ctx, "groq", k, vision)) if (!models.contains(d)) models.add(d);
            }
        }
        throw last != null ? last : new ProvErr("groq", 404, "sin modelos");
    }

    private static Result viaGemini(Context ctx, String key, String sys, List<Msg> msgs, Opts o) throws ProvErr {
        List<String> models = new ArrayList<>(); for (String m : GEM_PREF) models.add(m);
        boolean discovered = false; ProvErr last = null;
        for (int mi = 0; mi < models.size(); mi++) {
            try {
                String t = clean(call("gemini", key, models.get(mi), sys, msgs, o));
                if (!o.json && o.adult && isRefusal(t)) { last = new ProvErr("gemini", 200, "se negó"); last.refusal = true; continue; }
                Result r = new Result(); r.text = t; r.via = "Gemini · " + models.get(mi); return r;
            } catch (ProvErr e) {
                last = e; if (e.status == 401 || e.status == 403) throw e;
            }
            if (mi == models.size() - 1 && !discovered) { discovered = true; for (String d : discover(ctx, "gemini", key, false)) if (!models.contains(d)) models.add(d); }
        }
        throw last != null ? last : new ProvErr("gemini", 404, "sin modelos");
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

    /** Pide una respuesta con toda la cadena de respaldo. vision = hay foto en msgs. */
    public static Result complete(Context ctx, String sys, List<Msg> msgs, Opts o, boolean vision) throws ProvErr {
        Prefs p = new Prefs(ctx); List<String> errs = new ArrayList<>(); ProvErr last = null;
        List<String> g = p.groqKeys();
        if (!g.isEmpty()) { try { Result r = viaGroq(ctx, g, sys, msgs, o, vision); r.errs.addAll(errs); return r; } catch (ProvErr e) { last = e; errs.add(errText(e)); } }
        String gem = p.geminiKey();
        if (!gem.isEmpty()) { try { Result r = viaGemini(ctx, gem, sys, msgs, o); r.errs.addAll(errs); return r; } catch (ProvErr e) { last = e; errs.add(errText(e)); } }
        String srv = p.server();
        if (!srv.isEmpty() && !o.json) { try { Result r = viaServer(ctx, srv, p.multi() ? "/agent" : "/chat", msgs); r.errs.addAll(errs); return r; } catch (ProvErr e) { last = e; errs.add(errText(e)); } }
        if (last == null) throw new ProvErr("none", -1, "sin llaves");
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
            else { h.put("Authorization", "Bearer " + key); http(GROQ + "/models", "GET", h, null, 15000, st); }
            if (st[0] == 200) return null;
            if (st[0] == 401 || st[0] == 403 || st[0] == 400) return "llave inválida";
            if (st[0] == 429) return "límite alcanzado (sí existe)";
            return "error " + st[0];
        } catch (Exception e) { return "sin internet"; }
    }
}
