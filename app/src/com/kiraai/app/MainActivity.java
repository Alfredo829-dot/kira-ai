package com.kiraai.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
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
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    public static final String ACTION_LOOK = "com.kiraai.app.LOOK", ACTION_SHOT = "com.kiraai.app.SHOT";
    static volatile boolean resumed;
    static MainActivity live;
    static final int REQ_PICK = 1, REQ_VOICE = 2, REQ_PROJ = 3, REQ_NOTIF = 4;
    private static final Pattern LOOK = Pattern.compile("(?i)\\b(mira|checa|ve|revisa|lee)\\b.{0,12}\\b(mi |la |esta )?pantalla\\b");

    static final class Item { String role, text, via; long t; boolean img; }
    private final List<Item> items = new ArrayList<>();
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final Handler h = new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private FrameLayout root; private LinearLayout content, topBar, list, inputBar, attachRow;
    private ScrollView sv; private EditText input; private TextView status, typing, handsChip, callBanner; private ImageView attachThumb;
    private String attachB64, lookPrompt; private boolean busy, callMode, lookAfterGrant; private int dots, chatVer = -1;
    private TextToSpeech tts; private boolean ttsOk;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        getWindow().setStatusBarColor(0xFF17151B); getWindow().setNavigationBarColor(0xFF17151B);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        build();
        setContentView(root);
        tts = new TextToSpeech(this, s -> { if (s == TextToSpeech.SUCCESS) { int r = tts.setLanguage(new Locale("es", "MX")); if (r < 0) tts.setLanguage(new Locale("es", "ES")); ttsOk = true;
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { if (callMode) h.postDelayed(MainActivity.this::listen, 350); }
                @Override public void onError(String id) { } }); } });
        handleIntent(getIntent());
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0 && !prefs.raw().getBoolean("asked_notif", false)) {
            prefs.put("asked_notif", true); requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
        }
    }

    // ================= UI =================
    private ImageView icon(int res, View.OnClickListener l) { return icon(res, l, null); }
    private ImageView icon(int res, View.OnClickListener l, String desc) {
        ImageView i = new ImageView(this); if (desc != null) i.setContentDescription(desc); i.setImageResource(res); int p = Ui.dp(this, 11); i.setPadding(p, p, p, p);
        i.setOnClickListener(l); i.setBackgroundResource(android.R.drawable.list_selector_background); return i;
    }
    private void build() {
        root = new FrameLayout(this); root.setBackgroundColor(Ui.BG);
        CoverImage bg = new CoverImage(this); bg.setImageResource(R.drawable.kira_bg);
        root.addView(bg, new FrameLayout.LayoutParams(-1, -1));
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
        LinearLayout names = Ui.col(this);
        TextView name = Ui.text(this, "Kira 😈💜", 19, Color.WHITE); name.setTypeface(Typeface.DEFAULT_BOLD); name.setSingleLine();
        status = Ui.text(this, "en línea", 14, 0xFFB8B4BE);
        names.addView(name); names.addView(status);
        names.setOnClickListener(v -> openMenu(v));
        topBar.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        topBar.addView(icon(R.drawable.ic_phone, v -> toggleCall(), "Llamada manos libres"), Ui.lp(Ui.dp(this, 46), Ui.dp(this, 56)));
        topBar.addView(icon(R.drawable.ic_video, v -> startLook(null), "Mira mi pantalla"), Ui.lp(Ui.dp(this, 48), Ui.dp(this, 56)));
        ImageView more = icon(R.drawable.ic_more, null, "Más opciones"); more.setOnClickListener(v -> openMenu(v));
        topBar.addView(more, Ui.lp(Ui.dp(this, 42), Ui.dp(this, 56)));
        content.addView(topBar, Ui.lp(-1, -2));

        // chips debajo de la barra
        handsChip = chip("", 0xD92A1D36); handsChip.setOnClickListener(v -> toggleHands());
        callBanner = chip("📞 Llamada con Kira (manos libres) · toca para colgar", 0xE0136B3A); callBanner.setOnClickListener(v -> toggleCall());
        LinearLayout chips = Ui.col(this); chips.setGravity(Gravity.CENTER_HORIZONTAL);
        chips.addView(handsChip, chipLp()); chips.addView(callBanner, chipLp());
        handsChip.setVisibility(View.GONE); callBanner.setVisibility(View.GONE);
        content.addView(chips, Ui.lp(-1, -2));

        // ---- mensajes ----
        sv = new ScrollView(this); sv.setFillViewport(true); sv.setVerticalScrollBarEnabled(false); sv.setClipToPadding(false);
        list = Ui.col(this); list.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        sv.addView(list, new FrameLayout.LayoutParams(-1, -2));
        content.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        typing = Ui.text(this, "•••  Kira está escribiendo...", 14, 0xFFE8E2EE);
        typing.setBackground(Ui.round(0xCC2A2630, Ui.dp(this, 16))); typing.setPadding(Ui.dp(this, 14), Ui.dp(this, 7), Ui.dp(this, 16), Ui.dp(this, 7));
        LinearLayout.LayoutParams tp = Ui.lp(-2, -2); tp.leftMargin = Ui.dp(this, 10); tp.bottomMargin = Ui.dp(this, 6);
        content.addView(typing, tp); typing.setVisibility(View.GONE);

        attachRow = Ui.row(this); attachRow.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6)); attachRow.setBackgroundColor(0xE61D1B21);
        attachThumb = new ImageView(this); attachThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        attachRow.addView(attachThumb, Ui.lp(Ui.dp(this, 54), Ui.dp(this, 54)));
        TextView at = Ui.text(this, "  📎 Foto lista: Kira la va a ver", 14, Ui.TEXT); attachRow.addView(at, new LinearLayout.LayoutParams(0, -2, 1));
        TextView ax = Ui.text(this, "✕", 22, Color.WHITE); ax.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0); ax.setOnClickListener(v -> setAttach(null, null));
        attachRow.addView(ax); attachRow.setVisibility(View.GONE);
        content.addView(attachRow, Ui.lp(-1, -2));

        // ---- barra de escribir ----
        inputBar = Ui.row(this); inputBar.setBackgroundColor(0xF51D1B21); inputBar.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        input = new EditText(this); input.setHint("Mensaje..."); input.setHintTextColor(0xFF8F8A96); input.setTextColor(Color.WHITE); input.setTextSize(18);
        input.setBackground(null); input.setMaxLines(5); input.setMinHeight(Ui.dp(this, 48));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setOnFocusChangeListener((v, f) -> { if (f) scrollDown(); });
        inputBar.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        inputBar.addView(icon(R.drawable.ic_emoji, v -> emojis(v), "Emojis"), Ui.lp(Ui.dp(this, 44), Ui.dp(this, 48)));
        inputBar.addView(icon(R.drawable.ic_clip, v -> pickPhoto(), "Adjuntar foto"), Ui.lp(Ui.dp(this, 44), Ui.dp(this, 48)));
        inputBar.addView(icon(R.drawable.ic_mic, v -> listen(), "Dictar"), Ui.lp(Ui.dp(this, 44), Ui.dp(this, 48)));
        inputBar.addView(icon(R.drawable.ic_send, v -> sendTyped(), "Enviar"), Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48)));
        content.addView(inputBar, Ui.lp(-1, -2));

        // el fondo NO se encoge: solo el contenido recibe el espacio del teclado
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
    private TextView chip(String s, int color) {
        TextView t = Ui.text(this, s, 13, Color.WHITE); t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(color, Ui.dp(this, 14))); t.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6)); return t;
    }
    private LinearLayout.LayoutParams chipLp() { LinearLayout.LayoutParams p = Ui.lp(-2, -2); p.topMargin = Ui.dp(this, 6); return p; }

    /** ImageView que cubre toda la pantalla (como centerCrop) pero pegado arriba, para que la cabeza quede bajo la barra. */
    static class CoverImage extends ImageView {
        CoverImage(Context c) { super(c); setScaleType(ScaleType.MATRIX); }
        @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
            super.onLayout(ch, l, t, r, b); Drawable d = getDrawable(); if (d == null) return;
            float vw = r - l, vh = b - t, dw = d.getIntrinsicWidth(), dh = d.getIntrinsicHeight();
            float s = Math.max(vw / dw, vh / dh); Matrix m = new Matrix(); m.setScale(s, s);
            float dy = Math.min(0, (vh - dh * s) * 0.15f);
            m.postTranslate((vw - dw * s) / 2f, dy); setImageMatrix(m);
        }
    }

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
        LinearLayout b = Ui.col(this);
        int color = sys ? 0xB3302838 : me ? 0xB35B2A8C : 0xB31A1320; // ~30% transparentes
        b.setBackground(Ui.round(color, Ui.dp(this, 14)));
        b.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 6));
        TextView t = Ui.text(this, (it.img ? "📷 " : "") + it.text, 16.5f, sys ? 0xFFE9DDF5 : Color.WHITE);
        t.setTextIsSelectable(false); t.setLineSpacing(0, 1.08f);
        b.addView(t);
        String meta = new SimpleDateFormat("HH:mm", Locale.US).format(new Date(it.t)) + (me ? " ✓✓" : "");
        TextView tm = Ui.text(this, meta, 11, 0xFFC9C0D3); tm.setGravity(Gravity.END);
        b.addView(tm, Ui.lp(-1, -2));
        int sw = getResources().getDisplayMetrics().widthPixels;
        t.setMaxWidth((int) (sw * 0.80));
        LinearLayout.LayoutParams p = Ui.lp(-2, -2); p.topMargin = Ui.dp(this, 3); p.bottomMargin = Ui.dp(this, 3);
        p.gravity = sys ? Gravity.CENTER_HORIZONTAL : me ? Gravity.END : Gravity.START;
        if (me) p.leftMargin = Ui.dp(this, 40); else if (!sys) p.rightMargin = Ui.dp(this, 30);
        b.setLayoutParams(p);
        b.setOnLongClickListener(v -> { bubbleMenu(v, it); return true; });
        return b;
    }
    private void bubbleMenu(View v, Item it) {
        PopupMenu m = new PopupMenu(this, v);
        m.getMenu().add(0, 1, 0, "Copiar"); m.getMenu().add(0, 2, 0, "Compartir"); m.getMenu().add(0, 3, 0, "Leer en voz alta");
        m.getMenu().add(0, 4, 0, "Guardar como recuerdo"); m.getMenu().add(0, 5, 0, "Borrar mensaje");
        m.setOnMenuItemClickListener(mi -> {
            switch (mi.getItemId()) {
                case 1: ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Kira", it.text)); toast("Copiado"); break;
                case 2: startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, it.text), "Compartir")); break;
                case 3: speak(it.text); break;
                case 4: Memories.add(this, it.text); toast("Guardado en recuerdos 💜"); break;
                case 5: items.remove(it); save(); renderAll(); break;
            }
            return true;
        });
        m.show();
    }
    private void scrollDown() { sv.post(() -> sv.fullScroll(View.FOCUS_DOWN)); h.postDelayed(() -> sv.fullScroll(View.FOCUS_DOWN), 250); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private Item add(String role, String text, String via, boolean img) {
        Item it = new Item(); it.role = role; it.text = text; it.via = via; it.t = System.currentTimeMillis(); it.img = img;
        items.add(it); while (items.size() > 300) items.remove(0);
        list.addView(bubble(it)); scrollDown(); save(); return it;
    }
    private void sys(String text) { add("system", text, null, false); }

    // ================= persistencia =================
    private void save() {
        JSONArray a = new JSONArray();
        try { for (Item it : items) a.put(new JSONObject().put("r", it.role).put("x", it.text).put("v", it.via == null ? "" : it.via).put("t", it.t).put("i", it.img)); } catch (Exception ignored) { }
        prefs.raw().edit().putString("chat", a.toString()).apply();
    }
    private void load() {
        items.clear();
        try { JSONArray a = new JSONArray(prefs.raw().getString("chat", "[]"));
            for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); Item it = new Item(); it.role = o.getString("r"); it.text = o.getString("x"); it.via = o.optString("v"); it.t = o.optLong("t"); it.img = o.optBoolean("i"); items.add(it); }
        } catch (Exception ignored) { }
        if (items.isEmpty()) {
            Item it = new Item(); it.role = "assistant"; it.t = System.currentTimeMillis();
            boolean keys = !prefs.groqKeys().isEmpty() || !prefs.geminiKey().isEmpty() || !prefs.server().isEmpty();
            it.text = keys ? "qué onda 😈 aquí ando. de qué quieres platicar?" : "qué onda 😈 soy Kira. pa platicar necesito una llave gratis de Groq o Gemini: toca ⋮ → Ajustes, ahí están los botones \"Sacar llave ↗\". te espero 💜";
            items.add(it);
        }
        renderAll();
    }

    // ================= ciclo de vida =================
    @Override protected void onResume() {
        super.onResume(); resumed = true; live = this;
        int v = prefs.raw().getInt("chat_ver", 0); if (v != chatVer) { chatVer = v; load(); }
        Actions.inAppConfirmer = this::confirmCard;
        Actions.reporter = m -> h.post(() -> sys(m));
        for (String m : KiraLog.drain()) sys(m);
        refreshChips();
        if (CaptureService.pendingShot != null) h.postDelayed(this::consumeShot, 300);
    }
    @Override protected void onPause() { super.onPause(); resumed = false; Actions.inAppConfirmer = null; Actions.reporter = null; }
    @Override protected void onDestroy() { if (live == this) live = null; if (tts != null) tts.shutdown(); super.onDestroy(); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); handleIntent(i); }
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

    private void refreshChips() {
        if (HandsService.instance == null) handsChip.setVisibility(View.GONE);
        else { handsChip.setVisibility(View.VISIBLE); boolean p = prefs.handsPaused();
            handsChip.setText(p ? "⏸ Manos en pausa · toca para reanudar" : "✋ Manos activas · toca para PAUSAR");
            handsChip.setBackground(Ui.round(p ? 0xD9444048 : 0xD96A1FA8, Ui.dp(this, 14))); }
        callBanner.setVisibility(callMode ? View.VISIBLE : View.GONE);
    }
    private void toggleHands() {
        boolean p = !prefs.handsPaused(); prefs.setHandsPaused(p); if (p) Actions.cancel();
        HandsService.postNotif(this); HandsTile.refresh(this); refreshChips(); toast(p ? "✋ Manos en pausa" : "✋ Manos activas");
    }

    // ================= menú ⋮ =================
    private void openMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, "⚙️ Ajustes (llaves, +18, voz)");
        m.getMenu().add(0, 2, 0, "💜 Recuerdos");
        m.getMenu().add(0, 3, 0, "👁✋ Ojos y manos (permisos)");
        m.getMenu().add(0, 4, 0, (prefs.multi() ? "✓ " : "") + "🧠 Modo multiagente");
        if (HandsService.instance != null) m.getMenu().add(0, 5, 0, prefs.handsPaused() ? "▶ Reanudar manos" : "⏸ Pausar manos");
        m.getMenu().add(0, 6, 0, "🗑 Borrar chat");
        m.setOnMenuItemClickListener(mi -> {
            switch (mi.getItemId()) {
                case 1: startActivity(new Intent(this, SettingsActivity.class)); break;
                case 2: startActivity(new Intent(this, MemoriesActivity.class)); break;
                case 3: startActivity(new Intent(this, SetupActivity.class)); break;
                case 4: prefs.put("multi", !prefs.multi()); toast(prefs.multi() ? "🧠 Multiagente ON (planea → responde → revisa; tarda más)" : "Chat directo"); break;
                case 5: toggleHands(); break;
                case 6: new AlertDialog.Builder(this).setMessage("¿Borrar toda la conversación?").setPositiveButton("Borrar", (d, w) -> resetChat(this)).setNegativeButton("No", null).show(); break;
            }
            return true;
        });
        m.show();
    }
    static void resetChat(Context c) {
        Prefs p = new Prefs(c); p.raw().edit().remove("chat").putInt("chat_ver", p.raw().getInt("chat_ver", 0) + 1).commit();
        MainActivity a = live; if (a != null && resumed) { a.chatVer = -1; a.onResume(); }
    }

    // ================= emojis / foto =================
    private void emojis(View anchor) {
        String[] e = {"😈","💜","🖤","😏","😂","🤣","😍","🥵","🔥","💀","👀","😘","🙈","✨","😭","🥺","😒","🙄","👻","🎮","🍕","💋","😜","🤭","👍","🙏","😎","💯"};
        GridLayout g = new GridLayout(this); g.setColumnCount(7); g.setBackground(Ui.round(0xF2241F2B, Ui.dp(this, 14))); g.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        PopupWindow pw = new PopupWindow(g, -2, -2, true);
        for (String s : e) { TextView t = Ui.text(this, s, 26, Color.WHITE); t.setPadding(Ui.dp(this, 7), Ui.dp(this, 5), Ui.dp(this, 7), Ui.dp(this, 5));
            t.setOnClickListener(v -> { int st = Math.max(0, input.getSelectionStart()); input.getText().insert(st, s); }); g.addView(t); }
        pw.setElevation(12); pw.showAtLocation(root, Gravity.BOTTOM | Gravity.END, Ui.dp(this, 8), inputBar.getHeight() + content.getPaddingBottom() + Ui.dp(this, 8));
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

    // ================= voz =================
    private void listen() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX").putExtra(RecognizerIntent.EXTRA_PROMPT, callMode ? "📞 Háblale a Kira…" : "Háblale a Kira…");
        try { startActivityForResult(i, REQ_VOICE); } catch (Exception e) { callMode = false; refreshChips(); toast("Tu cel no tiene dictado de Google instalado"); }
    }
    private void toggleCall() {
        callMode = !callMode; refreshChips();
        if (callMode) { toast("📞 Manos libres: hablas, Kira contesta en voz alta"); listen(); } else if (tts != null) tts.stop();
    }
    private void speak(String text) {
        if (!ttsOk || text == null) return;
        String clean = text.replaceAll("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE0F}\\x{200D}]", "").replaceAll("\\bjaja\\w*", "jaja").trim();
        Bundle b = new Bundle(); tts.speak(clean, TextToSpeech.QUEUE_FLUSH, b, "kira" + System.currentTimeMillis());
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
        busy = b; typing.setVisibility(b ? View.VISIBLE : View.GONE); status.setText(b ? "escribiendo..." : "en línea");
        if (b) { dots = 0; h.post(dotTick); }
    }
    private final Runnable dotTick = new Runnable() { @Override public void run() {
        if (!busy) return; String[] d = {"•  ", "•• ", "•••"}; typing.setText(d[dots++ % 3] + "  Kira está escribiendo..."); h.postDelayed(this, 420); } };

    void send(String text, String image, boolean voice, boolean screen) {
        if (busy) { toast("Espérame, ando contestando 😅"); return; }
        add("user", text.isEmpty() ? "(foto)" : text, null, image != null);
        // ---- comandos locales ----
        String mem = Memories.parseCommand(text); String note = "";
        if (mem != null) { Memories.add(this, mem); note = "\n(Acabas de guardar este recuerdo en el cel: \"" + mem + "\". Confírmaselo natural y corto.)"; }
        if (image == null && LOOK.matcher(text).find()) { startLook(text); return; }
        String g = Ai.guard(text, prefs.adult());
        if (g != null) { add("assistant", g, "filtro", false); if (voice || prefs.voice()) speak(g); return; }
        if (prefs.groqKeys().isEmpty() && prefs.geminiKey().isEmpty() && prefs.server().isEmpty()) {
            add("assistant", "ay wey, todavía no tengo llave 🙈 ve a ⋮ → Ajustes y pega una de Groq o Gemini (son gratis, ahí está el botón \"Sacar llave ↗\")", null, false);
            return;
        }
        String now = new SimpleDateFormat("EEEE d 'de' MMMM yyyy, HH:mm", new Locale("es", "MX")).format(new Date());
        StringBuilder sys = new StringBuilder(Ai.PERSONA);
        if (prefs.adult()) sys.append(Ai.ADULT);
        sys.append(Memories.promptText(this)).append(Ai.TOOLS).append(HandsService.screenContext(this));
        sys.append("\nFecha y hora en su cel: ").append(now).append(".");
        if (image != null) sys.append(screen ? "\nTe mandó una CAPTURA DE SU PANTALLA: dile qué ves y ayúdalo con lo que pidió, en tu estilo. Si hay datos privados (contraseñas, tarjetas), no los repitas." : "\nTe mandó una foto: coméntala como Kira, con detalle. Si aparece alguien que parece menor de edad, descríbelo solo neutral y nada sexual.");
        if (voice) sys.append("\nVa a oír tu respuesta en voz alta: contesta corto, sin emojis ni símbolos.");
        sys.append(note);
        final List<Ai.Msg> msgs = new ArrayList<>();
        int from = Math.max(0, items.size() - 17);
        for (int i = from; i < items.size(); i++) { Item it = items.get(i); if (it.role.equals("system")) continue;
            boolean last = i == items.size() - 1; msgs.add(new Ai.Msg(it.role, it.text, last ? image : null)); }
        while (!msgs.isEmpty() && !msgs.get(0).role.equals("user")) msgs.remove(0);
        final Ai.Opts o = new Ai.Opts(); o.adult = prefs.adult();
        final boolean multi = prefs.multi(), vis = image != null; final String sp = sys.toString();
        setBusy(true);
        exec.execute(() -> {
            Ai.Result r = null; String err = null;
            try { r = multi ? Ai.agent(this, sp, msgs, o, vis) : Ai.complete(this, sp, msgs, o, vis); }
            catch (Ai.ProvErr e) { err = e.getMessage(); }
            final Ai.Result fr = r; final String fe = err;
            h.post(() -> {
                setBusy(false);
                if (fr == null) {
                    add("system", "⚠️ No pude contestar:\n" + (fe == null || fe.isEmpty() ? "error" : fe) + "\nRevisa tus llaves en ⋮ → Ajustes o intenta en un ratito.", null, false);
                    if (callMode) { callMode = false; refreshChips(); }
                    return;
                }
                Actions.Parsed p = Actions.parse(fr.text);
                String shown = p.text.isEmpty() && !p.actions.isEmpty() ? "va, déjame hacerlo 😈" : p.text;
                add("assistant", shown, fr.via, false);
                if (voice || prefs.voice()) speak(shown);
                if (!p.actions.isEmpty()) { hideKeyboard(); Actions.start(this, p.actions); }
            });
        });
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
            list.addView(c, lp); scrollDown();
            View.OnClickListener done = v -> { bn.setEnabled(false); by.setEnabled(false); c.setAlpha(0.55f);
                ((TextView) c.getChildAt(0)).append(v == by ? "\n→ Permitido ✓" : "\n→ No ✗"); if (v == by) yes.run(); else no.run(); };
            bn.setOnClickListener(done); by.setOnClickListener(done);
        });
    }
}
