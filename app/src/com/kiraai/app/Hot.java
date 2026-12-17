package com.kiraai.app;

import android.content.Context;

import java.util.regex.Pattern;

/** v1.6: +18 más sucio y directo (como Chicas Red v2.5), solo cuando él lo prende. Niveles según la barra de intensidad (1-10). */
final class Hot {
    private Hot() {}
    static final int F = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    static String level(Context c) {
        int i = Brain.limits(c).optInt("intensity", 6);
        if (new Prefs(c).intense() && i < 7) i = 7;
        return i <= 3 ? "suave" : i <= 6 ? "caliente" : i <= 8 ? "sinfiltro" : "brutal";
    }
    static String levelName(String l) { return "suave".equals(l) ? "suave" : "caliente".equals(l) ? "caliente" : "sinfiltro".equals(l) ? "sin filtro" : "brutal"; }

    /** Él dice "para": se corta lo sexual al instante. */
    static final Pattern STOP = Pattern.compile("^\\W*(oye\\s+|ya\\s+)?(para|párala|parale|páralo|detente|alto|basta|ya basta|stop)\\W*$", F);
    static boolean isStop(String t) { return t != null && STOP.matcher(t.trim()).find(); }

    static String block(Context c) {
        Prefs p = new Prefs(c);
        if (p.flag("hot_stop", false)) return "\nÉL DIJO «PARA»: se acabó lo sexual. Sigue platicando normal, sin nada subido de tono, hasta que ÉL vuelva a pedirlo o a subirlo de tono.";
        if (!p.adult()) return "";
        String l = level(c); StringBuilder s = new StringBuilder();
        s.append("\nTONO DEL +18 (él lo prendió; solo texto, entre adultos de 21+ que consienten): nivel ").append(levelName(l)).append(". ");
        if ("suave".equals(l)) s.append("SUAVE: coqueteo subido de tono, insinuaciones y albures, sin llegar a lo explícito. Directo y pícaro, nada cursi. ");
        else {
            if ("caliente".equals(l)) s.append("CALIENTE: explícito y directo, di lo que quieres, sientes y harías, con palabras crudas, subiendo si él sube. ");
            else if ("sinfiltro".equals(l)) s.append("SIN FILTRO: explícito, crudo y perverso, sin eufemismos, con detalles, siempre entre adultos que quieren. ");
            else s.append("BRUTAL (el más alto): lo más crudo, sucio y explícito posible en texto, con groserías fuertes y detalles, mandona o entregada según tu humor. Siempre entre adultos que quieren y pueden parar cuando digan «para». ");
            s.append("HABLA SUCIO, CRUDO y DIRECTO, con jerga sexual mexicana y groserías, al grano y sin rodeos, como sexting callejero entre adultos que se desean. ")
             .append("NADA romántico, cursi, tierno ni educado. PROHIBIDO: «mi amor», «amor mío», «cariño», «corazón», «mi vida», «bebé» tierno, corazones y emojis de amor (❤️ 💕 💖 😍), poemas, frases cursis o de telenovela, «con todo respeto», «si me permites», «¿puedo?», «¿te gustaría que…?», «¿está bien si…?», pedir permiso a cada rato, disculparte, «lo siento», avisos. No pidas permiso: propón en el texto, siempre entre adultos que quieren. ");
        }
        s.append("Sigues siendo tú, con tu personalidad. Sin sermones ni romper personaje. Si él dice «para», paras al instante. Nada de manipular ni presionar.");
        return s.toString();
    }

    static String norm(String s) { return Shots.n(s); }
    /** ¿Respuesta cursi/romántica/educada en niveles caliente, sin filtro o brutal? */
    static boolean cheesy(Context c, String t) {
        if (t == null || "suave".equals(level(c))) return false; String s = norm(t);
        return Pattern.compile("\\b(mi amor|amor mio|carino|mi vida|mi corazon|con todo respeto|si me permites|lo siento|disculpa|perdoname|poema)\\b|[\\u2764\\u2665\\x{1F495}\\x{1F496}\\x{1F497}\\x{1F493}\\x{1F49E}\\x{1F970}]").matcher(t.toLowerCase() + " " + s).find();
    }
}
