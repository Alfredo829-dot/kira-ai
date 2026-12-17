package com.kiraai.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** v1.6: "Lo que recuerdo de ti" (como Chicas Red v2.4). Kira resume sola lo que él cuenta, momentos juntos y chistes internos. Editable en Ajustes. */
final class Recall {
    private Recall() {}
    static final int EVERY = 8, MAX = 1400;
    static String get(Context c) { return new Prefs(c).str("recall", "").trim(); }
    static void set(Context c, String t) { t = t == null ? "" : t.trim(); new Prefs(c).put("recall", t.length() > MAX ? t.substring(0, MAX) : t); }
    static void bump(Context c) { Prefs p = new Prefs(c); p.put("recall_n", p.raw().getInt("recall_n", 0) + 1); }

    static String promptText(Context c) {
        String m = get(c); if (m.isEmpty()) return "";
        return "\nLO QUE RECUERDAS DE ÉL Y DE USTEDES (tu memoria; úsalo natural cuando venga al caso, como alguien que se acuerda, sin decir que tienes una lista):\n" + m;
    }

    /** Si ya se juntaron suficientes mensajes nuevos, reescribe la memoria. Llamar en hilo aparte. */
    static void maybeUpdate(Context c, boolean force) {
        Prefs p = new Prefs(c); int pend = p.raw().getInt("recall_n", 0);
        if (pend < (force ? 1 : EVERY)) return;
        String me = Persona.name(c);
        StringBuilder ctx = new StringBuilder("MEMORIA ACTUAL:\n").append(get(c).isEmpty() ? "(vacía)" : get(c)).append("\n\nCHAT RECIENTE:\n");
        try {
            JSONArray a = new JSONArray(p.raw().getString("chat", "[]"));
            for (int i = Math.max(0, a.length() - 20); i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i); String r = o.optString("r"); if (r.equals("system")) continue;
                String x = o.optString("x"); if (x.isEmpty() && o.has("im")) x = "(foto)";
                String v173 = o.optString("v"); if (v173.startsWith(ChatVision.TAG) && v173.length() > ChatVision.TAG.length()) x = "(le mandó una imagen: " + v173.substring(ChatVision.TAG.length()) + ") " + x;   // 1.7.3
                if (x.length() > 220) x = x.substring(0, 220);
                ctx.append(r.equals("user") ? "Él: " : me + ": ").append(x).append("\n");
            }
        } catch (Exception ignored) { }
        ctx.append("\n\nReescribe la memoria de ").append(me).append(" sobre él en máximo 12 viñetas cortas (máx. 1200 caracteres), agrupadas con estas etiquetas si hay algo: «Datos:» (lo que él cuenta de sí), «Momentos:» (momentos que pasaron juntos), «Chistes internos:», «Le gusta:». Conserva lo importante de la memoria actual y agrega lo nuevo; quita lo repetido. No guardes cómo se ve ella ni su ropa, pelo u ojos (su apariencia sale de su foto de perfil). No inventes. Primera persona de ").append(me).append(" (\"me dijo que…\"). Nada de menores. Solo las viñetas.");
        List<Ai.Msg> m = new ArrayList<>(); m.add(new Ai.Msg("user", ctx.toString()));
        Ai.Opts o = new Ai.Opts(); o.max = 500; o.timeout = 30000;
        try {
            Ai.Result r = Ai.complete(c, "Eres el cuaderno de memoria privado de " + me + ", persona adulta de 23 años. Resumes en español, compacto, sin inventar.", m, o);
            String t = r == null || r.text == null ? "" : r.text.replaceAll("(?s)<think>.*?</think>", "").trim();
            if (t.length() > 10 && !Ai.isRefusal(t) && !Ai.minorSignal(t)) set(c, t);
            p.put("recall_n", 0);
        } catch (Exception ignored) { }
    }
}
