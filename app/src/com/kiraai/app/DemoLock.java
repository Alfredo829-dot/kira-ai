package com.kiraai.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;

import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Candado de la DEMO: cuenta solo el tiempo con el chat abierto en pantalla (sumando sesiones).
 * - Reloj: SystemClock.elapsedRealtime() (no se puede adelantar/atrasar desde Ajustes → la hora del cel no importa).
 * - Id: SHA-256(ANDROID_ID + sal) → anónimo, sin email. ANDROID_ID no cambia al desinstalar/reinstalar
 *   (mientras sea la misma firma y el mismo cel, Android 8+); solo cambia con un reset de fábrica.
 * - Nube: Cfg.DEMO_DB + id guarda los ms usados; se toma siempre el MAYOR entre lo local y la nube.
 * - Instalación nueva sin internet: no arranca hasta revisar la nube una vez (falla cerrado).
 */
final class DemoLock {
    interface Listener { void onDemo(int state, long leftMs); }
    static final int OK = 0, CHECKING = 1, NEED_NET = 2, LOCKED = 3;
    private final Context c; private final SharedPreferences sp; private final Listener l; private final Handler h = new Handler(Looper.getMainLooper());
    private final String id; private long used, lastTick, lastPush; private boolean verified, running, checking, pushing; private int state = CHECKING;

    DemoLock(Context ctx, Listener listener) {
        c = ctx.getApplicationContext(); l = listener; sp = c.getSharedPreferences("demo", Context.MODE_PRIVATE);
        used = sp.getLong("used", 0); verified = sp.getBoolean("verified", false); id = makeId(c);
    }
    static long limitMs() { return Cfg.DEMO_MIN * 60_000L; }
    long left() { return Math.max(0, limitMs() - used); }
    int state() { return state; }
    boolean locked() { return state == LOCKED || used >= limitMs(); }

    static String makeId(Context c) {
        String aid = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ANDROID_ID);
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(("kira-demo-v1|" + aid + "|" + Cfg.DEMO_SALT).getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder("kirademo-"); for (int i = 0; i < 16; i++) sb.append(String.format(Locale.US, "%02x", d[i])); return sb.toString();
        } catch (Exception e) { return "kirademo-" + aid; }
    }

    void resume() {
        running = true; lastTick = SystemClock.elapsedRealtime();
        if (used >= limitMs()) { set(LOCKED); push(); return; }
        if (!verified) { check(); return; }
        set(OK); h.removeCallbacks(tick); h.postDelayed(tick, 5000);
        if (Ai.online(c)) pullAsync();
    }
    void pause() { if (!running) return; accrue(); running = false; h.removeCallbacks(tick); save(); push(); }
    void retry() { check(); }

    private final Runnable tick = new Runnable() { @Override public void run() {
        if (!running) return; accrue(); save();
        long now = SystemClock.elapsedRealtime();
        if (used >= limitMs()) { set(LOCKED); push(); return; }
        if (now - lastPush > 60_000) push();
        l.onDemo(state, left());
        h.postDelayed(this, 5000);
    } };
    private void accrue() {
        if (state != OK) { lastTick = SystemClock.elapsedRealtime(); return; }
        long now = SystemClock.elapsedRealtime(); long d = now - lastTick; lastTick = now;
        if (d > 0) used += Math.min(d, 30_000);   // tope por tick (si el cel durmió con la app abierta)
    }
    private void save() { sp.edit().putLong("used", used).putBoolean("verified", verified).commit(); }
    private void set(int s) { state = s; if (s != OK) h.removeCallbacks(tick); l.onDemo(s, left()); }

    /** Primera vez en esta instalación: hay que leer la nube sí o sí. */
    private void check() {
        if (checking) return; checking = true; set(CHECKING);
        new Thread(() -> {
            long cloud = read();
            h.post(() -> {
                checking = false;
                if (cloud < 0) { set(NEED_NET); return; }
                used = Math.max(used, cloud); verified = true; save();
                if (used >= limitMs()) { set(LOCKED); push(); return; }
                set(OK); lastTick = SystemClock.elapsedRealtime();
                if (running) { h.removeCallbacks(tick); h.postDelayed(tick, 5000); }
                push();
            });
        }).start();
    }
    private void pullAsync() {
        new Thread(() -> { long cloud = read(); if (cloud > 0) h.post(() -> { if (cloud > used) { used = cloud; save(); if (used >= limitMs()) set(LOCKED); else l.onDemo(state, left()); } }); }).start();
    }
    private synchronized void push() {
        if (pushing) return; pushing = true;   // 2.1: un solo envío a la nube a la vez
        lastPush = SystemClock.elapsedRealtime(); final long v = used;
        new Thread(() -> { try { long cloud = read(); if (cloud < 0 || cloud < v) write(Math.max(v, Math.max(cloud, 0))); } finally { synchronized (DemoLock.this) { pushing = false; } } }).start();
    }
    /** ms en la nube; 0 si no existe; -1 si no hay conexión/error. */
    private long read() {
        HttpURLConnection k = null;
        try {
            k = (HttpURLConnection) new URL(Cfg.DEMO_DB + id).openConnection(); k.setConnectTimeout(10_000); k.setReadTimeout(10_000);
            int code = k.getResponseCode(); if (code == 404) return 0; if (code != 200) return -1;
            byte[] b = new byte[256]; int n = 0, r; java.io.InputStream in = k.getInputStream(); while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r; in.close(); String s = n <= 0 ? "" : new String(b, 0, n, "UTF-8").trim();
            s = s.replaceAll("[^0-9]", ""); if (s.isEmpty()) return 0;
            return Long.parseLong(s.length() > 15 ? s.substring(0, 15) : s);
        } catch (Exception e) { return -1; } finally { if (k != null) k.disconnect(); }
    }
    private void write(long v) {
        HttpURLConnection k = null;
        try {
            k = (HttpURLConnection) new URL(Cfg.DEMO_DB + id).openConnection(); k.setConnectTimeout(10_000); k.setReadTimeout(10_000);
            k.setRequestMethod("POST"); k.setDoOutput(true); k.setRequestProperty("Content-Type", "text/plain");
            k.getOutputStream().write(String.valueOf(v).getBytes("UTF-8")); k.getOutputStream().close();
            android.util.Log.i("KiraDemo", "nube " + k.getResponseCode() + " usado=" + v / 1000 + "s");
        } catch (Exception e) { android.util.Log.w("KiraDemo", "sin nube: " + e.getClass().getSimpleName()); } finally { if (k != null) k.disconnect(); }
    }
}
