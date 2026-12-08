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
    private float[] rx, ry, wHead, wHair, wRise, wChest, wJaw, hLen, verts;
    private final Bitmap[][] lids = new Bitmap[2][3]; private final float[][] lidAt = new float[2][2];
    private void loadRig(BitmapFactory.Options o) throws Exception {
        byte[] all; try (InputStream is = getResources().openRawResource(R.raw.kira_rig)) { all = new byte[is.available()]; new DataInputStream(is).readFully(all); }
        ByteBuffer bb = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN);
        cols = bb.getInt(); rows = bb.getInt(); px = bb.getInt(); py = bb.getInt();
        int n = (cols + 1) * (rows + 1);
        rx = new float[n]; ry = new float[n]; wHead = new float[n]; wHair = new float[n]; wRise = new float[n]; wChest = new float[n]; wJaw = new float[n]; hLen = new float[n]; verts = new float[n * 2];
        float bw = kira.getWidth(), bh = kira.getHeight();
        for (int j = 0, i = 0; j <= rows; j++) for (int k = 0; k <= cols; k++, i++) {
            rx[i] = bw * k / cols; ry[i] = bh * j / rows;
            wHead[i] = (bb.get() & 0xFF) / 255f; wHair[i] = (bb.get() & 0xFF) / 255f; wRise[i] = (bb.get() & 0xFF) / 255f;
            wChest[i] = (bb.get() & 0xFF) / 255f; wJaw[i] = (bb.get() & 0xFF) / 255f; hLen[i] = (bb.get() & 0xFF) / 255f;
        }
        for (int e = 0; e < 2; e++) { lidAt[e][0] = bb.getInt(); lidAt[e][1] = bb.getInt(); }
        int[][] ids = {{R.drawable.kira_lid_l1, R.drawable.kira_lid_l2, R.drawable.kira_lid_l3}, {R.drawable.kira_lid_r1, R.drawable.kira_lid_r2, R.drawable.kira_lid_r3}};
        for (int e = 0; e < 2; e++) for (int k = 0; k < 3; k++) lids[e][k] = BitmapFactory.decodeResource(getResources(), ids[e][k], o);
        rigOk = true;
    }
    // humor -> {inclinación máx (°), sesgo (°), mirar cada min s, max s, periodo respiración s, pelo px, cabeceo px}
    private static final Object[][] MOODS = {
        {"auto", 1.6f, 0f, 3.5f, 7f, 4.0f, 4f, 2f}, {"traviesa", 2.6f, 0.7f, 2.2f, 4.5f, 3.8f, 6f, 3f},
        {"intensa", 1.1f, 0f, 4f, 8f, 4.8f, 3.5f, 1.5f}, {"tierna", 2.0f, 1.3f, 4f, 7f, 4.4f, 4f, 1.5f},
        {"sarcastica", 1.8f, -0.8f, 2.5f, 6f, 4.0f, 4f, 2f}, {"misteriosa", 0.9f, 0f, 5f, 9f, 5.0f, 3f, 1f},
        {"celosa", 1.4f, -0.4f, 2f, 4f, 3.4f, 4.5f, 2f}, {"mandona", 0.9f, 0f, 4f, 8f, 4.2f, 3.5f, -2f},
        {"chismosa", 2.3f, 0f, 1.8f, 3.8f, 3.8f, 5f, 2.5f},
    };
    private Object[] mood = MOODS[0];
    public void setMood(String id) { for (Object[] m : MOODS) if (m[0].equals(id)) { mood = m; return; } mood = MOODS[0]; }
    private BooleanSupplier talk; public void setTalk(BooleanSupplier t) { talk = t; }
    private boolean particles; public void setParticles(boolean p) { particles = p; parts.clear(); invalidate(); }
    // estado de la animación
    private float tilt, tiltV, tiltT, nod, nodV, nodT, hairA, hairV, breathPh, pendPh, jaw, jawT; private long nextLook, nextJaw;
    private final Matrix headM = new Matrix(); private final Paint pLid = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private static float f(Object o) { return (Float) o; }
    /** Solo en la build de prueba (TEST=1 la prende): graba cuadros exactos a 30 fps para el video demo. */
    public static boolean DEMO = false;
    private long fakeNow = -1; private boolean fakeTalk;
    public void renderDemo(java.io.File dir, int frames, float talkFrom, float talkTo, Runnable done) {
        int w = getWidth(), h = getHeight(); if (w == 0) return; dir.mkdirs();
        final Bitmap big = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); final Canvas bc = new Canvas(big);
        final boolean wasRunning = running; running = false; long base = SystemClock.uptimeMillis(); lastFrame = 0;
        final int[] i = {0};
        Runnable step = new Runnable() { @Override public void run() {
            if (i[0] >= frames) { fakeNow = -1; running = wasRunning; lastFrame = 0; big.recycle(); if (running) postInvalidateOnAnimation(); if (done != null) done.run(); return; }
            float ts = i[0] / 30f; fakeNow = base + (long) (ts * 1000); fakeTalk = ts >= talkFrom && ts < talkTo;
            if (i[0] == 0) lastFrame = fakeNow - 33;
            draw(bc);
            Bitmap sm = Bitmap.createScaledBitmap(big, w / 2, h / 2, true);
            try (java.io.FileOutputStream fo = new java.io.FileOutputStream(new java.io.File(dir, String.format(java.util.Locale.US, "f%04d.jpg", i[0])))) { sm.compress(Bitmap.CompressFormat.JPEG, 92, fo); } catch (Exception ignored) { }
            sm.recycle(); i[0]++; post(this);
        } };
        post(step);
    }
    public void setTheme(String id) { if (th == theme(id) && bgCache != null) return; th = theme(id); parts.clear(); if (bgCache != null) { bgCache.recycle(); bgCache = null; } if (still != null) { still.recycle(); still = null; } invalidate(); }
    public void setAnimate(boolean a) { if (a != animate) { animate = a; invalidate(); if (a && running) postInvalidateOnAnimation(); } }
    public void setBusy(boolean b) { busy = b; }
    public void setRunning(boolean r) { running = r; if (r) { lastFrame = 0; postInvalidateOnAnimation(); } }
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
        float tm = t * 1000f;
        boolean talking = fakeNow >= 0 ? fakeTalk : (talk != null && talk.getAsBoolean());
        float liv = 1f + 0.15f * excite;
        // ---- cabeza: mira a otro lado de vez en cuando (resorte suave) ----
        if (tm > nextLook) {
            float amp = f(mood[1]), bias = f(mood[2]);
            float side = rnd.nextBoolean() ? 1f : -1f;
            tiltT = (bias * side * (rnd.nextInt(3) == 0 ? -1 : 1)) + (rnd.nextFloat() * 2f - 1f) * amp;
            tiltT = Math.max(-amp - Math.abs(bias), Math.min(amp + Math.abs(bias), tiltT));
            nodT = (rnd.nextFloat() * 2f - 1f) * Math.abs(f(mood[7])) + (f(mood[7]) < 0 ? f(mood[7]) : 0);
            float lo = f(mood[3]), hi = f(mood[4]); if (busy) { lo *= 0.7f; hi *= 0.7f; }
            nextLook = (long) (tm + 1000f * (lo + rnd.nextFloat() * (hi - lo)));
        }
        float wob = 0.18f * (float) Math.sin(t * 2 * Math.PI / 5.3) + 0.1f * (float) Math.sin(t * 2 * Math.PI / 2.9 + 1.3);
        float k1 = 7f, d1 = 2f * (float) Math.sqrt(k1) * 1.05f;           // casi críticamente amortiguado
        tiltV += ((tiltT * liv + wob) - tilt) * k1 * dt - tiltV * d1 * dt; tilt += tiltV * dt;
        nodV += (nodT - nod) * k1 * dt - nodV * d1 * dt; nod += nodV * dt;
        float k2 = 3.2f, d2 = 2f * (float) Math.sqrt(k2) * 0.32f;          // pelo: más flojo, con rebote
        hairV += (tilt - hairA) * k2 * dt - hairV * d2 * dt; hairA += hairV * dt;
        // ---- respiración (4 s aprox) ----
        float per = f(mood[5]) - 0.6f * excite; breathPh += dt * (float) (2 * Math.PI) / per; if (breathPh > 1000) breathPh -= (float) (2 * Math.PI * 100);
        float br = 0.5f - 0.5f * (float) Math.cos(breathPh);            // 0 exhala .. 1 inhala
        float riseAmt = (mood[0].equals("intensa") ? 6f : 4.5f) * br;
        pendPh += dt * (float) (2 * Math.PI) / 3.4f;
        // ---- boca ----
        if (talking) { if (tm > nextJaw) { jawT = 0.25f + rnd.nextFloat() * 0.75f; if (rnd.nextInt(6) == 0) jawT = 0f; nextJaw = (long) (tm + 85 + rnd.nextInt(90)); } }
        else if (busy) { if (tm > nextJaw) { jawT = rnd.nextInt(3) == 0 ? 0.2f + rnd.nextFloat() * 0.25f : 0f; nextJaw = (long) (tm + 250 + rnd.nextInt(450)); } }
        else jawT = 0f;
        jaw += (jawT - jaw) * Math.min(1f, dt * 22f);
        float jawPx = 5.5f * jaw;
        // ---- malla ----
        float tr = (float) Math.toRadians(tilt), cs = (float) Math.cos(tr), sn = (float) Math.sin(tr);
        float hth = (float) Math.toRadians(hairA), pend = f(mood[6]) * liv, ps = (float) Math.sin(pendPh), ps2 = (float) Math.sin(pendPh * 0.77f + 1.9f);
        float chestK = 0.006f * br;
        if (rigOk) {
            for (int i = 0, n = rx.length; i < n; i++) {
                float x = rx[i], y = ry[i], dx = 0, dy = 0;
                float wh = wHead[i];
                if (wh > 0) { float ux = x - px, uy = y - py; dx += wh * (cs * ux - sn * uy - ux); dy += wh * (sn * ux + cs * uy - uy + nod); }
                float wr = wHair[i];
                if (wr > 0) { float L = hLen[i], L15 = L * (float) Math.sqrt(L);
                    dx += wr * (hth * (py - 230f) * (1f - 0.5f * L) + pend * L15 * (x < px ? ps : ps2));
                    dy += wr * (sn * (x - px) * 0.25f * (1f - L)); }
                float wc = wChest[i]; if (wc > 0) { dx += wc * (x - 540f) * chestK; dy -= wc * 1.2f * br; }
                dy -= wRise[i] * riseAmt;
                float wj = wJaw[i]; if (wj > 0) dy += wj * jawPx;
                verts[2 * i] = x + dx; verts[2 * i + 1] = y + dy;
            }
        }
        c.save();
        c.translate(ox, oy); c.scale(s, s); c.translate(0, LAYER_Y);
        if (kira != null) { if (rigOk) c.drawBitmapMesh(kira, cols, rows, verts, 0, null, 0, pBmp); else c.drawBitmap(kira, 0, 0, pBmp); }
        // ---- ojos (van pegados a la cabeza: misma transformación rígida) ----
        float blink = 0f;
        if (blinkAt < 0 && tm > nextBlink) { blinkAt = (long) tm; nextBlink = (long) tm + 2000 + rnd.nextInt(4000); if (rnd.nextInt(5) == 0) doubleAt = (long) tm + 330; }
        if (blinkAt < 0 && doubleAt > 0 && tm > doubleAt) { blinkAt = (long) tm; doubleAt = -1; }
        if (blinkAt >= 0) { float e = tm - blinkAt; // cierra 75 ms, se queda 45, abre 120
            if (e < 75) blink = e / 75f; else if (e < 120) blink = 1f; else if (e < 240) blink = 1f - (e - 120) / 120f; else { blinkAt = -1; blink = 0f; }
            blink = blink * blink * (3 - 2 * blink); }
        headM.reset(); headM.setRotate(tilt, px, py); headM.postTranslate(0, nod - riseAmt);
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
