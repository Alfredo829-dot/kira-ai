package com.kiraai.app;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Base para las pantallas de ajustes: fondo oscuro, título y scroll. */
public abstract class Screen extends Activity {
    protected LinearLayout body;
    protected LinearLayout setup(String title) {
        getWindow().setStatusBarColor(0xFF140E1C); getWindow().setNavigationBarColor(0xFF0C0810);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout outer = Ui.col(this); outer.setBackgroundColor(0xFF0C0810);   // 1.7
        LinearLayout bar = Ui.row(this); bar.setBackgroundColor(0xFF140E1C); bar.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 12), 0);
        TextView back = Ui.text(this, "←", 24, Color.WHITE); back.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10)); back.setOnClickListener(v -> finish());
        TextView t = Ui.text(this, title, 19, Color.WHITE); t.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(back); bar.addView(t);
        outer.addView(bar, Ui.lp(-1, Ui.dp(this, 56)));
        ScrollView sv = new ScrollView(this); body = Ui.col(this); int p = Ui.dp(this, 16); body.setPadding(p, 0, p, Ui.dp(this, 40));
        sv.addView(body); outer.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(outer);
        return body;
    }
    @Override public void finish() { super.finish(); overridePendingTransition(R.anim.kira_stay, R.anim.kira_out); }
    protected TextView note(String s) { TextView t = Ui.text(this, s, 14, Ui.MUTED); t.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4)); body.addView(t); return t; }
}
