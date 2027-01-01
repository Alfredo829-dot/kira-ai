package com.kiraai.app;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.InputType;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.PopupWindow;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.Normalizer;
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

/** v1.5 "puro chat": como WhatsApp. Kira de fondo en video, humores, memoria, fotos por chat. */
public class MainActivity extends Activity implements DemoLock.Listener {
    static volatile boolean resumed;
    static MainActivity live;
    private static final Pattern REAC = Pattern.compile("^\\s*\\[reac:\\s*([^\\]]{1,8})\\]\\s*");
    static final String[] REACTIONS = {"❤️", "😂", "😈", "🔥", "😮", "😢"};

    static final class Item { String role, text, via, reac, img, src; long t; View view; TextView badge; }
    private final List<Item> items = new ArrayList<>();
    private final ExecutorService exec = Executors.newSingleThreadExecutor(), imgExec = Executors.newFixedThreadPool(2);
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private Prefs prefs; private Stage stage; private DemoLock demo;
    private FrameLayout root; private LinearLayout content, topBar, list, inputBar, typingRow; private View lockView;
    private ScrollView sv; private EditText input; private TextView status;
    private String tone = "neutral"; private boolean busy, idlePinged, greeted; private int chatVer = -1;
    private long lastUserAt; private int renderFrom = -1;   // 2.1: ventana de render (historial largo sin trabar el cel)

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        Persona.defName(this);   // 1.7.5: decide el nombre por defecto antes de guardar nada
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        getWindow().setStatusBarColor(0xFF140E1C); getWindow().setNavigationBarColor(0xFF0C0810);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        build();
        setContentView(root);
        String draft = prefs.str("chat_draft", ""); if (!draft.isEmpty()) { input.setText(draft); input.setSelection(draft.length()); }   // 2.1: borrador que sobrevive cerrar la app
        if (Cfg.DEMO) demo = new DemoLock(this, this);
        testHook(getIntent());
        handleShare(getIntent());
    }

    // ================= fotos compartidas hacia Kira (desde Gemini u otra app) =================
    private Intent pendingShare;
    private void handleShare(Intent in) {
        if (in == null) return;
        String a = in.getAction();
        if (!Intent.ACTION_SEND.equals(a) && !Intent.ACTION_SEND_MULTIPLE.equals(a)) return;
        pendingShare = in; setIntent(new Intent(this, MainActivity.class));
    }
    /** 1.5.3: conversación compartida (.txt/.json o texto) → preguntar si se importa. */
    private boolean sharedChat(Intent in) {
        String type = in.getType() == null ? "" : in.getType().toLowerCase();
        boolean texty = type.startsWith("text/") || type.equals("application/json") || type.equals("application/octet-stream");
        if (!texty || Intent.ACTION_SEND_MULTIPLE.equals(in.getAction())) return false;
        Uri u = null; try { u = in.getParcelableExtra(Intent.EXTRA_STREAM); if (u == null && in.getClipData() != null && in.getClipData().getItemCount() > 0) u = in.getClipData().getItemAt(0).getUri(); } catch (Exception ignored) { }
        final Uri fu = u; final String txt = in.getStringExtra(Intent.EXTRA_TEXT);
        if (fu == null && txt == null) return false;
        imgExec.execute(() -> { String s = fu != null ? readAll(fu) : txt; h.post(() -> offerImport(s)); });
        return true;
    }
    private void receiveShared() {
        Intent in = pendingShare; pendingShare = null; if (in == null) return;
        if (sharedChat(in)) return;
        java.util.List<Uri> us = new ArrayList<>();
        try {
            if (Intent.ACTION_SEND_MULTIPLE.equals(in.getAction())) { java.util.List<Uri> l = in.getParcelableArrayListExtra(Intent.EXTRA_STREAM); if (l != null) us.addAll(l); }
            else { Uri u = in.getParcelableExtra(Intent.EXTRA_STREAM); if (u != null) us.add(u); }
            if (us.isEmpty() && in.getClipData() != null) for (int i = 0; i < in.getClipData().getItemCount(); i++) { Uri u = in.getClipData().getItemAt(i).getUri(); if (u != null) us.add(u); }
        } catch (Exception ignored) { }
        if (us.isEmpty()) return;
        if (locked()) { toast("La demo está bloqueada"); return; }
        final java.util.List<Uri> list0 = us.size() > 4 ? us.subList(0, 4) : us;
        imgExec.execute(() -> {
            java.util.List<String> keys = new ArrayList<>();
            for (Uri u : list0) { String k = Img.importUri(this, u); if (k != null) keys.add(k); }
            h.post(() -> {
                if (keys.isEmpty()) { add("assistant", "uy, esa foto no me llegó bien 😩 ¿me la compartes otra vez?", "compartida"); return; }
                prefs.put("gem_pending", "");
                for (String k : keys) addItem("assistant", Humano.pick(GEM_GOT), "gemini", k, null);
                stage.burst("📸", 6);
            });
        });
    }
    int accent() { return Stage.accent(prefs.theme()); }

    // ================= UI =================
    private ImageView icon(int res, View.OnClickListener l, String desc) {
        ImageView i = new ImageView(this); if (desc != null) i.setContentDescription(desc); i.setImageResource(res); int p = Ui.dp(this, 11); i.setPadding(p, p, p, p);
        i.setOnClickListener(l); i.setBackgroundResource(android.R.drawable.list_selector_background); return i;
    }
    private void build() {
        root = new FrameLayout(this); root.setBackgroundColor(Ui.BG);
        stage = new Stage(this); stage.setAnimate(prefs.flag("anim", true)); stage.setMood(Humano.eff(prefs));
        root.addView(stage, new FrameLayout.LayoutParams(-1, -1));
        content = Ui.col(this); root.addView(content, new FrameLayout.LayoutParams(-1, -1));

        // ---- barra de arriba estilo WhatsApp ----
        topBar = Ui.row(this); topBar.setBackgroundColor(0xD9140E1C);   // 1.7 topBar.setPadding(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
        topBar.addView(icon(R.drawable.ic_back, v -> moveTaskToBack(true), "Atrás"), Ui.lp(Ui.dp(this, 46), Ui.dp(this, 56)));
        FrameLayout av = new FrameLayout(this);
        ImageView face = new ImageView(this); face.setImageResource(R.drawable.kira_avatar); faceIv = face; applyAvatar();   // 1.7.2 face.setScaleType(ImageView.ScaleType.CENTER_CROP);
        // 1.7: foto redonda con aro de "en línea"
        android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable(); ring.setShape(android.graphics.drawable.GradientDrawable.OVAL); ring.setColor(0xFF2A2234); ring.setStroke(Ui.dp(this, 2), 0xFF9B4DFF);
        av.setBackground(ring); int rp = Ui.dp(this, 4); av.setPadding(rp, rp, rp, rp);
        face.setBackground(Ui.round(0xFF2A2234, Ui.dp(this, 20))); face.setClipToOutline(true);
        av.addView(face, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        View dot = new View(this); dot.setBackground(Ui.round(0xFF25D366, Ui.dp(this, 6), Ui.dp(this, 2), 0xFF140E1C));
        av.addView(dot, new FrameLayout.LayoutParams(Ui.dp(this, 12), Ui.dp(this, 12), Gravity.BOTTOM | Gravity.END));
        LinearLayout.LayoutParams avp = Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48)); avp.rightMargin = Ui.dp(this, 10);
        topBar.addView(av, avp);
        av.setContentDescription("Foto de Kira, toca para cambiar su humor"); av.setOnClickListener(v -> pickMood());
        LinearLayout names = Ui.col(this);
        TextView name = Ui.text(this, Cfg.DEMO ? "Kira 💜 (demo)" : "Kira 😈💜", 18, Color.WHITE); nameTv = name;   /* 1.6 */ name.setTypeface(Typeface.DEFAULT_BOLD); name.setSingleLine();
        status = Ui.text(this, "en línea", 14, 0xFFB8B4BE); status.setSingleLine();
        names.addView(name); names.addView(status);
        names.setOnClickListener(v -> pickMood());
        topBar.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView more = icon(R.drawable.ic_more, null, "Más opciones"); more.setOnClickListener(v -> openMenu(v));
        topBar.addView(more, Ui.lp(Ui.dp(this, 46), Ui.dp(this, 56)));
        content.addView(topBar, Ui.lp(-1, -2));

        // ---- mensajes ----
        sv = new ScrollView(this); sv.setFillViewport(true); sv.setVerticalScrollBarEnabled(false); sv.setClipToPadding(false);
        final android.view.GestureDetector gd = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onSingleTapUp(android.view.MotionEvent e) {
                float y = e.getY() + sv.getScrollY() - list.getTop();
                for (int i = 0; i < list.getChildCount(); i++) { View ch = list.getChildAt(i); if (y >= ch.getTop() && y <= ch.getBottom()) return false; }
                stage.tap(e.getX(), e.getY() + sv.getTop()); return false; } });
        sv.setOnTouchListener((v, ev) -> { gd.onTouchEvent(ev); return false; });
        list = Ui.col(this); list.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        sv.addView(list, new FrameLayout.LayoutParams(-1, -2));
        content.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        // ---- "escribiendo" con puntitos que brincan ----
        typingRow = Ui.row(this); typingRow.setBackground(Ui.round(0xCC1C1526, Ui.dp(this, 18), Ui.dp(this, 1), 0x33C9A6FF));   // 1.7
        typingRow.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        Stage.Dots dots = new Stage.Dots(this); typingRow.addView(dots, Ui.lp(Ui.dp(this, 34), Ui.dp(this, 20)));
        TextView tyTx = Ui.text(this, " Kira está escribiendo…", 14, 0xFFE8E2EE); typingTv = tyTx; typingRow.addView(tyTx);   // 1.6
        LinearLayout.LayoutParams tp = Ui.lp(-2, -2); tp.leftMargin = Ui.dp(this, 10); tp.bottomMargin = Ui.dp(this, 6);
        content.addView(typingRow, tp); typingRow.setVisibility(View.GONE);

        // ---- barra de escribir ----
        inputBar = Ui.row(this); inputBar.setBackgroundColor(0x00000000); inputBar.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 8));   // 1.7
        LinearLayout pill = Ui.row(this); pill.setBackground(Ui.round(0xE6221A2C, Ui.dp(this, 26), Ui.dp(this, 1), 0x40C9A6FF));
        pill.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 4), 0);
        inputBar.addView(pill, new LinearLayout.LayoutParams(0, -2, 1));
        input = new EditText(this); input.setHint("Mensaje..."); input.setHintTextColor(0xFF8F86A0); input.setTextColor(Color.WHITE); input.setTextSize(17);
        input.setBackground(null); input.setMaxLines(5); input.setMinHeight(Ui.dp(this, 48));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setOnFocusChangeListener((v, f) -> { if (f) scrollDown(); });
        input.addTextChangedListener(new android.text.TextWatcher() { public void beforeTextChanged(CharSequence s,int a,int b,int c){} public void onTextChanged(CharSequence s,int a,int b,int c){} public void afterTextChanged(android.text.Editable e){ prefs.put("chat_draft", e.toString()); } });
        pill.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        pill.addView(icon(R.drawable.ic_emoji, v -> emojis(v), "Emojis"), Ui.lp(Ui.dp(this, 42), Ui.dp(this, 46)));
        TextView clip = Ui.text(this, "📎", 20, Color.WHITE); clip.setGravity(Gravity.CENTER); clip.setContentDescription("Mandar imagen");   // 1.7.3
        clip.setOnClickListener(v -> pickChatImage());
        pill.addView(clip, Ui.lp(Ui.dp(this, 40), Ui.dp(this, 46)));
        ImageView send = icon(R.drawable.ic_send, null, "Enviar");
        android.graphics.drawable.GradientDrawable sb = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{0xFFB061FF, 0xFF6A1BBE});
        sb.setShape(android.graphics.drawable.GradientDrawable.OVAL); send.setBackground(sb);
        send.setOnClickListener(v -> { v.animate().cancel(); v.setScaleX(0.82f); v.setScaleY(0.82f); v.setRotation(-20f);
            v.animate().scaleX(1f).scaleY(1f).rotation(0f).setDuration(260).setInterpolator(new OvershootInterpolator(3f)).start(); sendTyped(); });
        LinearLayout.LayoutParams sp2 = Ui.lp(Ui.dp(this, 50), Ui.dp(this, 50)); sp2.leftMargin = Ui.dp(this, 8);
        inputBar.addView(send, sp2);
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
    static void pop(View v) {
        ObjectAnimator a = ObjectAnimator.ofPropertyValuesHolder(v, PropertyValuesHolder.ofFloat("scaleX", 0.88f, 1f), PropertyValuesHolder.ofFloat("scaleY", 0.88f, 1f));
        a.setDuration(220); a.setInterpolator(new OvershootInterpolator(2.2f)); a.start();
    }
    void go(Class<?> c) { startActivity(new Intent(this, c)); overridePendingTransition(R.anim.kira_in, R.anim.kira_dim); }

    // ================= burbujas =================
    private void renderAll() {
        list.removeAllViews();
        if (renderFrom < 0 || renderFrom > items.size()) renderFrom = Math.max(0, items.size() - 140);   // 2.1: solo se dibujan los últimos 140; el historial completo sigue guardado
        if (renderFrom > 0) {
            TextView older = Ui.text(this, "↑ Ver mensajes anteriores (" + renderFrom + ")", 13.5f, 0xFFE3D6F2);
            older.setGravity(Gravity.CENTER); older.setPadding(Ui.dp(this,14), Ui.dp(this,8), Ui.dp(this,14), Ui.dp(this,8));
            older.setBackground(Ui.round(0xB31C1526, Ui.dp(this,14), Ui.dp(this,1), 0x33C9A6FF));
            older.setOnClickListener(v -> { renderFrom = Math.max(0, renderFrom - 140); int y = sv.getScrollY(); renderAll(); sv.post(() -> sv.scrollTo(0, Math.max(0, list.getHeight() - y))); });
            LinearLayout w = Ui.row(this); w.setGravity(Gravity.CENTER_HORIZONTAL); w.addView(older);
            LinearLayout.LayoutParams wp = Ui.lp(-1,-2); wp.topMargin = Ui.dp(this,4); wp.bottomMargin = Ui.dp(this,8); w.setLayoutParams(wp); list.addView(w);
        }
        String prevDay = null;
        for (int i = renderFrom; i < items.size(); i++) { Item it = items.get(i); String d = dayKey(it.t); if (!d.equals(prevDay)) { list.addView(dayChip(dayLabel(it.t))); prevDay = d; } list.addView(bubble(it)); }
        if (items.isEmpty()) list.addView(dayChip("Hoy"));
        scrollDown();
    }
    static String dayKey(long t) { return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date(t)); }
    static String dayLabel(long t) {
        java.util.Calendar c = java.util.Calendar.getInstance(), n = java.util.Calendar.getInstance(); c.setTimeInMillis(t);
        String k = dayKey(t); if (k.equals(dayKey(n.getTimeInMillis()))) return "Hoy";
        n.add(java.util.Calendar.DAY_OF_YEAR, -1); if (k.equals(dayKey(n.getTimeInMillis()))) return "Ayer";
        String f = new SimpleDateFormat(c.get(java.util.Calendar.YEAR) == java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) ? "EEEE d 'de' MMMM" : "d 'de' MMMM 'de' yyyy", new Locale("es", "MX")).format(new Date(t));
        return f.substring(0, 1).toUpperCase(Locale.ROOT) + f.substring(1);
    }
    private View dayChip(String label) {
        TextView d = Ui.text(this, label, 12, 0xFFE3D6F2); d.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); d.setLetterSpacing(0.04f);
        d.setBackground(Ui.round(0xB31C1526, Ui.dp(this, 12), Ui.dp(this, 1), 0x33C9A6FF));
        d.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4));
        LinearLayout w = Ui.row(this); w.setGravity(Gravity.CENTER_HORIZONTAL); w.addView(d);
        LinearLayout.LayoutParams wp = Ui.lp(-1, -2); wp.topMargin = Ui.dp(this, 6); wp.bottomMargin = Ui.dp(this, 10); w.setLayoutParams(wp);
        return w;
    }
    private View bubble(final Item it) {
        boolean me = it.role.equals("user"), sys = it.role.equals("system");
        FrameLayout wrap = new FrameLayout(this);
        LinearLayout b = Ui.col(this);
        int sw = getResources().getDisplayMetrics().widthPixels;
        int acc = accent();
        // 1.7: burbujas modernas con colita; él degradado morado, Kira vidrio oscuro
        int tl = Ui.dp(this, 7);
        if (sys) b.setBackground(Ui.round(0xB3302838, Ui.dp(this, 14)));
        else b.setBackground(new BubbleBg(me, true, Ui.dp(this, 20), tl, acc));
        int px = Ui.dp(this, 14), py = Ui.dp(this, 9);
        b.setPadding(px + (!me && !sys ? tl : 0), py, px + (me ? tl : 0), Ui.dp(this, 6));
        if (it.img != null) {
            FrameLayout ph = new FrameLayout(this);
            int iw = (int) (sw * 0.66), ih = iw * Img.H / Img.W;
            ImageView iv = new ImageView(this); iv.setScaleType(ImageView.ScaleType.CENTER_CROP); iv.setBackground(Ui.round(0x33FFFFFF, Ui.dp(this, 10))); iv.setClipToOutline(true);
            ph.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            b.addView(ph, Ui.lp(iw, ih));
            showImage(it, iv, ph);
        }
        if (it.text != null && !it.text.isEmpty()) {
            TextView t = Ui.text(this, it.text, 16.5f, sys ? 0xFFE9DDF5 : Color.WHITE);
            if (!sys) t.setShadowLayer(Ui.dp(this, 2), 0, Ui.dp(this, 1), 0x99000000);   // 1.7.1: sombra sutil para leer sobre el video
            t.setLineSpacing(Ui.dp(this, 2), 1.06f); t.setMaxWidth((int) (sw * 0.90));   // 1.7: más ancho, sin scroll dentro
            t.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            b.addView(t);
        }
        if (it.src != null && !it.src.isEmpty()) {
            if (it.src.contains("http")) {   // 1.8
                for (String u : it.src.split("\\s+")) {
                    if (!u.startsWith("http")) continue;
                    String host = u; try { String hh = Uri.parse(u).getHost(); if (hh != null) host = hh; } catch (Exception ignored) { }
                    TextView s = Ui.text(this, "🔗 " + host, 12.5f, 0xFF9CC7FF); s.setMaxWidth((int) (sw * 0.90)); s.setPaintFlags(s.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
                    final String fu = u; s.setOnClickListener(v -> { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(fu))); } catch (Exception e) { toast("No pude abrir el enlace"); } });
                    b.addView(s);
                }
            } else { TextView s = Ui.text(this, "🔗 " + it.src, 11.5f, 0xFFBFA8E0); s.setMaxWidth((int) (sw * 0.90)); b.addView(s); }
        }
        String meta = new SimpleDateFormat("HH:mm", Locale.US).format(new Date(it.t)) + (me ? " ✓✓" : "");
        if (!me && !sys && it.via != null && it.via.startsWith("api:")) meta = it.via.substring(4) + "  ·  " + meta;   // 1.8.3: qué API contestó y cuánto tardó
        TextView tm = Ui.text(this, meta, 10.5f, me ? 0xB3EDE3F7 : 0x99CFC5DA); tm.setGravity(Gravity.END);   // 1.7: hora y palomitas discretas
        if (!me && !sys && !Voz.clean(it.text).isEmpty()) {   // 1.5.4: botón 🔊 en cada mensaje de Kira
            LinearLayout mr = Ui.row(this); mr.setGravity(Gravity.CENTER_VERTICAL);
            TextView sp = Ui.text(this, "🔊", 17, Color.WHITE); sp.setPadding(Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 14), Ui.dp(this, 2)); sp.setContentDescription("Escuchar a Kira");
            sp.setOnClickListener(v -> speakItem(it, sp));
            mr.addView(sp, new LinearLayout.LayoutParams(-2, -2)); mr.addView(tm, new LinearLayout.LayoutParams(0, -2, 1));
            b.addView(mr, Ui.lp(-1, -2));
        } else b.addView(tm, Ui.lp(-1, -2));
        // 1.7: la burbuja usa casi todo el ancho (lectura completa), alineada a su lado
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(sys ? -2 : -1, -2); bp.bottomMargin = Ui.dp(this, 4);
        bp.gravity = me ? Gravity.END : Gravity.START;
        if (!sys) { if (me) bp.leftMargin = Ui.dp(this, 40); else bp.rightMargin = Ui.dp(this, 28); }
        else bp.gravity = Gravity.CENTER_HORIZONTAL;
        wrap.addView(b, bp);
        TextView badge = Ui.text(this, it.reac == null ? "" : it.reac, 15, Color.WHITE);
        badge.setBackground(Ui.round(0xF02A2234, Ui.dp(this, 12), Ui.dp(this, 1), 0xFF3B3046)); badge.setPadding(Ui.dp(this, 6), Ui.dp(this, 1), Ui.dp(this, 6), Ui.dp(this, 1));
        FrameLayout.LayoutParams gp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | (me ? Gravity.START : Gravity.END)); gp.leftMargin = Ui.dp(this, 8); gp.rightMargin = Ui.dp(this, 8);
        wrap.addView(badge, gp); badge.setVisibility(it.reac == null ? View.GONE : View.VISIBLE);
        it.badge = badge;
        LinearLayout.LayoutParams p = Ui.lp(-1, -2); p.topMargin = Ui.dp(this, 3);
        p.gravity = sys ? Gravity.CENTER_HORIZONTAL : me ? Gravity.END : Gravity.START;
        if (sys) { p.leftMargin = Ui.dp(this, 16); p.rightMargin = Ui.dp(this, 16); }   // 1.7
        wrap.setLayoutParams(p);
        b.setOnLongClickListener(v -> { bubbleMenu(b, it); return true; });
        it.view = wrap;
        return wrap;
    }
    static int blend(int a, int b, float k) {
        int r = (int) (((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k), g = (int) (((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k), bl = (int) ((a & 255) * (1 - k) + (b & 255) * k);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
    private void animateIn(View v, boolean me) {
        v.setAlpha(0f); v.setTranslationY(Ui.dp(this, 22)); v.setScaleX(0.97f); v.setScaleY(0.97f);   // 1.7: entrada suave
        v.setPivotX(me ? v.getWidth() : 0);
        v.animate().alpha(1f).translationY(0).scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(new DecelerateInterpolator(1.6f)).start();
    }
    private void setReaction(Item it, String r) {
        it.reac = r; save();
        if (it.badge != null) { it.badge.setText(r == null ? "" : r); it.badge.setVisibility(r == null ? View.GONE : View.VISIBLE); if (r != null) { it.badge.setScaleX(0f); it.badge.setScaleY(0f); it.badge.animate().scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(new OvershootInterpolator(3f)).start(); } }
    }

    /** Menú al dejar presionado: reacciones + acciones. */
    private void bubbleMenu(View anchor, Item it) {
        LinearLayout box = Ui.col(this); box.setBackground(Ui.round(0xF71C1526, Ui.dp(this, 20), Ui.dp(this, 1), 0x4DC9A6FF));
        box.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        PopupWindow pw = new PopupWindow(box, -2, -2, true); pw.setElevation(14);
        if (!it.role.equals("system")) {
            LinearLayout er = Ui.row(this);
            for (String r : REACTIONS) {
                TextView t = Ui.text(this, r, 26, Color.WHITE); t.setPadding(Ui.dp(this, 7), Ui.dp(this, 4), Ui.dp(this, 7), Ui.dp(this, 4));
                t.setOnClickListener(v -> { pw.dismiss(); setReaction(it, r.equals(it.reac) ? null : r); if (it.role.equals("assistant")) stage.burst(r, 6); });
                er.addView(t);
            }
            box.addView(er);
        }
        List<String> acts = new ArrayList<>();
        if (it.text != null && !it.text.isEmpty()) { acts.add("📋 Copiar"); acts.add("📤 Compartir"); acts.add("💜 Guardar como recuerdo"); }
        if (it.role.equals("assistant") && !Voz.clean(it.text).isEmpty()) acts.add("🔊 Escuchar");
        if (it.img != null) acts.add("💾 Guardar foto en galería");
        if (it.role.equals("assistant") && isLastKira(it)) acts.add("↻ Otra respuesta");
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
    /** 1.5.4: 🔊 de cada burbuja. Toca otra vez para parar. */
    private void speakItem(Item it, TextView btn) {
        if (locked()) return;
        if (Voz.isActive(it.text)) { Voz.stop(); btn.setText("🔊"); return; }
        Voz.speak(this, prefs, it.text, st -> btn.setText(st == Voz.LOADING ? "⏳" : st == Voz.PLAYING ? "⏹" : "🔊"));
    }
    private boolean isLastKira(Item it) { int i = items.indexOf(it); return i >= 0 && i > lastUserIndex(); }
    private int lastUserIndex() { for (int i = items.size() - 1; i >= 0; i--) if (items.get(i).role.equals("user")) return i; return -1; }
    private void bubbleAction(String a, Item it) {
        if (a.startsWith("📋")) { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Kira", it.text)); toast("Copiado"); }
        else if (a.startsWith("📤")) startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, it.text), "Compartir"));
        else if (a.startsWith("💜")) { Memories.add(this, it.text); toast("Guardado en recuerdos 💜"); }
        else if (a.startsWith("🔊")) Voz.speak(this, prefs, it.text, null);
        else if (a.startsWith("💾")) saveImage(it);
        else if (a.startsWith("↻")) regenerate();
        else if (a.startsWith("🗑")) { items.remove(it); save(); renderAll(); }
    }

    private void scrollDown() { sv.post(() -> sv.fullScroll(View.FOCUS_DOWN)); h.postDelayed(() -> sv.fullScroll(View.FOCUS_DOWN), 280); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private Item add(String role, String text, String via) { return addItem(role, text, via, null, null); }
    private Item addItem(String role, String text, String via, String img, String src) {
        Item it = new Item(); it.role = role; it.text = text; it.via = via; it.t = System.currentTimeMillis(); it.img = img; it.src = src;
        if (Cfg.TEST) android.util.Log.i("KiraSay", role + ": " + (text == null ? "" : text.replace("\n", " ⏎ ")) + (img != null ? " [foto]" : "") + (via != null && role.equals("assistant") ? "   ‹" + via + "›" : ""));
        long prevT = items.isEmpty() ? 0 : items.get(items.size() - 1).t;
        items.add(it); while (items.size() > 400) items.remove(0);
        if (prevT == 0 || !dayKey(prevT).equals(dayKey(it.t))) list.addView(dayChip(dayLabel(it.t)));   // 1.7
        View v = bubble(it); list.addView(v); v.post(() -> animateIn(v, role.equals("user"))); scrollDown(); save(); return it;
    }

    // ================= persistencia =================
    private void save() {
        JSONArray a = new JSONArray();
        try { for (Item it : items) { JSONObject o = new JSONObject().put("r", it.role).put("x", it.text == null ? "" : it.text).put("v", it.via == null ? "" : it.via).put("t", it.t);
            if (it.reac != null) o.put("re", it.reac); if (it.img != null) o.put("im", it.img); if (it.src != null) o.put("src", it.src); a.put(o); } } catch (Exception ignored) { }
        prefs.raw().edit().putString("chat", a.toString()).apply();
    }
    private void load() {
        items.clear();
        try {
            JSONArray a = new JSONArray(prefs.raw().getString("chat", "[]"));
            for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); Item it = new Item(); it.role = o.getString("r"); it.text = o.getString("x"); it.via = o.optString("v"); it.t = o.optLong("t");
                it.reac = o.has("re") ? o.getString("re") : null; it.img = o.has("im") ? o.getString("im") : null; it.src = o.has("src") ? o.getString("src") : null;
                if (o.has("st") && it.text.isEmpty()) it.text = "(sticker)";          // chats viejos (1.4)
                if (o.has("gi") && it.text.isEmpty()) it.text = "(imagen)";
                if (it.img != null && !Img.file(this, it.img).exists()) { if (it.text.isEmpty()) continue; it.img = null; }
                if (it.text.isEmpty() && it.img == null) continue;
                items.add(it); }
        } catch (Exception ignored) { }
        if (items.isEmpty()) {
            Item it = new Item(); it.role = "assistant"; it.t = System.currentTimeMillis();
            it.text = prefs.anyKey() ? "qué onda 😈 aquí ando. de qué quieres platicar?" : "qué onda 😈 soy Kira. pa platicar conmigo pega una llave gratis de Groq o Gemini en ⋮ → Ajustes 💜 (o baja mi modelo sin internet ahí mismo)";
            items.add(it);
        }
        renderAll();
    }

    // ================= ciclo de vida =================
    @Override protected void onResume() {
        super.onResume(); resumed = true; live = this;
        int v = prefs.raw().getInt("chat_ver", 0); if (v != chatVer) { chatVer = v; load(); }
        stage.setAnimate(prefs.flag("anim", true)); stage.setMood(Humano.eff(prefs)); stage.setRunning(true);
        applyName();   // 1.6
        applyAvatar();   // 1.7.2
        String lookNow = Look.hasBgVideo(this) ? "v" : Look.hasBgPhoto(this) ? "p" : "o";
        if (lookSeen != null && !lookSeen.equals(lookNow)) stage.reloadBackground();
        lookSeen = lookNow;
        refreshStatus();
        if (demo != null) demo.resume();
        receiveShared();
        long lastT = items.isEmpty() ? 0 : items.get(items.size() - 1).t;
        if (!greeted && prefs.flag("kira_first", true) && lastUserIndex() >= 0 && System.currentTimeMillis() - lastT > 3 * 3_600_000L) {
            greeted = true; final long away = System.currentTimeMillis() - lastT; h.postDelayed(() -> kiraStarts(Brain.greetingHint(away) + " " + Humano.spec(Humano.eff(prefs)).proactive), 900);
        }
        scheduleIdle();
    }
    @Override protected void onPause() { super.onPause(); resumed = false; Voz.stop(); stage.setRunning(false); h.removeCallbacks(idleTick); if (demo != null) demo.pause(); }
    @Override protected void onDestroy() { if (live == this) live = null; h.removeCallbacksAndMessages(null); Voz.stop(); Llm.stop(); exec.shutdownNow(); imgExec.shutdownNow(); stage.release(); super.onDestroy(); }   // 2.1: sin hilos ni avisos colgados
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); testHook(i); handleShare(i); if (resumed) receiveShared(); }

    private final Runnable idleTick = () -> {
        if (!resumed || busy || idlePinged || !prefs.flag("kira_first", true) || locked()) return;
        if (input.length() > 0 || lastUserAt == 0) return;
        idlePinged = true; kiraStarts(Brain.idleHint() + " " + Humano.spec(Humano.eff(prefs)).proactive);
    };
    private void scheduleIdle() { h.removeCallbacks(idleTick); if (lastUserAt > 0 && !idlePinged) h.postDelayed(idleTick, 4 * 60_000L); }

    private ImageView faceIv; private String lookSeen;
    /** 1.7.2: foto de perfil elegida (o la original). */
    private void applyAvatar() {
        if (faceIv == null) return;
        Bitmap b = Look.hasAvatar(this) ? Look.decode(Look.avatar(this), 384) : null;
        if (b != null) faceIv.setImageBitmap(b); else faceIv.setImageResource(R.drawable.kira_avatar);
    }
    private TextView nameTv, typingTv;
    /** 1.6: nombre personalizado en la barra y en "escribiendo…". */
    private void applyName() {
        String n = Persona.name(this);
        if (nameTv != null && !Cfg.DEMO) nameTv.setText(n + " 😈💜");
        if (typingTv != null) typingTv.setText(" " + n + " está escribiendo…");
    }
    private void refreshStatus() {
        if (busy) { status.setText("escribiendo..."); return; }
        String em = Humano.eff(prefs); String[] m = Brain.mood(em);
        String s = prefs.mood().equals("auto") ? "en línea · ✨ " + m[2] + " " + Humano.spec(em).label : "en línea · " + m[2] + " " + Humano.spec(em).label;
        if (prefs.flag("serious", false)) s = "🧠 modo inteligente · " + s;   // 1.7.3
        if (prefs.flag("evil", false)) s = "😈 modo evil · " + s;   // 1.8.3
        if (demo != null && demo.state() == DemoLock.OK) s += " · demo " + (int) Math.ceil(demo.left() / 60000.0) + " min";
        status.setText(s);
    }

    // ================= DEMO: candado =================
    private boolean locked() { return demo != null && demo.state() != DemoLock.OK; }
    @Override public void onDemo(int st, long left) {
        refreshStatus();
        if (st == DemoLock.OK) { hideLock(); return; }
        showLock(st);
    }
    private void showLock(int st) {
        View f = getCurrentFocus(); if (f != null) ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0);
        if (lockView != null) root.removeView(lockView);
        LinearLayout c = Ui.col(this); c.setGravity(Gravity.CENTER); c.setBackgroundColor(0xF0100A16); c.setClickable(true); c.setFocusable(true);
        int p = Ui.dp(this, 28); c.setPadding(p, p, p, p);
        String t, m;
        if (st == DemoLock.LOCKED) { t = "⏳ Se acabó tu demo"; m = "Ya usaste tus " + Cfg.DEMO_MIN + " minutos de prueba con Kira en este cel.\n\nGracias por probarla 💜\nSi te late, pide la versión completa."; }
        else if (st == DemoLock.NEED_NET) { t = "📶 Conéctate a internet"; m = "Para empezar tu demo de " + Cfg.DEMO_MIN + " minutos, Kira necesita internet un momento."; }
        else { t = "💜 Un momento…"; m = "Preparando tu demo"; }
        TextView tt = Ui.text(this, t, 24, Color.WHITE); tt.setTypeface(Typeface.DEFAULT_BOLD); tt.setGravity(Gravity.CENTER);
        TextView mm = Ui.text(this, m, 16, 0xFFE0D6EA); mm.setGravity(Gravity.CENTER); mm.setLineSpacing(0, 1.15f);
        c.addView(tt); c.addView(mm, Ui.lpm(this, -2, -2, 14));
        if (st == DemoLock.CHECKING) c.addView(new ProgressBar(this), Ui.lpm(this, -2, -2, 20));
        if (st == DemoLock.NEED_NET) { Button r = Ui.button(this, "Reintentar", 0xFF8A2BE2); r.setOnClickListener(v -> demo.retry()); c.addView(r, Ui.lpm(this, -2, -2, 22)); }
        Button x = Ui.button(this, "Cerrar", 0xFF3A3340); x.setOnClickListener(v -> finishAndRemoveTask()); c.addView(x, Ui.lpm(this, -2, -2, 12));
        lockView = c; root.addView(c, new FrameLayout.LayoutParams(-1, -1));
        if (st == DemoLock.LOCKED) { busy = false; typingRow.setVisibility(View.GONE); input.setEnabled(false); }
    }
    private void hideLock() { if (lockView != null) { root.removeView(lockView); lockView = null; } input.setEnabled(true); }
    @Override public void onBackPressed() { if (lockView != null) { finishAndRemoveTask(); return; } super.onBackPressed(); }

    /** SOLO build de prueba (Cfg.TEST): maneja el chat por adb pa probar en el emulador. En el APK de verdad no hace nada. */
    private Dialog lastDlg;
    /** Solo TEST: captura por software (el emulador sin KVM no pinta la pantalla). */
    private void snap(String name) {
        try { View v = (lastDlg != null && lastDlg.isShowing()) ? lastDlg.getWindow().getDecorView() : getWindow().getDecorView();
            android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(v.getWidth(), v.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(b); v.draw(c);
            java.io.File o = new java.io.File(getExternalFilesDir(null), name + ".png");
            try (java.io.FileOutputStream fo = new java.io.FileOutputStream(o)) { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fo); }
            android.util.Log.i("KiraTest", "snap " + o);
        } catch (Exception e) { android.util.Log.w("KiraTest", "snap " + e); }
    }

    private void testHook(Intent in) {
        String sn = in.getStringExtra("t_snap"); if (sn != null) { h.postDelayed(() -> snap(sn), 300); return; }
        if (!Cfg.TEST || in == null) return;
        if (in.hasExtra("t_keys")) { int[] n = new int[8]; for (String l : in.getStringExtra("t_keys").split(";")) { int e = l.indexOf('='); if (e < 1) continue; String pv = l.substring(0, e).trim(), k = l.substring(e + 1).trim(); int idx = n[pv.length() % 8]++; prefs.setSecret(Prefs.keyName(pv, idx), k); } android.util.Log.i("KiraTest", "llaves de prueba cargadas"); }
        if (in.hasExtra("t_vozkey")) { prefs.setSecret(Voz.KEY_NAME, in.getStringExtra("t_vozkey")); android.util.Log.i("KiraTest", "clave de voz de prueba " + (in.getStringExtra("t_vozkey").isEmpty() ? "borrada" : "cargada")); }
        if (in.hasExtra("t_vozid")) { prefs.put("voz_id", in.getStringExtra("t_vozid")); android.util.Log.i("KiraTest", "voz_id=" + in.getStringExtra("t_vozid")); }
        if (in.hasExtra("t_vozauto")) prefs.put("voz_auto", in.getBooleanExtra("t_vozauto", false));
        if (in.getBooleanExtra("t_vozclear", false)) { Voz.clearCache(this); android.util.Log.i("KiraTest", "caché de voz borrada"); }
        if (in.hasExtra("t_vozplay")) { String vt = in.getStringExtra("t_vozplay"); if (vt == null || vt.isEmpty()) { for (int i = items.size() - 1; i >= 0; i--) if (items.get(i).role.equals("assistant") && !Voz.clean(items.get(i).text).isEmpty()) { vt = items.get(i).text; break; } } final String vt2 = vt; h.postDelayed(() -> Voz.speak(this, prefs, vt2, null), 500); }
        if (in.hasExtra("t_adult")) prefs.put("adult", in.getBooleanExtra("t_adult", false));
        if (in.hasExtra("t_mood")) { prefs.put("mood", in.getStringExtra("t_mood")); stage.setMood(Humano.eff(prefs)); refreshStatus(); }
        if (in.getBooleanExtra("t_clear", false)) { items.clear(); save(); renderAll(); prefs.put("auto_mood", ""); prefs.put("auto_left", 0); }
        if (in.hasExtra("t_kb")) { View f = getCurrentFocus(); if (f != null) ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0); }
        String say = in.getStringExtra("t_say"); if (say != null) h.postDelayed(() -> send(say), 600);
    }


    // ================= 1.5.3 exportar / importar conversación =================
    private static final int RQ_SAVE_TXT = 531, RQ_SAVE_JSON = 532, RQ_OPEN = 533, RQ_CHAT_IMG = 534;
    private String pendingExport; private boolean pendingExportJson;

    private List<ChatIO.Msg> snapshot() {
        List<ChatIO.Msg> l = new ArrayList<>();
        for (Item it : items) { ChatIO.Msg m = new ChatIO.Msg(); m.role = it.role; m.text = it.text; m.via = it.via; m.reac = it.reac; m.img = it.img; m.src = it.src; m.t = it.t; l.add(m); }
        return l;
    }
    private void exportDialog() {
        final String[] opts = {"📄 Texto (.txt), para leer o mandar", "🗂 Respaldo (.json), con las fotos, para seguir después"};
        new AlertDialog.Builder(this).setTitle("📤 Exportar conversación").setItems(opts, (d, w) -> {
            boolean json = w == 1;
            try { pendingExport = json ? ChatIO.toJson(this, snapshot()) : ChatIO.toTxt(snapshot()); } catch (Exception e) { toast("No se pudo preparar el archivo"); return; }
            pendingExportJson = json;
            new AlertDialog.Builder(this).setTitle("📤 Exportar " + (json ? ".json" : ".txt"))
                .setItems(new String[]{"💾 Guardar en el cel", "📤 Compartir (WhatsApp, Drive…)"}, (d2, w2) -> { if (w2 == 0) saveDoc(json); else shareExport(json); }).show();
        }).show();
    }
    private String exportName(boolean json) { return "kira-chat-" + ChatIO.stamp() + (json ? ".json" : ".txt"); }
    private void saveDoc(boolean json) {
        try { Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(json ? "application/json" : "text/plain").putExtra(Intent.EXTRA_TITLE, exportName(json));
            startActivityForResult(i, json ? RQ_SAVE_JSON : RQ_SAVE_TXT); } catch (Exception e) { toast("Este cel no deja guardar archivos así; usa Compartir"); }
    }
    private void shareExport(boolean json) {
        try {
            File d = new File(getCacheDir(), "share"); d.mkdirs(); File f = new File(d, exportName(json));
            java.io.FileOutputStream fo = new java.io.FileOutputStream(f); fo.write(pendingExport.getBytes("UTF-8")); fo.close();
            Uri u = Uri.parse("content://" + getPackageName() + ".share/" + f.getName());
            Intent s = new Intent(Intent.ACTION_SEND).setType(json ? "application/json" : "text/plain").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            s.setClipData(ClipData.newRawUri(f.getName(), u));
            startActivity(Intent.createChooser(s, "Compartir conversación"));
        } catch (Exception e) { toast("No se pudo compartir"); }
    }
    private void importPick() {
        try { Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "application/octet-stream"});
            startActivityForResult(i, RQ_OPEN); } catch (Exception e) { toast("Este cel no deja abrir archivos"); }
    }
    @Override protected void onActivityResult(int rq, int rc, Intent data) {
        super.onActivityResult(rq, rc, data);
        if (rc != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        if ((rq == RQ_SAVE_TXT || rq == RQ_SAVE_JSON) && pendingExport != null) {
            try { java.io.OutputStream o = getContentResolver().openOutputStream(u, "wt"); o.write(pendingExport.getBytes("UTF-8")); o.close(); toast("Conversación guardada ✓"); }
            catch (Exception e) { toast("No se pudo guardar"); }
            return;
        }
        if (rq == RQ_CHAT_IMG) { final Uri iu = u; sendChatImage(iu); return; }   // 1.7.3
        if (rq == RQ_OPEN) { final Uri uu = u; imgExec.execute(() -> { String s = readAll(uu); h.post(() -> offerImport(s)); }); }
    }
    private String readAll(Uri u) {
        try (java.io.InputStream in = getContentResolver().openInputStream(u); java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream()) {
            if (in == null) return null; byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) { bo.write(b, 0, n); if (bo.size() > 30_000_000) return null; }   // 2.1: archivo enorme = no se importa a medias
            return bo.toString("UTF-8");
        } catch (Exception e) { return null; }
    }
    private String pendingImportText;
    private void offerImport(String content) {
        if (locked()) { toast("La demo está bloqueada"); return; }
        List<ChatIO.Msg> l = ChatIO.parse(this, content);
        if (l == null || l.isEmpty()) { new AlertDialog.Builder(this).setTitle("📥 Importar").setMessage("No entendí ese archivo. Usa un .json exportado por Kira o un .txt con líneas \"Tú: …\" y \"Kira: …\".").setPositiveButton("OK", null).show(); return; }
        final List<ChatIO.Msg> fl = l;
        boolean onlyGreeting = items.size() <= 1;
        if (onlyGreeting) { applyImport(fl, true); return; }
        new AlertDialog.Builder(this).setTitle("📥 Importar conversación").setMessage("Encontré " + fl.size() + " mensajes. ¿Qué hago con el chat actual?")
            .setPositiveButton("Reemplazar chat actual", (d, w) -> applyImport(fl, true))
            .setNeutralButton("Añadir al final", (d, w) -> applyImport(fl, false))
            .setNegativeButton("Cancelar", null).show();
    }
    private void applyImport(List<ChatIO.Msg> l, boolean replace) {
        if (replace) items.clear();
        else if (items.size() == 1 && lastUserIndex() < 0) items.clear();   // solo el saludo
        long now = System.currentTimeMillis(); int k = 0;
        for (ChatIO.Msg m : l) {
            Item it = new Item(); it.role = m.role; it.text = m.text; it.via = m.via == null ? "importado" : m.via; it.reac = m.reac; it.img = m.img; it.src = m.src;
            it.t = m.t > 0 ? m.t : now - (l.size() - k) * 1000L; k++;
            items.add(it);
        }
        while (items.size() > 400) items.remove(0);
        save(); renderAll();
        toast(replace ? "Conversación importada ✓" : "Mensajes añadidos ✓");
    }

    // ================= menú ⋮ =================
    private void openMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, "🎭 Humor de Kira");
        m.getMenu().add(0, 11, 0, prefs.flag("serious", false) ? "🧠 Modo inteligente: PRENDIDO (apagar)" : "🧠 Modo inteligente / En serio");   // 1.7.3
        m.getMenu().add(0, 13, 0, prefs.flag("evil", false) ? "😈 Modo Evil: PRENDIDO (apagar)" : "😈 Modo Evil");   // 1.8.3
        m.getMenu().add(0, 2, 0, "🎮 Jugar algo");
        m.getMenu().add(0, 3, 0, "🎲 Sorpréndeme");
        m.getMenu().add(0, 4, 0, "💜 Recuerdos");
        m.getMenu().add(0, 5, 0, "🔍 Buscar en el chat");
        m.getMenu().add(0, 6, 0, "🌈 Color del chat");
        m.getMenu().add(0, 7, 0, "⚙️ Ajustes");
        m.getMenu().add(0, 8, 0, "🗑 Borrar chat");
        m.getMenu().add(0, 9, 0, "📤 Exportar conversación");
        m.getMenu().add(0, 10, 0, "📥 Importar conversación");
        m.getMenu().add(0, 12, 0, "⏰ Recordatorios y pendientes");   // 1.8
        m.getMenu().add(0, 14, 0, "🏢 Empresa IA");   // 2.0.0
        m.getMenu().add(0, 15, 0, "📡 Herramientas Kismet");   // 2.3.0
        m.setOnMenuItemClickListener(mi -> {
            switch (mi.getItemId()) {
                case 1: pickMood(); break;
                case 13: { boolean on = !prefs.flag("evil", false); prefs.put("evil", on); if (on) prefs.put("serious", false); refreshStatus();
                    add("system", on ? "😈 Modo Evil prendido: tu aliada villana, siempre de tu lado." : "Modo Evil apagado: ya volví a ser yo.", null); break; }
                case 11: { boolean on = !prefs.flag("serious", false); prefs.put("serious", on); if (on) prefs.put("evil", false); refreshStatus();
                    add("system", on ? "🧠 Modo inteligente prendido: te ayudo en serio, sin coqueteo." : "😈 Modo normal: ya volví a ser yo.", null); break; }
                case 2: pickGame(); break;
                case 3: surprise(); break;
                case 4: go(MemoriesActivity.class); break;
                case 5: searchChat(); break;
                case 6: pickTheme(); break;
                case 7: go(SettingsActivity.class); break;
                case 9: exportDialog(); break;
                case 10: importPick(); break;
                case 12: go(AutoListActivity.class); break;
                case 14: go(PaperclipWebActivity.class); break;
                case 15: go(KismetToolsActivity.class); break;
                case 8: new AlertDialog.Builder(this).setMessage("¿Borrar toda la conversación?").setPositiveButton("Borrar", (d, w) -> resetChat(this)).setNegativeButton("No", null).show(); break;
            }
            return true;
        });
        m.show();
    }
    static void resetChat(Context c) {
        Prefs p = new Prefs(c); p.raw().edit().remove("chat").putInt("chat_ver", p.raw().getInt("chat_ver", 0) + 1).commit();
        MainActivity a = live; if (a != null && resumed) { a.chatVer = -1; a.onResume(); }
    }

    // ================= humores / juegos =================
    private void pickMood() {
        String[] labels = new String[Brain.MOODS.length]; int cur = 0;
        for (int i = 0; i < labels.length; i++) { labels[i] = Brain.MOODS[i][2] + "  " + Brain.MOODS[i][1]; if (Brain.MOODS[i][0].equals(prefs.mood())) cur = i; }
        new AlertDialog.Builder(this).setTitle("🎭 ¿Cómo quieres a Kira hoy?").setSingleChoiceItems(labels, cur, (d, w) -> {
            d.dismiss(); prefs.put("mood", Brain.MOODS[w][0]); stage.setMood(Humano.eff(prefs)); refreshStatus(); stage.burst(Brain.MOODS[w][2], 8);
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
    private void pickTheme() {
        String[] labels = new String[Stage.THEMES.length + 1]; int cur = 0;
        for (int i = 0; i < Stage.THEMES.length; i++) { labels[i] = (String) Stage.THEMES[i][1]; if (Stage.THEMES[i][0].equals(prefs.theme())) cur = i; }
        labels[labels.length - 1] = prefs.flag("anim", true) ? "⏸ Kira quieta (foto fija, ahorra batería)" : "▶ Kira en video (se mueve)";
        new AlertDialog.Builder(this).setTitle("🌈 Color del chat").setSingleChoiceItems(labels, cur, (d, w) -> {
            d.dismiss();
            if (w == labels.length - 1) { prefs.put("anim", !prefs.flag("anim", true)); stage.setAnimate(prefs.flag("anim", true)); stage.setRunning(true); return; }
            prefs.put("theme", (String) Stage.THEMES[w][0]); renderAll();
        }).show();
    }
    static String norm(String s) { return Normalizer.normalize(s == null ? "" : s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "").trim(); }
    private void searchChat() {
        EditText e = dialogField("palabra a buscar");
        new AlertDialog.Builder(this).setTitle("🔍 Buscar en el chat").setView(e).setPositiveButton("Buscar", (d, w) -> {
            String q = norm(e.getText().toString()); if (q.isEmpty()) return;
            List<Item> hits = new ArrayList<>(); List<String> labels = new ArrayList<>();
            SimpleDateFormat f = new SimpleDateFormat("d MMM HH:mm", new Locale("es", "MX"));
            for (Item it : items) if (hits.size() < 100 && it.text != null && norm(it.text).contains(q)) { hits.add(it);   // 2.1: tope de resultados
                String s = it.text.length() > 70 ? it.text.substring(0, 70) + "…" : it.text; labels.add((it.role.equals("user") ? "Tú" : it.role.equals("assistant") ? "Kira" : "•") + " · " + f.format(new Date(it.t)) + "\n" + s); }
            if (hits.isEmpty()) { toast("No encontré nada 🙈"); return; }
            new AlertDialog.Builder(this).setTitle(hits.size() + " resultado(s)").setItems(labels.toArray(new String[0]), (d2, w2) -> {
                View v = hits.get(w2).view; if (v == null) return;
                sv.smoothScrollTo(0, Math.max(0, v.getTop() - Ui.dp(this, 80)));
                v.animate().scaleX(1.06f).scaleY(1.06f).setDuration(200).withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(260).start()).start();
            }).show();
        }).setNegativeButton("Cancelar", null).show();
    }

    // ================= emojis =================
    private void emojis(View anchor) {
        String[] e = {"😈","💜","🖤","😏","😂","🤣","😍","🥵","🔥","💀","👀","😘","🙈","✨","😭","🥺","😒","🙄","👻","🎮","🍕","💋","😜","🤭","👍","🙏","😎","💯"};
        LinearLayout box = Ui.col(this); box.setBackground(Ui.round(0xF71C1526, Ui.dp(this, 20), Ui.dp(this, 1), 0x4DC9A6FF)); box.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        GridLayout g = new GridLayout(this); g.setColumnCount(7);
        PopupWindow pw = new PopupWindow(box, -2, -2, true);
        for (String s : e) { TextView t = Ui.text(this, s, 26, Color.WHITE); t.setPadding(Ui.dp(this, 7), Ui.dp(this, 5), Ui.dp(this, 7), Ui.dp(this, 5));
            t.setOnClickListener(v -> { int st = Math.max(0, input.getSelectionStart()); input.getText().insert(st, s); }); g.addView(t); }
        box.addView(g);
        pw.setElevation(12); pw.showAtLocation(root, Gravity.BOTTOM | Gravity.END, Ui.dp(this, 8), inputBar.getHeight() + content.getPaddingBottom() + Ui.dp(this, 8));
    }

    // ================= fotos por chat =================
    private static final String[] PHOTO_HER = {"ahí te va 📸", "va, nomás porque eres tú 😏", "mira nomás 📸", "ten, pa que no me extrañes jaja", "uy ok, deja me acomodo la coleta… ya 📸"};
    private static final String[] PHOTO_OTHER = {"va, ahí te va 🎨", "órale, mira", "a ver qué tal quedó", "ten, chécalo"};
    private static final String[] PHOTO_FAIL = {"chale, se me trabó la cámara 😩 pídemela otra vez en un ratito", "uy no cargó wey, el internet anda de malas. luego te la mando", "nel, no salió la foto 😒 al rato lo intento otra vez"};
    private static final String[] PHOTO_NO = {"jaja nel, esas fotos no las mando 😏 pídeme otra cosa", "uy no wey, de esas no. pero una normal sí te la mando", "eso se queda en tu imaginación jaja 😈"};
    private static final Pattern FOTO_TAG_ANY = Pattern.compile("\\[\\s*(?:FOTO|PHOTO|IMG|IMAGEN)\\b[^\\]\\n]*\\]?", Pattern.CASE_INSENSITIVE);
    private static final Pattern FOTO_TAG = Pattern.compile("\\[\\s*(?:FOTO|PHOTO|IMG|IMAGEN)\\s*:\\s*([^\\]\\n]{0,400})\\]?", Pattern.CASE_INSENSITIVE);
    private static final Pattern IMAGINE = Pattern.compile("(?i)\\b(imag[ií]na(?:te)?|imaginaci[oó]n|no puedo (?:mandar|enviar|mandarte|enviarte) (?:fotos|im[aá]genes)|no tengo c[aá]mara)\\b");
    private static final String[] GEM_WAIT = {"va, dame un segundo 😏", "órale, deja me tomo la foto 📸", "sale, ahorita te la paso 😏", "va va, dame tantito 📸"};
    private static final String[] GEM_GOT = {"ahí te va 📸", "ya quedó 😏", "mira nomás 📸", "ten, pa que no me extrañes jaja", "lista 💜"};
    private static boolean geminiEngine(Prefs p) { return !Cfg.DEMO && p.str("photo_engine", "link").equals("gemini"); }

    /** Motor "Gemini (mi app)": Kira contesta en personaje, se copia el prompt y se abre la app oficial de Gemini (o gemini.google.com). */
    static final String GEM_PREFIX = "Skill Kira photo profesional: ";
    private void geminiPhoto(String prompt) {
        prompt = GEM_PREFIX + prompt; if (Cfg.TEST) android.util.Log.i("KiraFoto", "gemini prompt: " + prompt);   // 1.5.2: prefijo pedido por Alfredo (va al texto compartido y al portapapeles)
        prefs.put("gem_pending", String.valueOf(System.currentTimeMillis()));
        add("assistant", Humano.pick(GEM_WAIT), "gemini");
        try { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Kira", prompt)); } catch (Exception ignored) { }
        boolean ok = false;
        try { Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, prompt).setPackage("com.google.android.apps.bard"); startActivity(i); ok = true; } catch (Exception ignored) { }
        if (!ok) try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://gemini.google.com/app"))); } catch (Exception ignored) { }
        toast("Prompt copiado, pégalo si no aparece");
    }

    private void photo(String what, boolean her) { photoPrompt(Img.prompt(this, what, her), her); }
    private void photoPrompt(final String prompt, boolean her) {
        if (geminiEngine(prefs)) { geminiPhoto(prompt); return; }
        final String key = "k" + System.currentTimeMillis() + rnd.nextInt(1000);
        final long seed = Math.abs(rnd.nextInt(1_000_000));
        Item it = addItem("assistant", "", her ? "foto de Kira" : "imagen", key, null);
        it.text = ""; stage.burst("📸", 5);
        imgExec.execute(() -> {
            File f = Img.fetch(this, prompt, seed, key);   // la cadena HF ya reintenta y cae entre modelos; motivo en Img.lastError()
            final File ff = f;
            h.post(() -> {
                if (ff == null) { items.remove(it); if (it.view != null) list.removeView(it.view); save();
                    String why = Img.lastError();
                    add("assistant", Humano.pick(PHOTO_FAIL) + (why.isEmpty() ? "" : "\n\n🔎 Motivo: " + why), "imagen falló"); return; }
                it.text = Humano.pick(her ? PHOTO_HER : PHOTO_OTHER); save();
                int i = list.indexOfChild(it.view); if (i >= 0) { list.removeViewAt(i); View nv = bubble(it); list.addView(nv, i); }
                scrollDown();
            });
        });
    }
    private void showImage(Item it, ImageView iv, FrameLayout ph) {
        File f = Img.file(this, it.img);
        if (!f.exists()) {   // todavía se está tomando
            LinearLayout wait = Ui.col(this); wait.setGravity(Gravity.CENTER);
            wait.addView(new ProgressBar(this)); TextView t = Ui.text(this, "Kira está tomando la foto…", 14, 0xFFE8E2EE); t.setGravity(Gravity.CENTER); wait.addView(t, Ui.lpm(this, -2, -2, 8));
            ph.addView(wait, new FrameLayout.LayoutParams(-1, -1)); return;
        }
        imgExec.execute(() -> { Bitmap bm = Img.load(f, 900); h.post(() -> { if (bm != null) { iv.setImageBitmap(bm); iv.setAlpha(0f); iv.animate().alpha(1f).setDuration(350).start(); } }); });
        iv.setOnClickListener(v -> fullImage(it));
    }
    private void fullImage(Item it) {
        File f = Img.file(this, it.img); if (!f.exists()) return;
        Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen); lastDlg = d;
        FrameLayout fl = new FrameLayout(this); fl.setBackgroundColor(Color.BLACK);
        ImageView iv = new ImageView(this); iv.setScaleType(ImageView.ScaleType.FIT_CENTER); iv.setImageBitmap(Img.load(f, 2048));
        fl.addView(iv, new FrameLayout.LayoutParams(-1, -1)); iv.setOnClickListener(v -> d.dismiss());
        LinearLayout r = Ui.row(this); r.setGravity(Gravity.CENTER); r.setPadding(0, 0, 0, Ui.dp(this, 36));
        Button s = Ui.button(this, "💾 Guardar en galería", 0xCC8A2BE2); s.setOnClickListener(v -> saveImage(it)); r.addView(s);
        Button x = Ui.button(this, "✕", 0xCC3A3340); x.setOnClickListener(v -> d.dismiss()); LinearLayout.LayoutParams xl = Ui.lp(-2, -2); xl.leftMargin = Ui.dp(this, 12); r.addView(x, xl);
        fl.addView(r, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        d.setContentView(fl); d.show();
    }
    private void saveImage(Item it) {
        File f = Img.file(this, it.img); if (!f.exists()) { toast("Todavía está cargando…"); return; }
        try {
            ContentValues cv = new ContentValues(); cv.put(MediaStore.Images.Media.DISPLAY_NAME, "kira_" + System.currentTimeMillis() + ".jpg"); cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            if (Build.VERSION.SDK_INT >= 29) cv.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Kira");
            Uri u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv); if (u == null) { toast("No pude guardarla en la galería"); return; }
            try (OutputStream os = getContentResolver().openOutputStream(u); InputStream is = new java.io.FileInputStream(f)) { byte[] b = new byte[16384]; int n; while ((n = is.read(b)) > 0) os.write(b, 0, n); }
            toast("Guardada en Galería → Pictures/Kira 💾");
        } catch (Exception e) { toast("No pude guardarla: " + e.getClass().getSimpleName()); }
    }

    // ================= enviar =================
    private void sendTyped() {
        String t = input.getText().toString().trim(); if (t.isEmpty()) return;
        input.setText(""); prefs.put("chat_draft", ""); send(t);
    }
    private void setBusy(boolean b) {
        busy = b; typingRow.setVisibility(b ? View.VISIBLE : View.GONE); refreshStatus();
        if (b) { typingRow.setAlpha(0f); typingRow.setTranslationY(Ui.dp(this, 10)); typingRow.animate().alpha(1f).translationY(0).setDuration(220).start(); typingRow.getChildAt(0).invalidate(); }
    }


    // ================= 1.7.3: él manda una imagen =================
    private void pickChatImage() {
        if (locked()) return;
        if (busy) { toast("Espérame, ando contestando 😅"); return; }
        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), RQ_CHAT_IMG); }
        catch (Exception e) { toast("Este cel no deja abrir la galería"); }
    }
    private void sendChatImage(final Uri u) {
        final String caption = input.getText().toString().trim(); input.setText("");
        setBusy(true);
        if (typingTv != null) typingTv.setText(" Kira está viendo tu foto…");   // 1.7.4
        imgExec.execute(() -> {
            final String key = ChatVision.save(this, u);
            h.post(() -> {
                if (key == null) { setBusy(false); if (typingTv != null) typingTv.setText(" " + Persona.name(this) + " está escribiendo…"); toast("No se pudo leer esa imagen"); return; }
                Item it = addItem("user", caption, ChatVision.TAG, key, null);
                lastUserAt = System.currentTimeMillis(); idlePinged = false; h.removeCallbacks(idleTick);
                replyToImage(it);
            });
        });
    }
    private void replyToImage(final Item uit) {
        final boolean serious = prefs.flag("serious", false);
        String sys = Brain.system(this, null, tone);   // 1.9.1: el modo ya va dentro del prompt (arriba y abajo)
        final List<Ai.Msg> hist = new ArrayList<>();
        int from = Math.max(0, items.size() - 22);   // 1.9.1: más contexto (antes 7)
        for (int i = from; i < items.size(); i++) { Item x = items.get(i); if (x == uit) continue; if (x.role.equals("system")) { if (LookVision.isLookNote(x) && x.text != null) hist.add(new Ai.Msg("user", "(" + x.text + ")")); continue; }
            String tx = ChatVision.isUserImg(x) ? "(él te mandó una imagen" + (ChatVision.note(x).isEmpty() ? "" : ": " + ChatVision.note(x)) + ") " + (x.text == null ? "" : x.text) : x.text;
            if (tx != null && !tx.trim().isEmpty()) hist.add(new Ai.Msg(x.role, tx)); }
        while (!hist.isEmpty() && !hist.get(0).role.equals("user")) hist.remove(0);
        String cueImg = Brain.turnCue(this); if (!cueImg.isEmpty() && !hist.isEmpty() && hist.get(hist.size() - 1).role.equals("user")) { Ai.Msg lm = hist.get(hist.size() - 1); hist.set(hist.size() - 1, new Ai.Msg("user", lm.text + cueImg)); }   // 1.9.1
        for (int i = hist.size() - 1; i > 0; i--) if (hist.get(i).role.equals(hist.get(i - 1).role)) { hist.set(i - 1, new Ai.Msg(hist.get(i).role, hist.get(i - 1).text + "\n" + hist.get(i).text)); hist.remove(i); }
        final String fsys = sys; final boolean adult = prefs.adult() && !serious;
        exec.execute(() -> {
            ChatVision.Out o = ChatVision.reply(this, fsys, hist, uit.img, uit.text, adult);
            h.post(() -> {
                setBusy(false); if (typingTv != null) typingTv.setText(" " + Persona.name(this) + " está escribiendo…");
                if (o.fail || o.text == null || o.text.isEmpty()) { add("assistant", "uy, no pude ver bien esa imagen 😩 ¿me la mandas otra vez? (necesito internet y una llave de Gemini o Groq)", "imagen"); return; }
                ChatVision.setNote(uit, o.note); save();
                if (o.minor && prefs.adult()) { prefs.put("adult", false); }
                String t = o.minor ? o.text : Humano.polish(o.text, Humano.eff(prefs), true, serious ? 4 : 1.6);
                if (o.minor) t = o.text;
                t = Persona.reply(this, t);
                if (t.isEmpty()) t = "ya la vi";
                for (String part : split(t)) add("assistant", part, "visión");
            });
        });
    }

    void send(String text) {
        if (locked()) return;
        if (busy) { toast("Espérame, ando contestando 😅"); return; }
        add("user", text, null);
        lastUserAt = System.currentTimeMillis(); idlePinged = false; h.removeCallbacks(idleTick);
        // ---- comandos locales ----
        String mem = Memories.parseCommand(this, text); String note = "";
        if (mem != null) { Memories.add(this, mem); note = "\n(Acabas de guardar este recuerdo en el cel: \"" + mem + "\". Confírmaselo natural y corto.)"; stage.burst("💜", 6); }
        // ---- fotos ----
        String[] pr = Img.request(text);
        String g = Ai.guard(text, prefs.adult());
        if (g != null && !(pr != null && !Img.blocked(text))) { add("assistant", g, "filtro"); return; }
        if (pr != null) {
            if (Img.blocked(text)) { h.postDelayed(() -> add("assistant", Humano.pick(PHOTO_NO), "filtro"), 600); return; }
            photo(pr[0], pr[1].equals("ella")); scheduleIdle(); return;
        }
        String phys = Brain.physical(text); if (phys != null) stage.burst(phys, 9);
        // 1.6: «para» corta lo sexual; vuelve solo si él lo sube de tono otra vez
        if (Hot.isStop(text)) prefs.put("hot_stop", true);
        else if (prefs.flag("hot_stop", false) && (Ai.SEXY.matcher(text).find() || "caliente".equals(Brain.detectTone(text)))) prefs.put("hot_stop", false);
        Recall.bump(this);
        tone = Brain.detectTone(text);
        if (prefs.mood().equals("auto")) { Humano.autoMood(prefs, text, prefs.adult()); stage.setMood(Humano.eff(prefs)); refreshStatus(); }
        Brain.updateProfile(this, text); Brain.autoMemory(this, text); Brain.learnLimits(this, text);
        if (prefs.adult() && Ai.minorSignal(text)) { prefs.put("adult", false); note += "\n(Se apagó el modo +18 porque salió algo de menores. Sigue normal y sin nada sexual.)"; }
        requestReply(null, note, Brain.researchQuery(text));
    }

    /** Kira escribe primero (saludo, mensajito si te quedas callado, escenario, cambio de humor). */
    private void kiraStarts(String hint) {
        if (busy || locked()) return;
        requestReply("[nota interna, NO la menciones ni la cites: " + hint + "]", null, null);
    }
    private void regenerate() {
        if (busy || locked()) return;
        int lu = lastUserIndex();
        for (int i = items.size() - 1; i > lu; i--) if (!items.get(i).role.equals("user")) items.remove(i);
        save(); renderAll();
        requestReply(lu < 0 ? "[nota interna: saluda]" : null, "\n(Él pidió OTRA respuesta distinta a la anterior: cambia de enfoque y palabras.)", null);
    }

    boolean curKeepQ; double curCapMul = 1;
    private void requestReply(String hiddenUser, String note, String research) {
        String now = new SimpleDateFormat("EEEE d 'de' MMMM yyyy, HH:mm", new Locale("es", "MX")).format(new Date());
        final String mood = Humano.eff(prefs); final Humano.Spec sp = Humano.spec(mood);
        StringBuilder extra = new StringBuilder(), lh = new StringBuilder(); boolean botQ = false;
        extra.append("\nFecha y hora en su cel: ").append(now).append(".");
        String gid = prefs.str("game", ""); int left = prefs.num("game_left", 0);
        boolean gameOn = !gid.isEmpty() && left > 0 && Brain.game(gid) != null;
        curKeepQ = hiddenUser != null || gameOn; curCapMul = research != null ? 2.0 : 1.0;
        if (gameOn) { String gi = "\nESTÁN JUGANDO: " + Brain.game(gid)[4] + " Tu estilo en este humor: " + sp.game + " Si él dice que ya no o cambia de tema, sueltan el juego.";
            extra.append(gi); lh.append(gi); prefs.put("game_left", left - 1); }
        if (note != null) { extra.append(note); lh.append(note); }
        if (hiddenUser == null && !gameOn) {
            int lu0 = lastUserIndex(); String ut = lu0 >= 0 ? items.get(lu0).text : "";
            if (!prefs.flag("serious", false)) { String lenH = Humano.lengthHint(mood, ut, prefs.adult()); extra.append(lenH); }   // 1.9.1: en modo inteligente no se le pide respuestas cortitas
            if (Humano.asksIfBot(ut)) { extra.append(Humano.BOTQ_HINT); lh.append(Humano.BOTQ_HINT); botQ = true; }
            if (rnd.nextInt(7) == 0 && !prefs.flag("serious", false)) { String ld = Humano.leadHint(); extra.append(ld); curKeepQ = true; }
            List<String> am = Brain.autoMemories(this);
            if (!am.isEmpty() && rnd.nextInt(5) == 0) { String cb = "\n(Si viene al caso, retoma esto que él te contó antes, como amiga que se acuerda: " + am.get(rnd.nextInt(am.size())) + ")"; extra.append(cb); }
        }
        lh.append(Brain.toneText(tone, prefs.adult()));
        int luS = lastUserIndex(); String lastU = luS >= 0 && items.get(luS).text != null ? items.get(luS).text : "";
        final boolean serious = prefs.flag("serious", false);   // 1.7.3
        final boolean evil = !serious && prefs.flag("evil", false);   // 1.9.1
        final String sysBase = Brain.system(this, null, tone) + (serious || evil ? "" : Shots.block(this, lastU, mood, false)) + Auto.promptBlock(this);   // 1.6: 3 a 5 ejemplos de estilo; 1.8
        final List<Ai.Msg> msgs = new ArrayList<>();
        int from = Math.max(0, items.size() - 24);
        for (int i = from; i < items.size(); i++) { Item it = items.get(i); if (it.role.equals("system")) { if (LookVision.isLookNote(it) && it.text != null) msgs.add(new Ai.Msg("user", "(" + it.text + ". Esta es mi apariencia actual.)")); continue; }   // 1.7.4
            String tx = ChatVision.isUserImg(it) ? "(él te mandó una imagen" + (ChatVision.note(it).isEmpty() ? "" : ": " + ChatVision.note(it)) + ")" + (it.text == null || it.text.isEmpty() ? "" : " " + it.text)
                : it.img != null ? "(le mandaste una foto" + (it.via != null && it.via.contains("Kira") ? " tuya" : "") + ")" + (it.text == null || it.text.isEmpty() ? "" : " " + it.text) : it.text;
            if (tx == null || tx.isEmpty()) continue;
            msgs.add(new Ai.Msg(it.role, tx)); }
        if (hiddenUser != null) msgs.add(new Ai.Msg("user", hiddenUser));
        while (!msgs.isEmpty() && !msgs.get(0).role.equals("user")) msgs.remove(0);
        // 1.9.1: pista del modo junto al mensaje actual, para que el historial viejo no la regrese a su tono normal (no se guarda)
        String cue = Brain.turnCue(this);
        if (!cue.isEmpty()) for (int i = msgs.size() - 1; i >= 0; i--) if (msgs.get(i).role.equals("user")) { msgs.set(i, new Ai.Msg("user", msgs.get(i).text + cue)); break; }
        // fusiona turnos seguidos del mismo rol (algunos proveedores lo exigen)
        for (int i = msgs.size() - 1; i > 0; i--) if (msgs.get(i).role.equals(msgs.get(i - 1).role)) { msgs.set(i - 1, new Ai.Msg(msgs.get(i).role, msgs.get(i - 1).text + "\n" + msgs.get(i).text)); msgs.remove(i); }
        final Ai.Opts o = new Ai.Opts(); o.adult = prefs.adult() && !serious; o.smart = serious;
        o.temp = 0.88; o.max = sp.maxTok + (prefs.intense() ? 120 : 0);   // 1.9.1: chat normal/evil más natural y variado
        if (evil) o.temp = 0.9;
        if (serious) { o.max = Math.max(sp.maxTok, 900); o.temp = 0.55; curCapMul = Math.max(curCapMul, 4.0); curKeepQ = true; }   // 1.9.1: antes se pisaba con la temperatura del humor
        o.check = botQ ? Humano::badBotQ : Humano::bad; o.ctx = getApplicationContext(); o.hotLive = prefs.adult() && !prefs.flag("hot_stop", false);   /* 1.6 */ o.localSys = Brain.systemLocal(this); o.stream = txt -> h.post(() -> liveUpdate(txt));
        final String ex = extra.toString(); final String lhs = lh.toString();
        final Item lastUser = lastUserIndex() >= 0 ? items.get(lastUserIndex()) : null;
        setBusy(true);
        final long started = System.currentTimeMillis();
        exec.execute(() -> {
            String exAll = ex, lhAll = lhs; List<String> srcs = new ArrayList<>();
            if (research != null) {
                boolean canWeb = Ai.online(this) && !prefs.flag("local_only", false);
                String found = canWeb ? Brain.webSearch(this, research, srcs) : "";
                exAll += found.isEmpty() ? "\n(Buscaste \"" + research + "\" en internet y no salió nada claro o no hay conexión: dilo honesto y natural, y da lo que sepas sin inventar datos.)"
                        : "\nINVESTIGASTE \"" + research + "\" EN INTERNET. Datos encontrados (úsalos, no inventes nada fuera de esto). Cuéntalo como Kira: " + sp.research + "\n" + found;
                lhAll += found.isEmpty() ? "\n(No pudiste buscar en internet: dilo natural y da lo que sepas sin inventar datos.)" : "\nBuscaste \"" + research + "\". Datos (no inventes fuera de esto): " + (found.length() > 900 ? found.substring(0, 900) : found) + "\nCuéntalo corto: " + sp.research;
            }
            o.localHints = lhAll;
            o.localSys = Brain.systemLocal(this) + (serious || evil ? "" : "\n" + Shots.block(this, lastU, mood, true).replaceAll("(?m)^• ", ""));   // 1.6; 1.9.1: salto real y sin ejemplos juguetones en modos
            Ai.Result r = null; String err = null;
            try { r = Ai.complete(this, sysBase + exAll, msgs, o); }
            catch (Ai.ProvErr e) { err = e.getMessage(); }
            final Ai.Result fr = r; final String fe = err; final String src = srcs.isEmpty() ? null : android.text.TextUtils.join(" ", srcs.subList(0, Math.min(3, srcs.size())));   // 1.8
            long wait = Math.max(0, 500 - (System.currentTimeMillis() - started));
            if (fr != null && !Cfg.DEMO) { final android.content.Context app = getApplicationContext(); new Thread(() -> Recall.maybeUpdate(app, false)).start(); }   // 1.6
            h.postDelayed(() -> {
                if (locked()) { clearLive(); setBusy(false); return; }
                if (fr == null) {
                    clearLive(); setBusy(false);
                    add("system", "⚠️ No pude contestar:\n" + (fe == null || fe.isEmpty() ? "error" : fe) + "\nRevisa tus llaves en ⋮ → Ajustes, o baja el modelo sin internet (Ajustes → 📴 Kira sin internet).", null);
                    return;
                }
                deliver(fr, lastUser, src);
            }, wait);
        });
    }
    // ---- texto en vivo (modelo del cel) ----
    private View liveWrap;
    private void liveUpdate(String raw) {
        if (!busy) return;
        String t = raw.replaceAll("\\[(reac|sticker):[^\\]]*\\]?", "").replaceAll("^\\s*(?i:kira)\\s*[:：]\\s*", "").trim();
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

    /** Entrega la respuesta como varios mensajitos con "escribiendo…" entre ellos, y reacciones. */
    private void deliver(Ai.Result fr, Item lastUser, String src) {
        clearLive(); final String mood = Humano.eff(prefs);
        String[] aref = {fr.text}; final String autoNote = Auto.run(this, aref);   // 1.8
        String text = aref[0].replaceAll("(?s)\\n?ACCIONES:.*$", "");
        Matcher rm = REAC.matcher(text);
        String reac = null; if (rm.find()) { reac = rm.group(1).trim(); text = text.substring(rm.end()); }
        text = text.replaceAll("\\[(reac|sticker):[^\\]]*\\]", "").trim();
        String fotoTag = null; Matcher fm = FOTO_TAG.matcher(text);
        if (fm.find()) { fotoTag = fm.group(1).trim(); text = (text.substring(0, fm.start()) + " " + text.substring(fm.end())).trim(); }
        text = FOTO_TAG_ANY.matcher(text).replaceAll(" ").replaceAll("\\s{2,}", " ").trim();   // la etiqueta nunca se muestra
        String lastUserText = lastUser != null && lastUser.text != null ? lastUser.text : "";
        // 1.5.2: manda la foto SOLO si el ÚLTIMO mensaje de él pide foto. La etiqueta del modelo o el respaldo no cuentan solos.
        boolean userAskedLast = !items.isEmpty() && items.get(items.size() - 1).role.equals("user");
        boolean userWantsPhoto = userAskedLast && !lastUserText.isEmpty() && Img.wantsSee(lastUserText) && !Img.blocked(lastUserText);
        if (fotoTag != null && !userWantsPhoto) { if (Cfg.TEST) android.util.Log.i("KiraFoto", "etiqueta ignorada: él no pidió foto"); fotoTag = null; }
        if (fotoTag == null && userAskedLast && !lastUserText.isEmpty() && Img.wantsSee(lastUserText)) {   // pidió ver algo y el modelo no puso la etiqueta
            String[] rq = Img.request(lastUserText); if (rq == null) rq = new String[]{"", "ella"};
            if (rq != null && !Img.blocked(lastUserText) && !Img.blocked(text)) { fotoTag = rq[0].isEmpty() ? "casual selfie looking at camera, playful smile" : rq[0]; if (rq[1].equals("otra")) fotoTag = "OBJ:" + fotoTag; }
        }
        if (fotoTag != null && (Img.blocked(fotoTag) || Img.blocked(lastUserText))) { fotoTag = null; if (text.isEmpty()) text = Humano.pick(PHOTO_NO); }
        if (fotoTag != null && (IMAGINE.matcher(text).find() || Ai.isRefusal(text))) {   // quita "imagínate que estoy así…" si ya va la foto
            StringBuilder kb = new StringBuilder();
            for (String q : text.split("(?<=[.!?…])\\s*|\\n+")) if (!q.isEmpty() && !IMAGINE.matcher(q).find() && !Ai.isRefusal(q)) kb.append(q).append(' ');
            text = kb.toString().trim();
        }
        text = prefs.flag("serious", false) ? text.trim() : Humano.polish(text, mood, curKeepQ, curCapMul);   // 1.7.3: en serio no se recorta ni se le quitan listas
        text = Persona.reply(this, text);   // 1.6: masculino si es hombre
        if (!autoNote.isEmpty()) text = (text + "\n" + autoNote.trim()).trim();
        if (reac == null && rnd.nextInt(9) == 0) reac = Humano.spec(mood).reac;
        if (text.isEmpty() && fotoTag == null) text = "jaja";
        if (lastUser != null && reac == null && !tone.equals("neutral") && rnd.nextInt(4) == 0) reac = tone.equals("caliente") ? "🔥" : tone.equals("tierno") ? "❤️" : tone.equals("jugueton") ? "😂" : null;
        if (lastUser != null && reac != null && lastUser.reac == null) { final String fr2 = reac; final Item lu = lastUser; h.postDelayed(() -> setReaction(lu, fr2), 250); }
        final List<String> parts = split(text);
        final Runnable[] step = new Runnable[1]; final int[] idx = {0};
        final boolean wasLive = fr.local; final String ft = fotoTag;
        step[0] = () -> {
            if (locked()) { setBusy(false); return; }
            if (idx[0] < parts.size() && parts.get(idx[0]).trim().isEmpty()) idx[0]++;   // sin texto: solo va la foto
            if (idx[0] < parts.size()) {
                setBusy(false);
                addItem("assistant", parts.get(idx[0]), fr.via, null, idx[0] == parts.size() - 1 ? src : null);
                idx[0]++;
                if (idx[0] < parts.size()) { h.postDelayed(() -> setBusy(true), 200); h.postDelayed(step[0], 450 + Math.min(2600, parts.get(idx[0]).length() * 40)); return; }
            }
            setBusy(false);
            if (resumed && !locked() && prefs.flag("voz_auto", false) && !parts.isEmpty()) Voz.speak(MainActivity.this, prefs, android.text.TextUtils.join(" ", parts), null);   // 1.5.4
            if (ft != null) { boolean other = ft.startsWith("OBJ:"); String w = other ? ft.substring(4).trim() : ft; photoPrompt(Img.prompt(this, w, !other), !other); }
            scheduleIdle();
        };
        h.postDelayed(step[0], wasLive || parts.isEmpty() ? 0 : Math.max(0, Math.min(1900, parts.get(0).length() * 30 - 500)));
    }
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

    /** 1.8: pide notificaciones la primera vez que se guarda un recordatorio. */
    void askNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33 && !Auto.notifAllowed(this)) { try { requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 818); } catch (Exception ignored) { } }
    }

    @Override public void onRequestPermissionsResult(int rq, String[] p, int[] res) {
        super.onRequestPermissionsResult(rq, p, res);
        if (rq == 818 && (res.length == 0 || res[0] != android.content.pm.PackageManager.PERMISSION_GRANTED)) toast("Sin permiso de notificaciones no te puedo avisar los recordatorios");
    }

}
