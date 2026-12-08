package com.kiraai.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Ojos (lee el texto de la pantalla) y manos (toca, desliza, escribe) con confirmación. */
public class HandsService extends AccessibilityService {
    public static volatile HandsService instance;
    static volatile String lastPkg, lastScreen = "";
    static volatile long lastScreenT;
    static final String CH = "kira_manos";
    static final int NID = 41;
    private final Handler h = new Handler(Looper.getMainLooper());
    private View card;
    private long lastDump;

    @Override protected void onServiceConnected() { instance = this; postNotif(); }
    @Override public boolean onUnbind(Intent i) { instance = null; hideCard(); cancelNotif(); return super.onUnbind(i); }
    @Override public void onDestroy() { instance = null; cancelNotif(); super.onDestroy(); }
    @Override public void onInterrupt() { }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getPackageName() == null) return;
        String pkg = e.getPackageName().toString();
        if (pkg.equals(getPackageName()) || pkg.equals("com.android.systemui")) return;
        if (e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) lastPkg = pkg;
        if (new Prefs(this).handsPaused()) return;
        long now = System.currentTimeMillis();
        if (now - lastDump < 800) return;
        lastDump = now;
        try { AccessibilityNodeInfo r = getRootInActiveWindow(); if (r != null && r.getPackageName() != null && !r.getPackageName().toString().equals(getPackageName())) { lastPkg = r.getPackageName().toString(); lastScreen = dump(r); lastScreenT = now; } } catch (Exception ignored) { }
    }

    static String label(Context c, String pkg) {
        if (pkg == null) return null;
        try { PackageManager pm = c.getPackageManager(); ApplicationInfo ai = pm.getApplicationInfo(pkg, 0); return pm.getApplicationLabel(ai).toString(); } catch (Exception e) { return null; }
    }
    public static String currentAppLabel(Context c) {
        HandsService s = instance; String pkg = null;
        if (s != null) { try { AccessibilityNodeInfo r = s.getRootInActiveWindow(); if (r != null && r.getPackageName() != null) pkg = r.getPackageName().toString(); } catch (Exception ignored) { } }
        if (pkg == null) pkg = lastPkg;
        if (pkg == null || pkg.equals(c.getPackageName()) || pkg.contains("launcher")) return pkg != null && pkg.equals(c.getPackageName()) ? "Kira" : null;
        return label(c, pkg);
    }
    /** Texto de la última pantalla que no es Kira (para que la IA "vea" sin foto). */
    public static String screenContext(Context c) {
        if (instance == null || new Prefs(c).handsPaused() || lastScreen.isEmpty() || System.currentTimeMillis() - lastScreenT > 10 * 60_000) return "";
        String app = label(c, lastPkg);
        return "\n[Texto que había en su pantalla hace poco" + (app != null ? " (app " + app + ")" : "") + ", úsalo solo si viene al caso; [b]=botón tocable con su centro x,y]:\n" + lastScreen;
    }
    static String dump(AccessibilityNodeInfo root) {
        StringBuilder sb = new StringBuilder(); List<AccessibilityNodeInfo> st = new ArrayList<>(); st.add(root); int n = 0;
        while (!st.isEmpty() && n < 90 && sb.length() < 2600) {
            AccessibilityNodeInfo x = st.remove(0); if (x == null) continue;
            CharSequence t = x.getText() != null && x.getText().length() > 0 ? x.getText() : x.getContentDescription();
            if (t != null && t.toString().trim().length() > 0 && x.isVisibleToUser()) {
                Rect b = new Rect(); x.getBoundsInScreen(b); String s = t.toString().replace('\n', ' ').trim(); if (s.length() > 80) s = s.substring(0, 80) + "…";
                sb.append(x.isClickable() || x.isEditable() ? (x.isEditable() ? "[campo] " : "[b] ") : "").append(s);
                if (x.isClickable() || x.isEditable()) sb.append(" (").append(b.centerX()).append(',').append(b.centerY()).append(')');
                sb.append('\n'); n++;
            }
            for (int i = 0; i < x.getChildCount(); i++) st.add(x.getChild(i));
        }
        return sb.toString();
    }

    // ---------------- acciones ----------------
    private List<AccessibilityNodeInfo> roots() {
        List<AccessibilityNodeInfo> l = new ArrayList<>();
        try { for (AccessibilityWindowInfo w : getWindows()) { if (w.getType() == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue; AccessibilityNodeInfo r = w.getRoot(); if (r != null) l.add(r); } } catch (Exception ignored) { }
        if (l.isEmpty()) { AccessibilityNodeInfo r = getRootInActiveWindow(); if (r != null) l.add(r); }
        return l;
    }
    private AccessibilityNodeInfo findByText(String text) {
        String want = Actions.norm(text); AccessibilityNodeInfo partial = null;
        for (AccessibilityNodeInfo r : roots()) {
            List<AccessibilityNodeInfo> st = new ArrayList<>(); st.add(r);
            while (!st.isEmpty()) {
                AccessibilityNodeInfo x = st.remove(0); if (x == null) continue;
                String a = Actions.norm(x.getText() == null ? "" : x.getText().toString()), d = Actions.norm(x.getContentDescription() == null ? "" : x.getContentDescription().toString());
                if (x.isVisibleToUser() && (a.equals(want) || d.equals(want))) return x;
                if (partial == null && x.isVisibleToUser() && want.length() > 1 && (a.contains(want) || d.contains(want))) partial = x;
                for (int i = 0; i < x.getChildCount(); i++) st.add(x.getChild(i));
            }
        }
        return partial;
    }
    private boolean tapXY(float x, float y) {
        Path p = new Path(); p.moveTo(x, y);
        return dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null);
    }
    private boolean swipe(String dir) {
        DisplayMetrics m = getResources().getDisplayMetrics(); float w = m.widthPixels, hh = m.heightPixels;
        float x1 = w / 2, y1 = hh / 2, x2 = x1, y2 = y1;
        switch (dir == null ? "arriba" : Actions.norm(dir)) {
            case "abajo": y1 = hh * 0.3f; y2 = hh * 0.75f; break;
            case "izquierda": x1 = w * 0.85f; x2 = w * 0.15f; break;
            case "derecha": x1 = w * 0.15f; x2 = w * 0.85f; break;
            default: y1 = hh * 0.75f; y2 = hh * 0.3f;
        }
        Path p = new Path(); p.moveTo(x1, y1); p.lineTo(x2, y2);
        return dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 350)).build(), null, null);
    }
    /** Ejecuta una acción aprobada. null = bien. */
    public String perform(JSONObject a) {
        String t = a.optString("tipo");
        switch (t) {
            case "atras": return performGlobalAction(GLOBAL_ACTION_BACK) ? null : "No pude ir atrás.";
            case "inicio": return performGlobalAction(GLOBAL_ACTION_HOME) ? null : "No pude ir al inicio.";
            case "recientes": return performGlobalAction(GLOBAL_ACTION_RECENTS) ? null : "No pude abrir recientes.";
            case "deslizar": return swipe(a.optString("dir")) ? null : "No pude deslizar.";
            case "tocar_xy": return tapXY(a.optInt("x"), a.optInt("y")) ? null : "No pude tocar ahí.";
            case "tocar": {
                AccessibilityNodeInfo n = findByText(a.optString("texto"));
                if (n == null) return "No encontré '" + a.optString("texto") + "' en la pantalla.";
                AccessibilityNodeInfo c = n; int up = 0;
                while (c != null && !c.isClickable() && up < 6) { c = c.getParent(); up++; }
                if (c != null && c.isClickable() && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return null;
                Rect b = new Rect(); n.getBoundsInScreen(b); return tapXY(b.centerX(), b.centerY()) ? null : "No pude tocar '" + a.optString("texto") + "'.";
            }
            case "escribir": {
                AccessibilityNodeInfo f = null;
                for (AccessibilityNodeInfo r : roots()) { f = r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT); if (f != null && f.isEditable()) break; f = null; }
                if (f == null) for (AccessibilityNodeInfo r : roots()) { f = firstEditable(r); if (f != null) break; }
                if (f == null) return "No hay dónde escribir en esta pantalla.";
                Bundle b = new Bundle(); b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, a.optString("texto"));
                return f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b) ? null : "No pude escribir.";
            }
        }
        return "Acción desconocida.";
    }
    private AccessibilityNodeInfo firstEditable(AccessibilityNodeInfo r) {
        List<AccessibilityNodeInfo> st = new ArrayList<>(); st.add(r);
        while (!st.isEmpty()) { AccessibilityNodeInfo x = st.remove(0); if (x == null) continue; if (x.isEditable() && x.isVisibleToUser()) return x; for (int i = 0; i < x.getChildCount(); i++) st.add(x.getChild(i)); }
        return null;
    }

    // ---------------- tarjeta de confirmación encima de cualquier app ----------------
    public void showCard(String q, Runnable yes, Runnable no) {
        h.post(() -> {
            removeCardNow();
            Context c = this; LinearLayout box = Ui.col(c);
            box.setBackground(Ui.round(0xF0201628, Ui.dp(c, 18), Ui.dp(c, 1), 0xFFB65CFF));
            int p = Ui.dp(c, 14); box.setPadding(p, p, p, p);
            TextView t = Ui.text(c, "😈 " + q, 16, Color.WHITE); box.addView(t);
            LinearLayout r = Ui.row(c); r.setGravity(Gravity.END);
            Button bn = Ui.button(c, "No", 0xFF3A3340), by = Ui.button(c, "Permitir", 0xFF8A2BE2);
            LinearLayout.LayoutParams lp = Ui.lpm(c, -2, -2, 10); lp.leftMargin = Ui.dp(c, 10);
            r.addView(bn, Ui.lpm(c, -2, -2, 10)); r.addView(by, lp); box.addView(r);
            bn.setOnClickListener(v -> { removeCardNow(); no.run(); });
            by.setOnClickListener(v -> { removeCardNow(); h.postDelayed(yes, 250); }); // se quita la tarjeta antes de tocar
            WindowManager.LayoutParams wl = new WindowManager.LayoutParams(-1, -2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
            wl.gravity = Gravity.TOP; wl.y = Ui.dp(c, 60); wl.horizontalMargin = 0.03f;
            try { ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(box, wl); card = box; } catch (Exception e) { no.run(); }
        });
    }
    public void hideCard() { h.post(this::removeCardNow); }
    private void removeCardNow() { if (card != null) { try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(card); } catch (Exception ignored) { } card = null; } }

    // ---------------- notificación fija con "Pausar manos" ----------------
    static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm.getNotificationChannel(CH) == null) nm.createNotificationChannel(new NotificationChannel(CH, "Manos y ojos de Kira", NotificationManager.IMPORTANCE_LOW));
        }
    }
    void postNotif() { postNotif(this); }
    static void postNotif(Context c) {
        if (instance == null) return;
        ensureChannel(c); boolean paused = new Prefs(c).handsPaused();
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent toggle = PendingIntent.getBroadcast(c, 1, new Intent(c, ToggleReceiver.class).setAction(ToggleReceiver.TOGGLE), fl);
        PendingIntent look = PendingIntent.getBroadcast(c, 2, new Intent(c, ToggleReceiver.class).setAction(ToggleReceiver.LOOK), fl);
        PendingIntent open = PendingIntent.getActivity(c, 3, new Intent(c, MainActivity.class), fl);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_hand).setContentTitle(paused ? "✋ Manos de Kira en PAUSA" : "✋ Manos de Kira activas")
                .setContentText(paused ? "No toca nada. Toca Reanudar cuando quieras." : "Pide permiso antes de cada toque. Apágalas al jugar Free Fire.")
                .setOngoing(true).setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, paused ? "▶ Reanudar manos" : "⏸ Pausar manos", toggle).build())
                .addAction(new Notification.Action.Builder(null, "👁 Mirar pantalla", look).build());
        try { c.getSystemService(NotificationManager.class).notify(NID, b.build()); } catch (Exception ignored) { }
    }
    void cancelNotif() { try { getSystemService(NotificationManager.class).cancel(NID); } catch (Exception ignored) { } }
    public static void dismissShade() { HandsService s = instance; if (s != null && Build.VERSION.SDK_INT >= 31) s.performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE); }
}
