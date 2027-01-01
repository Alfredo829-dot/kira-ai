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
    private Prefs p; private final List<EditText> keyFields = new ArrayList<>(); private EditText persona;
    private Button saveBtn; private final Handler h = new Handler();
    private EditText imgUrl, hfModel;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); p = new Prefs(this); setup("Ajustes");

        // ---------- llaves ----------
        for (String[] pv : Ai.OPENAI_PROVS) {
            int n = Integer.parseInt(pv[3]);
            header("🔑 " + pv[1] + (pv[0].equals("groq") ? " (va primero)" : " (opcional)"), pv[4]);
            if (pv[0].equals("groq")) note("Hasta 5 llaves. Se turnan; si una llega al límite descansa 60 s y sigue la otra. Todo se guarda cifrado solo en tu cel.");
            for (int i = 0; i < n; i++) keyFields.add(keyField("Llave " + pv[1] + (n > 1 ? " " + (i + 1) : ""), Prefs.keyName(pv[0], i)));
        }
        header("🔑 Gemini (respaldo, hasta 4)", "https://aistudio.google.com/app/apikey");
        for (int i = 0; i < 4; i++) keyFields.add(keyField("Llave Gemini " + (i + 1) + "  (AIza…)", Prefs.keyName("gemini", i)));
        note("Solo Groq y Gemini: se turnan tus llaves; si una llega al límite descansa y sigue la otra. Sin llaves, Kira contesta con el modelo sin internet si lo bajaste.");

        // ---------- voz (1.5.4) ----------
        header("🔊 Voz de Kira (Gemini)", "https://aistudio.google.com/app/apikey");
        note("Kira habla con una voz mexicana de Gemini. Pega aquí tu clave de Gemini (la misma de AI Studio sirve). Se guarda cifrada solo en tu cel.");
        EditText vozKey = keyField("Clave de Gemini (voz)  (AIza…)", Voz.KEY_NAME); keyFields.add(vozKey);
        vozKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        sw("🔊 Leer respuestas de Kira en voz alta", "voz_auto", false, false);
        Button vozTest = Ui.button(this, "▶️ Probar la voz", 0xFF3A3340); body.addView(vozTest, Ui.lpm(this, -1, -2, 6));
        vozTest.setOnClickListener(v -> { save(); Voz.speak(this, p, "Hola, soy Kira. Ya me escuchas, ¿qué onda?", null); });
        note("También hay un 🔊 en cada mensaje de Kira para escucharlo cuando quieras. El audio se guarda en el cel y repetirlo no gasta cuota. Ojo: el plan gratis de Google da unas 10 voces al día por modelo (Kira usa 2 modelos, ~20 al día); si se acaba, avisa y vuelve mañana. Si tu clave es de otro proyecto de Google, Kira crea su voz sola la primera vez.");

        // ---------- Kira ----------
        body.addView(Ui.title(this, "😈 Personalidad"));
        // 1.6
        Button editK = Ui.button(this, "🎭 Editar a " + Persona.name(this) + " (nombre, personalidad, mujer/hombre)", 0xFF2E2440); body.addView(editK, Ui.lpm(this, -1, -2, 8));
        editK.setOnClickListener(v -> startActivity(new Intent(this, EditKiraActivity.class)));
        // 1.7.2: fondo y foto de perfil
        Button bgB = Ui.button(this, "🎬 Cambiar fondo (video o foto)", 0xFF2E2440); body.addView(bgB, Ui.lpm(this, -1, -2, 8));
        bgB.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("🎬 Cambiar fondo").setItems(new String[]{"🎥 Video de mi galería (máx. 2 minutos)", "🖼️ Foto de mi galería"}, (d, w) -> pick(w == 0 ? "video/*" : "image/*", w == 0 ? RQ_BG_VIDEO : RQ_BG_PHOTO)).show());
        Button bgO = Ui.button(this, "↩ Fondo original", 0xFF2E2440); body.addView(bgO, Ui.lpm(this, -1, -2, 8));
        bgO.setOnClickListener(v -> { Look.resetBg(this); Toast.makeText(this, "Fondo original ✅", Toast.LENGTH_SHORT).show(); });
        Button avB = Ui.button(this, "🖼️ Cambiar foto de perfil", 0xFF2E2440); body.addView(avB, Ui.lpm(this, -1, -2, 8));
        avB.setOnClickListener(v -> pick("image/*", RQ_AVATAR));
        Button avO = Ui.button(this, "↩ Foto original", 0xFF2E2440); body.addView(avO, Ui.lpm(this, -1, -2, 8));
        avO.setOnClickListener(v -> { Look.resetAvatar(this); LookVision.setDesc(this, ""); LookVision.noteChange(this, "🖼️ Volví a mi foto original, otra vez me veo como siempre."); Toast.makeText(this, "Foto original ✅", Toast.LENGTH_SHORT).show(); });   // 1.7.3
        note("El fondo puede ser un video (se repite en loop) o una foto. La foto de perfil se recorta en cuadrado y sale en la barra de arriba.");
        Button recK = Ui.button(this, "🧠 Lo que recuerdo de ti", 0xFF2E2440); body.addView(recK, Ui.lpm(this, -1, -2, 8));
        recK.setOnClickListener(v -> startActivity(new Intent(this, RecallActivity.class)));
        sw("🔥 +18 (plática libre entre adultos)", "adult", false, true);
        note("Kira siempre es adulta de 23. Nada con menores, nada sin consentimiento, nada con personas reales. Si sale algo de menores, el +18 se apaga solo.");
        sw("🌶 Modo intenso (dentro del +18: más directa y toma la iniciativa)", "intense", false, false);
        note("En +18, de caliente para arriba, habla sucio y directo, nada cursi. Si una IA contesta cursi o se niega, se reintenta con otra. Si escribes «para», se corta lo sexual.");   // 1.6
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

        localSection();

        // ---------- fotos ----------
        body.addView(Ui.title(this, "📸 Fotos por chat"));
        note("Pídele \"mándame una foto tuya\" o \"hazme una imagen de…\". Motores: tu enlace, la app de Gemini, Hugging Face (capa gratuita) o SDXL. El chat sigue solo con Gemini y Groq; esto es solo pa' imágenes.");
        imgUrl = field("Enlace de imágenes (https://…)"); imgUrl.setText(p.str("img_url", ""));
        keyFields.add(keyField("Clave del enlace", "img_token"));
        header("🤗 Hugging Face (imágenes gratis)", "https://huggingface.co/settings/tokens");
        note("Crea tu token en huggingface.co → Settings → Access Tokens. OJO: un token solo de lectura (Read) ya NO alcanza para imágenes: crea uno fine-grained y marca el permiso «Make calls to Inference Providers». Debe empezar con hf_. Claves tipo AWS no sirven. Pégalo aquí: se guarda cifrado solo en tu cel, nunca en el código.");
        keyFields.add(keyField("Token de Hugging Face  (hf_…)", "hf_token"));
        hfModel = field("Modelo de imágenes (vacío = FLUX.1-schnell)"); hfModel.setText(p.str("hf_model", ""));
        note("Cómo genera Kira (2.6.1): FLUX.1-schnell vía el proveedor fal-ai de Hugging Face; si falla, cae a SD3-medium (hf-inference) y luego a SDXL. Todo con tu mismo token hf_ y tus créditos/cuota gratis de Inference Providers. Si dejas un modelo propio arriba, se prueba primero por hf-inference. Si algo falla, Kira te dice el motivo exacto en el chat.");
        Button hfTest = Ui.button(this, "🧪 Probar imágenes HF", 0xFF3A3340); body.addView(hfTest, Ui.lpm(this, -1, -2, 8));
        hfTest.setOnClickListener(v -> { save(); hfTest.setEnabled(false); hfTest.setText("Generando imagen de prueba…");
            new Thread(() -> { String r = Img.testHf(this);
                runOnUiThread(() -> { hfTest.setEnabled(true); hfTest.setText("🧪 Probar imágenes HF");
                    new AlertDialog.Builder(this).setTitle("🤗 Hugging Face").setMessage(r).setPositiveButton("Ok", null).show(); }); }).start(); });
        if (!Cfg.DEMO) {
            note("Motor de fotos:");
            final String[][] engines = {{"link", "Mi enlace de imágenes"}, {"gemini", "Gemini (mi app)"}, {"hf", "Hugging Face (gratis)"}, {"sdxl", "SDXL (Stable Diffusion XL)"}};
            final Button[] btns = new Button[engines.length];
            final Runnable[] paint = new Runnable[1];
            paint[0] = () -> { String cur = p.str("photo_engine", "link");
                for (int i = 0; i < engines.length; i++) { boolean on = engines[i][0].equals(cur);
                    btns[i].setText((on ? "◉  " : "○  ") + engines[i][1]);
                    btns[i].setBackground(Ui.round(on ? 0xFF6A2BB0 : 0xFF2A2530, Ui.dp(this, 14))); } };
            for (int i = 0; i < engines.length; i++) { final String id = engines[i][0];
                btns[i] = Ui.button(this, "", 0xFF3A3340);
                btns[i].setOnClickListener(v -> { p.put("photo_engine", id); paint[0].run(); });
                body.addView(btns[i], Ui.lpm(this, -1, -2, 6)); }
            paint[0].run();
            note("Con \"Gemini (mi app)\": le pides la foto a Kira, el prompt se copia, se abre tu app de Gemini, generas la foto y la compartes → \"Kira AI\".");
            note("SDXL local, derecho: Stable Diffusion XL pesa ~7 GB y pide mucha RAM/GPU; en un cel como el Galaxy A17 no corre local de forma usable. La opción SDXL de arriba corre el MISMO modelo SDXL vía Hugging Face gratis con tu token (y si ese modelo no responde, cae a FLUX y luego a tu enlace). Si algún día tienes una compu con GPU, tu enlace de imágenes puede apuntar a tu SDXL local y Kira lo usa directo.");
        }

        body.addView(Ui.title(this, "🌌 Cielo 2.2"));
        note("Chat con Kira estilo WhatsApp: humores, memoria, fotos, voz, exportar/importar, Empresa IA y Sala IA, demo de 30 min y modelo sin internet. Tus llaves y tu chat viven solo en tu cel.");
        Button vozCache = Ui.button(this, "🧹 Borrar audios de voz guardados", 0xFF3A3340); body.addView(vozCache, Ui.lpm(this, -1, -2, 8));
        vozCache.setOnClickListener(v -> { Voz.stop(); Voz.clearCache(this); Toast.makeText(this, "Audios de voz borrados ✅", Toast.LENGTH_SHORT).show(); });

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
    // Si sale con ← o atrás sin picar Guardar, igual se guarda (como WhatsApp).
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(localTick); p.put("persona_extra", persona.getText().toString().trim());
        if (imgUrl != null) { p.put("img_url", imgUrl.getText().toString().trim()); if (hfModel != null) p.put("hf_model", hfModel.getText().toString().trim().isEmpty() ? Img.HF_FLUX : hfModel.getText().toString().trim()); for (EditText e : keyFields) { String v = Prefs.cleanKey(e.getText().toString()); if (!v.isEmpty()) p.setSecret((String) e.getTag(), v); } } }
    @Override protected void onDestroy() { h.removeCallbacks(localTick); super.onDestroy(); }
    @Override protected void onResume() { super.onResume(); h.removeCallbacks(localTick); if (localState != null) h.post(localTick); testSnap(); }
    /** Solo build de prueba: captura por software (la pantalla del emulador sale negra). t_snap=nombre, t_scroll=y en dp. */
    private void testSnap() {
        if (!Cfg.TEST) return; final String sn = getIntent().getStringExtra("t_snap"); if (sn == null) return;
        final int sy = getIntent().getIntExtra("t_scroll", 0);
        h.postDelayed(() -> { try {
            android.widget.ScrollView sv = (android.widget.ScrollView) body.getParent(); sv.scrollTo(0, Ui.dp(this, sy));
            h.postDelayed(() -> { try { android.view.View v = getWindow().getDecorView();
                android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(v.getWidth(), v.getHeight(), android.graphics.Bitmap.Config.ARGB_8888); v.draw(new android.graphics.Canvas(b));
                java.io.File o = new java.io.File(getExternalFilesDir(null), sn + ".png"); try (java.io.FileOutputStream fo = new java.io.FileOutputStream(o)) { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fo); }
                android.util.Log.i("KiraTest", "snap " + o); } catch (Exception e) { android.util.Log.w("KiraTest", "snap " + e); } }, 600);
        } catch (Exception e) { android.util.Log.w("KiraTest", "snap " + e); } }, 800);
    }

    // ---------- Kira sin internet (modelo en el cel) ----------
    private TextView localState; private ProgressBar localBar; private final List<Button> localBtns = new ArrayList<>(); private final List<Button> localPick = new ArrayList<>();
    private final Runnable localTick = new Runnable() { @Override public void run() { refreshLocal(); Llm.Dl d = Llm.dl(); if ("run".equals(d.state)) h.postDelayed(this, 700); } };
    private void localSection() {
        body.addView(Ui.title(this, "📴 Kira sin internet"));
        note("Un modelo de lenguaje que corre DENTRO de tu cel (llama.cpp + Qwen2.5 sin censura, solo adultos). Se baja una vez (usa WiFi) y no viene en el APK. Con internet Kira usa tus llaves de Groq/Gemini; sin internet o si todo falla, contesta con este modelo, ya sin mandar nada fuera.");
        localState = Ui.text(this, "", 14, Ui.LILAC); body.addView(localState);
        localBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); localBar.setMax(1000); localBar.setVisibility(android.view.View.GONE); body.addView(localBar, Ui.lp(-1, -2));
        for (final String[] m : Llm.MODELS) {
            if (Cfg.DEMO && !m[0].equals("q15")) continue;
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
        p.put("img_url", imgUrl.getText().toString().trim()); if (hfModel != null) p.put("hf_model", hfModel.getText().toString().trim().isEmpty() ? Img.HF_FLUX : hfModel.getText().toString().trim());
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
            if (sb.length() == 0) sb.append("No hay llaves guardadas todavía. Pega una de Groq o Gemini.");
            runOnUiThread(() -> { b.setEnabled(true); b.setText("🧪 Probar mis llaves"); new AlertDialog.Builder(this).setTitle("Resultado").setMessage(sb.toString().trim()).setPositiveButton("Ok", null).show(); });
        }).start();
    }

    // ================= 1.7.2: fondo y foto de perfil =================
    static final int RQ_BG_VIDEO = 721, RQ_BG_PHOTO = 722, RQ_AVATAR = 723;
    private void pick(String type, int rq) {
        try { Intent in = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type); startActivityForResult(in, rq); }
        catch (Exception e) { Toast.makeText(this, "Este cel no deja abrir la galería", Toast.LENGTH_SHORT).show(); }
    }
    @Override protected void onActivityResult(int rq, int rc, Intent data) {
        super.onActivityResult(rq, rc, data);
        if (rc != RESULT_OK || data == null || data.getData() == null) return;
        final Uri u = data.getData();
        if (rq == RQ_BG_VIDEO) {
            Toast.makeText(this, "Copiando video…", Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                java.io.File tmp = new java.io.File(getCacheDir(), "bgpick.mp4"); String msg;
                if (!Look.copy(this, u, tmp)) msg = "No se pudo leer ese video";
                else {
                    long d = Look.duration(tmp);
                    if (d < 0) { tmp.delete(); msg = "Ese archivo no es un video que se pueda usar"; }
                    else if (d > Look.MAX_MS) { tmp.delete(); msg = "El video dura más de 2 minutos. Escoge uno más corto."; }
                    else { Look.bgPhoto(this).delete(); Look.bgVideo(this).delete(); msg = tmp.renameTo(Look.bgVideo(this)) ? "Fondo cambiado ✅" : "No se pudo guardar el video"; }
                }
                final String m = msg; runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show());
            }).start();
        } else if (rq == RQ_BG_PHOTO) {
            new Thread(() -> { boolean ok = Look.saveBgPhoto(this, u); runOnUiThread(() -> Toast.makeText(this, ok ? "Fondo cambiado ✅" : "No se pudo usar esa foto", Toast.LENGTH_LONG).show()); }).start();
        } else if (rq == RQ_AVATAR) {
            new Thread(() -> {
                boolean ok = Look.saveAvatar(this, u);
                if (!ok) { runOnUiThread(() -> Toast.makeText(this, "No se pudo usar esa imagen", Toast.LENGTH_LONG).show()); return; }
                LookVision.setDesc(this, "");   // 1.7.3: la descripción vieja ya no aplica
                runOnUiThread(() -> Toast.makeText(this, "Analizando tu nueva foto…", Toast.LENGTH_LONG).show());
                String r = LookVision.analyze(this);
                final String msg;
                if (LookVision.MINOR.equals(r)) { Look.resetAvatar(this); msg = "Esa foto parece de una persona menor de edad, así que no la uso. Se queda la foto anterior."; }
                else if (r == null) msg = "Foto de perfil cambiada ✅, pero no pude analizarla. Motivo: " + LookVision.lastError() + ". Puedes escribir su apariencia en 🎭 Editar a Kira → Mi apariencia.";
                else { LookVision.setDesc(this, r); LookVision.cleanMemory(this); LookVision.noteChange(this, "🖼️ Cambié mi foto, ahora me veo así: " + r); msg = "Listo, ahora me veo así: " + r; }
                runOnUiThread(() -> new AlertDialog.Builder(this).setTitle("🖼️ Foto de perfil").setMessage(msg).setPositiveButton("OK", null).show());
            }).start();
        }
    }
}
