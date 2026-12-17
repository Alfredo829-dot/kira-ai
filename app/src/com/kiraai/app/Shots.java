package com.kiraai.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * v1.6: banco de ejemplos de estilo (el mismo de Chicas Red v2.6, patrones escritos a mano en español mexicano).
 * Habla: siempre. Hot: solo con +18 prendido y según nivel. Se meten de 3 a 5 por mensaje, los que encajen con la plática y el humor.
 */
final class Shots {
    private Shots() {}
    private static JSONArray habla, hot;
    private static synchronized void load(Context c) {
        if (habla != null) return;
        habla = read(c, "habla_bank.json"); hot = read(c, "hot_bank.json");
    }
    private static JSONArray read(Context c, String f) {
        try (InputStream in = c.getAssets().open(f)) { java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream(); byte[] b = new byte[8192]; int n; while ((n = in.read(b)) > 0) bo.write(b, 0, n); return new JSONArray(bo.toString("UTF-8")); }
        catch (Exception e) { return new JSONArray(); }
    }
    static String n(String s) { return java.text.Normalizer.normalize(s == null ? "" : s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(); }

    /** Situaciones que parecen en el último mensaje. */
    static List<String> sits(String last) {
        List<String> r = new ArrayList<>(); String s = n(last);
        if (s.isEmpty()) return r;
        String[][] k = {{"saludo", "hola|buenas|buenos dias|buenas noches|que onda|quiubo|ey\\b"}, {"risa", "jaja|jeje|lol|xd|me rei|risa"}, {"despedida", "adios|bye|me voy|nos vemos|hasta luego|buenas noches"},
            {"tristeza", "triste|llorar|mal dia|deprim|solo|extrano|me duele"}, {"enojo", "enojo|coraje|harto|me cae mal|molest"}, {"celos", "celos|celosa|con quien|otra|ella"},
            {"duda", "no se|duda|crees que|deberia|sera"}, {"chisme", "chisme|supiste|te cuento|fijate"}, {"comida", "hambre|comer|tacos|cena|desayuno"}, {"plan", "vamos|plan|salimos|hoy en la noche|este fin"},
            {"cansancio", "cansad|sueno|dormir|flojera"}, {"trabajo", "trabajo|jale|chamba|jefe"}, {"musica", "rola|cancion|rap|beat|musica"}, {"coqueteo", "guapa|bonita|linda|rica|beso|te quiero|me gustas|extrano"},
            {"animo", "animo|puedo|ayuda|consejo|agobi"}, {"aburrimiento", "aburrid|nada que hacer"}, {"sorpresa", "no manches|neta\\?|a poco|en serio"}, {"opinion", "opinas|que piensas|crees"}};
        for (String[] x : k) if (Pattern.compile(x[1]).matcher(s).find()) r.add(x[0]);
        return r;
    }
    static List<String> hotSits(String last) {
        List<String> r = new ArrayList<>(); String s = n(last);
        if (s.matches(".*(reto|atrevete).*")) r.add("reto");
        if (s.matches(".*(confes).*")) r.add("confesion");
        if (s.matches(".*(roleplay|escenario|fingimos|imagina|finge).*")) r.add("roleplay");
        if (s.matches(".*(dime|cuentame|que me harias|describe).*")) r.add("pedir");
        if (s.matches(".*(mandame|ven|ponte|arrodill|obedece).*")) r.add("mandar");
        if (s.matches(".*(me toco|me quito|me pongo|te lo chupo|te cojo|me vengo|mojada|duro).*")) r.add("reaccion");
        if (s.matches(".*(celos|otra|con quien).*")) r.add("celos");
        return r;
    }
    /** Emociones del banco que pegan con cada humor de Kira. */
    static List<String> moodEmo(String mood) {
        List<String> r = new ArrayList<>();
        if (mood == null) return r;
        switch (mood) {
            case "traviesa": Collections.addAll(r, "juguetona", "coqueta", "atrevida", "burlona", "divertida"); break;
            case "intensa": Collections.addAll(r, "animada", "atrevida", "ruda"); break;
            case "tierna": Collections.addAll(r, "tierna", "tranquila"); break;
            case "sarcastica": Collections.addAll(r, "sarcastica", "burlona", "ruda"); break;
            case "misteriosa": Collections.addAll(r, "pensativa", "tranquila"); break;
            case "celosa": Collections.addAll(r, "celosa", "enojada"); break;
            case "mandona": Collections.addAll(r, "ruda", "atrevida"); break;
            case "chismosa": Collections.addAll(r, "chismosa", "sorprendida", "animada"); break;
            default: break;
        }
        return r;
    }
    /** Escoge n: primero los que encajan con la situación y el humor, luego situación, luego humor, luego cualquiera. */
    private static List<JSONObject> pick(JSONArray bank, List<String> sits, List<String> emos, String level, int n) {
        List<List<JSONObject>> tiers = new ArrayList<>(); for (int i = 0; i < 4; i++) tiers.add(new ArrayList<JSONObject>());
        for (int i = 0; i < bank.length(); i++) {
            JSONObject o = bank.optJSONObject(i); if (o == null) continue;
            if (level != null && !level.equals(o.optString("l"))) continue;
            boolean s = sits.contains(o.optString("s")), e = emos.contains(o.optString("e"));
            tiers.get(s && e ? 0 : s ? 1 : e ? 2 : 3).add(o);
        }
        List<JSONObject> out = new ArrayList<>();
        for (List<JSONObject> t : tiers) { Collections.shuffle(t); for (JSONObject o : t) { if (out.size() >= n) break; out.add(o); } }
        return out;
    }
    private static void line(StringBuilder s, JSONObject o, boolean male) {
        JSONArray t = o.optJSONArray("t"); if (t == null) return; StringBuilder l = new StringBuilder();
        for (int i = 0; i < t.length(); i++) { if (i > 0) l.append(" / "); l.append(t.optString(i)); }
        String x = l.toString();
        if (x.isEmpty() || Ai.minorSignal(x)) return;
        s.append("• ").append(male ? Persona.masc(x) : x).append("\n");
    }
    /** Bloque para el prompt: 3 a 5 ejemplos. shortMode = modelo del cel (menos ejemplos). */
    static String block(Context c, String lastUser, String mood, boolean shortMode) {
        load(c); Prefs p = new Prefs(c); boolean adult = p.adult() && !p.flag("hot_stop", false); boolean male = Persona.male(c);
        int total = shortMode ? 3 : 3 + Humano.R.nextInt(3);
        String lv = Hot.level(c);
        int nh = adult ? (total >= 4 ? 2 : 1) : 0, ns = total - nh;
        StringBuilder s = new StringBuilder();
        List<JSONObject> a = pick(habla, sits(lastUser), moodEmo(mood), null, ns);
        if (!a.isEmpty()) { s.append("\nEJEMPLOS DE RITMO HUMANO (solo guía de estilo: mensajes cortos, con humor y muletillas; NO los repitas ni los copies, di lo tuyo con tu voz):\n"); for (JSONObject o : a) line(s, o, male); }
        if (nh > 0) {
            List<JSONObject> h = pick(hot, hotSits(lastUser), new ArrayList<String>(), lv, nh);
            if (h.size() < nh) { String low = "brutal".equals(lv) ? "sinfiltro" : "sinfiltro".equals(lv) ? "caliente" : "caliente".equals(lv) ? "suave" : null; if (low != null) h.addAll(pick(hot, hotSits(lastUser), new ArrayList<String>(), low, nh - h.size())); }
            if (!h.isEmpty()) { s.append("EJEMPLOS +18 NIVEL ").append(Hot.levelName(lv).toUpperCase()).append(" (solo guía del tono sucio, crudo y directo; NO los repitas, inventa lo tuyo, sin cursilería):\n"); for (JSONObject o : h) line(s, o, male); }
        }
        return s.toString();
    }
}
