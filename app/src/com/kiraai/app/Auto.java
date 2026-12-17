package com.kiraai.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** v1.8: automatizaciones que Cielo dispara desde la plática (recordatorios, alarmas, abrir apps, WhatsApp, pendientes y notas). Sin root. */
final class Auto {
    private Auto() {}
    static final String CH = "cielo_recordatorios";

    // ---------- recordatorios ----------
    static final class Rem { int id; long at; String text; }

    static List<Rem> reminders(Context c) {
        List<Rem> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(new Prefs(c).str("reminders", "[]"));
            for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); Rem r = new Rem(); r.id = o.getInt("id"); r.at = o.getLong("at"); r.text = o.optString("t"); l.add(r); }
        } catch (Exception ignored) { }
        return l;
    }
    static void saveReminders(Context c, List<Rem> l) {
        try { JSONArray a = new JSONArray(); for (Rem r : l) a.put(new JSONObject().put("id", r.id).put("at", r.at).put("t", r.text)); new Prefs(c).put("reminders", a.toString()); } catch (Exception ignored) { }
    }
    static PendingIntent pi(Context c, int id) {
        Intent i = new Intent(c, ReminderReceiver.class).setAction("com.kiraai.app.REMIND").putExtra("id", id);
        return PendingIntent.getBroadcast(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    /** Programa la alarma; exacta si se puede, si no inexacta. */
    static boolean schedule(Context c, Rem r) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE); if (am == null) return false;
        PendingIntent p = pi(c, r.id);
        boolean exact = true;
        if (Build.VERSION.SDK_INT >= 31) { try { exact = am.canScheduleExactAlarms(); } catch (Throwable t) { exact = false; } }
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, p);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, p);
            return exact;
        } catch (SecurityException se) {
            try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, p); } catch (Exception ignored) { }
            return false;
        }
    }
    static Rem addReminder(Context c, long at, String text) {
        Prefs p = new Prefs(c); int id = p.raw().getInt("rem_seq", 100) + 1; p.put("rem_seq", id);
        Rem r = new Rem(); r.id = id; r.at = at; r.text = text;
        List<Rem> l = reminders(c); l.add(r); saveReminders(c, l);
        schedule(c, r);
        return r;
    }
    static void deleteReminder(Context c, int id) {
        List<Rem> l = reminders(c);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id == id) l.remove(i);
        saveReminders(c, l);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE); if (am != null) am.cancel(pi(c, id));
    }
    static void rescheduleAll(Context c) {
        long now = System.currentTimeMillis(); List<Rem> keep = new ArrayList<>();
        for (Rem r : reminders(c)) if (r.at > now - 60_000) { schedule(c, r); keep.add(r); }
        saveReminders(c, keep);
    }
    static String fmt(long at) { return new SimpleDateFormat("EEE d MMM, HH:mm", new Locale("es", "MX")).format(new Date(at)); }

    static boolean notifAllowed(Context c) {
        return Build.VERSION.SDK_INT < 33 || c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED;
    }
    static void show(Context c, int id, String text) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "Recordatorios de Cielo", NotificationManager.IMPORTANCE_HIGH);
            ch.enableVibration(true); nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent cp = PendingIntent.getActivity(c, id, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle("⏰ " + Persona.name(c) + " te recuerda").setContentText(text)
            .setStyle(new Notification.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(cp)
            .setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        try { nm.notify(id, b.build()); } catch (Exception ignored) { }
    }

    public static final class ReminderReceiver extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            int id = i.getIntExtra("id", -1); String text = null;
            List<Rem> l = reminders(c);
            for (int k = l.size() - 1; k >= 0; k--) if (l.get(k).id == id) { text = l.get(k).text; l.remove(k); }
            saveReminders(c, l);
            if (text != null) show(c, id, text);
        }
    }
    public static final class BootReceiver extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) || "android.intent.action.LOCKED_BOOT_COMPLETED".equals(i.getAction())) rescheduleAll(c);
        }
    }

    // ---------- abrir apps ----------
    static String norm(String s) {
        if (s == null) return "";
        String n = java.text.Normalizer.normalize(s.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replaceAll("[^a-z0-9]", "");
    }
    /** Busca la app instalada por nombre y la abre. Devuelve el nombre encontrado o null. */
    static String openApp(Context c, String name) {
        String want = norm(name); if (want.isEmpty()) return null;
        PackageManager pm = c.getPackageManager();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<android.content.pm.ResolveInfo> apps = pm.queryIntentActivities(q, 0);
        android.content.pm.ResolveInfo best = null; int bestScore = 0; String bestLabel = null;
        for (android.content.pm.ResolveInfo ri : apps) {
            String label = String.valueOf(ri.loadLabel(pm)); String n = norm(label);
            int score = n.equals(want) ? 100 : n.startsWith(want) ? 80 : n.contains(want) ? 60 : want.contains(n) && n.length() >= 3 ? 40 : 0;
            if (score == 0 && norm(ri.activityInfo.packageName).contains(want)) score = 30;
            if (score > bestScore) { bestScore = score; best = ri; bestLabel = label; }
        }
        if (best == null) return null;
        Intent launch = pm.getLaunchIntentForPackage(best.activityInfo.packageName);
        if (launch == null) launch = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(best.activityInfo.packageName, best.activityInfo.name);
        try { c.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return bestLabel; } catch (Exception e) { return null; }
    }

    // ---------- WhatsApp ya escrito (él presiona enviar) ----------
    static boolean whatsapp(Context c, String number, String text) {
        String d = number == null ? "" : number.replaceAll("\\D", "");
        if (d.length() == 10) d = "52" + d;   // México sin lada de país
        if (d.length() < 10) return false;
        String url = "https://wa.me/" + d + (text == null || text.isEmpty() ? "" : "?text=" + Uri.encode(text));
        try { c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; } catch (Exception e) { return false; }
    }

    static boolean setAlarm(Context c, int hour, int min, String msg) {
        try {
            Intent i = new Intent(android.provider.AlarmClock.ACTION_SET_ALARM).putExtra(android.provider.AlarmClock.EXTRA_HOUR, hour)
                .putExtra(android.provider.AlarmClock.EXTRA_MINUTES, min).putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (msg != null && !msg.isEmpty()) i.putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, msg);
            c.startActivity(i); return true;
        } catch (Exception e) { return false; }
    }

    // ---------- pendientes y notas ----------
    static final class Todo { String text; boolean done; }
    static List<Todo> todos(Context c) {
        List<Todo> l = new ArrayList<>();
        try { JSONArray a = new JSONArray(new Prefs(c).str("todos", "[]")); for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); Todo t = new Todo(); t.text = o.optString("t"); t.done = o.optBoolean("d"); l.add(t); } } catch (Exception ignored) { }
        return l;
    }
    static void saveTodos(Context c, List<Todo> l) {
        try { JSONArray a = new JSONArray(); for (Todo t : l) a.put(new JSONObject().put("t", t.text).put("d", t.done)); new Prefs(c).put("todos", a.toString()); } catch (Exception ignored) { }
    }
    static List<String> notes(Context c) {
        List<String> l = new ArrayList<>();
        try { JSONArray a = new JSONArray(new Prefs(c).str("notes", "[]")); for (int i = 0; i < a.length(); i++) l.add(a.getString(i)); } catch (Exception ignored) { }
        return l;
    }
    static void saveNotes(Context c, List<String> l) { new Prefs(c).put("notes", new JSONArray(l).toString()); }

    static int findTodo(List<Todo> l, String q) {
        String n = norm(q); if (n.isEmpty()) return -1;
        for (int i = 0; i < l.size(); i++) if (norm(l.get(i).text).equals(n)) return i;
        for (int i = 0; i < l.size(); i++) if (norm(l.get(i).text).contains(n) || n.contains(norm(l.get(i).text))) return i;
        try { int k = Integer.parseInt(q.trim()) - 1; if (k >= 0 && k < l.size()) return k; } catch (Exception ignored) { }
        return -1;
    }
    static String todoListText(Context c) {
        List<Todo> l = todos(c); if (l.isEmpty()) return "(tu lista de pendientes está vacía)";
        StringBuilder sb = new StringBuilder(); for (int i = 0; i < l.size(); i++) sb.append(i + 1).append(". ").append(l.get(i).done ? "✅ " : "⬜ ").append(l.get(i).text).append('\n');
        return sb.toString().trim();
    }

    /** Bloque para el prompt: cómo pedir acciones y qué pendientes tiene. */
    static String promptBlock(Context c) {
        StringBuilder sb = new StringBuilder();
        sb.append("\n\nAUTOMATIZACIONES (1.8): puedes hacer cosas reales en su cel. Si él te pide una, contesta normal y corto, y AL FINAL de tu respuesta pon en una línea aparte la etiqueta [[ACCION]]{json}[[/ACCION]]. Si no pide nada de esto, no pongas etiqueta. Acciones:\n")
          .append("- Recordatorio con notificación: [[ACCION]]{\"a\":\"recordatorio\",\"texto\":\"sacar la ropa\",\"cuando\":\"2026-12-17 17:00\"}[[/ACCION]] (cuando en formato yyyy-MM-dd HH:mm, hora local; calcula bien \"en 20 min\", \"mañana\", etc. con la fecha y hora actual que te di).\n")
          .append("- Alarma en el reloj del cel: [[ACCION]]{\"a\":\"alarma\",\"hora\":7,\"min\":30,\"texto\":\"despertar\"}[[/ACCION]] (hora 0-23).\n")
          .append("- Abrir una app: [[ACCION]]{\"a\":\"abrir\",\"app\":\"YouTube\"}[[/ACCION]].\n")
          .append("- WhatsApp con mensaje ya escrito (él presiona enviar): [[ACCION]]{\"a\":\"whatsapp\",\"numero\":\"5512345678\",\"texto\":\"voy tarde\"}[[/ACCION]]. Solo si da un número.\n")
          .append("- Pendientes: {\"a\":\"todo_add\",\"texto\":\"...\"}, {\"a\":\"todo_done\",\"texto\":\"...\"}, {\"a\":\"todo_del\",\"texto\":\"...\"}, {\"a\":\"todo_list\"}.\n")
          .append("- Notas: {\"a\":\"nota_add\",\"texto\":\"...\"}, {\"a\":\"nota_list\"}, {\"a\":\"nota_del\",\"texto\":\"...\"}.\n")
          .append("Si falta un dato (hora, número), pregúntaselo y no pongas etiqueta. Nunca digas que mandaste un WhatsApp: solo lo dejas escrito.\n");
        List<Todo> l = todos(c); boolean any = false;
        StringBuilder p = new StringBuilder();
        for (Todo t : l) if (!t.done) { p.append("• ").append(t.text).append('\n'); any = true; }
        if (any) sb.append("SUS PENDIENTES (los guardaste tú; menciónale alguno solo si viene al caso, sin insistir):\n").append(p);
        List<String> ns = notes(c);
        if (!ns.isEmpty()) { sb.append("SUS NOTAS:\n"); for (int i = Math.max(0, ns.size() - 8); i < ns.size(); i++) sb.append("• ").append(ns.get(i)).append('\n'); }
        return sb.toString();
    }

    // ---------- ejecutar la etiqueta del modelo ----------
    static final java.util.regex.Pattern TAG = java.util.regex.Pattern.compile("(?s)\\[\\[?\\s*ACCION\\s*\\]?\\]\\s*(\\{.*?\\})\\s*\\[\\[?\\s*/\\s*ACCION\\s*\\]?\\]?");

    static long parseWhen(String w) {
        if (w == null) return -1;
        w = w.trim().replace('T', ' ');
        for (String f : new String[]{"yyyy-MM-dd HH:mm", "yyyy-MM-dd HH:mm:ss", "dd/MM/yyyy HH:mm"}) {
            try { SimpleDateFormat df = new SimpleDateFormat(f, Locale.US); df.setLenient(false); Date d = df.parse(w.length() > 19 ? w.substring(0, 19) : w); if (d != null) return d.getTime(); } catch (Exception ignored) { }
        }
        return -1;
    }

    /** Ejecuta las etiquetas y las quita del texto. Devuelve notas para él si algo falló. Llamar en el hilo principal. */
    static String run(MainActivity act, String[] textRef) {
        String text = textRef[0]; StringBuilder note = new StringBuilder();
        java.util.regex.Matcher m = TAG.matcher(text);
        List<String> jsons = new ArrayList<>();
        while (m.find()) jsons.add(m.group(1));
        text = TAG.matcher(text).replaceAll("").trim();
        textRef[0] = text;
        for (String js : jsons) {
            try {
                JSONObject o = new JSONObject(js); String a = o.optString("a");
                if (a.equals("recordatorio")) {
                    long at = parseWhen(o.optString("cuando")); String t = o.optString("texto", "Recordatorio");
                    if (at <= 0) { note.append("\n⏰ No entendí la hora del recordatorio. Dímela otra vez, porfa."); continue; }
                    if (at < System.currentTimeMillis() - 60_000) { note.append("\n⏰ Esa hora ya pasó. ¿Me dices otra?"); continue; }
                    addReminder(act, at, t);
                    act.askNotifPermission();
                    note.append("\n⏰ Recordatorio guardado: ").append(t).append(" · ").append(fmt(at));
                    if (!notifAllowed(act)) note.append(" (activa las notificaciones para que te llegue)");
                } else if (a.equals("alarma")) {
                    int hh = o.optInt("hora", -1), mm = o.optInt("min", 0);
                    if (hh < 0 || hh > 23) { note.append("\n⏰ No entendí la hora de la alarma."); continue; }
                    if (!setAlarm(act, hh, mm, o.optString("texto", ""))) note.append("\n⏰ No encontré la app de reloj.");
                } else if (a.equals("abrir")) {
                    String app = o.optString("app"); String got = openApp(act, app);
                    if (got == null) note.append("\n📱 No encontré la app \"").append(app).append("\" instalada.");
                } else if (a.equals("whatsapp")) {
                    if (!whatsapp(act, o.optString("numero"), o.optString("texto"))) note.append("\n💬 No pude abrir WhatsApp con ese número.");
                    else note.append("\n💬 Te dejé el WhatsApp escrito; tú solo presiona enviar.");
                } else if (a.equals("todo_add")) {
                    String t = o.optString("texto").trim(); if (t.isEmpty()) continue;
                    List<Todo> l = todos(act); Todo x = new Todo(); x.text = t; l.add(x); saveTodos(act, l);
                } else if (a.equals("todo_done") || a.equals("todo_del")) {
                    List<Todo> l = todos(act); int k = findTodo(l, o.optString("texto"));
                    if (k < 0) { note.append("\n📝 No encontré ese pendiente."); continue; }
                    if (a.equals("todo_done")) l.get(k).done = true; else l.remove(k);
                    saveTodos(act, l);
                } else if (a.equals("todo_list")) {
                    note.append("\n📝 Tus pendientes:\n").append(todoListText(act));
                } else if (a.equals("nota_add")) {
                    String t = o.optString("texto").trim(); if (t.isEmpty()) continue;
                    List<String> l = notes(act); l.add(t); saveNotes(act, l);
                } else if (a.equals("nota_del")) {
                    List<String> l = notes(act); String q = norm(o.optString("texto")); boolean rm = false;
                    for (int i = l.size() - 1; i >= 0; i--) if (!q.isEmpty() && norm(l.get(i)).contains(q)) { l.remove(i); rm = true; break; }
                    saveNotes(act, l); if (!rm) note.append("\n🗒️ No encontré esa nota.");
                } else if (a.equals("nota_list")) {
                    List<String> l = notes(act); note.append("\n🗒️ Tus notas:");
                    if (l.isEmpty()) note.append(" (vacías)"); for (String n : l) note.append("\n• ").append(n);
                }
            } catch (Exception e) { /* etiqueta mal formada: se ignora */ }
        }
        return note.toString();
    }
}
