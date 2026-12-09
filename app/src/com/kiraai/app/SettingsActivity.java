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
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class SettingsActivity extends Screen {
    private Prefs p; private final List<EditText> keyFields = new ArrayList<>(); private EditText server, persona;
    private Button saveBtn; private final Handler h = new Handler();
    private Voice voice; private TextView voiceState; private Button dlBtn; private ProgressBar dlBar;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); p = new Prefs(this); setup("Ajustes");
        voice = new Voice(this);

        // ---------- llaves ----------
        for (String[] pv : Ai.OPENAI_PROVS) {
            int n = Integer.parseInt(pv[3]);
            header("🔑 " + pv[1] + (pv[0].equals("groq") ? " (va primero)" : " (opcional)"), pv[4]);
            if (pv[0].equals("groq")) note("Hasta 5 llaves. Se turnan; si una llega al límite descansa 60 s y sigue la otra. Todo se guarda cifrado solo en tu cel.");
            for (int i = 0; i < n; i++) keyFields.add(keyField("Llave " + pv[1] + (n > 1 ? " " + (i + 1) : ""), Prefs.keyName(pv[0], i)));
        }
        header("🔑 Gemini (respaldo, hasta 4)", "https://aistudio.google.com/app/apikey");
        for (int i = 0; i < 4; i++) keyFields.add(keyField("Llave Gemini " + (i + 1) + "  (AIza…)", Prefs.keyName("gemini", i)));
        sw("🆓 Si no hay llaves o todas fallan: Pollinations gratis sin llave", "polli", true, false);
        note("Orden: Groq → OpenRouter → Cohere → AIHubMix → Gemini → servidor → Pollinations. Pollinations es más lento y básico, pero no pide llave.");

        // ---------- Kira ----------
        body.addView(Ui.title(this, "😈 Personalidad"));
        sw("🔥 +18 (plática libre entre adultos)", "adult", false, true);
        note("Kira siempre es adulta de 23. Nada con menores, nada sin consentimiento, nada con personas reales. Si sale algo de menores, el +18 se apaga solo.");
        sw("🌶 Modo intenso (dentro del +18: más directa y toma la iniciativa)", "intense", false, false);
        TextView il = Ui.text(this, "", 15, Color.WHITE); body.addView(il, Ui.lpm(this, -1, -2, 8));
        SeekBar inten = new SeekBar(this); inten.setMax(9);
        JSONObject lim = Brain.limits(this); inten.setProgress(lim.optInt("intensity", 6) - 1);
        il.setText("Intensidad +18: " + (inten.getProgress() + 1) + "/10");
        inten.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean u) { il.setText("Intensidad +18: " + (v + 1) + "/10"); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { try { JSONObject l = Brain.limits(SettingsActivity.this); l.put("intensity", s.getProgress() + 1); Brain.saveLimits(SettingsActivity.this, l); } catch (Exception ignored) { } }
        });
        body.addView(inten, Ui.lp(-1, -2));
        Button moodB = Ui.button(this, "🎭 Humor: " + Brain.mood(p.mood())[2] + " " + Brain.mood(p.mood())[1], 0xFF2E2440); body.addView(moodB, Ui.lpm(this, -1, -2, 8));
        moodB.setOnClickListener(v -> {
            String[] l = new String[Brain.MOODS.length]; for (int i = 0; i < l.length; i++) l[i] = Brain.MOODS[i][2] + "  " + Brain.MOODS[i][1];
            new AlertDialog.Builder(this).setItems(l, (d, w) -> { p.put("mood", Brain.MOODS[w][0]); moodB.setText("🎭 Humor: " + Brain.MOODS[w][2] + " " + Brain.MOODS[w][1]); }).show();
        });
        Button limB = Ui.button(this, "🚧 Lo que le gusta / no le gusta (aprendido)", 0xFF2E2440); body.addView(limB, Ui.lpm(this, -1, -2, 8));
        limB.setOnClickListener(v -> editLimits());
        note("Extra de personalidad (opcional, se suma a la de Kira sin quitar los límites):");
        persona = new EditText(this); persona.setHint("ej. es fan del rap, le dice 'mi rey', odia el reguetón"); persona.setHintTextColor(0xFF7C7585); persona.setTextColor(Color.WHITE);
        persona.setBackground(Ui.round(0xFF221D29, Ui.dp(this, 10), Ui.dp(this, 1), 0xFF3A3145)); int q = Ui.dp(this, 12); persona.setPadding(q, q, q, q); persona.setMinLines(2);
        persona.setText(p.str("persona_extra", "")); body.addView(persona, Ui.lpm(this, -1, -2, 6));
        sw("💬 Kira te escribe sola (saludo al regresar y si te quedas callado 4 min)", "kira_first", true, false);
        sw("🧠 Modo multiagente (planea → responde → revisa)", "multi", false, false);

        // ---------- movimiento ----------
        body.addView(Ui.title(this, "💃 Movimiento de Kira"));
        sw("✨ Kira viva (se mueve, parpadea, reacciona)", "anim", true, false);
        sw("🪶 Modo 2D ligero (Kira plana de antes; gasta menos pila. Apagado = Kira 3D)", "lite2d", false, false);
        final String[] lv = {"suave", "normal", "vivo"};
        TextView ml = Ui.text(this, "", 14, Color.WHITE); body.addView(ml, Ui.lpm(this, -1, -2, 8));
        SeekBar mv = new SeekBar(this); mv.setMax(2); mv.setProgress(Math.max(0, Math.min(2, p.num("motion", 1))));
        ml.setText("Movimiento: " + lv[mv.getProgress()]);
        mv.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int v, boolean u) { ml.setText("Movimiento: " + lv[v]); }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { p.put("motion", sb.getProgress()); }
        });
        body.addView(mv, Ui.lp(-1, -2));
        note("Tócala en el chat (donde no hay mensajes) o en ⋮ → 👀 Ver a Kira: reacciona distinto si le tocas la cabeza, el pelo o el cuerpo. En 3D siempre te ve de frente; si tu cel se calienta o va lento, prende el modo 2D ligero.");

        localSection();

        // ---------- voz ----------
        body.addView(Ui.title(this, "🔊 Voz"));
        sw("🔊 Leer todas sus respuestas en voz alta", "voice", false, false);
        voiceState = Ui.text(this, "", 14, Ui.LILAC); body.addView(voiceState);
        dlBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); dlBar.setMax(100); dlBar.setVisibility(android.view.View.GONE);
        body.addView(dlBar, Ui.lp(-1, -2));
        dlBtn = Ui.button(this, "", 0xFF6A1FA8); body.addView(dlBtn, Ui.lpm(this, -1, -2, 6));
        dlBtn.setOnClickListener(v -> neuralButton());
        Button sysB = Ui.button(this, "🗣 Escoger voz del sistema (respaldo)", 0xFF2E2440); body.addView(sysB, Ui.lpm(this, -1, -2, 8));
        sysB.setOnClickListener(v -> pickSystemVoice());
        slider("Velocidad", "voice_rate", 60, 160);
        slider("Tono (solo voz del sistema)", "voice_pitch", 60, 160);
        Button test = Ui.button(this, "▶ Probar voz", 0xFF3A3340); body.addView(test, Ui.lpm(this, -1, -2, 8));
        test.setOnClickListener(v -> voice.speak("qué onda güey, soy Kira. ¿así me escuchas chido o le cambio?", null));
        sw("🎙 Micrófono sin pitido (dentro de la app)", "mic_inapp", true, false);
        sw("🔇 Silenciar el pitido del micrófono", "no_beep", true, false);
        note("El micrófono sin pitido silencia un instante los sonidos del cel mientras te escucha. Usa el reconocimiento de voz de Google de tu cel (necesita internet).");
        refreshVoice();

        // ---------- servidor ----------
        body.addView(Ui.title(this, "🌐 URL del servidor (opcional)"));
        note("Solo si tienes el backend Node de Kira en internet (https://…). Si no sabes qué es, déjalo vacío.");
        server = field("https://tu-servidor.com"); server.setText(p.server());

        saveBtn = Ui.button(this, "💾 Guardar", 0xFF8A2BE2); saveBtn.setTextSize(17);
        body.addView(saveBtn, Ui.lpm(this, -1, -2, 22));
        saveBtn.setOnClickListener(v -> save());
        Button testK = Ui.button(this, "🧪 Probar mis llaves", 0xFF3A3340); body.addView(testK, Ui.lpm(this, -1, -2, 10));
        testK.setOnClickListener(v -> testKeys(testK));
        Button reset = Ui.button(this, "🗑 Reiniciar conversación", 0xFF4A2030); body.addView(reset, Ui.lpm(this, -1, -2, 10));
        reset.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage("¿Borrar toda la conversación con Kira? (los recuerdos se quedan)")
                .setPositiveButton("Borrar", (d, w) -> { MainActivity.resetChat(this); Toast.makeText(this, "Conversación reiniciada", Toast.LENGTH_SHORT).show(); }).setNegativeButton("No", null).show());
        refreshHints();
    }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(localTick); p.put("persona_extra", persona.getText().toString().trim()); }
    @Override protected void onDestroy() { voice.shutdown(); h.removeCallbacks(localTick); super.onDestroy(); }
    @Override protected void onResume() { super.onResume(); h.removeCallbacks(localTick); if (localState != null) h.post(localTick); }

    // ---------- Kira sin internet (modelo en el cel) ----------
    private TextView localState; private ProgressBar localBar; private final List<Button> localBtns = new ArrayList<>(); private final List<Button> localPick = new ArrayList<>();
    private final Runnable localTick = new Runnable() { @Override public void run() { refreshLocal(); Llm.Dl d = Llm.dl(); if ("run".equals(d.state)) h.postDelayed(this, 700); } };
    private void localSection() {
        body.addView(Ui.title(this, "📴 Kira sin internet"));
        note("Un modelo de lenguaje que corre DENTRO de tu cel (llama.cpp + Qwen2.5 sin censura, solo adultos). Se baja una vez (usa WiFi) y no viene en el APK. Con internet Kira usa tus llaves/Pollinations; sin internet o si todo falla, contesta con este modelo, ya sin mandar nada fuera.");
        localState = Ui.text(this, "", 14, Ui.LILAC); body.addView(localState);
        localBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); localBar.setMax(1000); localBar.setVisibility(android.view.View.GONE); body.addView(localBar, Ui.lp(-1, -2));
        for (final String[] m : Llm.MODELS) {
            TextView d = Ui.text(this, m[1] + "\n" + m[5] + (m[0].equals(Llm.defaultModel(this)) ? "\n⭐ Recomendada para tu cel (según tu RAM)" : ""), 13, 0xFFBFAFD0); body.addView(d, Ui.lpm(this, -1, -2, 10));
            LinearLayout r = Ui.row(this);
            Button b = Ui.button(this, "", 0xFF6A1FA8); b.setTag(m[0]); localBtns.add(b); r.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
            Button u = Ui.button(this, "", 0xFF2E2440); u.setTag(m[0]); localPick.add(u); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1); lp.leftMargin = Ui.dp(this, 8); r.addView(u, lp);
            body.addView(r, Ui.lpm(this, -1, -2, 4));
            b.setOnClickListener(v -> localButton(m[0]));
            u.setOnClickListener(v -> { p.put("local_model", m[0]); refreshLocal(); });
        }
        sw("📴 Solo local (nunca usar internet para contestar)", "local_only", false, false);
        Button t = Ui.button(this, "🧪 Probar modelo del cel", 0xFF3A3340); body.addView(t, Ui.lpm(this, -1, -2, 8));
        t.setOnClickListener(v -> testLocal(t));
        note(Llm.supported() ? "Necesita ~2 GB de RAM libre (la rápida) o ~3 GB (la lista). Mientras piensa gasta batería; las primeras palabras tardan unos segundos y luego salen solitas." : "⚠️ Este cel no puede correrlo: " + Llm.whyNot() + ".");
        refreshLocal();
    }
    private static String mb(long b) { return b >= 1_000_000_000L ? String.format(java.util.Locale.US, "%.2f GB", b / 1e9) : (b / 1_000_000) + " MB"; }
    private void refreshLocal() {
        Llm.Dl d = Llm.dl(); boolean run = "run".equals(d.state); String act = Llm.active(this);
        StringBuilder sb = new StringBuilder();
        if (!Llm.supported()) sb.append("No disponible en este cel.");
        else if (run) sb.append("⬇️ Bajando ").append(Llm.model(d.id)[1]).append(": ").append(mb(d.done)).append(" de ").append(mb(d.total)).append(" (").append(d.total > 0 ? (int) (d.done * 100 / d.total) : 0).append("%)");
        else if (act != null) sb.append("✅ Listo sin internet: ").append(Llm.model(act)[1]);
        else sb.append("Todavía no hay modelo bajado.");
        if ("err".equals(d.state)) sb.append("\n⚠️ ").append(d.err).append(" — toca Reanudar.");
        localState.setText(sb.toString());
        localBar.setVisibility(run ? android.view.View.VISIBLE : android.view.View.GONE); if (run && d.total > 0) localBar.setProgress((int) (d.done * 1000 / d.total));
        for (Button b : localBtns) {
            String id = (String) b.getTag(); boolean here = Llm.installed(this, id), mine = run && id.equals(d.id), part = Llm.partial(this, id) > 0;
            b.setEnabled(Llm.supported() && (!run || mine));
            b.setText(mine ? "✕ Cancelar" : here ? "🗑 Borrar (" + mb(Long.parseLong(Llm.model(id)[2])) + ")" : part ? "↻ Reanudar (" + mb(Llm.partial(this, id)) + ")" : "⬇ Bajar (" + mb(Long.parseLong(Llm.model(id)[2])) + ")");
        }
        for (Button u : localPick) { String id = (String) u.getTag(); boolean here = Llm.installed(this, id); u.setVisibility(here ? android.view.View.VISIBLE : android.view.View.INVISIBLE); u.setText(id.equals(act) ? "✓ En uso" : "Usar esta"); }
    }
    private void localButton(String id) {
        Llm.Dl d = Llm.dl();
        if ("run".equals(d.state) && id.equals(d.id)) { Llm.cancelDownload(); h.postDelayed(this::refreshLocal, 400); return; }
        if (Llm.installed(this, id)) { new AlertDialog.Builder(this).setMessage("¿Borrar este modelo del cel? Luego se puede volver a bajar.").setPositiveButton("Borrar", (x, w) -> { Llm.delete(this, id); refreshLocal(); }).setNegativeButton("No", null).show(); return; }
        Llm.startDownload(this, id); h.post(localTick);
    }
    private void testLocal(Button b) {
        if (!Llm.ready(this)) { Toast.makeText(this, "Primero baja un modelo", Toast.LENGTH_SHORT).show(); return; }
        b.setEnabled(false); b.setText("Pensando…");
        new Thread(() -> {
            String out; long t0 = System.currentTimeMillis();
            try {
                List<Ai.Msg> m = new ArrayList<>(); m.add(new Ai.Msg("user", "qué onda kira, cómo andas hoy?"));
                String r = Llm.generate(this, Brain.systemLocal(this), m, "", 90, 0.95, null);
                out = Humano.polish(r, Humano.eff(p), false, 1) + "\n\n" + Llm.stats() + " · " + (System.currentTimeMillis() - t0) / 1000 + " s";
            } catch (Exception e) { out = "❌ " + e.getMessage(); }
            final String fo = out;
            runOnUiThread(() -> { b.setEnabled(true); b.setText("🧪 Probar modelo del cel"); if (isFinishing() || isDestroyed()) return; new AlertDialog.Builder(this).setTitle("Kira (sin internet)").setMessage(fo).setPositiveButton("Ok", null).show(); });
        }).start();
    }

    private void refreshVoice() {
        boolean inst = Voice.installed(this), neural = p.str("voice_engine", "neural").equals("neural");
        voiceState.setText(inst ? (neural ? "✅ Voz neural mexicana activa (sin internet, natural)" : "Voz neural instalada pero apagada (usando la del sistema)")
                : "Voz neural mexicana: no instalada (≈23 MB, una sola vez). Mientras, usa la voz del sistema.");
        dlBtn.setText(inst ? (neural ? "Usar la voz del sistema en su lugar" : "✅ Usar la voz neural") : "⬇ Bajar voz neural (≈23 MB)");
    }
    private void neuralButton() {
        if (Voice.installed(this)) { p.put("voice_engine", p.str("voice_engine", "neural").equals("neural") ? "system" : "neural"); refreshVoice(); return; }
        dlBtn.setEnabled(false); dlBar.setVisibility(android.view.View.VISIBLE); dlBar.setProgress(0);
        new Thread(() -> Voice.download(this, (pct, msg) -> runOnUiThread(() -> {
            voiceState.setText(msg); if (pct >= 0) dlBar.setProgress(pct);
            if (pct < 0 || pct == 100) { dlBtn.setEnabled(true); dlBar.setVisibility(android.view.View.GONE); if (pct == 100) { p.put("voice_engine", "neural"); refreshVoice(); voice.speak("listo, ya tengo mi voz nueva. ¿qué tal?", null); } else dlBtn.setText("Reintentar descarga"); }
        }))).start();
    }
    private void pickSystemVoice() {
        List<String[]> vs = voice.systemVoices();
        if (vs.isEmpty()) { Toast.makeText(this, "No encontré voces en español. Instala 'Speech Services by Google' o 'Samsung TTS'.", Toast.LENGTH_LONG).show(); return; }
        String[] l = new String[vs.size()]; for (int i = 0; i < l.length; i++) l[i] = vs.get(i)[0];
        new AlertDialog.Builder(this).setTitle("Voces en español (★ = mejor calidad)").setItems(l, (d, w) -> {
            voice.setSystemVoice(vs.get(w)[1]); p.put("voice_engine", "system"); refreshVoice(); voice.speak("así sueno con esta voz, güey", null);
        }).show();
    }
    private void slider(String label, String key, int min, int max) {
        TextView t = Ui.text(this, "", 14, Color.WHITE); body.addView(t, Ui.lpm(this, -1, -2, 8));
        SeekBar s = new SeekBar(this); s.setMax(max - min); s.setProgress(p.num(key, 100) - min);
        t.setText(label + ": " + p.num(key, 100) + "%");
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int v, boolean u) { t.setText(label + ": " + (v + min) + "%"); }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { p.put(key, sb.getProgress() + min); }
        });
        body.addView(s, Ui.lp(-1, -2));
    }
    private void editLimits() {
        JSONObject l = Brain.limits(this);
        LinearLayout c = Ui.col(this); int q = Ui.dp(this, 16); c.setPadding(q, q, q, 0);
        c.addView(Ui.text(this, "Kira lo aprende sola cuando dices \"no me gusta…\" o \"me encanta…\". Sepáralos con comas.", 13, Ui.MUTED));
        EditText no = new EditText(this); no.setHint("NO le gusta"); no.setText(Brain.join(l.optJSONArray("no")));
        EditText yes = new EditText(this); yes.setHint("Le encanta"); yes.setText(Brain.join(l.optJSONArray("likes")));
        c.addView(Ui.text(this, "🚫 No le gusta:", 14, Color.WHITE)); c.addView(no); c.addView(Ui.text(this, "💜 Le encanta:", 14, Color.WHITE)); c.addView(yes);
        new AlertDialog.Builder(this).setTitle("🚧 Gustos y límites").setView(c).setPositiveButton("Guardar", (d, w) -> {
            try { l.put("no", toArr(no.getText().toString())).put("likes", toArr(yes.getText().toString())); Brain.saveLimits(this, l); } catch (Exception ignored) { }
        }).setNegativeButton("Cancelar", null).show();
    }
    static org.json.JSONArray toArr(String s) { org.json.JSONArray a = new org.json.JSONArray(); for (String x : s.split(",")) if (!x.trim().isEmpty()) a.put(x.trim()); return a; }

    private void header(String title, String url) {
        LinearLayout r = Ui.row(this); TextView t = Ui.title(this, title); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        Button l = Ui.button(this, "Sacar llave ↗", 0xFF2E2440); l.setTextSize(13); l.setTextColor(Ui.LILAC); l.setMinHeight(Ui.dp(this, 38)); l.setMinimumHeight(Ui.dp(this, 38));
        l.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4));
        l.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))));
        LinearLayout.LayoutParams lp = Ui.lp(-2, Ui.dp(this, 40)); lp.topMargin = Ui.dp(this, 12); r.addView(l, lp); body.addView(r);
    }
    private EditText field(String hint) {
        EditText e = new EditText(this); e.setHint(hint); e.setHintTextColor(0xFF7C7585); e.setTextColor(Color.WHITE); e.setTextSize(15); e.setSingleLine();
        e.setBackground(Ui.round(0xFF221D29, Ui.dp(this, 10), Ui.dp(this, 1), 0xFF3A3145)); int q = Ui.dp(this, 12); e.setPadding(q, q, q, q);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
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
    private void sw(String label, String key, boolean def, boolean adultGate) {
        Switch s = new Switch(this); s.setText(label); s.setTextColor(Color.WHITE); s.setTextSize(16); s.setChecked(p.raw().getBoolean(key, def));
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
        for (EditText e : keyFields) { String v = Prefs.cleanKey(e.getText().toString()); if (!v.isEmpty()) ok &= p.setSecret((String) e.getTag(), v); e.setText(""); }
        p.put("server", server.getText().toString().trim());
        p.put("persona_extra", persona.getText().toString().trim());
        refreshHints();
        if (ok) { saveBtn.setText("Guardado ✓"); Toast.makeText(this, "Guardado ✓", Toast.LENGTH_SHORT).show(); h.postDelayed(() -> saveBtn.setText("💾 Guardar"), 2200); }
        else Toast.makeText(this, "⚠️ No se pudo guardar, intenta otra vez", Toast.LENGTH_LONG).show();
    }
    private void testKeys(Button b) {
        save(); b.setEnabled(false); b.setText("Probando…");
        new Thread(() -> {
            StringBuilder sb = new StringBuilder();
            for (String[] pv : Ai.OPENAI_PROVS) { List<String> ks = p.keys(pv[0]);
                for (int i = 0; i < ks.size(); i++) { String r = Ai.testKey(pv[0], ks.get(i)); sb.append(pv[1]).append(ks.size() > 1 ? " " + (i + 1) : "").append(": ").append(r == null ? "✅ sirve" : "❌ " + r).append('\n'); } }
            List<String> g = p.geminiKeys();
            for (int i = 0; i < g.size(); i++) { String r = Ai.testKey("gemini", g.get(i)); sb.append("Gemini ").append(i + 1).append(": ").append(r == null ? "✅ sirve" : "❌ " + r).append('\n'); }
            if (sb.length() == 0) sb.append("No hay llaves guardadas todavía (Kira usa Pollinations gratis mientras).");
            runOnUiThread(() -> { b.setEnabled(true); b.setText("🧪 Probar mis llaves"); new AlertDialog.Builder(this).setTitle("Resultado").setMessage(sb.toString().trim()).setPositiveButton("Ok", null).show(); });
        }).start();
    }
}
