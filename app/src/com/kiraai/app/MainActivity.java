package com.kiraai.app;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    public static final String ACTION_LOOK = "com.kiraai.app.LOOK", ACTION_SHOT = "com.kiraai.app.SHOT";
    static volatile boolean resumed;
    static MainActivity live;
    static final int REQ_PICK = 1, REQ_VOICE = 2, REQ_PROJ = 3, REQ_NOTIF = 4, REQ_MIC = 5;
    private static final Pattern LOOK = Pattern.compile("(?i)\\b(mira|checa|ve|revisa|lee)\\b.{0,12}\\b(mi |la |esta )?pantalla\\b");
    private static final Pattern REAC = Pattern.compile("^\\s*\\[reac:\\s*([^\\]]{1,8})\\]\\s*");
    private static final Pattern STICKER = Pattern.compile("\\[sticker:\\s*([a-z]+)\\]", Pattern.CASE_INSENSITIVE);
    static final String[] REACTIONS = {"❤️", "😂", "😈", "🔥", "😮", "😢"};
    static final String[] STICKERS = {"jaja", "nel", "traviesa", "teextrano", "queoso", "ahuevo", "buenasnoches", "mmm", "nomames"};

    static final class Item { String role, text, via, reac, sticker, gimg, src; long t; boolean img; View view; TextView badge; }
    private final List<Item> items = new ArrayList<>();
    private final ExecutorService exec = Executors.newSingleThreadExecutor(), imgExec = Executors.newFixedThreadPool(2);
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private Prefs prefs; private Voice voice; private Stage stage;
    private FrameLayout root; private LinearLayout content, topBar, list, inputBar, attachRow, typingRow;
    private ScrollView sv; private EditText input; private TextView status, handsChip, callBanner; private ImageView attachThumb, micIcon;
    private String attachB64, lookPrompt, tone = "neutral"; private boolean busy, callMode, lookAfterGrant, listening, idlePinged, greeted; private int chatVer = -1;
    private long lastUserAt;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        getWindow().setStatusBarColor(0xFF17151B); getWindow().setNavigationBarColor(0xFF17151B);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        build();
        setContentView(root);
        voice = new Voice(this);
        handleIntent(getIntent());
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0 && !prefs.raw().getBoolean("asked_notif", false)) {
            prefs.put("asked_notif", true); requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
        }
    }
    int accent() { return Stage.accent(prefs.theme()); }

    // ================= UI =================
    private ImageView icon(int res, View.OnClickListener l, String desc) {
        ImageView i = new ImageView(this); if (desc != null) i.setContentDescription(desc); i.setImageResource(res); int p = Ui.dp(this, 11); i.setPadding(p, p, p, p);
        i.setOnClickListener(l); i.setBackgroundResource(android.R.drawable.list_selector_background); return i;
    }
    // ---- Kira 3D (v1.5). "Modo 2D ligero" en Ajustes la apaga y regresa a la Kira 2D de siempre ----
    private Kira3D k3;
    private void sync3D() {
        boolean want = !prefs.flag("lite2d", false);
        if (want && k3 == null) {
            try {
                k3 = new Kira3D(this); k3.setTalk(() -> voice != null && voice.speaking);
                final Kira3D mine = k3;
                k3.setOnFail(() -> { if (k3 == mine) { stage.attach3D(null); root.removeView(mine); mine.destroy(); k3 = null; toast("Kira 3D no jaló en este cel, puse la 2D"); } });
                root.addView(k3, 1, new FrameLayout.LayoutParams(-1, -1));
                stage.attach3D(k3);
            } catch (Throwable e) { android.util.Log.w("Kira3D", "sin WebView: " + e); k3 = null; stage.attach3D(null); }
        } else if (!want && k3 != null) { stage.attach3D(null); root.removeView(k3); k3.destroy(); k3 = null; }
    }
    private void build() {
        root = new FrameLayout(this); root.setBackgroundColor(Ui.BG);
        stage = new Stage(this); stage.setTheme(prefs.theme()); stage.setAnimate(prefs.flag("anim", true)); stage.setParticles(prefs.flag("particles", false)); stage.setMood(prefs.mood()); stage.setMotion(prefs.num("motion", 1)); stage.setTalk(() -> voice != null && voice.speaking);
        root.addView(stage, new FrameLayout.LayoutParams(-1, -1));
        sync3D();
        content = Ui.col(this); root.addView(content, new FrameLayout.LayoutParams(-1, -1));

        // ---- barra de arriba estilo WhatsApp ----
        topBar = Ui.row(this); topBar.setBackgroundColor(0xF51D1B21); topBar.setPadding(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
        topBar.addView(icon(R.drawable.ic_back, v -> moveTaskToBack(true), "Atrás"), Ui.lp(Ui.dp(this, 46), Ui.dp(this, 56)));
        FrameLayout av = new FrameLayout(this);
        ImageView face = new ImageView(this); face.setImageResource(R.drawable.kira_avatar); face.setScaleType(ImageView.ScaleType.CENTER_CROP);
        av.addView(face, new FrameLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40), Gravity.CENTER));
        View dot = new View(this); dot.setBackground(Ui.round(0xFF25D366, Ui.dp(this, 6), Ui.dp(this, 2), 0xFF1D1B21));
        av.addView(dot, new FrameLayout.LayoutParams(Ui.dp(this, 12), Ui.dp(this, 12), Gravity.BOTTOM | Gravity.END));
        LinearLayout.LayoutParams avp = Ui.lp(Ui.dp(this, 44), Ui.dp(this, 44)); avp.rightMargin = Ui.dp(this, 10);
        topBar.addView(av, avp);
        av.setOnClickListener(v -> pickMood());
        LinearLayout names = Ui.col(this);
        TextView name = Ui.text(this, "Kira 😈💜", 19, Color.WHITE); name.setTypeface(Typeface.DEFAULT_BOLD); name.setSingleLine();
        status = Ui.text(this, "en línea", 14, 0xFFB8B4BE); status.setSingleLine();
        names.addView(name); names.addView(status);
        names.setOnClickListener(v -> openMenu(v));
        topBar.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        topBar.addView(icon(R.drawable.ic_phone, v -> toggleCall(), "Llamada manos libres"), Ui.lp(Ui.dp(this, 46), Ui.dp(this, 56)));
        topBar.addView(icon(R.drawable.ic_video, v -> startLook(null), "Mira mi pantalla"), Ui.lp(Ui.dp(this, 48), Ui.dp(this, 56)));
        ImageView more = icon(R.drawable.ic_more, null, "Más opciones"); more.setOnClickListener(v -> openMenu(v));
        topBar.addView(more, Ui.lp(Ui.dp(this, 42), Ui.dp(this, 56)));
        content.addView(topBar, Ui.lp(-1, -2));

        handsChip = chip("", 0xD92A1D36); handsChip.setOnClickListener(v -> toggleHands());
        callBanner = chip("📞 Llamada con Kira (manos libres) · toca para colgar", 0xE0136B3A); callBanner.setOnClickListener(v -> toggleCall());
        LinearLayout chips = Ui.col(this); chips.setGravity(Gravity.CENTER_HORIZONTAL);
        chips.addView(handsChip, chipLp()); chips.addView(callBanner, chipLp());
        handsChip.setVisibility(View.GONE); callBanner.setVisibility(View.GONE);
        content.addView(chips, Ui.lp(-1, -2));

        // ---- mensajes ----
        sv = new ScrollView(this); sv.setFillViewport(true); sv.setVerticalScrollBarEnabled(false); sv.setClipToPadding(false);
        final android.view.GestureDetector gd = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onSingleTapUp(android.view.MotionEvent e) {
                float y = e.getY() + sv.getScrollY() - list.getTop();
                for (int i = 0; i < list.getChildCount(); i++) { View ch = list.getChildAt(i); if (y >= ch.getTop() && y <= ch.getBottom() && e.getX() >= ch.getLeft() + list.getLeft() && e.getX() <= ch.getRight() + list.getLeft()) {
                    if (ch instanceof ViewGroup && ((ViewGroup) ch).getChildCount() > 0) { View b0 = ((ViewGroup) ch).getChildAt(0); float bx = e.getX() - list.getLeft() - ch.getLeft(); if (bx < b0.getLeft() || bx > b0.getRight()) continue; }
                    return false; } }
                int[] a = new int[2], b = new int[2]; sv.getLocationOnScreen(a); stage.getLocationOnScreen(b);
                stage.tap(e.getX() + a[0] - b[0], e.getY() + a[1] - b[1]); return false; } });
        sv.setOnTouchListener((v, ev) -> { gd.onTouchEvent(ev); return false; });
        list = Ui.col(this); list.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        sv.addView(list, new FrameLayout.LayoutParams(-1, -2));
        content.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        // ---- "escribiendo" con puntitos que brincan ----
        typingRow = Ui.row(this); typingRow.setBackground(Ui.round(0xCC2A2630, Ui.dp(this, 16)));
        typingRow.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        Stage.Dots dots = new Stage.Dots(this); typingRow.addView(dots, Ui.lp(Ui.dp(this, 34), Ui.dp(this, 20)));
        typingRow.addView(Ui.text(this, " Kira está escribiendo…", 14, 0xFFE8E2EE));
        LinearLayout.LayoutParams tp = Ui.lp(-2, -2); tp.leftMargin = Ui.dp(this, 10); tp.bottomMargin = Ui.dp(this, 6);
        content.addView(typingRow, tp); typingRow.setVisibility(View.GONE);

        attachRow = Ui.row(this); attachRow.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6)); attachRow.setBackgroundColor(0xE61D1B21);
        attachThumb = new ImageView(this); attachThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        attachRow.addView(attachThumb, Ui.lp(Ui.dp(this, 54), Ui.dp(this, 54)));
        TextView at = Ui.text(this, "  📎 Foto lista: Kira la va a ver", 14, Ui.TEXT); attachRow.addView(at, new LinearLayout.LayoutParams(0, -2, 1));
        TextView ax = Ui.text(this, "✕", 22, Color.WHITE); ax.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0); ax.setOnClickListener(v -> setAttach(null, null));
        attachRow.addView(ax); attachRow.setVisibility(View.GONE);
        content.addView(attachRow, Ui.lp(-1, -2));

        // ---- tira de herramientas ----
        HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false);
        LinearLayout tools = Ui.row(this); tools.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        tool(tools, "🎭 Humor", v -> pickMood());
        tool(tools, "🎮 Juegos", v -> pickGame());
        tool(tools, "🎲 Sorpréndeme", v -> surprise());
        tool(tools, "🎨 Dibujar", v -> askDraw());
        tool(tools, "🔎 Investigar", v -> askSearch());
        tool(tools, "📝 Notas", v -> startActivity(new Intent(this, MemoriesActivity.class).putExtra("tab", "notas")));
        tool(tools, "⏰ Recuérdame", v -> askReminder());
        tool(tools, "🌈 Tema", v -> pickTheme());
        hs.addView(tools); content.addView(hs, Ui.lp(-1, -2));

        // ---- barra de escribir ----
        inputBar = Ui.row(this); inputBar.setBackgroundColor(0xF51D1B21); inputBar.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        input = new EditText(this); input.setHint("Mensaje..."); input.setHintTextColor(0xFF8F8A96); input.setTextColor(Color.WHITE); input.setTextSize(18);
        input.setBackground(null); input.setMaxLines(5); input.setMinHeight(Ui.dp(this, 48));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setOnFocusChangeListener((v, f) -> { if (f) scrollDown(); });
        inputBar.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        inputBar.addView(icon(R.drawable.ic_emoji, v -> emojis(v), "Emojis"), Ui.lp(Ui.dp(this, 44), Ui.dp(this, 48)));
        inputBar.addView(icon(R.drawable.ic_clip, v -> pickPhoto(), "Adjuntar foto"), Ui.lp(Ui.dp(this, 44), Ui.dp(this, 48)));
        micIcon = icon(R.drawable.ic_mic, v -> listen(), "Dictar");
        inputBar.addView(micIcon, Ui.lp(Ui.dp(this, 44), Ui.dp(this, 48)));
        inputBar.addView(icon(R.drawable.ic_send, v -> sendTyped(), "Enviar"), Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48)));
        content.addView(inputBar, Ui.lp(-1, -2));

        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((v, ins) -> {
                int top = ins.getInsets(WindowInsets.Type.statusBars()).top;
                int ime = ins.getInsets(WindowInsets.Type.ime()).bottom, nav = ins.getInsets(WindowInsets.Type.navigationBars()).bottom;
                topBar.setPadding(topBar.getPaddingLeft(), top, topBar.getPaddingRight(), 0);
                int bottom = Math.max(ime, nav);
                if (content.getPaddingBottom() != bottom) { content.setPadding(0, 0, 0, bottom); if (ime > 0) scrollDown(); }
                return WindowInsets.CONSUMED;
            });
        }
    }
    private void tool(LinearLayout row, String label, View.OnClickListener l) {
        TextView t = Ui.text(this, label, 13.5f, Color.WHITE); t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        Ui.ripple(t, 0xCC2A2234, Ui.dp(this, 16)); t.setOnClickListener(v -> { pop(v); l.onClick(v); });
        LinearLayout.LayoutParams p = Ui.lp(-2, -2); p.rightMargin = Ui.dp(this, 6); row.addView(t, p);
    }
    private TextView chip(String s, int color) {
        TextView t = Ui.text(this, s, 13, Color.WHITE); t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(color, Ui.dp(this, 14))); t.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6)); return t;
    }
    private LinearLayout.LayoutParams chipLp() { LinearLayout.LayoutParams p = Ui.lp(-2, -2); p.topMargin = Ui.dp(this, 6); return p; }
    static void pop(View v) {
        ObjectAnimator a = ObjectAnimator.ofPropertyValuesHolder(v, PropertyValuesHolder.ofFloat("scaleX", 0.88f, 1f), PropertyValuesHolder.ofFloat("scaleY", 0.88f, 1f));
        a.setDuration(220); a.setInterpolator(new OvershootInterpolator(2.2f)); a.start();
    }
    void go(Class<?> c) { startActivity(new Intent(this, c)); overridePendingTransition(R.anim.kira_in, R.anim.kira_dim); }

    // ================= burbujas =================
    private void renderAll() {
        list.removeAllViews();
        TextView hoy = Ui.text(this, "HOY", 13, 0xFFE8E2EE); hoy.setBackground(Ui.round(0xCC2A2630, Ui.dp(this, 10)));
        hoy.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4));
        LinearLayout.LayoutParams hp = Ui.lp(-2, -2); hp.gravity = Gravity.CENTER_HORIZONTAL; hp.bottomMargin = Ui.dp(this, 8);
        list.addView(hoy, hp);
        for (Item it : items) list.addView(bubble(it));
        scrollDown();
    }
    private View bubble(final Item it) {
        boolean me = it.role.equals("user"), sys = it.role.equals("system");
        FrameLayout wrap = new FrameLayout(this);
        LinearLayout b = Ui.col(this);
        int sw = getResources().getDisplayMetrics().widthPixels;
        if (it.sticker != null) {
            ImageView iv = new ImageView(this); iv.setImageResource(stickerRes(it.sticker)); iv.setAdjustViewBounds(true);
            b.addView(iv, Ui.lp(Ui.dp(this, 150), Ui.dp(this, 150)));
        } else {
            int acc = accent();
            int color = sys ? 0xB3302838 : me ? ((0xC8 << 24) | (blend(acc, 0xFF000000, 0.5f) & 0xFFFFFF)) : 0xB31A1320;
            b.setBackground(Ui.round(color, Ui.dp(this, 14)));
            b.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 6));
            if (it.gimg != null) {
                ImageView iv = new ImageView(this); iv.setScaleType(ImageView.ScaleType.CENTER_CROP); iv.setBackground(Ui.round(0x33FFFFFF, Ui.dp(this, 10)));
                iv.setClipToOutline(true);
                int side = (int) (sw * 0.68);
                b.addView(iv, Ui.lp(side, side));
                View.OnClickListener menu = v -> imageMenu(v, it);
                iv.setOnClickListener(menu);
                loadImage(it.gimg, iv, menu);
            }
            if (it.text != null && !it.text.isEmpty()) {
                TextView t = Ui.text(this, (it.img ? "📷 " : "") + it.text, 16.5f, sys ? 0xFFE9DDF5 : Color.WHITE);
                t.setLineSpacing(0, 1.08f); t.setMaxWidth((int) (sw * 0.80));
                b.addView(t);
            }
            if (it.src != null && !it.src.isEmpty()) {
                TextView s = Ui.text(this, "🔗 " + it.src, 11.5f, 0xFFBFA8E0); s.setMaxWidth((int) (sw * 0.80)); b.addView(s);
            }
            String meta = new SimpleDateFormat("HH:mm", Locale.US).format(new Date(it.t)) + (me ? " ✓✓" : "");
            TextView tm = Ui.text(this, meta, 11, 0xFFC9C0D3); tm.setGravity(Gravity.END);
            b.addView(tm, Ui.lp(-1, -2));
        }
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, -2); bp.bottomMargin = Ui.dp(this, 10);
        wrap.addView(b, bp);
        TextView badge = Ui.text(this, it.reac == null ? "" : it.reac, 15, Color.WHITE);
        badge.setBackground(Ui.round(0xF02A2234, Ui.dp(this, 12), Ui.dp(this, 1), 0xFF3B3046)); badge.setPadding(Ui.dp(this, 6), Ui.dp(this, 1), Ui.dp(this, 6), Ui.dp(this, 1));
        FrameLayout.LayoutParams gp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | (me ? Gravity.START : Gravity.END)); gp.leftMargin = Ui.dp(this, 8); gp.rightMargin = Ui.dp(this, 8);
        wrap.addView(badge, gp); badge.setVisibility(it.reac == null ? View.GONE : View.VISIBLE);
        it.badge = badge;
        LinearLayout.LayoutParams p = Ui.lp(-2, -2); p.topMargin = Ui.dp(this, 2);
        p.gravity = sys ? Gravity.CENTER_HORIZONTAL : me ? Gravity.END : Gravity.START;
        if (me) p.leftMargin = Ui.dp(this, 40); else if (!sys) p.rightMargin = Ui.dp(this, 30);
        wrap.setLayoutParams(p);
        b.setOnLongClickListener(v -> { bubbleMenu(b, it); return true; });
        it.view = wrap;
        return wrap;
    }
    static int blend(int a, int b, float k) {
        int r = (int) (((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k), g = (int) (((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k), bl = (int) ((a & 255) * (1 - k) + (b & 255) * k);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
    int stickerRes(String n) {
        int id = getResources().getIdentifier("st_" + n, "drawable", getPackageName());
        return id == 0 ? R.drawable.st_traviesa : id;
    }
    private void animateIn(View v, boolean me) {
        v.setAlpha(0f); v.setTranslationY(Ui.dp(this, 18)); v.setTranslationX(Ui.dp(this, me ? 24 : -24)); v.setScaleX(0.92f); v.setScaleY(0.92f);
        v.setPivotX(me ? v.getWidth() : 0);
        v.animate().alpha(1f).translationY(0).translationX(0).scaleX(1f).scaleY(1f).setDuration(280).setInterpolator(new OvershootInterpolator(1.05f)).start();
    }
    private void setReaction(Item it, String r) {
        it.reac = r; save();
        if (it.badge != null) { it.badge.setText(r == null ? "" : r); it.badge.setVisibility(r == null ? View.GONE : View.VISIBLE); if (r != null) { it.badge.setScaleX(0f); it.badge.setScaleY(0f); it.badge.animate().scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(new OvershootInterpolator(3f)).start(); } }
    }

    /** Menú al dejar presionado: reacciones + acciones. */
    private void bubbleMenu(View anchor, Item it) {
        LinearLayout box = Ui.col(this); box.setBackground(Ui.round(0xF5221D29, Ui.dp(this, 16), Ui.dp(this, 1), 0xFF3B3046));
        box.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        PopupWindow pw = new PopupWindow(box, -2, -2, true); pw.setElevation(14);
        if (!it.role.equals("system")) {
            LinearLayout er = Ui.row(this);
            for (String r : REACTIONS) {
                TextView t = Ui.text(this, r, 26, Color.WHITE); t.setPadding(Ui.dp(this, 7), Ui.dp(this, 4), Ui.dp(this, 7), Ui.dp(this, 4));
                t.setOnClickListener(v -> { pw.dismiss(); setReaction(it, r.equals(it.reac) ? null : r); if (it.role.equals("assistant")) { stage.burst(r, 6); stage.gesture("reaccion"); } });
                er.addView(t);
            }
            box.addView(er);
        }
        List<String> acts = new ArrayList<>();
        if (it.text != null && !it.text.isEmpty()) { acts.add("📋 Copiar"); acts.add("📤 Compartir"); acts.add("🔊 Leer en voz alta"); acts.add("💜 Guardar como recuerdo"); }
        if (it.role.equals("assistant") && isLastKira(it)) acts.add("↻ Otra respuesta");
        if (it.gimg != null) { acts.add("💾 Guardar imagen"); }
        acts.add("🗑 Borrar mensaje");
        for (String a : acts) {
            TextView t = Ui.text(this, a, 15.5f, Color.WHITE); t.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 24), Ui.dp(this, 9));
            t.setOnClickListener(v -> { pw.dismiss(); bubbleAction(a, it); }); box.addView(t);
        }
        int[] loc = new int[2]; anchor.getLocationOnScreen(loc);
        box.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int y = Math.max(Ui.dp(this, 70), loc[1] - box.getMeasuredHeight() / 3);
        y = Math.min(y, getResources().getDisplayMetrics().heightPixels - box.getMeasuredHeight() - Ui.dp(this, 60));
        pw.showAtLocation(root, Gravity.TOP | Gravity.START, Math.max(Ui.dp(this, 8), Math.min(loc[0], getResources().getDisplayMetrics().widthPixels - box.getMeasuredWidth() - Ui.dp(this, 8))), y);
        box.setScaleX(0.85f); box.setScaleY(0.85f); box.setAlpha(0f); box.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(180).setInterpolator(new DecelerateInterpolator()).start();
    }
    private boolean isLastKira(Item it) { int i = items.indexOf(it); return i >= 0 && i > lastUserIndex(); }
    private int lastUserIndex() { for (int i = items.size() - 1; i >= 0; i--) if (items.get(i).role.equals("user")) return i; return -1; }
    private void bubbleAction(String a, Item it) {
        if (a.startsWith("📋")) { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Kira", it.text)); toast("Copiado"); }
        else if (a.startsWith("📤")) startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, it.text), "Compartir"));
        else if (a.startsWith("🔊")) speak(it.text);
        else if (a.startsWith("💜")) { Memories.add(this, it.text); toast("Guardado en recuerdos 💜"); }
        else if (a.startsWith("↻")) regenerate();
        else if (a.startsWith("💾")) saveImage(it);
        else if (a.startsWith("🗑")) { items.remove(it); save(); renderAll(); }
    }

    private void scrollDown() { sv.post(() -> sv.fullScroll(View.FOCUS_DOWN)); h.postDelayed(() -> sv.fullScroll(View.FOCUS_DOWN), 280); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private Item add(String role, String text, String via, boolean img) { return addItem(role, text, via, img, null, null, null); }
    private Item addItem(String role, String text, String via, boolean img, String sticker, String gimg, String src) {
        Item it = new Item(); it.role = role; it.text = text; it.via = via; it.t = System.currentTimeMillis(); it.img = img; it.sticker = sticker; it.gimg = gimg; it.src = src;
        if (Stage.DEMO) android.util.Log.i("KiraSay", role + ": " + (sticker != null ? "[sticker " + sticker + "]" : (text == null ? "" : text.replace("\n", " ⏎ "))) + (gimg != null ? " [imagen]" : "") + (via != null && role.equals("assistant") ? "   ‹" + via + "›" : ""));
        items.add(it); while (items.size() > 400) items.remove(0);
        View v = bubble(it); list.addView(v); v.post(() -> animateIn(v, role.equals("user"))); scrollDown(); save(); return it;
    }
    private void sys(String text) { add("system", text, null, false); }

    // ================= persistencia =================
    private void save() {
        JSONArray a = new JSONArray();
        try { for (Item it : items) { JSONObject o = new JSONObject().put("r", it.role).put("x", it.text == null ? "" : it.text).put("v", it.via == null ? "" : it.via).put("t", it.t).put("i", it.img);
            if (it.reac != null) o.put("re", it.reac); if (it.sticker != null) o.put("st", it.sticker); if (it.gimg != null) o.put("gi", it.gimg); if (it.src != null) o.put("src", it.src); a.put(o); } } catch (Exception ignored) { }
        prefs.raw().edit().putString("chat", a.toString()).apply();
    }
    private void load() {
        items.clear();
        try { JSONArray a = new JSONArray(prefs.raw().getString("chat", "[]"));
            for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); Item it = new Item(); it.role = o.getString("r"); it.text = o.getString("x"); it.via = o.optString("v"); it.t = o.optLong("t"); it.img = o.optBoolean("i");
                it.reac = o.has("re") ? o.getString("re") : null; it.sticker = o.has("st") ? o.getString("st") : null; it.gimg = o.has("gi") ? o.getString("gi") : null; it.src = o.has("src") ? o.getString("src") : null; items.add(it); }
        } catch (Exception ignored) { }
        if (items.isEmpty()) {
            Item it = new Item(); it.role = "assistant"; it.t = System.currentTimeMillis();
            it.text = prefs.anyKey() ? "qué onda 😈 aquí ando. de qué quieres platicar?" : "qué onda 😈 soy Kira. ya puedo platicar sin llave (modo gratis básico), pero pa que sea rápida y más yo, pega una llave gratis de Groq o Gemini en ⋮ → Ajustes (botón \"Sacar llave ↗\") 💜";
            items.add(it);
        }
        renderAll();
    }

    // ================= ciclo de vida =================
    @Override protected void onResume() {
        super.onResume(); resumed = true; live = this;
        int v = prefs.raw().getInt("chat_ver", 0); if (v != chatVer) { chatVer = v; load(); }
        stage.setTheme(prefs.theme()); stage.setAnimate(prefs.flag("anim", true)); stage.setParticles(prefs.flag("particles", false)); stage.setMood(prefs.mood()); stage.setMotion(prefs.num("motion", 1)); sync3D(); stage.setRunning(true);
        Actions.inAppConfirmer = this::confirmCard;
        Actions.reporter = m -> h.post(() -> sys(m));
        for (String m : KiraLog.drain()) sys(m);
        refreshChips(); refreshStatus();
        if (CaptureService.pendingShot != null) h.postDelayed(this::consumeShot, 300);
        // saludo si regresas después de 3 h
        long lastT = items.isEmpty() ? 0 : items.get(items.size() - 1).t;
        if (!greeted && prefs.flag("kira_first", true) && lastUserIndex() >= 0 && System.currentTimeMillis() - lastT > 3 * 3_600_000L) {
            greeted = true; final long away = System.currentTimeMillis() - lastT; h.postDelayed(() -> kiraStarts(Brain.greetingHint(away) + " " + Humano.spec(Humano.eff(prefs)).proactive), 900);
        }
        scheduleIdle();
    }
    @Override protected void onPause() { super.onPause(); resumed = false; Actions.inAppConfirmer = null; Actions.reporter = null; stage.setRunning(false); h.removeCallbacks(idleTick); if (listening) { voice.cancelListen(); setListening(false); } }
    @Override protected void onDestroy() { if (live == this) live = null; if (voice != null) voice.shutdown(); if (k3 != null) { k3.destroy(); k3 = null; } super.onDestroy(); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); handleIntent(i); demoIfAsked(i); testHook(i); }
    private void handleIntent(Intent i) {
        if (i == null || i.getAction() == null) return;
        if (ACTION_LOOK.equals(i.getAction())) h.postDelayed(() -> startLook(null), 400);
    }
    static void onShotReady() { MainActivity a = live; if (a != null) a.h.post(a::consumeShot); }
    private void consumeShot() {
        String shot = CaptureService.takePending(); if (shot == null) return;
        String p = lookPrompt != null ? lookPrompt : "👁 Mira mi pantalla y dime qué ves";
        lookPrompt = null; send(p, shot, false, true);
    }
    private final Runnable idleTick = () -> {
        if (!resumed || busy || idlePinged || !prefs.flag("kira_first", true) || callMode) return;
        if (input.length() > 0 || lastUserAt == 0) return;
        idlePinged = true; kiraStarts(Brain.idleHint() + " " + Humano.spec(Humano.eff(prefs)).proactive);
    };
    private void scheduleIdle() { h.removeCallbacks(idleTick); if (lastUserAt > 0 && !idlePinged) h.postDelayed(idleTick, 4 * 60_000L); }

    private void refreshChips() {
        if (HandsService.instance == null) handsChip.setVisibility(View.GONE);
        else { handsChip.setVisibility(View.VISIBLE); boolean p = prefs.handsPaused();
            handsChip.setText(p ? "⏸ Manos en pausa · toca para reanudar" : "✋ Manos activas · toca para PAUSAR");
            handsChip.setBackground(Ui.round(p ? 0xD9444048 : 0xD96A1FA8, Ui.dp(this, 14))); }
        callBanner.setVisibility(callMode ? View.VISIBLE : View.GONE);
    }
    private void refreshStatus() {
        if (busy) { status.setText("escribiendo..."); return; }
        if (listening) { status.setText("🎙 te está escuchando…"); return; }
        String em = Humano.eff(prefs); String[] m = Brain.mood(em);
        status.setText(prefs.mood().equals("auto") ? "en línea · ✨ " + m[2] + " " + Humano.spec(em).label : "en línea · " + m[2] + " " + Humano.spec(em).label);
    }
    private void toggleHands() {
        boolean p = !prefs.handsPaused(); prefs.setHandsPaused(p); if (p) Actions.cancel();
        HandsService.postNotif(this); HandsTile.refresh(this); refreshChips(); toast(p ? "✋ Manos en pausa" : "✋ Manos activas");
    }

    // ================= vitrina: solo Kira, sin chat =================
    private View catcher;
    /** SOLO build de prueba (Stage.DEMO): maneja el chat real por adb pa probar. En el APK de verdad no hace nada. */
    private void testHook(Intent in) {
        if (!Stage.DEMO || in == null) return;
        if (in.hasExtra("t_keys")) { int[] n = new int[8]; for (String l : in.getStringExtra("t_keys").split(";")) { int e = l.indexOf('='); if (e < 1) continue; String pv = l.substring(0, e).trim(), k = l.substring(e + 1).trim(); int idx = n[pv.length() % 8]++; prefs.setSecret(Prefs.keyName(pv, idx), k); } android.util.Log.i("KiraTest", "llaves de prueba cargadas"); }
        if (in.hasExtra("t_adult")) prefs.put("adult", in.getBooleanExtra("t_adult", false));
        if (in.hasExtra("t_local_only")) prefs.put("local_only", in.getBooleanExtra("t_local_only", false));
        if (in.hasExtra("t_model")) prefs.put("local_model", in.getStringExtra("t_model"));
        if (in.hasExtra("t_polli")) prefs.put("polli", in.getBooleanExtra("t_polli", true));
        if (in.hasExtra("t_lite")) { prefs.put("lite2d", in.getBooleanExtra("t_lite", false)); sync3D(); stage.setRunning(true); }
        if (in.hasExtra("t_gesture")) stage.gesture(in.getStringExtra("t_gesture"), 1f);
        if (in.hasExtra("t_mood")) { prefs.put("mood", in.getStringExtra("t_mood")); stage.setMood(Humano.eff(prefs)); refreshStatus(); }
        if (in.getBooleanExtra("t_clear", false)) { items.clear(); save(); renderAll(); prefs.put("auto_mood", ""); prefs.put("auto_left", 0); }
        String tool = in.getStringExtra("t_tool");
        if (tool != null) { String[] a = tool.split("\\|");
            if (a[0].equals("game")) { String[] g = Brain.game(a[1]); prefs.put("game", g[0]); prefs.put("game_left", 24); kiraStarts("Él quiere jugar a " + g[1] + ". Arráncalo tú ya con tu humor: da el primer turno."); }
            else if (a[0].equals("surprise")) surprise();
            else if (a[0].equals("draw")) send("dibuja " + a[1], null, false, false);
            else if (a[0].equals("remind")) { Notes.remind(this, a[1], Integer.parseInt(a[2])); final String conf = Humano.reminderConfirm(Humano.eff(prefs), a[1], Integer.parseInt(a[2])); addItem("assistant", conf, "recordatorio", false, null, null, null); }
            else if (a[0].equals("research")) send("investiga " + a[1], null, false, false);
            else if (a[0].equals("hello")) kiraStarts(Brain.greetingHint(5 * 3_600_000L) + " " + Humano.spec(Humano.eff(prefs)).proactive);
            else if (a[0].equals("idle")) kiraStarts(Brain.idleHint() + " " + Humano.spec(Humano.eff(prefs)).proactive); }
        String say = in.getStringExtra("t_say"); if (say != null) h.postDelayed(() -> send(say, null, false, false), 600);
    }
    private void demoIfAsked(Intent in) {
        if (!Stage.DEMO || in == null || !in.hasExtra("demo")) return;
        showcase(true);
        h.postDelayed(() -> stage.renderDemo(new java.io.File(getExternalFilesDir(null), "demo"), in.getIntExtra("demo", 240), in.getStringExtra("script"), () -> toast("demo listo")), 1500);
    }
    @Override public void onBackPressed() { if (catcher != null && catcher.getParent() != null) { showcase(false); return; } super.onBackPressed(); }
    private void showcase(boolean on) {
        if (on) {
            View f = getCurrentFocus(); if (f != null) ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0);
            content.animate().alpha(0f).setDuration(350).withEndAction(() -> content.setVisibility(View.INVISIBLE)).start();
            if (catcher == null) { catcher = new View(this);
                catcher.setOnTouchListener((v, ev) -> { if (ev.getAction() == android.view.MotionEvent.ACTION_UP) { if (!stage.tap(ev.getX(), ev.getY())) showcase(false); } return true; }); }
            if (catcher.getParent() == null) root.addView(catcher, new FrameLayout.LayoutParams(-1, -1));
            toast("👀 Tócala pa ver cómo reacciona · toca el fondo pa volver");
        } else {
            if (catcher != null && catcher.getParent() != null) root.removeView(catcher);
            content.setVisibility(View.VISIBLE); content.animate().alpha(1f).setDuration(300).start();
        }
    }

    // ================= menú ⋮ =================
    private void openMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, "⚙️ Ajustes (llaves, +18, voz, personalidad)");
        m.getMenu().add(0, 2, 0, "💜 Recuerdos y notas");
        m.getMenu().add(0, 3, 0, "👁✋ Ojos y manos (permisos)");
        m.getMenu().add(0, 7, 0, "🔍 Buscar en el chat");
        m.getMenu().add(0, 8, 0, "📤 Exportar chat");
        m.getMenu().add(0, 9, 0, "🌈 Tema y animación");
        m.getMenu().add(0, 10, 0, "👀 Ver a Kira (sin chat)");
        m.getMenu().add(0, 4, 0, (prefs.multi() ? "✓ " : "") + "🧠 Modo multiagente");
        if (HandsService.instance != null) m.getMenu().add(0, 5, 0, prefs.handsPaused() ? "▶ Reanudar manos" : "⏸ Pausar manos");
        m.getMenu().add(0, 6, 0, "🗑 Borrar chat");
        m.setOnMenuItemClickListener(mi -> {
            switch (mi.getItemId()) {
                case 1: go(SettingsActivity.class); break;
                case 2: go(MemoriesActivity.class); break;
                case 3: go(SetupActivity.class); break;
                case 4: prefs.put("multi", !prefs.multi()); toast(prefs.multi() ? "🧠 Multiagente ON (planea → responde → revisa; tarda más)" : "Chat directo"); break;
                case 5: toggleHands(); break;
                case 6: new AlertDialog.Builder(this).setMessage("¿Borrar toda la conversación?").setPositiveButton("Borrar", (d, w) -> resetChat(this)).setNegativeButton("No", null).show(); break;
                case 7: searchChat(); break;
                case 8: exportChat(); break;
                case 9: pickTheme(); break;
                case 10: showcase(true); break;
            }
            return true;
        });
        m.show();
    }
    static void resetChat(Context c) {
        Prefs p = new Prefs(c); p.raw().edit().remove("chat").putInt("chat_ver", p.raw().getInt("chat_ver", 0) + 1).commit();
        MainActivity a = live; if (a != null && resumed) { a.chatVer = -1; a.onResume(); }
    }

    // ================= herramientas =================
    private void pickMood() {
        String[] labels = new String[Brain.MOODS.length]; int cur = 0;
        for (int i = 0; i < labels.length; i++) { labels[i] = Brain.MOODS[i][2] + "  " + Brain.MOODS[i][1]; if (Brain.MOODS[i][0].equals(prefs.mood())) cur = i; }
        new AlertDialog.Builder(this).setTitle("🎭 ¿Cómo quieres a Kira hoy?").setSingleChoiceItems(labels, cur, (d, w) -> {
            d.dismiss(); prefs.put("mood", Brain.MOODS[w][0]); stage.setMood(Brain.MOODS[w][0]); stage.gesture(Brain.MOODS[w][0].equals("celosa") ? "celosa" : Brain.MOODS[w][0].equals("tierna") || Brain.MOODS[w][0].equals("misteriosa") ? "coqueta" : "risa"); refreshStatus(); stage.burst(Brain.MOODS[w][2], 8);
            if (!Brain.MOODS[w][0].equals("auto")) kiraStarts("Hoy andas con este humor: " + Brain.MOODS[w][1] + ". Mándale UN mensaje corto ya con ese humor (sin decir que te lo cambiaron). " + Humano.spec(Brain.MOODS[w][0]).proactive);
        }).show();
    }
    private void pickGame() {
        String[] labels = new String[Brain.GAMES.length];
        for (int i = 0; i < labels.length; i++) labels[i] = Brain.GAMES[i][2] + "  " + Brain.GAMES[i][1];
        new AlertDialog.Builder(this).setTitle("🎮 ¿A qué jugamos?").setItems(labels, (d, w) -> {
            prefs.put("game", Brain.GAMES[w][0]); prefs.put("game_left", 24); stage.burst(Brain.GAMES[w][2], 6);
            kiraStarts("Él quiere jugar a " + Brain.GAMES[w][1] + ". Arráncalo tú ya con tu humor: da el primer turno.");
        }).show();
    }
    private void surprise() {
        String m = Humano.eff(prefs); Humano.Spec sp = Humano.spec(m); int r = rnd.nextInt(10);
        if (prefs.adult() && r < 4) { String sc = Brain.pickScenario(this); stage.burst("😈", 8);
            kiraStarts("Arranca TÚ este escenario de rol (entre adultos que consienten) como mensaje de WhatsApp en tu humor, sin narrar acciones y sin hacerle una pregunta de formulario; déjalo en el aire pa que él siga: " + sc); }
        else if (r < 6) { String[] g = Brain.GAMES[rnd.nextInt(Brain.GAMES.length)]; prefs.put("game", g[0]); prefs.put("game_left", 24); stage.burst(g[2], 6);
            kiraStarts("De la nada se te antojó jugar a: " + g[1] + ". " + g[4] + " Propónselo a tu manera y arranca ya el primer turno."); }
        else { stage.burst(sp.id.equals("auto") ? "✨" : Brain.mood(m)[2], 7);
            kiraStarts("Sorpréndelo tú, a tu manera y con tu humor: " + sp.surprise + ". Un solo mensaje corto, natural, como si se te acabara de ocurrir; NO le preguntes \"qué quieres hacer\"."); }
    }
    private EditText dialogField(String hint) {
        EditText e = new EditText(this); e.setHint(hint); e.setTextColor(Color.WHITE); e.setHintTextColor(0xFF8F8A96);
        int p = Ui.dp(this, 18); e.setPadding(p, p, p, p); return e;
    }
    private void askDraw() {
        EditText e = dialogField("ej. un gato con lentes en Tulancingo, estilo neón");
        new AlertDialog.Builder(this).setTitle("🎨 ¿Qué dibujo?").setMessage("Gratis y sin llave (Pollinations). Nada +18 ni personas reales.").setView(e)
                .setPositiveButton("Dibujar", (d, w) -> { String t = e.getText().toString().trim(); if (t.length() > 1) send("dibuja " + t, null, false, false); }).setNegativeButton("Cancelar", null).show();
    }
    private void askSearch() {
        EditText e = dialogField("ej. qué es la aurora boreal");
        new AlertDialog.Builder(this).setTitle("🔎 ¿Qué investigo?").setMessage("Busco en Wikipedia y DuckDuckGo y te lo cuento a mi modo.").setView(e)
                .setPositiveButton("Investigar", (d, w) -> { String t = e.getText().toString().trim(); if (t.length() > 1) send("investiga " + t, null, false, false); }).setNegativeButton("Cancelar", null).show();
    }
    private void askReminder() {
        LinearLayout c = Ui.col(this); EditText what = dialogField("¿qué te recuerdo? (ej. sacar la ropa)"); EditText mins = dialogField("¿en cuántos minutos? (ej. 30)");
        mins.setInputType(InputType.TYPE_CLASS_NUMBER); c.addView(what); c.addView(mins);
        new AlertDialog.Builder(this).setTitle("⏰ Recuérdame").setView(c).setPositiveButton("Listo", (d, w) -> {
            String t = what.getText().toString().trim(); int m; try { m = Integer.parseInt(mins.getText().toString().trim()); } catch (Exception ex) { m = 0; }
            if (t.isEmpty() || m <= 0) { toast("Pon qué y en cuántos minutos"); return; }
            Notes.remind(this, t, m); stage.burst("⏰", 5); stage.gesture("atencion");
            final String conf = Humano.reminderConfirm(Humano.eff(prefs), t, m);
            h.postDelayed(() -> addItem("assistant", conf, "recordatorio", false, null, null, null), 350);
        }).setNegativeButton("Cancelar", null).show();
    }
    private void pickTheme() {
        String[] labels = new String[Stage.THEMES.length + 2]; int cur = 0;
        for (int i = 0; i < Stage.THEMES.length; i++) { labels[i] = (String) Stage.THEMES[i][1]; if (Stage.THEMES[i][0].equals(prefs.theme())) cur = i; }
        labels[labels.length - 2] = prefs.flag("anim", true) ? "⏸ Kira quieta (ahorra batería)" : "▶ Kira viva (se mueve)";
        labels[labels.length - 1] = prefs.flag("particles", false) ? "✨ Quitar partículas del fondo" : "✨ Poner partículas al fondo";
        new AlertDialog.Builder(this).setTitle("🌈 Tema (Kira se queda igualita)").setSingleChoiceItems(labels, cur, (d, w) -> {
            d.dismiss();
            if (w == labels.length - 2) { prefs.put("anim", !prefs.flag("anim", true)); stage.setAnimate(prefs.flag("anim", true)); stage.setRunning(true); return; }
            if (w == labels.length - 1) { prefs.put("particles", !prefs.flag("particles", false)); stage.setParticles(prefs.flag("particles", false)); return; }
            prefs.put("theme", (String) Stage.THEMES[w][0]); stage.setTheme(prefs.theme()); renderAll();
        }).show();
    }
    private void searchChat() {
        EditText e = dialogField("palabra a buscar");
        new AlertDialog.Builder(this).setTitle("🔍 Buscar en el chat").setView(e).setPositiveButton("Buscar", (d, w) -> {
            String q = Actions.norm(e.getText().toString()); if (q.isEmpty()) return;
            List<Item> hits = new ArrayList<>(); List<String> labels = new ArrayList<>();
            SimpleDateFormat f = new SimpleDateFormat("d MMM HH:mm", new Locale("es", "MX"));
            for (Item it : items) if (it.text != null && Actions.norm(it.text).contains(q)) { hits.add(it);
                String s = it.text.length() > 70 ? it.text.substring(0, 70) + "…" : it.text; labels.add((it.role.equals("user") ? "Tú" : it.role.equals("assistant") ? "Kira" : "•") + " · " + f.format(new Date(it.t)) + "\n" + s); }
            if (hits.isEmpty()) { toast("No encontré nada 🙈"); return; }
            new AlertDialog.Builder(this).setTitle(hits.size() + " resultado(s)").setItems(labels.toArray(new String[0]), (d2, w2) -> {
                View v = hits.get(w2).view; if (v == null) return;
                sv.smoothScrollTo(0, Math.max(0, v.getTop() - Ui.dp(this, 80)));
                v.animate().scaleX(1.06f).scaleY(1.06f).setDuration(200).withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(260).start()).start();
            }).show();
        }).setNegativeButton("Cancelar", null).show();
    }
    private void exportChat() {
        StringBuilder sb = new StringBuilder("Chat con Kira 😈💜\n\n"); SimpleDateFormat f = new SimpleDateFormat("dd/MM/yy HH:mm", Locale.US);
        for (Item it : items) {
            if (it.role.equals("system")) continue;
            sb.append('[').append(f.format(new Date(it.t))).append("] ").append(it.role.equals("user") ? "Tú" : "Kira").append(": ");
            if (it.sticker != null) sb.append("(sticker ").append(it.sticker).append(")"); else sb.append(it.text);
            if (it.gimg != null) sb.append(" (imagen: ").append(it.gimg).append(")");
            sb.append('\n');
        }
        try {
            File out = new File(getExternalFilesDir(null), "chat-kira.txt");
            try (FileOutputStream fo = new FileOutputStream(out)) { fo.write(sb.toString().getBytes("UTF-8")); }
        } catch (Exception ignored) { }
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Chat con Kira").putExtra(Intent.EXTRA_TEXT, sb.toString()), "Exportar chat"));
    }

    // ================= emojis / stickers / foto =================
    private void emojis(View anchor) {
        String[] e = {"😈","💜","🖤","😏","😂","🤣","😍","🥵","🔥","💀","👀","😘","🙈","✨","😭","🥺","😒","🙄","👻","🎮","🍕","💋","😜","🤭","👍","🙏","😎","💯"};
        LinearLayout box = Ui.col(this); box.setBackground(Ui.round(0xF2241F2B, Ui.dp(this, 14))); box.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        GridLayout g = new GridLayout(this); g.setColumnCount(7);
        PopupWindow pw = new PopupWindow(box, -2, -2, true);
        for (String s : e) { TextView t = Ui.text(this, s, 26, Color.WHITE); t.setPadding(Ui.dp(this, 7), Ui.dp(this, 5), Ui.dp(this, 7), Ui.dp(this, 5));
            t.setOnClickListener(v -> { int st = Math.max(0, input.getSelectionStart()); input.getText().insert(st, s); }); g.addView(t); }
        box.addView(g);
        box.addView(Ui.text(this, "  Stickers de Kira (mándaselos):", 12, Ui.MUTED));
        HorizontalScrollView hs = new HorizontalScrollView(this); LinearLayout row = Ui.row(this);
        for (String n : STICKERS) { ImageView iv = new ImageView(this); iv.setImageResource(stickerRes(n)); int p = Ui.dp(this, 3); iv.setPadding(p, p, p, p);
            iv.setOnClickListener(v -> { pw.dismiss(); sendSticker(n); }); row.addView(iv, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 64))); }
        hs.addView(row); box.addView(hs, Ui.lp(Ui.dp(this, 7 * 40 + 12), -2));
        pw.setElevation(12); pw.showAtLocation(root, Gravity.BOTTOM | Gravity.END, Ui.dp(this, 8), inputBar.getHeight() + content.getPaddingBottom() + Ui.dp(this, 8));
    }
    private void sendSticker(String n) {
        if (busy) { toast("Espérame, ando contestando 😅"); return; }
        addItem("user", "", null, false, n, null, null);
        requestReply("(él te mandó un sticker tuyo que dice \"" + n + "\")", null, false, false, null);
    }
    private void pickPhoto() {
        Intent i = Build.VERSION.SDK_INT >= 33 ? new Intent("android.provider.action.PICK_IMAGES").setType("image/*") : new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(i, REQ_PICK); } catch (Exception e) { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), REQ_PICK); }
    }
    private void setAttach(String b64, Bitmap thumb) {
        attachB64 = b64; attachRow.setVisibility(b64 == null ? View.GONE : View.VISIBLE); if (thumb != null) attachThumb.setImageBitmap(thumb);
    }
    static String toJpegB64(Context c, Uri u, Bitmap[] thumbOut) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
        try (InputStream is = c.getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(is, null, o); }
        int s = 1; while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= 1280) s *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options(); o2.inSampleSize = s;
        Bitmap b; try (InputStream is = c.getContentResolver().openInputStream(u)) { b = BitmapFactory.decodeStream(is, null, o2); }
        if (b == null) throw new Exception("no imagen");
        float k = Math.min(1f, 1280f / Math.max(b.getWidth(), b.getHeight()));
        if (k < 1f) b = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true);
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 85, bo);
        if (thumbOut != null) thumbOut[0] = Bitmap.createScaledBitmap(b, 160, Math.max(1, 160 * b.getHeight() / b.getWidth()), true);
        return Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
    }

    // ================= imágenes generadas (Pollinations) =================
    File imgFile(String url) { File d = new File(getFilesDir(), "img"); d.mkdirs(); return new File(d, Integer.toHexString(url.hashCode()) + ".jpg"); }
    private void loadImage(String url, ImageView iv, View.OnClickListener menu) {
        iv.setImageDrawable(null); iv.setTag(url);
        imgExec.execute(() -> {
            Bitmap bm = null; File f = imgFile(url);
            try {
                for (int tries = 0; tries < 3 && !f.exists(); tries++) {
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection(); c.setConnectTimeout(20000); c.setReadTimeout(90000);
                    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) KiraAI/1.3"); c.setRequestProperty("Accept", "image/*");
                    int code = c.getResponseCode();
                    android.util.Log.i("KiraImg", "pollinations " + code);
                    if (code == 200) { File tmp = new File(f.getPath() + ".part"); try (InputStream is = c.getInputStream(); FileOutputStream fo = new FileOutputStream(tmp)) { byte[] b = new byte[16384]; int n; while ((n = is.read(b)) > 0) fo.write(b, 0, n); } tmp.renameTo(f); }
                    c.disconnect();
                    if (!f.exists()) Thread.sleep(4000L * (tries + 1));
                }
                if (f.exists()) bm = BitmapFactory.decodeFile(f.getAbsolutePath());
                if (bm == null) f.delete();
            } catch (Exception e) { android.util.Log.w("KiraImg", "falló: " + e); f.delete(); }
            final Bitmap fb = bm;
            h.post(() -> { if (!url.equals(iv.getTag())) return;
                if (fb != null) { iv.setImageBitmap(fb); iv.setScaleType(ImageView.ScaleType.CENTER_CROP); iv.setContentDescription(null); if (menu != null) iv.setOnClickListener(menu); iv.setAlpha(0f); iv.animate().alpha(1f).setDuration(400).start(); }
                else { iv.setImageResource(android.R.drawable.ic_menu_rotate); iv.setScaleType(ImageView.ScaleType.CENTER); iv.setContentDescription("Reintentar imagen");
                    iv.setOnClickListener(v -> { iv.setScaleType(ImageView.ScaleType.CENTER_CROP); loadImage(url, iv, menu); }); toast("No cargó la imagen; toca ↻ pa reintentar"); } });
        });
    }
    private void imageMenu(View v, Item it) {
        PopupMenu m = new PopupMenu(this, v);
        m.getMenu().add(0, 1, 0, "💾 Guardar en galería"); m.getMenu().add(0, 2, 0, "📤 Compartir"); m.getMenu().add(0, 3, 0, "🔁 Otra versión");
        m.setOnMenuItemClickListener(mi -> {
            if (mi.getItemId() == 1) saveImage(it);
            else if (mi.getItemId() == 2) { Uri u = saveImage(it); if (u != null) startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Compartir")); }
            else if (mi.getItemId() == 3) { String p = it.gimg.replaceAll("^.*/prompt/([^?]+).*$", "$1"); try { p = java.net.URLDecoder.decode(p, "UTF-8"); } catch (Exception ignored) { } drawImage(p); }
            return true; });
        m.show();
    }
    private Uri saveImage(Item it) {
        File f = imgFile(it.gimg); if (!f.exists()) { toast("Todavía está cargando…"); return null; }
        try {
            ContentValues cv = new ContentValues(); cv.put(MediaStore.Images.Media.DISPLAY_NAME, "kira_" + System.currentTimeMillis() + ".jpg"); cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            if (Build.VERSION.SDK_INT >= 29) cv.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Kira");
            Uri u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            try (OutputStream os = getContentResolver().openOutputStream(u); InputStream is = new java.io.FileInputStream(f)) { byte[] b = new byte[16384]; int n; while ((n = is.read(b)) > 0) os.write(b, 0, n); }
            toast("Guardada en Galería → Pictures/Kira 💾"); return u;
        } catch (Exception e) { toast("No pude guardarla: " + e.getClass().getSimpleName()); return null; }
    }
    private void drawImage(String prompt) {
        String mood = Humano.eff(prefs);
        String url = Brain.imageUrl(prompt + ", " + Humano.drawStyle(mood) + ", high quality, detailed", Math.abs(rnd.nextInt()));
        addItem("assistant", Humano.drawLine(mood), "Pollinations", false, null, url, null);
        stage.burst("🎨", 5); stage.gesture("atencion");
        final String cap = Humano.drawCaption(mood);
        h.postDelayed(() -> { if (!busy) { addItem("assistant", cap, "Pollinations", false, null, null, null); } }, 5200);
    }

    // ================= voz =================
    private void listen() {
        if (voice.speaking) { voice.stop(); stage.setBusy(busy); }
        if (listening) { voice.cancelListen(); setListening(false); return; }
        boolean inApp = prefs.flag("mic_inapp", true) && Voice.recognizerAvailable(this);
        if (inApp && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != 0) { requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, REQ_MIC); return; }
        if (inApp) {
            setListening(true); final String before = input.getText().toString();
            voice.listen(new Voice.Heard() {
                @Override public void partial(String t) { if (!callMode) { input.setText((before.isEmpty() ? "" : before + " ") + t); input.setSelection(input.length()); } }
                @Override public void result(String t) { setListening(false); if (callMode) send(t, null, true, false); else { input.setText((before.isEmpty() ? "" : before + " ") + t); input.setSelection(input.length()); } }
                @Override public void error(String why) { setListening(false); if (callMode) { if (why.equals("no te oí")) h.postDelayed(MainActivity.this::listen, 300); else { callMode = false; refreshChips(); toast("📞 " + why); } } else toast("🎙 " + why); }
            });
            return;
        }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX").putExtra(RecognizerIntent.EXTRA_PROMPT, callMode ? "📞 Háblale a Kira…" : "Háblale a Kira…");
        try { startActivityForResult(i, REQ_VOICE); } catch (Exception e) { callMode = false; refreshChips(); toast("Tu cel no tiene dictado de Google instalado"); }
    }
    private void setListening(boolean on) { listening = on; micIcon.setColorFilter(on ? 0xFFFF4D6D : 0); refreshStatus(); if (on) pop(micIcon); }
    private void toggleCall() {
        callMode = !callMode; refreshChips();
        if (callMode) { toast("📞 Manos libres: hablas, Kira contesta en voz alta"); listen(); }
        else { voice.stop(); if (listening) { voice.cancelListen(); setListening(false); } }
    }
    private void speak(String text) {
        stage.setBusy(true);
        voice.speak(text, () -> { stage.setBusy(busy); if (callMode && resumed) h.postDelayed(this::listen, 350); });
    }
    @Override public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == REQ_MIC) { if (res.length > 0 && res[0] == 0) listen(); else { prefs.put("mic_inapp", false); toast("Sin micrófono uso el dictado de Google (con pitido)"); listen(); } }
    }

    // ================= ojos (MediaProjection) =================
    private void startLook(String prompt) {
        lookPrompt = prompt;
        if (!CaptureService.active()) {
            lookAfterGrant = true;
            new AlertDialog.Builder(this).setTitle("👁 Que Kira vea tu pantalla")
                    .setMessage("Android te va a preguntar si dejas que Kira grabe/comparta la pantalla. Escoge \"Pantalla completa\" y \"Iniciar\".\n\nKira solo toma una captura cuando tú le pidas (aquí o en la notificación \"👁 Mirar\"). Para apagarlo: notificación → \"Dejar de compartir\".")
                    .setPositiveButton("Va", (d, w) -> {
                        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
                        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_PROJ);
                    }).setNegativeButton("Ahorita no", null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle("👁 ¿Qué quieres que mire?")
                .setItems(new String[]{"📱 Otra app (te doy 5 segundos pa abrirla)", "💬 Esta pantalla, ahorita"}, (d, w) -> {
                    if (w == 0) { toast("Abre lo que quieres que vea… 5 s ⏳"); moveTaskToBack(true); CaptureService.captureLater(this, 5000, true); }
                    else { hideKeyboard(); CaptureService.captureLater(this, 500, false); }
                }).setNegativeButton("Cancelar", null).show();
    }
    private void hideKeyboard() { ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(), 0); }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_PICK && res == RESULT_OK && data != null && data.getData() != null) {
            try { Bitmap[] th = new Bitmap[1]; String b = toJpegB64(this, data.getData(), th); setAttach(b, th[0]); } catch (Exception e) { toast("No pude abrir esa foto"); }
        } else if (req == REQ_VOICE) {
            ArrayList<String> r = data == null ? null : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (res == RESULT_OK && r != null && !r.isEmpty()) { if (callMode) send(r.get(0), null, true, false); else { input.append((input.length() > 0 ? " " : "") + r.get(0)); input.setSelection(input.length()); } }
            else if (callMode) { callMode = false; refreshChips(); toast("📞 Colgaste"); }
        } else if (req == REQ_PROJ) {
            if (res == RESULT_OK && data != null) {
                Intent s = new Intent(this, CaptureService.class).putExtra(CaptureService.EXTRA_CODE, res).putExtra(CaptureService.EXTRA_DATA, data);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(s); else startService(s);
                if (lookAfterGrant) { lookAfterGrant = false; h.postDelayed(() -> { if (CaptureService.active()) startLook(lookPrompt); else toast("No se activó la captura"); }, 900); }
            } else toast("Sin permiso no puedo ver tu pantalla 🙈");
        }
    }

    // ================= enviar =================
    private void sendTyped() {
        String t = input.getText().toString().trim(); if (t.isEmpty() && attachB64 == null) return;
        String img = attachB64; input.setText(""); setAttach(null, null); send(t, img, false, false);
    }
    private void setBusy(boolean b) {
        busy = b; typingRow.setVisibility(b ? View.VISIBLE : View.GONE); refreshStatus(); stage.setBusy(b || voice.speaking);
        if (b) { typingRow.setAlpha(0f); typingRow.setTranslationY(Ui.dp(this, 10)); typingRow.animate().alpha(1f).translationY(0).setDuration(220).start(); typingRow.getChildAt(0).invalidate(); }
    }

    void send(String text, String image, boolean voiceIn, boolean screen) {
        if (busy) { toast("Espérame, ando contestando 😅"); return; }
        add("user", text.isEmpty() ? "(foto)" : text, null, image != null);
        stage.gesture("atencion");
        lastUserAt = System.currentTimeMillis(); idlePinged = false; h.removeCallbacks(idleTick);
        // ---- comandos locales ----
        String mem = Memories.parseCommand(text); String note = "";
        if (mem != null) { Memories.add(this, mem); note = "\n(Acabas de guardar este recuerdo en el cel: \"" + mem + "\". Confírmaselo natural y corto.)"; stage.burst("💜", 6); }
        String nt = Brain.noteCmd(text);
        if (nt != null) { Notes.add(this, nt, 0); note += "\n(Acabas de anotar en sus notas: \"" + nt + "\". Confírmaselo corto; está en ⋮ → Recuerdos y notas.)"; stage.burst("📝", 5); }
        if (image == null && LOOK.matcher(text).find()) { startLook(text); return; }
        String g = Ai.guard(text, prefs.adult());
        if (g != null) { add("assistant", g, "filtro", false); if (voiceIn || prefs.voice()) speak(g); return; }
        // ---- dibujar ----
        String dq = image == null ? Brain.drawQuery(text) : null;
        if (dq != null) {
            if (Ai.guard(dq, false) != null || Pattern.compile("(?i)\\b(desnud|sexy|sexo|porno|nude|bikini|lencer|encuerad|tetas|nalgas|hot)\\w*").matcher(dq).find())
                { add("assistant", "nel, eso no lo dibujo 🙅 pídeme otra cosa y te la hago bien chida", "filtro", false); return; }
            if (!Ai.online(this) || prefs.flag("local_only", false)) { requestReply(null, null, voiceIn, false, "\n(Te pidió que le dibujes \"" + dq + "\" pero ahorita no hay internet y dibujar lo necesita: díselo en tu voz, corto, y propón otra cosa.)", null); return; }
            drawImage(dq); return;
        }
        String phys = Brain.physical(text); if (phys != null) stage.burst(phys, 9);
        tone = Brain.detectTone(text);
        if (prefs.mood().equals("auto")) { Humano.autoMood(prefs, text, prefs.adult()); stage.setMood(Humano.eff(prefs)); refreshStatus(); }
        Object[] rm = image == null ? Humano.parseReminder(text) : null;
        if (rm != null) { Notes.remind(this, (String) rm[0], (Integer) rm[1]); stage.burst("⏰", 5);
            note += "\n(Acabas de programar en el cel un recordatorio para dentro de " + rm[1] + " minutos: \"" + rm[0] + "\". Confírmaselo en tu voz y con tu humor, corto. Te va a avisar con una notificación.)"; }
        Brain.updateProfile(this, text); Brain.autoMemory(this, text); Brain.learnLimits(this, text);
        if (prefs.adult() && Ai.minorSignal(text)) { prefs.put("adult", false); note += "\n(Se apagó el modo +18 porque salió algo de menores. Sigue normal y sin nada sexual.)"; }
        String q = image == null ? Brain.researchQuery(text) : null;
        requestReply(null, image, voiceIn, screen, note, q);
    }
    private void requestReply(String hiddenUser, String image, boolean voiceIn, boolean screen, String note) { requestReply(hiddenUser, image, voiceIn, screen, note, null); }

    /** Kira escribe primero (saludo, mensajito si te quedas callado, escenario, cambio de humor). */
    private void kiraStarts(String hint) {
        if (busy) return;
        requestReply("[nota interna, NO la menciones ni la cites: " + hint + "]", null, false, false, null, null);
    }
    private void regenerate() {
        if (busy) return;
        int lu = lastUserIndex();
        for (int i = items.size() - 1; i > lu; i--) if (!items.get(i).role.equals("user")) items.remove(i);
        save(); renderAll();
        requestReply(lu < 0 ? "[nota interna: saluda]" : null, null, false, false, "\n(Él pidió OTRA respuesta distinta a la anterior: cambia de enfoque y palabras.)", null);
    }

    boolean curKeepQ; double curCapMul = 1;
    private void requestReply(String hiddenUser, String image, boolean voiceIn, boolean screen, String note, String research) {
        String now = new SimpleDateFormat("EEEE d 'de' MMMM yyyy, HH:mm", new Locale("es", "MX")).format(new Date());
        final String mood = Humano.eff(prefs); final Humano.Spec sp = Humano.spec(mood);
        StringBuilder extra = new StringBuilder(), lh = new StringBuilder(); boolean botQ = false;
        extra.append(HandsService.screenContext(this));
        extra.append("\nFecha y hora en su cel: ").append(now).append(".");
        String gid = prefs.str("game", ""); int left = prefs.num("game_left", 0);
        boolean gameOn = !gid.isEmpty() && left > 0 && Brain.game(gid) != null;
        curKeepQ = hiddenUser != null || gameOn; curCapMul = research != null ? 2.0 : 1.0;
        if (gameOn) { String gi = "\nESTÁN JUGANDO: " + Brain.game(gid)[4] + " Tu estilo en este humor: " + sp.game + " Si él dice que ya no o cambia de tema, sueltan el juego.";
            extra.append(gi); lh.append(gi); prefs.put("game_left", left - 1); }
        if (image != null) extra.append(screen ? "\nTe mandó una CAPTURA DE SU PANTALLA: dile qué ves y ayúdalo con lo que pidió, en tu estilo. Si hay datos privados (contraseñas, tarjetas), no los repitas." : "\nTe mandó una foto: coméntala como Kira, con detalle. Si aparece alguien que parece menor de edad, descríbelo solo neutral y nada sexual.");
        if (voiceIn) extra.append("\nVa a oír tu respuesta en voz alta: contesta corto, sin emojis ni símbolos.");
        if (note != null) { extra.append(note); lh.append(note); }
        if (hiddenUser == null && image == null && !gameOn) {
            int lu0 = lastUserIndex(); String ut = lu0 >= 0 ? items.get(lu0).text : "";
            String lenH = Humano.lengthHint(mood, ut, prefs.adult()); extra.append(lenH);
            if (Humano.asksIfBot(ut)) { extra.append(Humano.BOTQ_HINT); lh.append(Humano.BOTQ_HINT); botQ = true; }
            if (rnd.nextInt(7) == 0) { String ld = Humano.leadHint(); extra.append(ld); curKeepQ = true; }
            List<String> am = Brain.autoMemories(this);
            if (!am.isEmpty() && rnd.nextInt(5) == 0) { String cb = "\n(Si viene al caso, retoma esto que él te contó antes, como amiga que se acuerda: " + am.get(rnd.nextInt(am.size())) + ")"; extra.append(cb); }
        }
        lh.append(Brain.toneText(tone, prefs.adult()));
        final String sysBase = Brain.system(this, null, true, tone);
        final List<Ai.Msg> msgs = new ArrayList<>();
        int from = Math.max(0, items.size() - 24);
        for (int i = from; i < items.size(); i++) { Item it = items.get(i); if (it.role.equals("system")) continue;
            String tx = it.sticker != null ? "(sticker: " + it.sticker + ")" : it.gimg != null ? "(le mandaste una imagen que dibujaste)" + (it.text == null ? "" : " " + it.text) : it.text;
            boolean last = i == items.size() - 1; msgs.add(new Ai.Msg(it.role, tx, last && hiddenUser == null ? image : null)); }
        if (hiddenUser != null) msgs.add(new Ai.Msg("user", hiddenUser));
        while (!msgs.isEmpty() && !msgs.get(0).role.equals("user")) msgs.remove(0);
        // fusiona turnos seguidos del mismo rol (algunos proveedores lo exigen)
        for (int i = msgs.size() - 1; i > 0; i--) if (msgs.get(i).role.equals(msgs.get(i - 1).role) && msgs.get(i).image == null && msgs.get(i - 1).image == null) { msgs.set(i - 1, new Ai.Msg(msgs.get(i).role, msgs.get(i - 1).text + "\n" + msgs.get(i).text)); msgs.remove(i); }
        final Ai.Opts o = new Ai.Opts(); o.adult = prefs.adult(); o.temp = sp.temp; o.max = sp.maxTok + (prefs.intense() ? 120 : 0);
        o.check = botQ ? Humano::badBotQ : Humano::bad; o.localSys = Brain.systemLocal(this); o.stream = txt -> h.post(() -> liveUpdate(txt));
        final boolean multi = prefs.multi(), vis = image != null; final String ex = extra.toString(); final String lhs = lh.toString();
        final Item lastUser = lastUserIndex() >= 0 ? items.get(lastUserIndex()) : null;
        setBusy(true);
        final long started = System.currentTimeMillis();
        exec.execute(() -> {
            String exAll = ex, lhAll = lhs; List<String> srcs = new ArrayList<>();
            if (research != null) {
                boolean canWeb = Ai.online(this) && !prefs.flag("local_only", false);
                String found = canWeb ? Brain.webSearch(research, srcs) : "";
                exAll += found.isEmpty() ? "\n(Buscaste \"" + research + "\" en internet y no salió nada claro o no hay conexión: dilo honesto y natural, y da lo que sepas sin inventar datos.)"
                        : "\nINVESTIGASTE \"" + research + "\" EN INTERNET. Datos encontrados (úsalos, no inventes nada fuera de esto). Cuéntalo como Kira: " + sp.research + "\n" + found;
                lhAll += found.isEmpty() ? "\n(No pudiste buscar en internet: dilo natural y da lo que sepas sin inventar datos.)" : "\nBuscaste \"" + research + "\". Datos (no inventes fuera de esto): " + (found.length() > 900 ? found.substring(0, 900) : found) + "\nCuéntalo corto: " + sp.research;
            }
            o.localHints = lhAll;
            Ai.Result r = null; String err = null;
            try { r = multi ? Ai.agent(this, sysBase + exAll, msgs, o, vis) : Ai.complete(this, sysBase + exAll, msgs, o, vis); }
            catch (Ai.ProvErr e) { err = e.getMessage(); }
            final Ai.Result fr = r; final String fe = err; final String src = srcs.isEmpty() ? null : host(srcs);
            long wait = Math.max(0, 500 - (System.currentTimeMillis() - started));
            h.postDelayed(() -> {
                if (fr == null) {
                    clearLive(); setBusy(false);
                    add("system", "⚠️ No pude contestar:\n" + (fe == null || fe.isEmpty() ? "error" : fe) + "\nRevisa tus llaves en ⋮ → Ajustes, o baja el modelo sin internet (Ajustes → 📴 Kira sin internet).", null, false);
                    if (callMode) { callMode = false; refreshChips(); }
                    return;
                }
                deliver(fr, lastUser, voiceIn, src);
            }, wait);
        });
    }
    // ---- texto en vivo (modelo del cel) ----
    private View liveWrap;
    private void liveUpdate(String raw) {
        if (!busy) return;
        String t = raw.replaceAll("(?s)ACCIONES:.*", "").replaceAll("\\[(reac|sticker):[^\\]]*\\]?", "").replaceAll("^\\s*(?i:kira)\\s*[:：]\\s*", "").trim();
        if (t.isEmpty()) return;
        if (liveWrap == null) {
            Item tmp = new Item(); tmp.role = "assistant"; tmp.text = t; tmp.t = System.currentTimeMillis();
            liveWrap = bubble(tmp); list.addView(liveWrap); typingRow.setVisibility(View.GONE);
        } else {
            LinearLayout b = (LinearLayout) ((FrameLayout) liveWrap).getChildAt(0);
            if (b.getChildCount() > 0 && b.getChildAt(0) instanceof TextView) ((TextView) b.getChildAt(0)).setText(t);
        }
        scrollDown();
    }
    private void clearLive() { if (liveWrap != null) { list.removeView(liveWrap); liveWrap = null; } }
    static String host(List<String> urls) {
        List<String> out = new ArrayList<>();
        for (String u : urls) { try { String hst = Uri.parse(u).getHost(); if (hst != null && !out.contains(hst)) out.add(hst); } catch (Exception ignored) { } }
        return String.join(" · ", out);
    }

    /** Entrega la respuesta como varios mensajitos con "escribiendo…" entre ellos, reacciones y stickers. */
    private void deliver(Ai.Result fr, Item lastUser, boolean voiceIn, String src) {
        clearLive(); final String mood = Humano.eff(prefs);
        Actions.Parsed p = Actions.parse(fr.text);
        String text = p.text;
        Matcher rm = REAC.matcher(text);
        String reac = null; if (rm.find()) { reac = rm.group(1).trim(); text = text.substring(rm.end()); }
        String sticker = null; Matcher sm = STICKER.matcher(text);
        if (sm.find()) { sticker = sm.group(1).toLowerCase(Locale.ROOT); text = (text.substring(0, sm.start()) + text.substring(sm.end())).trim(); }
        text = text.replaceAll("\\[(reac|sticker):[^\\]]*\\]", "").trim();
        text = Humano.polish(text, mood, curKeepQ, curCapMul);
        if (sticker == null && !curKeepQ && p.actions.isEmpty()) sticker = Humano.stickerFor(mood, text);
        if (reac == null && rnd.nextInt(9) == 0) reac = Humano.spec(mood).reac;
        if (text.isEmpty() && sticker == null && !p.actions.isEmpty()) text = "va, déjame hacerlo 😈";
        if (text.isEmpty() && sticker == null) text = "jaja";
        if (lastUser != null && reac == null && !tone.equals("neutral") && rnd.nextInt(4) == 0) reac = tone.equals("caliente") ? "🔥" : tone.equals("tierno") ? "❤️" : tone.equals("jugueton") ? "😂" : null;
        if (lastUser != null && reac != null && lastUser.reac == null) { final String fr2 = reac; final Item lu = lastUser; h.postDelayed(() -> setReaction(lu, fr2), 250); }
        final List<String> parts = split(text);
        final String fsticker = STICKERS_SET(sticker) ? sticker : null; final String full = text;
        final Runnable[] step = new Runnable[1]; final int[] idx = {0};
        final boolean wasLive = fr.local;
        step[0] = () -> {
            if (idx[0] < parts.size()) {
                setBusy(false);
                Item it = addItem("assistant", parts.get(idx[0]), fr.via, false, null, null, idx[0] == parts.size() - 1 ? src : null);
                idx[0]++;
                if (idx[0] < parts.size() || fsticker != null) { h.postDelayed(() -> setBusy(true), 200); h.postDelayed(step[0], 450 + Math.min(2600, parts.get(Math.min(idx[0], parts.size() - 1)).length() * 40)); return; }
            } else if (fsticker != null) { setBusy(false); addItem("assistant", "", fr.via, false, fsticker, null, null); }
            setBusy(false);
            String gz = replyGesture(full); if (gz != null) stage.gesture(gz);
            if (voiceIn || prefs.voice()) speak(full);
            if (!p.actions.isEmpty()) { hideKeyboard(); Actions.start(this, p.actions); }
            scheduleIdle();
        };
        h.postDelayed(step[0], wasLive || parts.isEmpty() ? 0 : Math.max(0, Math.min(1900, parts.get(0).length() * 30 - 500)));
    }
    static final Pattern G_LAUGH = Pattern.compile("(?i)(ja(ja)+|je(je)+|jsjs|\\bxd\\b|😂|🤣|😜|😝|te pasas|no mames|qué menso|tontito)");
    static final Pattern G_FLIRT = Pattern.compile("(?i)(😈|🔥|😘|💋|😏|🥵|guapo|rico|antoj|bes[oa]|provoc|travies|mi rey|papacito|ganas de ti)");
    static final Pattern G_SAD = Pattern.compile("(?i)(triste|😢|😭|😔|🥺|me dolió|me duele|extrañ|me siento mal|qué mal)");
    static final Pattern G_JEALOUS = Pattern.compile("(?i)(celos|con quién (andas|estabas|hablas)|quién es esa|ni me hables|me vale|hmph|😒|😤|😠)");
    /** Qué gesto hace Kira según lo que contestó y su humor. */
    String replyGesture(String t) {
        String m = Humano.eff(prefs);
        if (G_JEALOUS.matcher(t).find() || (m.equals("celosa") && rnd.nextInt(3) == 0)) return "celosa";
        if (G_SAD.matcher(t).find()) return "triste";
        if (G_LAUGH.matcher(t).find()) return "risa";
        if ((prefs.adult() || m.equals("traviesa") || m.equals("intensa")) && G_FLIRT.matcher(t).find()) return "coqueta";
        if (m.equals("tierna") && rnd.nextInt(3) == 0) return "coqueta";
        return Humano.gestureFor(m);
    }
    static boolean STICKERS_SET(String s) { if (s == null) return false; for (String x : STICKERS) if (x.equals(s)) return true; return false; }
    static List<String> split(String text) {
        List<String> out = new ArrayList<>();
        String[] blocks = text.split("\\n\\s*\\n");
        if (blocks.length == 1) {
            String[] lines = text.split("\\n");
            boolean shortLines = lines.length >= 2 && lines.length <= 3;
            for (String l : lines) if (l.length() > 140 || l.trim().matches("^([-•*]|\\d+[.)]).*")) shortLines = false;
            if (shortLines) { for (String l : lines) if (!l.trim().isEmpty()) out.add(l.trim()); return out; }
            out.add(text.trim()); return out;
        }
        for (String b : blocks) if (!b.trim().isEmpty()) out.add(b.trim());
        if (out.size() == 1 && out.get(0).length() > 80 && out.get(0).length() < 280 && !out.get(0).contains("\n") && Humano.R.nextInt(3) == 0) {
            String t0 = out.get(0); int mid = t0.length() / 2, best = -1;
            Matcher mm = Pattern.compile("[.!?…]+\\s+").matcher(t0);
            while (mm.find()) { if (best < 0 || Math.abs(mm.end() - mid) < Math.abs(best - mid)) best = mm.end(); }
            if (best > 20 && t0.length() - best > 15) { out.clear(); out.add(t0.substring(0, best).trim()); out.add(t0.substring(best).trim()); }
        }
        if (out.size() > 4) { List<String> m = new ArrayList<>(out.subList(0, 3)); m.add(String.join("\n\n", out.subList(3, out.size()))); return m; }
        return out;
    }

    /** Tarjeta "¿Permitir?" dentro del chat. */
    private void confirmCard(String q, Runnable yes, Runnable no) {
        h.post(() -> {
            LinearLayout c = Ui.col(this); c.setBackground(Ui.round(0xE0251832, Ui.dp(this, 16), Ui.dp(this, 1), Ui.PURPLE));
            int p = Ui.dp(this, 12); c.setPadding(p, p, p, p);
            c.addView(Ui.text(this, "😈 " + q, 16, Color.WHITE));
            LinearLayout r = Ui.row(this); r.setGravity(Gravity.END);
            Button bn = Ui.button(this, "No", 0xFF3A3340), by = Ui.button(this, "Permitir", 0xFF8A2BE2);
            LinearLayout.LayoutParams l2 = Ui.lpm(this, -2, -2, 8); l2.leftMargin = Ui.dp(this, 10);
            r.addView(bn, Ui.lpm(this, -2, -2, 8)); r.addView(by, l2); c.addView(r);
            LinearLayout.LayoutParams lp = Ui.lp(-1, -2); lp.topMargin = Ui.dp(this, 6); lp.bottomMargin = Ui.dp(this, 6); lp.leftMargin = Ui.dp(this, 12); lp.rightMargin = Ui.dp(this, 12);
            list.addView(c, lp); c.post(() -> animateIn(c, false)); scrollDown();
            View.OnClickListener done = v -> { bn.setEnabled(false); by.setEnabled(false); c.setAlpha(0.55f); r.setVisibility(View.GONE);
                ((TextView) c.getChildAt(0)).append(v == by ? "\n→ Permitido ✓" : "\n→ No ✗"); if (v == by) yes.run(); else no.run(); };
            bn.setOnClickListener(done); by.setOnClickListener(done);
        });
    }
}
