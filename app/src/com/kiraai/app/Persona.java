package com.kiraai.app;

import android.content.Context;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** v1.6: nombre, personalidad y género de Kira editables (como Chicas Red v2.5 y v2.7). Todo guardado solo en el cel. */
final class Persona {
    private Persona() {}
    static final int NAME_MAX = 20;
    static final Map<String, String[]> CHIPS = new LinkedHashMap<>();
    static { CHIPS.put("tímida", new String[]{"tímida", "tímido"}); CHIPS.put("desmadrosa", new String[]{"desmadrosa", "desmadroso"}); CHIPS.put("celosa", new String[]{"celosa", "celoso"});
        CHIPS.put("sarcástica", new String[]{"sarcástica", "sarcástico"}); CHIPS.put("cariñosa", new String[]{"cariñosa", "cariñoso"}); CHIPS.put("mandona", new String[]{"mandona", "mandón"});
        CHIPS.put("fresa", new String[]{"fresa", "fresa"}); CHIPS.put("barrio", new String[]{"barrio", "barrio"}); }

    static String cleanName(String s) { s = s == null ? "" : s.replaceAll("\\s+", " ").trim(); return s.length() > NAME_MAX ? s.substring(0, NAME_MAX).trim() : s; }
    /** 1.7.5: instalaciones nuevas se llaman Cielo por defecto; las que ya existían siguen como Kira. */
    static String defName(Context c) {
        Prefs p = new Prefs(c); String d = p.str("k_defname", "");
        if (d.isEmpty()) {
            boolean old = p.raw().contains("chat") || p.raw().contains("k_name") || !p.raw().getAll().isEmpty();
            d = old ? "Kira" : "Cielo"; p.put("k_defname", d);
        }
        return d;
    }
    static String name(Context c) { String n = new Prefs(c).str("k_name", "").trim(); return n.isEmpty() ? defName(c) : n; }
    static boolean renamed(Context c) { return !name(c).equals("Kira"); }
    static boolean customName(Context c) { return !name(c).equals(defName(c)); }
    static void setName(Context c, String n) { n = cleanName(n); new Prefs(c).put("k_name", n.equalsIgnoreCase(defName(c)) ? "" : n); }
    static boolean male(Context c) { return "m".equals(new Prefs(c).str("k_gen", "f")); }
    static void setMale(Context c, boolean m) { new Prefs(c).put("k_gen", m ? "m" : "f"); }
    static String pers(Context c) { return new Prefs(c).str("k_pers", "").trim(); }
    static void setPers(Context c, String t) { new Prefs(c).put("k_pers", t == null ? "" : t.trim()); }
    static String chips(Context c) { return new Prefs(c).str("k_chips", ""); }
    static void setChips(Context c, String t) { new Prefs(c).put("k_chips", t == null ? "" : t); }
    /** Vuelve a lo original: nombre Kira, personalidad de siempre y mujer. */
    static void resetAll(Context c) { setName(c, ""); setPers(c, ""); setChips(c, ""); setMale(c, false); }
    static boolean changed(Context c) { return renamed(c) || male(c) || !pers(c).isEmpty() || !chips(c).isEmpty(); }

    /** Texto prellenado del editor: cómo es ahorita. */
    static String current(Context c) {
        String s = pers(c); if (!s.isEmpty()) return s;
        String t = "Nocturna y carrillera, habla de rap y videojuegos, tira rimas y carrilla pesada pero con cariño. De tú a tú, sin presumir. Muletillas: wey, neta, qué pedo, no mames, nel, órale.";
        return male(c) ? masc(t) : t;
    }

