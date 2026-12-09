package com.kiraai.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Notas rápidas ("Kira, anota: ...") y recordatorios con notificación (sin servidor). */
public final class Notes {
    private Notes() {}
    public static final class Note { public long t; public String text; public long remindAt; }
    public static List<Note> list(Context c) {
        List<Note> l = new ArrayList<>();
        try { JSONArray a = new JSONArray(new Prefs(c).str("notes", "[]"));
            for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); Note n = new Note(); n.t = o.optLong("t"); n.text = o.optString("x"); n.remindAt = o.optLong("r"); l.add(n); } } catch (Exception ignored) { }
        return l;
    }
    static void store(Context c, List<Note> l) {
        JSONArray a = new JSONArray();
        try { for (Note n : l) a.put(new JSONObject().put("t", n.t).put("x", n.text).put("r", n.remindAt)); } catch (Exception ignored) { }
        new Prefs(c).put("notes", a.toString());
    }
    public static Note add(Context c, String text, long remindAt) {
        List<Note> l = list(c); Note n = new Note(); n.t = System.currentTimeMillis(); n.text = text; n.remindAt = remindAt;
        l.add(n); while (l.size() > 200) l.remove(0); store(c, l); return n;
    }
    public static void delete(Context c, long t) { List<Note> l = list(c); for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).t == t) { if (l.get(i).remindAt > 0) cancel(c, t); l.remove(i); } store(c, l); }
    public static String fmt(long ms) { return new SimpleDateFormat("d MMM HH:mm", new Locale("es", "MX")).format(new Date(ms)); }

    public static void remind(Context c, String text, int minutes) {
        long at = System.currentTimeMillis() + minutes * 60_000L;
        Note n = add(c, "⏰ " + text, at);
        schedule(c, n.t, text, at);
    }
    static void schedule(Context c, long id, String text, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent p = pi(c, id, text);
        boolean exact = android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
        } catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p); }
    }
    static PendingIntent pi(Context c, long id, String text) {
        Intent i = new Intent(c, Receiver.class).putExtra("text", text).putExtra("id", id);
        return PendingIntent.getBroadcast(c, (int) (id & 0x7fffffff), i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static void cancel(Context c, long id) { ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(pi(c, id, "")); }

    public static class Receiver extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent in) {
            if (Intent.ACTION_BOOT_COMPLETED.equals(in.getAction())) {
                long now = System.currentTimeMillis();
                for (Note x : list(c)) if (x.remindAt > now) schedule(c, x.t, x.text.replaceFirst("^⏰ ", ""), x.remindAt);
                return;
            }
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel("kira_rec", "Recordatorios de Kira", NotificationManager.IMPORTANCE_HIGH));
            PendingIntent open = PendingIntent.getActivity(c, 7, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
            String text = in.getStringExtra("text");
            String[] vz = Humano.reminderNotif(Humano.eff(new Prefs(c)), text); String body = vz[1];
            Notification n = new Notification.Builder(c, "kira_rec").setSmallIcon(R.drawable.ic_eye).setContentTitle(vz[0])
                    .setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(open).build();
            nm.notify((int) (in.getLongExtra("id", 1) & 0x7fffffff), n);
            KiraLog.add("⏰ Recordatorio: " + text);
        }
    }
}
