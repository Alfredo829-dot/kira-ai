package com.kiraai.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class Ui {
    public static final int BG = 0xFF0E0A12, BAR = 0xF21F1C24, PURPLE = 0xFFB65CFF, LILAC = 0xFFE0B9FF, TEXT = 0xFFF2ECF7, MUTED = 0xFFA79FB0;
    public static int dp(Context c, float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics())); }
    public static GradientDrawable round(int color, float radiusPx) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(radiusPx); return g; }
    public static GradientDrawable round(int color, float r, int stroke, int strokeColor) { GradientDrawable g = round(color, r); g.setStroke(stroke, strokeColor); return g; }
    public static View ripple(View v, int color, float r) { v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), round(color, r), null)); return v; }
    public static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c); t.setText(s); t.setTextSize(sp); t.setTextColor(color); return t;
    }
    public static TextView title(Context c, String s) { TextView t = text(c, s, 18, TEXT); t.setTypeface(Typeface.DEFAULT_BOLD); t.setPadding(0, dp(c, 18), 0, dp(c, 6)); return t; }
    public static Button button(Context c, String s, int color) {
        Button b = new Button(c); b.setText(s); b.setAllCaps(false); b.setTextColor(Color.WHITE); b.setTextSize(15);
        ripple(b, color, dp(c, 16)); b.setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10)); b.setMinHeight(dp(c, 48));   // 1.7
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return b;
    }
    public static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }
    public static LinearLayout.LayoutParams lpm(Context c, int w, int h, int top) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h); p.topMargin = dp(c, top); return p; }
    public static LinearLayout row(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    public static LinearLayout col(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
}