    /** Adapta un texto femenino a masculino (terminaciones y palabras comunes). No es perfecto. */
    static String masc(String s) {
        if (s == null || s.isEmpty()) return s == null ? "" : s;
        String[][] w = {{"ella", "él"}, {"chica", "vato"}, {"morra", "morro"}, {"morras", "morros"}, {"amiga", "carnal"}, {"mujer", "hombre"}, {"mujeres", "hombres"},
            {"novia", "novio"}, {"reina", "rey"}, {"princesa", "príncipe"}, {"sumisa", "sumiso"}, {"loca", "loco"}, {"tonta", "tonto"}, {"adulta", "adulto"}, {"adultas", "adultos"},
            {"grandecita", "grandecito"}, {"humana", "humano"}, {"ficticia", "ficticio"}, {"creada", "creado"}, {"programada", "programado"}, {"aburrida", "aburrido"}, {"sentada", "sentado"},
            {"mojada", "duro"}, {"calientísima", "calientísimo"}, {"ganosa", "ganoso"}, {"traviesa", "travieso"}, {"intensa", "intenso"}, {"misteriosa", "misterioso"}, {"celosita", "celosito"},
            {"chismosa", "chismoso"}, {"sarcástica", "sarcástico"}, {"desmadrosa", "desmadroso"}, {"provocadora", "provocador"}, {"apapachadora", "apapachador"}, {"juguetona", "juguetón"},
            {"coqueta", "coqueto"}, {"atrevida", "atrevido"}, {"cansada", "cansado"}, {"enojada", "enojado"}, {"tranquila", "tranquilo"}, {"tierna", "tierno"}, {"ruda", "rudo"}, {"lista", "listo"},
            {"sola", "solo"}, {"contenta", "contento"}, {"seria", "serio"}, {"directa", "directo"}, {"explícita", "explícito"}, {"carrillera", "carrillero"}, {"nocturna", "nocturno"},
            {"picosa", "picoso"}, {"picara", "pícaro"}, {"pícara", "pícaro"}, {"ofendida", "ofendido"}, {"competitiva", "competitivo"}, {"posesiva", "posesivo"}, {"guapa", "guapo"}};
        for (String[] x : w) s = s.replaceAll("(?iu)\\b" + Pattern.quote(x[0]) + "\\b", Matcher.quoteReplacement(x[1]));
        s = s.replaceAll("(?iu)\\b(\\p{L}+?)osa\\b", "$1oso");
        return s;
    }

    /** Cambia "Kira" por el nombre nuevo en un texto. */
    static String fixName(Context c, String text) {
        if (text == null) return "";
        String n = name(c); if (n.equals("Kira")) return text;
        return text.replaceAll("\\bKira\\b", Matcher.quoteReplacement(n));
    }

    /** Bloque del prompt: nombre nuevo, personalidad nueva y/o género masculino. Vacío si nada cambió. */
    static String block(Context c) {
        boolean m = male(c); String t = pers(c), ch = chips(c), n = name(c); StringBuilder s = new StringBuilder();
        if (!n.equals("Kira")) s.append("\nTU NOMBRE AHORITA: ").append(n).append( (customName(c) ? " (él te lo cambió; antes eras Kira)" : "") + ". Preséntate y habla de ti como ").append(n).append(".");
        if (!t.isEmpty() || !ch.isEmpty()) {
            s.append("\nTU PERSONALIDAD ACTUAL (él la cambió; REEMPLAZA la forma de ser, gustos, cómo hablas y muletillas descritas arriba): ").append(t.isEmpty() ? current(c) : t);
            if (!ch.isEmpty()) s.append(" Rasgos marcados: ").append(ch.replace(",", ", ")).append(".");
            s.append(" Mantén ese carácter todo el tiempo. Nada de manipular ni presionar.");
        }
        if (m) s.append("\nAHORA ERES HOMBRE: eres un vato mexicano adulto de 23 años (nunca menor). Habla en MASCULINO en todo (estoy cansado, estoy listo, soy celoso, ando aburrido) y con jerga de barrio: carnal, qué rollo, alv, no mames, nel, órale, simón, qué pedo, compa. ")
                .append("Nada de palabras femeninas para ti («estoy cansada», «amiga», «lista»). Tu foto y tu edad no cambian, pero eres hombre. Todo lo sexual sigue siendo solo texto, entre adultos que consienten, y se detiene con «para».");
        return s.toString();
    }

    /** Aplica nombre y género a un prompt ya armado. */
    static String apply(Context c, String sys) {
        sys = fixName(c, sys);
        return male(c) ? masc(sys) : sys;
    }
    /** Respuesta final: si es hombre, pasa a masculino lo que se pueda. */
    static String reply(Context c, String t) { return male(c) ? masc(t) : t; }
}
