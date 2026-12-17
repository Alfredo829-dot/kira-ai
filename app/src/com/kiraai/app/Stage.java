package com.kiraai.app;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.os.SystemClock;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * v1.5: Kira de fondo = video en loop (app/assets/kira/idle.mp4), siempre de frente.
 * Si el video falla o "Kira quieta" está activo, se queda la foto fija (app/assets/kira/still.jpg).
 * Encima: viñeta, brillo según humor y lluvia de emojis.
 */
public class Stage extends FrameLayout implements TextureView.SurfaceTextureListener {
    public static final String VIDEO = "kira/idle.mp4", STILL = "kira/still.jpg";
    /** id, nombre, (sin uso), (sin uso), acento */
    public static final Object[][] THEMES = {
        {"noche", "🌙 Morado noche", 0, 0, 0xFFB65CFF},
        {"neon", "💗 Neón rosa", 0, 0, 0xFFFF5FD2},
        {"pasion", "❤️ Rojo pasión", 0, 0, 0xFFFF4D6D},
        {"lluvia", "🌧 Azul noche", 0, 0, 0xFF6FB7FF},
        {"oro", "✨ Oro oscuro", 0, 0, 0xFFFFC857},
        {"bosque", "🌿 Verde luciérnaga", 0, 0, 0xFF5FFFB0},
    };
    public static Object[] theme(String id) { for (Object[] t : THEMES) if (t[0].equals(id)) return t; return THEMES[0]; }
    public static int accent(String id) { return (int) theme(id)[4]; }
    /** Brillo de humor encima del video (muy sutil). */
    static int moodGlow(String id) {
        switch (id == null ? "" : id) {
            case "traviesa": return 0x33FF3FB4; case "intensa": return 0x38FF2A40; case "tierna": return 0x2EFF9AD0;
            case "sarcastica": return 0x2A9AFF4A; case "misteriosa": return 0x40201060; case "celosa": return 0x3030FF70;
            case "mandona": return 0x33FF9A20; case "chismosa": return 0x2E40B8FF; default: return 0x26A040FF;
        }
    }

    private final ImageView still; private final TextureView tv; private final Fx fx;
    private MediaPlayer mp; private Surface surface; private boolean running, animate = true, videoOk = true, prepared;
    private int vw, vh;

    public Stage(Context c) {
        super(c);
        setBackgroundColor(0xFF120A18);
        still = new ImageView(c); still.setScaleType(ImageView.ScaleType.CENTER_CROP);
        loadStill();   // 1.7.2
        addView(still, new LayoutParams(-1, -1));
        tv = new TextureView(c); tv.setSurfaceTextureListener(this); tv.setAlpha(0f); tv.setOpaque(false);
        addView(tv, new LayoutParams(-1, -1));
        fx = new Fx(c); addView(fx, new LayoutParams(-1, -1));
    }

