package com.kiraai.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Random;

/**
 * Escenario animado: Kira (la misma imagen, sin redibujarla) respira, se mece tantito, sus ojos brillan y "parpadean";
 * partículas de ambiente según el tema y lluvia de emojis para reacciones. Todo en Canvas, ~30 fps, se apaga en pausa.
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
        long now = SystemClock.uptimeMillis(); float t = (now - t0) / 1000f;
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
        c.drawBitmap(bgCache, null, new RectF(0, 0, w, h), pBmp);
        // ---- partículas de ambiente detrás de ella ----
        if (anim) ambient(c, dt, w, h, true);
        // ---- Kira: respiración + vaivén ----
        float breath = anim ? (float) Math.sin(t * Math.PI * 2 / (4.2f - excite * 1.2f)) : 0f;
        float sway = anim ? (float) Math.sin(t * Math.PI * 2 / 7.3f) : 0f;
        c.save();
        c.translate(ox, oy); c.scale(s, s);
        float sc = 1f + 0.009f * breath;
        c.rotate(0.55f * sway, PIVOT_X, PIVOT_Y);
        c.scale(1f + 0.004f * breath, sc, PIVOT_X, PIVOT_Y);
        c.translate(0, -5f * breath);
        if (kira != null) c.drawBitmap(kira, 0, LAYER_Y, pBmp);
        // ---- ojos: brillo que late + parpadeo ----
        if (anim) {
            float tm = t * 1000, blink = 0f;
            if (blinkAt < 0 && tm > nextBlink) { blinkAt = (long) tm; nextBlink = (long) tm + 2600 + rnd.nextInt(3800); if (rnd.nextInt(5) == 0) doubleAt = (long) tm + 260; }
            if (blinkAt < 0 && doubleAt > 0 && tm > doubleAt) { blinkAt = (long) tm; doubleAt = -1; }
            if (blinkAt >= 0) { float k = (tm - blinkAt) / 170f; if (k >= 1f) blinkAt = -1; else blink = (float) Math.sin(Math.PI * k); }
            float glow = 0.35f + 0.25f * (float) (0.5 + 0.5 * Math.sin(t * Math.PI * 2 / (2.6f - excite * 1.4f))) + 0.35f * excite;
            int acc = (int) th[4];
            for (float[] e : EYES) {
                int a = (int) (glow * 150 * (1f - blink));
                pFx.setShader(new RadialGradient(e[0], e[1], 95, new int[]{(a << 24) | (acc & 0xFFFFFF), (acc & 0xFFFFFF)}, null, Shader.TileMode.CLAMP));
                c.drawCircle(e[0], e[1], 95, pFx); pFx.setShader(null);
                if (blink > 0.02f) { pFx.setColor(Color.argb((int) (235 * blink), 8, 4, 10)); c.drawOval(new RectF(e[0] - 70, e[1] - 40 * blink - 2, e[0] + 70, e[1] + 40 * blink + 2), pFx); }
            }
        }
        c.restore();
        // ---- luz según la hora + viñeta ----
        c.drawRect(0, 0, w, h, pVig);
        if (anim) ambient(c, dt, w, h, false);
        drawBursts(c, dt);
        if (running) postInvalidateDelayed(bursts.isEmpty() ? 45 : 33);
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
