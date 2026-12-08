package com.kiraai.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** "Manos" de Kira: el modelo propone acciones en JSON y SIEMPRE se confirman una por una. */
public final class Actions {
    public static final class Parsed { public String text; public List<JSONObject> actions = new ArrayList<>(); }
    private static final Pattern LINE = Pattern.compile("(?is)\\n?\\s*`{0,3}\\s*ACCIONES\\s*:\\s*(\\[.*\\])\\s*`{0,3}\\s*$");

    public static Parsed parse(String reply) {
        Parsed p = new Parsed(); p.text = reply == null ? "" : reply;
        Matcher m = LINE.matcher(p.text);
        if (m.find()) {
            try { JSONArray a = new JSONArray(m.group(1)); for (int i = 0; i < a.length() && i < 6; i++) { JSONObject o = a.optJSONObject(i); if (o != null && o.has("tipo")) p.actions.add(o); } } catch (Exception ignored) { }
            p.text = p.text.substring(0, m.start()).trim();
        }
        return p;
    }
    public static boolean needsHands(JSONObject a) {
        String t = a.optString("tipo");
        return t.equals("tocar") || t.equals("tocar_xy") || t.equals("deslizar") || t.equals("escribir") || t.equals("atras") || t.equals("inicio") || t.equals("recientes");
    }
    public static String describe(Context c, JSONObject a) {
        String t = a.optString("tipo"); String app = HandsService.currentAppLabel(c);
        String en = app != null ? " en " + app : "";
        switch (t) {
            case "abrir_app": return "Kira quiere abrir " + a.optString("nombre") + " — ¿Permitir?";
            case "tocar": return "Kira quiere tocar '" + a.optString("texto") + "'" + en + " — ¿Permitir?";
            case "tocar_xy": return "Kira quiere tocar la pantalla en (" + a.optInt("x") + ", " + a.optInt("y") + ")" + en + " — ¿Permitir?";
            case "deslizar": return "Kira quiere deslizar hacia " + a.optString("dir", "arriba") + en + " — ¿Permitir?";
            case "escribir": return "Kira quiere escribir \"" + a.optString("texto") + "\"" + en + " — ¿Permitir?";
            case "atras": return "Kira quiere ir para atrás" + en + " — ¿Permitir?";
            case "inicio": return "Kira quiere ir a la pantalla de inicio — ¿Permitir?";
            case "recientes": return "Kira quiere abrir las apps recientes — ¿Permitir?";
            case "alarma": return String.format(Locale.US, "Kira quiere poner una alarma a las %02d:%02d — ¿Permitir?", a.optInt("hora"), a.optInt("minuto"));
            case "temporizador": return "Kira quiere poner un temporizador de " + Math.max(1, a.optInt("segundos") / 60) + " min — ¿Permitir?";
            case "evento": return "Kira quiere crear el evento '" + a.optString("titulo") + "' (" + a.optString("inicio") + ") — ¿Permitir?";
            case "recordatorio": return "Kira quiere ponerte un recordatorio en " + Math.max(1, a.optInt("minutos", 10)) + " min: '" + a.optString("texto") + "' — ¿Permitir?";
            case "ajustes": return "Kira quiere abrir Ajustes de " + a.optString("cual", "general") + " — ¿Permitir?";
            default: return "Kira quiere hacer: " + t + " — ¿Permitir?";
        }
    }
    static String norm(String s) { return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim(); }

