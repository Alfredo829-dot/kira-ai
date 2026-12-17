package com.kiraai.app;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Recuerdos explícitos, solo en el cel. "Kira, recuerda: ..." */
public final class Memories {
    public static final class Mem { public String id, content; public long t; }
    private static final Pattern CMD = Pattern.compile("^\\s*kira[,\\s]+recuerda\\s*(?:que|:)?\\s*:?\\s*(.{3,1000})$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL | Pattern.UNICODE_CASE);

    public static String parseCommand(Context c, String text) {
        if (text == null) return null; String t = text.trim(); String nm = Persona.name(c);
        if (!nm.equals("Kira")) t = t.replaceFirst("(?iu)^\\s*" + Pattern.quote(nm) + "\\b", "Kira");
        Matcher m = CMD.matcher(t);
        return m.find() ? m.group(1).trim() : null;
    }
    public static List<Mem> list(Context c) {
        List<Mem> out = new ArrayList<>();
        try { JSONArray a = new JSONArray(new Prefs(c).raw().getString("memories", "[]"));
            for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); Mem m = new Mem(); m.id = o.getString("id"); m.content = o.getString("content"); m.t = o.optLong("t"); out.add(m); }
        } catch (Exception ignored) { }
        return out;
    }
    private static void store(Context c, List<Mem> l) {
        JSONArray a = new JSONArray();
        try { for (Mem m : l) a.put(new JSONObject().put("id", m.id).put("content", m.content).put("t", m.t)); } catch (Exception ignored) { }
        new Prefs(c).put("memories", a.toString());
    }
    public static Mem add(Context c, String content) {
        List<Mem> l = list(c); Mem m = new Mem(); m.id = Long.toString(System.currentTimeMillis(), 36); m.content = content.trim(); m.t = System.currentTimeMillis();
        l.add(m); while (l.size() > 100) l.remove(0); store(c, l); return m;
    }
    public static void delete(Context c, String id) { List<Mem> l = list(c); for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id.equals(id)) l.remove(i); store(c, l); }
    public static void clear(Context c) { store(c, new ArrayList<Mem>()); }
    /** 1.8.2 */
    public static final String HEAD = "MEMORIA QUE ÉL GUARDÓ (datos reales que Alfredo escribió en tu memoria; DEBES recordarlos, conocerlos y usarlos con naturalidad cuando vengan al caso. Si él habla de algo que está aquí, NUNCA digas que no sabes de qué te habla ni que no lo recuerdas. No digas que tienes una lista):";

    public static String promptText(Context c) {
        List<Mem> l = list(c); if (l.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("\n" + HEAD + "\n");
        for (Mem m : l) sb.append("- ").append(m.content).append('\n');
        return sb.toString();
    }
}