    // ---------- video ----------
    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) { surface = new Surface(st); startVideo(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { fit(); }
    /** 1.7: con el teclado abierto la ventana se encoge; el fondo conserva su alto completo para que el video no se reencuadre ni se trabe. */
    private int fullH;
    @Override protected void onMeasure(int wm, int hm) {
        int h = MeasureSpec.getSize(hm);
        if (h > fullH) fullH = h;
        super.onMeasure(wm, fullH > 0 ? MeasureSpec.makeMeasureSpec(fullH, MeasureSpec.EXACTLY) : hm);
    }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) { stopVideo(); if (surface != null) surface.release(); surface = null; return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }

    private void startVideo() {
        if (!videoOk || !animate || !running || surface == null) return;
        if (mp != null) { if (prepared && !mp.isPlaying()) { mp.start(); tv.animate().alpha(1f).setDuration(250).start(); } return; }
        if (Look.hasBgPhoto(getContext())) { tv.setAlpha(0f); return; }   // 1.7.2: fondo de foto
        try {
            mp = new MediaPlayer(); prepared = false;
            if (Look.hasBgVideo(getContext())) mp.setDataSource(Look.bgVideo(getContext()).getPath());   // 1.7.2
            else { AssetFileDescriptor afd = getContext().getAssets().openFd(VIDEO); mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength()); afd.close(); }
            mp.setSurface(surface); mp.setLooping(true); mp.setVolume(0f, 0f);
            mp.setOnPreparedListener(p -> { prepared = true; vw = p.getVideoWidth(); vh = p.getVideoHeight(); fit(); if (running && animate) { p.start(); tv.animate().alpha(1f).setDuration(350).start(); } });
            mp.setOnErrorListener((p, what, extra) -> { videoOk = false; android.util.Log.w("KiraVideo", "error " + what + "/" + extra + " → foto fija"); stopVideo(); return true; });
            mp.prepareAsync();
        } catch (Exception e) { videoOk = false; android.util.Log.w("KiraVideo", "sin video: " + e); stopVideo(); }
    }
    private void stopVideo() {
        tv.setAlpha(0f);
        if (mp != null) { try { mp.release(); } catch (Exception ignored) { } mp = null; prepared = false; }
    }
    private void pauseVideo() { if (mp != null && prepared && mp.isPlaying()) mp.pause(); }
    /** Center-crop del video sobre la pantalla (Kira centrada, siempre de frente). */
    private void fit() {
        int w = tv.getWidth(), h = tv.getHeight(); if (w == 0 || h == 0 || vw == 0 || vh == 0) return;
        float s = Math.max(w / (float) vw, h / (float) vh);
        float sx = vw * s / w, sy = vh * s / h;
        Matrix m = new Matrix(); m.setScale(sx, sy, w / 2f, h / 2f); tv.setTransform(m);
    }
    public boolean videoPlaying() { return mp != null && prepared && mp.isPlaying(); }

    // ---------- API que usa el chat ----------
    public void setTheme(String id) { fx.invalidate(); }
    public void setMood(String id) { fx.glow = moodGlow(id); fx.rebuild = true; fx.invalidate(); }
    public void setAnimate(boolean a) { animate = a; if (a) startVideo(); else pauseVideo(); if (!a) tv.animate().alpha(0f).setDuration(250).start(); }
    public void setRunning(boolean r) { running = r; if (r) startVideo(); else pauseVideo(); fx.invalidate(); }
    /** 1.7: pausa el video cuando la app no se ve (ahorra batería). */
    @Override protected void onWindowVisibilityChanged(int v) { super.onWindowVisibilityChanged(v); if (v != VISIBLE) pauseVideo(); else if (running) startVideo(); }
    /** 1.7.2: vuelve a cargar el fondo (original, video o foto elegidos). */
    public void reloadBackground() {
        stopVideo(); videoOk = true; loadStill();
        if (animate) startVideo();
    }
    private void loadStill() {
        try {
            if (Look.hasBgPhoto(getContext())) { Bitmap b = Look.decode(Look.bgPhoto(getContext()), 1920); if (b != null) { still.setImageBitmap(b); return; } }
            try (InputStream is = getContext().getAssets().open(STILL)) { still.setImageBitmap(BitmapFactory.decodeStream(is)); }
        } catch (Exception ignored) { }
    }
    public void release() { stopVideo(); }
    /** Lluvia de emojis (reacciones, besos, abrazos…). */
    public void burst(String emoji, int n) { fx.burst(emoji, n); }
    /** Toque en el fondo: corazoncitos. */
    public boolean tap(float x, float y) { fx.burstAt("💜", 4, x, y); return true; }

    /** Capa de efectos: viñeta + brillo del humor + emojis. */
    static final class Fx extends View {
        private static final class P { float x, y, vx, vy, r, life, age; String emoji; }
        private final List<P> bursts = new ArrayList<>(); private final Random rnd = new Random();
        private final Paint pEmoji = new Paint(Paint.ANTI_ALIAS_FLAG), pVig = new Paint(), pGlow = new Paint(), pBottom = new Paint(), pTop = new Paint();   // 1.7
        int glow = 0x26A040FF; boolean rebuild = true; private long last;
        Fx(Context c) { super(c); }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { rebuild = true; }
        void burst(String emoji, int n) {
            float w = getWidth(), h = getHeight(); if (w == 0) return;
            for (int i = 0; i < n; i++) burstOne(emoji, w * (0.25f + rnd.nextFloat() * 0.5f), h * (0.55f + rnd.nextFloat() * 0.25f), i);
            invalidate();
        }
        void burstAt(String emoji, int n, float x, float y) { if (getWidth() == 0) return; for (int i = 0; i < n; i++) burstOne(emoji, x, y, i); invalidate(); }
        private void burstOne(String emoji, float x, float y, int i) {
            float w = getWidth(), h = getHeight(); P p = new P(); p.emoji = emoji; p.x = x; p.y = y;
            p.vx = (rnd.nextFloat() - 0.5f) * w * 0.25f; p.vy = -h * (0.18f + rnd.nextFloat() * 0.22f);
            p.r = w * (0.06f + rnd.nextFloat() * 0.05f); p.life = 1.6f + rnd.nextFloat() * 0.9f; p.age = -i * 0.07f; bursts.add(p);
        }
        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (rebuild) {
                rebuild = false;
                pVig.setShader(new RadialGradient(w / 2f, h * 0.40f, Math.max(w, h) * 0.78f, new int[]{0x00000000, 0x00000000, 0x8C05020A}, new float[]{0f, 0.58f, 1f}, Shader.TileMode.CLAMP));
                pBottom.setShader(new android.graphics.LinearGradient(0, h * 0.42f, 0, h, new int[]{0x00000000, 0x730A0610, 0xD90A0610}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                pTop.setShader(new android.graphics.LinearGradient(0, 0, 0, h * 0.16f, 0x990A0610, 0x00000000, Shader.TileMode.CLAMP));
                pGlow.setShader(new RadialGradient(w / 2f, h * 0.30f, Math.max(w, h) * 0.6f, new int[]{glow, glow & 0x00FFFFFF}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            }
            c.drawRect(0, 0, w, h, pGlow);
            c.drawRect(0, 0, w, h, pVig);
            c.drawRect(0, 0, w, h, pBottom);
            c.drawRect(0, 0, w, h * 0.16f, pTop);
            long now = SystemClock.uptimeMillis(); float dt = last == 0 ? 0.033f : Math.min(0.1f, (now - last) / 1000f); last = now;
            for (int i = bursts.size() - 1; i >= 0; i--) {
                P p = bursts.get(i); p.age += dt; if (p.age < 0) continue;
                if (p.age > p.life) { bursts.remove(i); continue; }
                p.x += p.vx * dt; p.y += p.vy * dt; p.vy *= 0.985f;
                float k = p.age / p.life, sz = p.r * (0.6f + 0.6f * Math.min(1f, p.age * 4));
                pEmoji.setTextSize(sz); pEmoji.setAlpha((int) (255 * (1f - k * k)));
                c.drawText(p.emoji, p.x + (float) Math.sin(p.age * 6) * 12, p.y, pEmoji);
            }
            if (!bursts.isEmpty()) postInvalidateOnAnimation(); else last = 0;
        }
    }

    /** Puntitos que brincan (indicador "escribiendo"). */
    public static class Dots extends View {
        private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG); private final long t0 = SystemClock.uptimeMillis(); private int color = 0xFFE8E2EE;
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
