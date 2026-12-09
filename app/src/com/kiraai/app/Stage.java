package com.kiraai.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;

/**
 * Escenario: el fondo se queda QUIETO; solo Kira se mueve tipo Live2D con una malla (drawBitmapMesh) sobre su recorte:
 * respira (hombros/pecho), ladea la cabeza desde el cuello (la cara es rígida, nunca se deforma), el pelo se mece
 * con retraso, parpadea con párpados de su misma máscara y abre tantito la boca cuando escribe o habla.
 * Pesos por vértice en res/raw/kira_rig.bin (art/make12.py). Se apaga en pausa o con el switch.
 */
public class Stage extends View {
    // espacio de diseño = el mismo de 1.0 (1080x2340), la capa de Kira va en (0,170)
    static final float DW = 1080, DH = 2340, LAYER_Y = 170, PIVOT_X = 540, PIVOT_Y = 2068;
    static final float[][] EYES = {{456, 576}, {660, 561}};
    /** id, nombre, color centro, color orilla, acento, partículas */
    public static final Object[][] THEMES = {
        {"noche", "🌙 Noche morada", 0xFF3A1C48, 0xFF0A060E, 0xFFB65CFF, "polvo"},
        {"neon", "💗 Neón rosa", 0xFF5A1450, 0xFF0C0412, 0xFFFF5FD2, "chispas"},
        {"pasion", "❤️ Rojo pasión", 0xFF5A0E1E, 0xFF0E0408, 0xFFFF4D6D, "corazones"},
        {"lluvia", "🌧 Noche lluviosa", 0xFF162440, 0xFF05080F, 0xFF6FB7FF, "lluvia"},
        {"oro", "✨ Oro oscuro", 0xFF46300F, 0xFF0C0804, 0xFFFFC857, "polvo"},
        {"bosque", "🌿 Luciérnagas", 0xFF103428, 0xFF040C0A, 0xFF5FFFB0, "luces"},
        {"nieve", "❄️ Nieve", 0xFF2A3040, 0xFF08090E, 0xFFDDE6FF, "nieve"},
    };
    public static Object[] theme(String id) { for (Object[] t : THEMES) if (t[0].equals(id)) return t; return THEMES[0]; }
    public static int accent(String id) { return (int) theme(id)[4]; }