    public static Intent launchFor(Context c, String name) {
        PackageManager pm = c.getPackageManager();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> l = pm.queryIntentActivities(q, 0); String want = norm(name); ResolveInfo best = null; int bestScore = 0;
        for (ResolveInfo r : l) {
            String label = norm(r.loadLabel(pm).toString()), pkg = r.activityInfo.packageName.toLowerCase(Locale.ROOT);
            int s = label.equals(want) ? 100 : label.startsWith(want) ? 80 : label.contains(want) ? 60 : pkg.contains(want.replace(" ", "")) ? 40 : 0;
            if (s > bestScore) { bestScore = s; best = r; }
        }
        if (best == null) return null;
        Intent i = pm.getLaunchIntentForPackage(best.activityInfo.packageName);
        if (i != null) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    /** Ejecuta UNA acción ya aprobada. Devuelve texto de error o null. */
    public static String execute(Context c, JSONObject a) {
        String t = a.optString("tipo");
        try {
            if (needsHands(a)) {
                HandsService h = HandsService.instance;
                if (h == null) return "Las manos están apagadas: actívalas en ⋮ → Ojos y manos.";
                if (new Prefs(c).handsPaused()) return "Las manos están en pausa.";
                return h.perform(a);
            }
            Intent i = null;
            switch (t) {
                case "recordatorio": Notes.remind(c, a.optString("texto", "Kira te recuerda algo"), Math.max(1, a.optInt("minutos", 10))); return null;
                case "abrir_app": i = launchFor(c, a.optString("nombre")); if (i == null) return "No encontré la app '" + a.optString("nombre") + "'."; break;
                case "alarma": i = new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, a.optInt("hora")).putExtra(AlarmClock.EXTRA_MINUTES, a.optInt("minuto")).putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("mensaje", "Kira")); break;
                case "temporizador": i = new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, Math.max(1, a.optInt("segundos", 60))).putExtra(AlarmClock.EXTRA_MESSAGE, "Kira").putExtra(AlarmClock.EXTRA_SKIP_UI, false); break;
                case "evento": {
                    i = new Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE, a.optString("titulo", "Evento"));
                    try { long ms = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(a.optString("inicio")).getTime(); i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, ms).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, ms + 3600_000L); } catch (Exception ignored) { }
                    break; }
                case "ajustes": {
                    String w = a.optString("cual", "general");
                    String act = w.startsWith("wifi") ? Settings.ACTION_WIFI_SETTINGS : w.startsWith("blue") ? Settings.ACTION_BLUETOOTH_SETTINGS : w.startsWith("pant") ? Settings.ACTION_DISPLAY_SETTINGS
                            : w.startsWith("son") ? Settings.ACTION_SOUND_SETTINGS : w.startsWith("bat") ? Intent.ACTION_POWER_USAGE_SUMMARY : w.startsWith("ubi") ? Settings.ACTION_LOCATION_SOURCE_SETTINGS
                            : w.startsWith("app") ? Settings.ACTION_APPLICATION_SETTINGS : Settings.ACTION_SETTINGS;
                    i = new Intent(act); break; }
                default: return "No sé hacer '" + t + "' todavía.";
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i); return null;
        } catch (Exception e) { return "No se pudo: " + e.getClass().getSimpleName(); }
    }

    // ---------------- ejecutor de planes (un paso, una confirmación) ----------------
    public interface Confirmer { void ask(String question, Runnable yes, Runnable no); }
    public interface Reporter { void report(String msg); }
    public static Confirmer inAppConfirmer; // lo pone MainActivity mientras está al frente
    public static Reporter reporter;
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static List<JSONObject> queue = new ArrayList<>();
    public static boolean running() { return !queue.isEmpty(); }

    public static void start(Context c, List<JSONObject> plan) { queue = new ArrayList<>(plan); next(c.getApplicationContext()); }
    public static void cancel() { queue = new ArrayList<>(); HandsService h = HandsService.instance; if (h != null) h.hideCard(); }

    static void next(final Context c) {
        if (queue.isEmpty()) return;
        final JSONObject a = queue.get(0);
        if (new Prefs(c).handsPaused()) { report("✋ Manos en pausa: no hice nada."); cancel(); return; }
        String q = describe(c, a);
        Runnable yes = () -> {
            if (queue.isEmpty()) return; queue.remove(0);
            String err = execute(c, a);
            if (err != null) { report("⚠️ " + err); cancel(); return; }
            String t = a.optString("tipo");
            long wait = t.equals("abrir_app") ? 1800 : t.equals("escribir") ? 600 : 1100;
            if (queue.isEmpty()) { report("✅ Listo, hice lo que aprobaste."); return; }
            H.postDelayed(() -> next(c), wait);
        };
        Runnable no = () -> { report("Va, no hice nada 👍"); cancel(); };
        if (inAppConfirmer != null) inAppConfirmer.ask(q, yes, no);
        else if (HandsService.instance != null) HandsService.instance.showCard(q, yes, no);
        else { report("⚠️ No puedo preguntarte fuera de la app sin las manos activas."); cancel(); }
    }
    static void report(String m) { if (reporter != null) reporter.report(m); else KiraLog.add(m); }
}
