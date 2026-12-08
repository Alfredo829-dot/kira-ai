package com.kiraai.app;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class SettingsActivity extends Screen {
    private Prefs p; private final EditText[] groq = new EditText[Prefs.MAX_GROQ]; private EditText gem, server;
    private Button saveBtn; private final Handler h = new Handler();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); p = new Prefs(this); setup("Ajustes");

        LinearLayout hr = header("🔑 Llaves de Groq (va primero)", "https://console.groq.com/keys");
        note("Hasta 5 llaves. Se turnan una por una; si una llega al límite descansa 60 s y sigue la otra. Se guardan cifradas solo en tu cel.");
        for (int i = 0; i < Prefs.MAX_GROQ; i++) groq[i] = keyField("Llave Groq " + (i + 1) + "  (gsk_…)", "groq" + i);
        header("🔑 Llave de Gemini (respaldo)", "https://aistudio.google.com/app/apikey");
        gem = keyField("Llave Gemini  (AIza…)", "gemini");

        body.addView(Ui.title(this, "🎚 Modo"));
        sw("🔥 +18 (plática libre entre adultos)", "adult", true);
        note("Kira siempre es adulta de 23. Nada con menores, nada sin consentimiento, nada con personas reales.");
        sw("🔊 Leer respuestas en voz alta", "voice", false);
        sw("🧠 Modo multiagente (planea → responde → revisa)", "multi", false);
        note("Multiagente gasta hasta 3 llamadas por mensaje y tarda más; úsalo pa cosas difíciles.");

        body.addView(Ui.title(this, "🌐 URL del servidor (opcional)"));
        note("Solo si tienes el backend Node de Kira en internet (https://…). Se usa si fallan Groq y Gemini. Si no sabes qué es, déjalo vacío.");
        server = field("https://tu-servidor.com", false); server.setText(p.server());

        saveBtn = Ui.button(this, "💾 Guardar", 0xFF8A2BE2); saveBtn.setTextSize(17);
        body.addView(saveBtn, Ui.lpm(this, -1, -2, 22));
        saveBtn.setOnClickListener(v -> save());
        Button test = Ui.button(this, "🧪 Probar mis llaves", 0xFF3A3340); body.addView(test, Ui.lpm(this, -1, -2, 10));
        test.setOnClickListener(v -> testKeys(test));
        Button reset = Ui.button(this, "🗑 Reiniciar conversación", 0xFF4A2030); body.addView(reset, Ui.lpm(this, -1, -2, 10));
        reset.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage("¿Borrar toda la conversación con Kira? (los recuerdos se quedan)")
                .setPositiveButton("Borrar", (d, w) -> { MainActivity.resetChat(this); Toast.makeText(this, "Conversación reiniciada", Toast.LENGTH_SHORT).show(); }).setNegativeButton("No", null).show());
        refreshHints();
    }
    private LinearLayout header(String title, String url) {
        LinearLayout r = Ui.row(this); TextView t = Ui.title(this, title); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        Button l = Ui.button(this, "Sacar llave ↗", 0xFF2E2440); l.setTextSize(13); l.setTextColor(Ui.LILAC); l.setMinHeight(Ui.dp(this, 38)); l.setMinimumHeight(Ui.dp(this, 38));
        l.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4));
        l.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))));
        LinearLayout.LayoutParams lp = Ui.lp(-2, Ui.dp(this, 40)); lp.topMargin = Ui.dp(this, 12); r.addView(l, lp); body.addView(r); return r;
    }
    private EditText field(String hint, boolean secret) {
        EditText e = new EditText(this); e.setHint(hint); e.setHintTextColor(0xFF7C7585); e.setTextColor(Color.WHITE); e.setTextSize(15); e.setSingleLine();
        e.setBackground(Ui.round(0xFF221D29, Ui.dp(this, 10), Ui.dp(this, 1), 0xFF3A3145)); int q = Ui.dp(this, 12); e.setPadding(q, q, q, q);
        e.setInputType(secret ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        body.addView(e, Ui.lpm(this, -1, -2, 8)); return e;
    }
    private final List<Runnable> hintUpdaters = new ArrayList<>();
    private EditText keyField(String hint, String name) {
        LinearLayout r = Ui.row(this);
        EditText e = new EditText(this); e.setHintTextColor(0xFF9E8FB0); e.setTextColor(Color.WHITE); e.setTextSize(15); e.setSingleLine();
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setBackground(Ui.round(0xFF221D29, Ui.dp(this, 10), Ui.dp(this, 1), 0xFF3A3145)); int q = Ui.dp(this, 12); e.setPadding(q, q, q, q);
        r.addView(e, new LinearLayout.LayoutParams(0, -2, 1));
        TextView x = Ui.text(this, "✕", 20, 0xFFBFAFD0); x.setGravity(Gravity.CENTER); x.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0);
        x.setOnClickListener(v -> { e.setText(""); if (!p.secret(name).isEmpty()) new AlertDialog.Builder(this).setMessage("¿Quitar esta llave guardada?")
                .setPositiveButton("Quitar", (d, w) -> { p.setSecret(name, ""); refreshHints(); Toast.makeText(this, "Llave quitada", Toast.LENGTH_SHORT).show(); }).setNegativeButton("No", null).show(); });
        r.addView(x);
        body.addView(r, Ui.lpm(this, -1, -2, 8));
        e.setTag(name);
        hintUpdaters.add(() -> { String k = p.secret(name); e.setHint(k.isEmpty() ? hint : "✓ " + Prefs.mask(k)); });
        return e;
    }
    private void refreshHints() { for (Runnable r : hintUpdaters) r.run(); }
    private void sw(String label, String key, boolean adultGate) {
        Switch s = new Switch(this); s.setText(label); s.setTextColor(Color.WHITE); s.setTextSize(16); s.setChecked(p.raw().getBoolean(key, false));
        s.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        s.setOnCheckedChangeListener((CompoundButton b, boolean on) -> {
            if (adultGate && on) {
                new AlertDialog.Builder(this).setTitle("🔥 Modo +18").setMessage("¿Confirmas que tienes 18 años o más? Es plática de texto entre adultos; Kira mantiene los límites duros.")
                        .setPositiveButton("Sí, soy mayor", (d, w) -> { p.put(key, true); Toast.makeText(this, "+18 activado", Toast.LENGTH_SHORT).show(); })
                        .setNegativeButton("No", (d, w) -> b.setChecked(false)).setOnCancelListener(d -> b.setChecked(false)).show();
            } else p.put(key, on);
        });
        body.addView(s, Ui.lp(-1, -2));
    }
    private void save() {
        boolean ok = true;
        for (EditText e : groq) { String v = Prefs.cleanKey(e.getText().toString()); if (!v.isEmpty()) ok &= p.setSecret((String) e.getTag(), v); e.setText(""); }
        String g = Prefs.cleanKey(gem.getText().toString()); if (!g.isEmpty()) ok &= p.setSecret("gemini", g); gem.setText("");
        p.put("server", server.getText().toString().trim());
        refreshHints();
        if (ok) { saveBtn.setText("Guardado ✓"); Toast.makeText(this, "Guardado ✓", Toast.LENGTH_SHORT).show(); h.postDelayed(() -> saveBtn.setText("💾 Guardar"), 2200); }
        else Toast.makeText(this, "⚠️ No se pudo guardar, intenta otra vez", Toast.LENGTH_LONG).show();
    }
    private void testKeys(Button b) {
        save(); b.setEnabled(false); b.setText("Probando…");
        new Thread(() -> {
            StringBuilder sb = new StringBuilder(); List<String> g = p.groqKeys();
            for (int i = 0; i < g.size(); i++) { String r = Ai.testKey("groq", g.get(i)); sb.append("Groq ").append(i + 1).append(": ").append(r == null ? "✅ sirve" : "❌ " + r).append('\n'); }
            String gm = p.geminiKey(); if (!gm.isEmpty()) { String r = Ai.testKey("gemini", gm); sb.append("Gemini: ").append(r == null ? "✅ sirve" : "❌ " + r).append('\n'); }
            if (sb.length() == 0) sb.append("No hay llaves guardadas todavía.");
            runOnUiThread(() -> { b.setEnabled(true); b.setText("🧪 Probar mis llaves"); new AlertDialog.Builder(this).setTitle("Resultado").setMessage(sb.toString().trim()).setPositiveButton("Ok", null).show(); });
        }).start();
    }
}