    private Bitmap kira, bgCache, still; private int bgHour = -1; private final Paint pBmp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG), pFx = new Paint(Paint.ANTI_ALIAS_FLAG), pBg = new Paint();
    private final Paint pEmoji = new Paint(Paint.ANTI_ALIAS_FLAG), pVig = new Paint();
    private Object[] th = THEMES[0]; private boolean running, animate = true;
    private long t0 = SystemClock.uptimeMillis(), nextBlink = 2500, blinkAt = -1, doubleAt = -1, lastFrame;
    private float excite; // 0..1: sube cuando escribe o habla
    private boolean busy;
    private final Random rnd = new Random();
    private static final class P { float x, y, vx, vy, r, a, life, age; String emoji; }
    private final List<P> parts = new ArrayList<>(), bursts = new ArrayList<>();

    public Stage(Context c) {
        super(c);
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false;
        kira = BitmapFactory.decodeResource(getResources(), R.drawable.kira_layer, o);
        pEmoji.setTextAlign(Paint.Align.CENTER);
        try { loadRig(o); } catch (Exception e) { android.util.Log.w("KiraRig", "sin rig: " + e); rigOk = false; }
    }

    // ================= rig (malla) =================
    private int cols, rows; private float px, py; private boolean rigOk;
    private float[] rx, ry, wHead, wHair, wRise, wChest, wJaw, hLen, wTorso, wHip, wShrug, wArm, verts;
    private final Bitmap[][] lids = new Bitmap[2][3]; private final float[][] lidAt = new float[2][2];
    static final float HIPX = 540f, HIPY = 1450f;                       // pivote del torso (cadera), en coords de la capa
    static final float[][] ROOTS = {{215f, 200f}, {870f, 170f}};        // raíz de cada coleta
    private void loadRig(BitmapFactory.Options o) throws Exception {
        byte[] all; try (InputStream is = getResources().openRawResource(R.raw.kira_rig)) { all = new byte[is.available()]; new DataInputStream(is).readFully(all); }
        ByteBuffer bb = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN);
        cols = bb.getInt(); rows = bb.getInt(); px = bb.getInt(); py = bb.getInt();
        int n = (cols + 1) * (rows + 1);
        rx = new float[n]; ry = new float[n]; wHead = new float[n]; wHair = new float[n]; wRise = new float[n]; wChest = new float[n]; wJaw = new float[n]; hLen = new float[n];
        wTorso = new float[n]; wHip = new float[n]; wShrug = new float[n]; wArm = new float[n]; verts = new float[n * 2];
        float bw = kira.getWidth(), bh = kira.getHeight();
        for (int j = 0, i = 0; j <= rows; j++) for (int k = 0; k <= cols; k++, i++) {
            rx[i] = bw * k / cols; ry[i] = bh * j / rows;
            wHead[i] = u8(bb); wHair[i] = u8(bb); wRise[i] = u8(bb); wChest[i] = u8(bb); wJaw[i] = u8(bb); hLen[i] = u8(bb);
            wTorso[i] = u8(bb); wHip[i] = u8(bb); wShrug[i] = u8(bb); wArm[i] = u8(bb);
        }
        for (int e = 0; e < 2; e++) { lidAt[e][0] = bb.getInt(); lidAt[e][1] = bb.getInt(); }
        int[][] ids = {{R.drawable.kira_lid_l1, R.drawable.kira_lid_l2, R.drawable.kira_lid_l3}, {R.drawable.kira_lid_r1, R.drawable.kira_lid_r2, R.drawable.kira_lid_r3}};
        for (int e = 0; e < 2; e++) for (int k = 0; k < 3; k++) lids[e][k] = BitmapFactory.decodeResource(getResources(), ids[e][k], o);
        rigOk = true;
    }
    private static float u8(ByteBuffer bb) { return (bb.get() & 0xFF) / 255f; }
    // humor -> {id, inclinación máx (°), sesgo (°), mirar cada min s, max s, periodo respiración s, viento pelo, cabeceo px, energía, parpadeo lento %}
    private static final Object[][] MOODS = {
        {"auto", 3.0f, 0f, 2.6f, 5.5f, 4.0f, 1.0f, 3f, 1.0f, 6f}, {"traviesa", 3.8f, 0.8f, 1.8f, 4.0f, 3.8f, 1.2f, 4f, 1.2f, 4f},
        {"intensa", 2.2f, 0f, 3.2f, 6.5f, 4.8f, 0.8f, 2.5f, 1.0f, 10f}, {"tierna", 3.2f, 1.4f, 3.0f, 6.0f, 4.4f, 0.9f, 2.5f, 0.85f, 35f},
        {"sarcastica", 3.0f, -0.9f, 2.0f, 5.0f, 4.0f, 1.0f, 3f, 1.0f, 8f}, {"misteriosa", 1.8f, 0f, 4.0f, 8.0f, 5.0f, 0.7f, 1.5f, 0.6f, 40f},
        {"celosa", 2.6f, -0.5f, 1.6f, 3.6f, 3.4f, 1.1f, 3f, 1.1f, 4f}, {"mandona", 1.8f, 0f, 3.5f, 7.0f, 4.2f, 0.8f, -2.5f, 0.8f, 6f},
        {"chismosa", 3.6f, 0f, 1.5f, 3.4f, 3.8f, 1.2f, 3.5f, 1.25f, 4f},
    };
    private Object[] mood = MOODS[0];
    // ---- Kira 3D (v1.5): si está prendida, Stage solo pinta el fondo/partículas y le reenvía todo al 3D ----
    private Kira3D k3;
    public void attach3D(Kira3D k) { k3 = k; if (k != null) { k.js("kira.setMood(" + Kira3D.q(moodRaw) + ")"); k.js("kira.setMotion(" + motionLvl + ")"); k.js("kira.setAnimate(" + animate + ")"); k.js("kira.setRunning(" + running + ")"); } invalidate(); }
    public boolean use3D() { return k3 != null && k3.ok(); }
    private String moodRaw = "auto";
    public void setMood(String id) { moodRaw = id == null ? "auto" : id; setMood0(id); if (use3D()) k3.js("kira.setMood(" + Kira3D.q(moodRaw) + ")"); }
    private void setMood0(String id) { for (Object[] m : MOODS) if (m[0].equals(id)) { mood = m; return; } mood = MOODS[0]; }
    public String mood() { return (String) mood[0]; }
    private BooleanSupplier talk; public void setTalk(BooleanSupplier t) { talk = t; }
    private boolean particles; public void setParticles(boolean p) { particles = p; parts.clear(); invalidate(); }
    private float motionMul = 1f;
    /** 0 suave, 1 normal, 2 vivo */
    private int motionLvl = 1;
    public void setMotion(int level) { motionLvl = level; if (use3D()) k3.js("kira.setMotion(" + level + ")"); motionMul = level <= 0 ? 0.6f : level >= 2 ? 1.45f : 1f; }
    // estado de la animación
    private float tiltF, tiltFV, nodF, nodFV, breathPh, jaw, jawT; private long nextJaw;
    private float lookFrom, lookTo, nodFrom, nodTo, lookStart, lookDur = 1f, nextLookT, tNow, lastEvent, nextBored = 32f, nextShrug = 18f;
    private float armS, armSV;
    private final float[][] hx = new float[2][3], hy = new float[2][3], hvx = new float[2][3], hvy = new float[2][3];
    private final Matrix headM = new Matrix(); private final Paint pLid = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private static float f(Object o) { return (Float) o; }

    // ================= gestos (un tiro, entran y salen suave) =================
    private static final class G { String id; float t0, dur, side; }
    private final List<G> gs = new ArrayList<>();
    private static float dur(String id) {
        switch (id) { case "atencion": return 1.6f; case "risa": return 1.9f; case "coqueta": return 3.2f; case "celosa": return 2.2f; case "triste": return 3.0f;
            case "reaccion": return 1.0f; case "tap_cabeza": return 1.1f; case "tap_pelo": return 1.4f; case "tap_cuerpo": return 1.3f; case "mirar": return 4.2f;
            case "estirarse": return 3.0f; case "hombros": return 1.3f; default: return 1.2f; }
    }
    public void gesture(String id) { gesture(id, rnd.nextBoolean() ? 1f : -1f); }
    public void gesture(String id, float side) {
        if (use3D()) { if (animate) k3.js("kira.gesture(" + Kira3D.q(id) + "," + side + ")"); return; }
        if (!animate || !rigOk) return;
        for (int i = gs.size() - 1; i >= 0; i--) if (gs.get(i).id.equals(id)) gs.remove(i);
        while (gs.size() > 3) gs.remove(0);
        G g = new G(); g.id = id; g.t0 = tNow; g.dur = dur(id); g.side = side; gs.add(g); lastEvent = tNow;
        if (id.equals("tap_cabeza") || id.equals("tap_cuerpo") || id.equals("celosa")) { blinkAt = -1; nextBlink = (long) (tNow * 1000) + 60; }
        if (id.equals("tap_pelo")) { int sd = side < 0 ? 0 : 1; hvx[sd][2] += 260f * (sd == 0 ? -1 : 1); hvx[sd][1] += 140f * (sd == 0 ? -1 : 1); hvy[sd][2] -= 60f; }
        invalidate();
    }
    /** Toque sobre Kira (coords de pantalla). Regresa false si tocaste el fondo. */
    public boolean tap(float sx, float sy) {
        if (use3D()) return animate && getWidth() > 0 && k3.tap(sx / getWidth(), sy / getHeight());
        if (!rigOk || !animate || s == 0) return false;
        float lx = (sx - ox) / s, ly = (sy - oy) / s - LAYER_Y;
        if (lx < 0 || ly < 0 || lx >= kira.getWidth() || ly >= kira.getHeight()) return false;
        if (((kira.getPixel((int) lx, (int) ly) >>> 24) & 0xFF) < 90) return false;
        int k = Math.round(lx / kira.getWidth() * cols), j = Math.round(ly / kira.getHeight() * rows), i = j * (cols + 1) + k;
        float side = lx < px ? -1f : 1f;
        if (wHead[i] > 0.5f) gesture("tap_cabeza", side); else if (wHair[i] > 0.35f) gesture("tap_pelo", side); else gesture("tap_cuerpo", side);
        return true;
    }
    private static float ss(float a, float b, float x) { float t = Math.max(0f, Math.min(1f, (x - a) / (b - a))); return t * t * (3 - 2 * t); }
    private static float env(float u, float a, float b) { return ss(0f, a, u) * (1f - ss(b, 1f, u)); }
    private static float bump(float u, float a, float b) { return ss(a, a + 0.12f, u) * (1f - ss(b - 0.12f, b, u)); }
    private float gTilt, gNod, gHdx, gShrug, gLean, gHip, gJaw;
    private void gestures(float t) {
        gTilt = gNod = gHdx = gShrug = gLean = gHip = gJaw = 0f;
        float E = f(mood[8]) * motionMul;
        for (int i = gs.size() - 1; i >= 0; i--) {
            G g = gs.get(i); float tl = t - g.t0, u = tl / g.dur;
            if (u >= 1f) { gs.remove(i); continue; } if (u < 0) continue;
            float sd = g.side, e, PI = (float) Math.PI;
            switch (g.id) {
                case "atencion": e = env(u, .25f, .6f); gNod += 6f * e; gTilt += 2.2f * e * sd; gShrug += 2.5f * (float) Math.sin(PI * u); break;
                case "risa": { e = env(u, .1f, .55f); float b = Math.abs((float) Math.sin(2 * PI * 5.2f * tl)) * (1f - u);
                    gShrug += 6f * b * e; gNod += -2.5f * e + 2.5f * b * e; gTilt += -1.8f * e * sd; gJaw = Math.max(gJaw, (0.3f + 0.7f * b) * e); gHip += 2f * (float) Math.sin(2 * PI * 2.6f * tl) * e; break; }
                case "coqueta": e = env(u, .3f, .6f); gTilt += 4.5f * e * sd; gHip += 7f * (float) Math.sin(2 * PI * u) * e; gLean += -0.7f * (float) Math.sin(2 * PI * u) * e; gNod += 2.5f * e; break;
                case "celosa": e = env(u, .07f, .72f); gTilt += -5.5f * e * sd; gHdx += -11f * e * sd; gShrug += 3f * e; gNod += -2f * e; break;
                case "triste": e = env(u, .35f, .65f); gNod += 11f * e; gTilt += 2.2f * e * sd; gShrug += -3f * e; gLean += 0.2f * e; break;
                case "reaccion": e = (float) Math.sin(PI * u); gNod += -4f * e; gShrug += 3f * e; break;
                case "tap_cabeza": e = ss(0f, .07f, u) * (1f - ss(.2f, 1f, u)); gShrug += 7f * e; gTilt += -2.5f * e * sd; gNod += -4f * e; break;
                case "tap_pelo": e = env(u, .15f, .5f); gTilt += 2.5f * e * sd; break;
                case "tap_cuerpo": e = ss(0f, .07f, u) * (1f - ss(.2f, 1f, u)); gShrug += 5f * e; gHip += 4f * (float) Math.sin(2 * PI * 1.5f * u) * env(u, .1f, .5f); gTilt += 1.8f * env(u, .15f, .5f) * sd; break;
                case "mirar": { float a = bump(u, .05f, .45f), b = bump(u, .5f, .95f); gTilt += 3.6f * sd * (a - b); gHdx += 5f * sd * (a - b); break; }
                case "estirarse": e = env(u, .4f, .6f); gShrug += 10f * e; gNod += -5f * e; gTilt += 1.5f * (float) Math.sin(PI * u) * sd; gLean += 0.3f * (float) Math.sin(2 * PI * u); break;
                case "hombros": e = (float) Math.sin(PI * u); gShrug += 6f * e * e; break;
            }
        }
        gTilt *= E; gNod *= E; gHdx *= E; gShrug *= E; gLean *= E; gHip *= E;
    }

    /** Solo en la build de prueba (TEST=1 la prende): graba cuadros exactos a 30 fps para el video demo. */
    public static boolean DEMO = false;
    private long fakeNow = -1; private boolean fakeTalk;
    /** script: "seg:accion[:a[:b]];..." acciones: gesto (con lado opcional), tap (x,y en fracción de pantalla), talk_on, talk_off, mood */
    public void renderDemo(java.io.File dir, int frames, String script, Runnable done) {
        int w = getWidth(), h = getHeight(); if (w == 0) return; dir.mkdirs();
        final Bitmap big = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); final Canvas bc = new Canvas(big);
        final boolean wasRunning = running; running = false; long base = SystemClock.uptimeMillis(); lastFrame = 0;
        final String[] ev = script == null || script.isEmpty() ? new String[0] : script.split(";"); final boolean[] used = new boolean[ev.length];
        final int[] i = {0};
        Runnable step = new Runnable() { @Override public void run() {
            if (i[0] >= frames) { fakeNow = -1; running = wasRunning; lastFrame = 0; big.recycle(); if (running) postInvalidateOnAnimation(); if (done != null) done.run(); return; }
            float ts = i[0] / 30f; fakeNow = base + (long) (ts * 1000);
            if (i[0] == 0) lastFrame = fakeNow - 33;
            for (int k = 0; k < ev.length; k++) { if (used[k]) continue; String[] p = ev[k].split(":"); if (Float.parseFloat(p[0]) > ts) continue; used[k] = true;
                tNow = (fakeNow - t0) / 1000f;
                switch (p[1]) { case "talk_on": fakeTalk = true; break; case "talk_off": fakeTalk = false; break; case "mood": setMood(p[2]); break;
                    case "tap": android.util.Log.i("KiraDemo", "tap " + p[2] + "," + p[3] + " -> " + tap(Float.parseFloat(p[2]) * getWidth(), Float.parseFloat(p[3]) * getHeight())); break;
                    default: if (p.length > 2) gesture(p[1], Float.parseFloat(p[2])); else gesture(p[1]); } }
            draw(bc);
            Bitmap sm = Bitmap.createScaledBitmap(big, w / 2, h / 2, true);
            try (java.io.FileOutputStream fo = new java.io.FileOutputStream(new java.io.File(dir, String.format(java.util.Locale.US, "f%04d.jpg", i[0])))) { sm.compress(Bitmap.CompressFormat.JPEG, 92, fo); } catch (Exception ignored) { }
            sm.recycle(); i[0]++; post(this);
        } };
        post(step);
    }

    public void setTheme(String id) { if (th == theme(id) && bgCache != null) return; th = theme(id); parts.clear(); if (bgCache != null) { bgCache.recycle(); bgCache = null; } if (still != null) { still.recycle(); still = null; } invalidate(); }
    public void setAnimate(boolean a) { if (use3D()) k3.js("kira.setAnimate(" + a + ")"); if (a != animate) { animate = a; invalidate(); if (a && running) postInvalidateOnAnimation(); } }
    public void setBusy(boolean b) { if (b != busy && use3D()) k3.js("kira.setBusy(" + b + ")"); busy = b; }
    public void setRunning(boolean r) { if (use3D()) k3.js("kira.setRunning(" + r + ")"); running = r; if (r) { lastFrame = 0; postInvalidateOnAnimation(); } }
    /** Lluvia de emojis (reacciones, besos, abrazos…). */
    public void burst(String emoji, int n) {
        float w = getWidth(), h = getHeight(); if (w == 0) return;
        for (int i = 0; i < n; i++) {
            P p = new P(); p.emoji = emoji; p.x = w * (0.25f + rnd.nextFloat() * 0.5f); p.y = h * (0.55f + rnd.nextFloat() * 0.25f);
            p.vx = (rnd.nextFloat() - 0.5f) * w * 0.25f; p.vy = -h * (0.18f + rnd.nextFloat() * 0.22f);
            p.r = w * (0.06f + rnd.nextFloat() * 0.05f); p.life = 1.6f + rnd.nextFloat() * 0.9f; p.age = -i * 0.07f; bursts.add(p);
        }
        invalidate();
    }

    private float s, ox, oy; // escala y desplazamiento diseño -> pantalla
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        s = Math.max(w / DW, h / DH); ox = (w - DW * s) / 2f; oy = Math.min(0, (h - DH * s) * 0.15f);
        parts.clear();
    }

    @Override protected void onDraw(Canvas c) {
        long now = fakeNow >= 0 ? fakeNow : SystemClock.uptimeMillis(); float t = (now - t0) / 1000f;
        float dt = lastFrame == 0 ? 0.033f : Math.min(0.1f, (now - lastFrame) / 1000f); lastFrame = now;
        int w = getWidth(), h = getHeight();
        excite += ((busy ? 1f : 0f) - excite) * Math.min(1f, dt * 2.5f);
        // ---- fondo: degradado del tema + luz según la hora ----
        if (bgCache == null || bgCache.getWidth() != w / 2 || bgCache.getHeight() != h / 2 || bgHour != Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            if (still != null) { still.recycle(); still = null; }
            if (bgCache != null) bgCache.recycle();
            bgCache = Bitmap.createBitmap(Math.max(1, w / 2), Math.max(1, h / 2), Bitmap.Config.ARGB_8888);
            Canvas bc = new Canvas(bgCache); float hw = w / 2f, hh = h / 2f;
            pBg.setShader(new RadialGradient(hw / 2f, hh * 0.42f, Math.max(hw, hh) * 0.7f, new int[]{(int) th[2], (int) th[3]}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            bc.drawRect(0, 0, hw, hh, pBg); pBg.setShader(null);
            int hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY); bgHour = hr;
            bc.drawColor(hr >= 7 && hr < 18 ? 0x14FFC890 : hr >= 18 && hr < 21 ? 0x1AFF7A50 : 0x22101040);
            pVig.setShader(new RadialGradient(w / 2f, h * 0.45f, Math.max(w, h) * 0.75f, new int[]{0x00000000, 0x00000000, 0x99000000}, new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        }
        boolean anim = animate;
        if (use3D()) {   // el fondo se queda quieto; Kira la pinta el WebView 3D encima
            c.drawBitmap(bgCache, null, new RectF(0, 0, w, h), pBmp);
            if (particles && anim) ambient(c, dt, w, h, true);
            c.drawRect(0, 0, w, h, pVig);
            if (particles && anim) ambient(c, dt, w, h, false);
            drawBursts(c, dt);
            if (running && ((particles && anim) || !bursts.isEmpty())) postInvalidateOnAnimation();
            return;
        }
        if (!anim) {
            if (still == null || still.getWidth() != w || still.getHeight() != h) {
                if (still != null) still.recycle();
                still = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
                Canvas sc0 = new Canvas(still);
                sc0.drawBitmap(bgCache, null, new RectF(0, 0, w, h), pBmp);
                sc0.save(); sc0.translate(ox, oy); sc0.scale(s, s); if (kira != null) sc0.drawBitmap(kira, 0, LAYER_Y, pBmp); sc0.restore();
                sc0.drawRect(0, 0, w, h, pVig);
            }
            c.drawBitmap(still, 0, 0, null);
            drawBursts(c, dt);
            if (running && !bursts.isEmpty()) postInvalidateDelayed(33);
            return;
        }
        if (still != null) { still.recycle(); still = null; }
        // ---- fondo QUIETO (el tema no se mueve) ----
        c.drawBitmap(bgCache, null, new RectF(0, 0, w, h), pBmp);
        if (particles) ambient(c, dt, w, h, true);
        tNow = t;
        float tm = t * 1000f;
        boolean talking = fakeNow >= 0 ? fakeTalk : (talk != null && talk.getAsBoolean());
        float M = motionMul, liv = 1f + 0.15f * excite;
        // ---- mirada/cabeza en reposo: va a un punto con easing, se queda (pausa) y luego a otro ----
        if (t >= nextLookT) {
            float amp = Math.min(4.5f, f(mood[1]) * M), bias = f(mood[2]) * M;
            float cur = lookFrom + (lookTo - lookFrom) * easeIO(Math.min(1f, (t - lookStart) / lookDur));
            float curN = nodFrom + (nodTo - nodFrom) * easeIO(Math.min(1f, (t - lookStart) / lookDur));
            lookFrom = cur; nodFrom = curN;
            boolean center = rnd.nextInt(4) == 0;
            lookTo = center ? bias * 0.5f : (rnd.nextFloat() * 2f - 1f) * amp + bias * (rnd.nextBoolean() ? 1 : -1) * 0.6f;
            lookTo = Math.max(-amp - Math.abs(bias), Math.min(amp + Math.abs(bias), lookTo));
            float na = f(mood[7]) * M; nodTo = (rnd.nextFloat() * 2f - 1f) * Math.abs(na) * 0.8f + (na < 0 ? na * 0.6f : 0f);
            lookStart = t; lookDur = 0.9f + rnd.nextFloat() * 0.9f;
            float lo = f(mood[3]), hi = f(mood[4]); if (busy) { lo *= 0.75f; hi *= 0.75f; }
            float hold = lo + rnd.nextFloat() * (hi - lo); if (rnd.nextInt(4) == 0) hold *= 1.6f; // pausas de vez en cuando
            nextLookT = t + lookDur + hold;
        }
        float lu = easeIO(Math.min(1f, (t - lookStart) / lookDur));
        float idleTilt = lookFrom + (lookTo - lookFrom) * lu, idleNod = nodFrom + (nodTo - nodFrom) * lu;
        float wob = M * (0.22f * (float) Math.sin(t * 2 * Math.PI / 5.3) + 0.12f * (float) Math.sin(t * 2 * Math.PI / 2.9 + 1.3));
        // gestos de aburrida / hombros de vez en cuando
        if (!busy && !talking && gs.isEmpty()) {
            if (t - lastEvent > nextBored) { gesture(rnd.nextBoolean() ? "mirar" : "estirarse"); nextBored = 30f + rnd.nextFloat() * 20f; }
            else if (t > nextShrug) { gesture("hombros"); nextShrug = t + 14f + rnd.nextFloat() * 14f; }
        } else if (t > nextShrug) nextShrug = t + 8f;
        gestures(t);
        // suavizado final (resorte crítico) para que nada brinque
        float k1 = 90f, d1 = 2f * (float) Math.sqrt(k1);
        float tiltT = (idleTilt * liv + wob + gTilt), nodTg = idleNod + gNod;
        tiltFV += (tiltT - tiltF) * k1 * dt - tiltFV * d1 * dt; tiltF += tiltFV * dt;
        nodFV += (nodTg - nodF) * k1 * dt - nodFV * d1 * dt; nodF += nodFV * dt;
        float tilt = tiltF, nod = nodF, hdx = gHdx;
        // ---- respiración (~4 s), cadera que se recarga, torso que compensa ----
        float per = f(mood[5]) - 0.6f * excite; breathPh += dt * (float) (2 * Math.PI) / per; if (breathPh > 1000) breathPh -= (float) (2 * Math.PI * 100);
        float br = 0.5f - 0.5f * (float) Math.cos(breathPh);
        float riseAmt = (mood[0].equals("intensa") ? 6f : 4.5f) * br;
        float hipShift = 3.2f * M * (float) Math.sin(t * 2 * Math.PI / 9.5) + gHip;
        float lean = -0.28f * M * (float) Math.sin(t * 2 * Math.PI / 9.5 + 0.5) + gLean;
        float shrugPx = gShrug;
        // brazos: siguen a la cadera con retraso (movimiento secundario)
        float ka = 14f, da = 2f * (float) Math.sqrt(ka) * 0.45f;
        armSV += (hipShift - armS) * ka * dt - armSV * da * dt; armS += armSV * dt;
        float armLag = Math.max(-6f, Math.min(6f, (armS - hipShift) * 0.9f + 1.2f * M * (float) Math.sin(t * 2 * Math.PI / 4.3)));
        // ---- boca ----
        if (talking) { if (tm > nextJaw) { jawT = 0.25f + rnd.nextFloat() * 0.75f; if (rnd.nextInt(6) == 0) jawT = 0f; nextJaw = (long) (tm + 85 + rnd.nextInt(90)); } }
        else if (busy) { if (tm > nextJaw) { jawT = rnd.nextInt(3) == 0 ? 0.2f + rnd.nextFloat() * 0.25f : 0f; nextJaw = (long) (tm + 250 + rnd.nextInt(450)); } }
        else jawT = 0f;
        jawT = Math.max(jawT, gJaw);
        jaw += (jawT - jaw) * Math.min(1f, dt * 22f);
        float jawPx = 5.5f * jaw;
        // ---- transformaciones ----
        float lr = (float) Math.toRadians(lean), lc = (float) Math.cos(lr), ls = (float) Math.sin(lr);
        float tr = (float) Math.toRadians(tilt), cs = (float) Math.cos(tr), sn = (float) Math.sin(tr);
        float pTx = lc * (px - HIPX) - ls * (py - HIPY) + HIPX, pTy = ls * (px - HIPX) + lc * (py - HIPY) + HIPY - riseAmt - shrugPx;
        float chestK = 0.006f * br;
        // ---- pelo: cadena de resortes por coleta (raíz pegada a la cabeza, puntas con retraso) ----
        float wind = f(mood[6]) * M;
        int sub = dt > 0.034f ? 3 : 2; float sdt = dt / sub;
        for (int sd = 0; sd < 2; sd++) {
            float rx0 = ROOTS[sd][0], ry0 = ROOTS[sd][1];
            float bx = lc * (rx0 - HIPX) - ls * (ry0 - HIPY) + HIPX, by = ls * (rx0 - HIPX) + lc * (ry0 - HIPY) + HIPY - riseAmt - shrugPx;
            float hx0 = cs * (bx - pTx) - sn * (by - pTy) + pTx + hdx, hy0 = sn * (bx - pTx) + cs * (by - pTy) + pTy + nod;
            hx[sd][0] = hx0 - rx0; hy[sd][0] = hy0 - ry0;
            float wf = wind * 2.2f * (float) Math.sin(t * 2 * Math.PI / 3.4 + sd * 1.9) + wind * 1.1f * (float) Math.sin(t * 2 * Math.PI / 1.9 + sd);
            for (int st = 0; st < sub; st++) for (int q = 1; q < 3; q++) {
                float fx = q == 1 ? 0.7f : 0.62f, fy = q == 1 ? 0.92f : 0.9f, k = q == 1 ? 30f : 22f, cdm = q == 1 ? 3.6f : 2.8f;
                float txq = hx[sd][q - 1] * fx + (q == 2 ? wf : 0f), tyq = hy[sd][q - 1] * fy;
                hvx[sd][q] += ((txq - hx[sd][q]) * k - hvx[sd][q] * cdm) * sdt; hvy[sd][q] += ((tyq - hy[sd][q]) * k - hvy[sd][q] * cdm) * sdt;
                hx[sd][q] += hvx[sd][q] * sdt; hy[sd][q] += hvy[sd][q] * sdt;
                hx[sd][q] = Math.max(-28f, Math.min(28f, hx[sd][q])); hy[sd][q] = Math.max(-16f, Math.min(16f, hy[sd][q]));
            }
        }
        // ---- malla ----
        if (rigOk) {
            int stride = cols + 1;
            for (int i = 0, n = rx.length; i < n; i++) {
                float x = rx[i], y = ry[i];
                float wt = wTorso[i];
                float bxv = x, byv = y;
                if (wt > 0) { float ux = x - HIPX, uy = y - HIPY; bxv += wt * (lc * ux - ls * uy - ux); byv += wt * (ls * ux + lc * uy - uy); }
                bxv += wHip[i] * hipShift + wArm[i] * armLag;
                float wc = wChest[i]; if (wc > 0) { bxv += wc * (x - 540f) * chestK; byv -= wc * 1.2f * br; }
                byv -= wRise[i] * riseAmt + wShrug[i] * shrugPx;
                float wh = wHead[i];
                if (wh > 0) { float ux = bxv - pTx, uy = byv - pTy; bxv += wh * (cs * ux - sn * uy + pTx + hdx - bxv); byv += wh * (sn * ux + cs * uy + pTy + nod - byv); }
                float wj = wJaw[i]; if (wj > 0) byv += wj * jawPx;
                float wr = wHair[i];
                if (wr > 0) { int sd = x < px ? 0 : 1; float L = hLen[i], ox2, oy2;
                    if (L < 0.5f) { float a = L / 0.5f; ox2 = hx[sd][0] + (hx[sd][1] - hx[sd][0]) * a; oy2 = hy[sd][0] + (hy[sd][1] - hy[sd][0]) * a; }
                    else { float a = (L - 0.5f) / 0.5f; ox2 = hx[sd][1] + (hx[sd][2] - hx[sd][1]) * a; oy2 = hy[sd][1] + (hy[sd][2] - hy[sd][1]) * a; }
                    bxv = bxv * (1f - wr) + (x + ox2) * wr; byv = byv * (1f - wr) + (y + oy2) * wr; }
                int col = i % stride;
                if (col == 0 || col == cols) bxv = x + Math.max(-2f, Math.min(2f, bxv - x));   // orillas fijas: no se ve el corte
                verts[2 * i] = bxv; verts[2 * i + 1] = byv;
            }
        }
        c.save();
        c.translate(ox, oy); c.scale(s, s); c.translate(0, LAYER_Y);
        if (kira != null) { if (rigOk) c.drawBitmapMesh(kira, cols, rows, verts, 0, null, 0, pBmp); else c.drawBitmap(kira, 0, 0, pBmp); }
        // ---- ojos (van pegados a la cabeza: misma transformación rígida) ----
        float blink = 0f;
        if (blinkAt < 0 && tm > nextBlink) { blinkAt = (long) tm; sleepy = rnd.nextFloat() * 100f < f(mood[9]);
            nextBlink = (long) tm + (sleepy ? 3000 : 2000) + rnd.nextInt(4000); if (!sleepy && rnd.nextInt(5) == 0) doubleAt = (long) tm + 330; }
        if (blinkAt < 0 && doubleAt > 0 && tm > doubleAt) { blinkAt = (long) tm; doubleAt = -1; sleepy = false; }
        if (blinkAt >= 0) { float e = tm - blinkAt;
            float c1 = sleepy ? 230 : 75, c2 = sleepy ? 520 : 120, c3 = sleepy ? 950 : 240;  // cierra, se queda, abre
            if (e < c1) blink = e / c1; else if (e < c2) blink = 1f; else if (e < c3) blink = 1f - (e - c2) / (c3 - c2); else { blinkAt = -1; blink = 0f; }
            blink = blink * blink * (3 - 2 * blink); }
        headM.reset(); headM.setRotate(lean, HIPX, HIPY); headM.postTranslate(0, -riseAmt - shrugPx); headM.postRotate(tilt, pTx, pTy); headM.postTranslate(hdx, nod);
        c.save(); c.concat(headM);
        float glow = 0.22f + 0.14f * (float) (0.5 + 0.5 * Math.sin(t * Math.PI * 2 / (2.8f - excite * 1.2f))) + 0.25f * excite;
        int acc = (int) th[4];
        for (int e = 0; e < 2; e++) {
            float ex = EYES[e][0], ey = EYES[e][1] - LAYER_Y;
            int al = (int) (glow * 140 * (1f - blink));
            if (al > 2) { pFx.setShader(new RadialGradient(ex, ey, 80, new int[]{(al << 24) | (acc & 0xFFFFFF), (acc & 0xFFFFFF)}, null, Shader.TileMode.CLAMP)); c.drawCircle(ex, ey, 80, pFx); pFx.setShader(null); }
            if (rigOk && blink > 0.02f) {
                float v = blink * 3f; int lo = Math.min(2, (int) Math.floor(v - 0.001f)); float fr = v - lo;
                if (lo >= 1 && fr < 1f) { pLid.setAlpha(255); c.drawBitmap(lids[e][lo - 1], lidAt[e][0], lidAt[e][1], pLid); }
                pLid.setAlpha((int) (255 * Math.min(1f, fr))); c.drawBitmap(lids[e][lo], lidAt[e][0], lidAt[e][1], pLid);
            }
        }
        c.restore();
        c.restore();
        // ---- viñeta ----
        c.drawRect(0, 0, w, h, pVig);
        if (particles) ambient(c, dt, w, h, false);
        drawBursts(c, dt);
        if (running) postInvalidateOnAnimation();
    }
    private boolean sleepy;
    private static float easeIO(float u) { return 0.5f - 0.5f * (float) Math.cos(Math.PI * Math.max(0f, Math.min(1f, u))); }
    private void drawBursts(Canvas c, float dt) {
        for (int i = bursts.size() - 1; i >= 0; i--) {
            P p = bursts.get(i); p.age += dt; if (p.age < 0) continue;
            if (p.age > p.life) { bursts.remove(i); continue; }
            p.x += p.vx * dt; p.y += p.vy * dt; p.vy *= 0.985f;
            float k = p.age / p.life, sz = p.r * (0.6f + 0.6f * Math.min(1f, p.age * 4));
            pEmoji.setTextSize(sz); pEmoji.setAlpha((int) (255 * (1f - k * k)));
            c.drawText(p.emoji, p.x + (float) Math.sin(p.age * 6) * 12, p.y, pEmoji);
        }
    }

    static final String[] HEARTS = {"💜", "❤️", "💗"};
    private void ambient(Canvas c, float dt, int w, int h, boolean back) {
        String kind = (String) th[5]; int acc = (int) th[4];
        int want = kind.equals("lluvia") ? 70 : kind.equals("nieve") ? 55 : kind.equals("corazones") ? 14 : 34;
        while (parts.size() < want) parts.add(spawn(kind, w, h, true));
        for (int i = 0; i < parts.size(); i++) {
            P p = parts.get(i); boolean isBack = (i % 2 == 0); if (isBack != back) continue;
            p.age += dt; p.x += p.vx * dt; p.y += p.vy * dt;
            if (p.y < -60 || p.y > h + 60 || p.x < -60 || p.x > w + 60 || p.age > p.life) { parts.set(i, spawn(kind, w, h, false)); continue; }
            float fade = Math.min(1f, Math.min(p.age, p.life - p.age) * 1.5f);
            switch (kind) {
                case "lluvia": pFx.setColor((acc & 0xFFFFFF) | ((int) (90 * p.a * fade) << 24)); pFx.setStrokeWidth(2.2f * p.r); c.drawLine(p.x, p.y, p.x + p.vx * 0.03f, p.y + p.vy * 0.03f, pFx); break;
                case "corazones": pEmoji.setTextSize(p.r * 9); pEmoji.setAlpha((int) (150 * p.a * fade)); c.drawText(HEARTS[i % 3], p.x, p.y, pEmoji); break;
                case "nieve": pFx.setColor(Color.argb((int) (200 * p.a * fade), 240, 244, 255)); c.drawCircle(p.x + (float) Math.sin(p.age * 1.3 + i) * 10, p.y, p.r * 1.6f, pFx); break;
                case "luces": {
                    float tw = 0.5f + 0.5f * (float) Math.sin(p.age * 3 + i);
                    pFx.setShader(new RadialGradient(p.x, p.y, p.r * 9, new int[]{((int) (200 * tw * fade) << 24) | (acc & 0xFFFFFF), acc & 0xFFFFFF}, null, Shader.TileMode.CLAMP));
                    c.drawCircle(p.x, p.y, p.r * 9, pFx); pFx.setShader(null); break; }
                case "chispas": pFx.setColor((acc & 0xFFFFFF) | ((int) (220 * p.a * fade * (0.5f + 0.5f * (float) Math.sin(p.age * 9 + i))) << 24)); c.drawCircle(p.x, p.y, p.r, pFx); break;
                default: pFx.setColor((acc & 0xFFFFFF) | ((int) (120 * p.a * fade) << 24)); c.drawCircle(p.x, p.y, p.r, pFx);
            }
        }
    }
    private P spawn(String kind, int w, int h, boolean anywhere) {
        P p = new P(); float d = getResources().getDisplayMetrics().density;
        p.x = rnd.nextFloat() * w; p.a = 0.4f + rnd.nextFloat() * 0.6f; p.r = d * (0.8f + rnd.nextFloat() * 1.8f); p.age = 0;
        switch (kind) {
            case "lluvia": p.y = anywhere ? rnd.nextFloat() * h : -40; p.vx = -h * 0.05f; p.vy = h * (0.9f + rnd.nextFloat() * 0.5f); p.life = 5; break;
            case "nieve": p.y = anywhere ? rnd.nextFloat() * h : -20; p.vx = (rnd.nextFloat() - 0.5f) * 30 * d; p.vy = h * (0.04f + rnd.nextFloat() * 0.06f); p.life = 40; break;
            case "corazones": p.y = anywhere ? rnd.nextFloat() * h : h + 30; p.vx = (rnd.nextFloat() - 0.5f) * 20 * d; p.vy = -h * (0.03f + rnd.nextFloat() * 0.04f); p.life = 40; break;
            default: p.y = rnd.nextFloat() * h; p.vx = (rnd.nextFloat() - 0.5f) * 14 * d; p.vy = -(4 + rnd.nextFloat() * 14) * d; p.life = 5 + rnd.nextFloat() * 8;
                if (anywhere) p.age = rnd.nextFloat() * p.life * 0.5f;
        }
        return p;
    }

    /** Puntitos que brincan (indicador "escribiendo"). */
    public static class Dots extends View {
        private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG); private long t0 = SystemClock.uptimeMillis(); private int color = 0xFFE8E2EE;
        public Dots(Context c) { super(c); pt.setColor(color); }
        public void setColor(int c) { color = c; pt.setColor(c); }
        @Override protected void onDraw(Canvas c) {
            float t = (SystemClock.uptimeMillis() - t0) / 1000f, w = getWidth(), h = getHeight(), r = h * 0.16f;
            for (int i = 0; i < 3; i++) {
                float ph = (float) Math.sin((t * 2.2f - i * 0.18f) * Math.PI * 2); float up = Math.max(0, ph);
                pt.setAlpha((int) (140 + 115 * up));
                c.drawCircle(w * (0.22f + i * 0.28f), h * 0.62f - up * h * 0.28f, r, pt);
            }
            if (getVisibility() == VISIBLE && isAttachedToWindow()) postInvalidateDelayed(33);
        }
    }
}
