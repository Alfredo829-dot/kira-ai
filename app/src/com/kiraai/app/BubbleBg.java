package com.kiraai.app;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** v1.7: fondo de burbuja con esquinas redondeadas y colita. me = degradado morado; Kira = gris oscuro translúcido tipo vidrio. */
final class BubbleBg extends Drawable {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG), shine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final boolean me, tail;
    private final float r, t;
    private final int accent;

    BubbleBg(boolean me, boolean tail, float radiusPx, float tailPx, int accent) {
        this.me = me; this.tail = tail; this.r = radiusPx; this.t = tailPx; this.accent = accent;
        stroke.setStyle(Paint.Style.STROKE); stroke.setStrokeWidth(Math.max(1f, tailPx * 0.16f));
    }

    @Override protected void onBoundsChange(android.graphics.Rect b) {
        float l = b.left + (me || !tail ? 0 : t), rt = b.right - (me && tail ? t : 0), top = b.top, bot = b.bottom;
        path.reset();
        RectF body = new RectF(l, top, rt, bot);
        float rad = Math.min(r, Math.min(body.width(), body.height()) / 2f);
        path.addRoundRect(body, rad, rad, Path.Direction.CW);
        if (tail) {
            Path tp = new Path();
            float y0 = top + rad * 0.35f, y1 = top + rad * 1.9f;
            if (me) { tp.moveTo(rt - rad * 0.6f, y0); tp.lineTo(b.right, top); tp.lineTo(rt - 1, y1); }
            else { tp.moveTo(l + rad * 0.6f, y0); tp.lineTo(b.left, top); tp.lineTo(l + 1, y1); }
            tp.close();
            path.addPath(tp);
        }
        if (me) {
            // 1.7.1: más transparentes (~50%)
            int top0 = (blend(accent, 0xFFB061FF, 0.55f) & 0x00FFFFFF) | 0x80000000, bot0 = (blend(accent, 0xFF3A0E6E, 0.62f) & 0x00FFFFFF) | 0x80000000;
            fill.setShader(new LinearGradient(0, top, 0, bot, top0, bot0, Shader.TileMode.CLAMP));
            stroke.setColor(0x40FFFFFF);
            shine.setShader(new LinearGradient(0, top, 0, top + (bot - top) * 0.5f, 0x30FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        } else {
            fill.setShader(new LinearGradient(0, top, 0, bot, 0x59261E30, 0x59140F1B, Shader.TileMode.CLAMP));
            stroke.setColor(0x38D9C4FF);
            shine.setShader(new LinearGradient(0, top, 0, top + (bot - top) * 0.45f, 0x1EFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        }
    }
    static int blend(int a, int b, float k) {
        int rr = (int) (((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k), g = (int) (((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k), bl = (int) ((a & 255) * (1 - k) + (b & 255) * k);
        return 0xFF000000 | (rr << 16) | (g << 8) | bl;
    }
    @Override public void draw(Canvas c) { c.drawPath(path, fill); c.drawPath(path, shine); c.drawPath(path, stroke); }
    @Override public void setAlpha(int a) { fill.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter f) { fill.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
