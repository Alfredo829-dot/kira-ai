package com.kiraai.app;

import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** v1.9.0: MiroFish — simulador "¿Y si...?" de 25 ciudadanos con slider de variable, grilla de colores y reacciones reales. */
public class MiroFishActivity extends Screen {
    static final String KEY = "mirofish_last";
    static final int GREEN = 0xFF22C55E, AMBER = 0xFFF59E0B, RED = 0xFFEF4444;

    static final class Citizen {
        String name, role, mood, quote;
    }

    private Prefs prefs;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private EditText eventEt;
    private SeekBar slider;
    private TextView varTv, statusTv, statsTv, selectedTv;
    private Button runBtn;
    private LinearLayout barRow, gridBox, listBox;
    private final List<Citizen> citizens = new ArrayList<>();
    private int selectedIdx = -1;
    private int varVal = 5;
    private volatile boolean running;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        setup("🐟 MiroFish");
        note("Simula cómo reaccionarían 25 personas distintas a una noticia o cambio según el porcentaje que ajustes.");

        eventEt = new EditText(this);
        eventEt.setHint("Noticia o escenario (ej. Sube el precio del pan)");
        eventEt.setHintTextColor(0xFF8D829E); eventEt.setTextColor(Color.WHITE); eventEt.setTextSize(15);
        eventEt.setBackground(Ui.round(0xFF221D29, Ui.dp(this, 12), Ui.dp(this, 1), 0xFF3A3145));
        int q = Ui.dp(this, 12); eventEt.setPadding(q, q, q, q);
        body.addView(eventEt, Ui.lpm(this, -1, -2, 8));

        varTv = Ui.text(this, "Variable: +5%", 15, 0xFFE0B9FF);
        varTv.setTypeface(Typeface.DEFAULT_BOLD);
        varTv.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 4));
        body.addView(varTv);

        slider = new SeekBar(this);
        slider.setMax(150);
        slider.setProgress(55);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                varVal = progress - 50;
                varTv.setText("Variable: " + fmtVar(varVal));
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        body.addView(slider, Ui.lpm(this, -1, -2, 2));

        LinearLayout presets = Ui.row(this);
        for (final int pv : new int[]{-25, 5, 25, 50, 100}) {
            Button pb = Ui.button(this, fmtVar(pv), 0xFF2A2234);
            pb.setTextSize(12.5f); pb.setMinHeight(Ui.dp(this, 36));
            pb.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
            pb.setOnClickListener(v -> slider.setProgress(pv + 50));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1); lp.rightMargin = Ui.dp(this, 4);
            presets.addView(pb, lp);
        }
        body.addView(presets, Ui.lpm(this, -1, -2, 6));

        runBtn = Ui.button(this, "🐟 Simular 25 ciudadanos", 0xFF8A2BE2);
        runBtn.setOnClickListener(v -> runSim());
        body.addView(runBtn, Ui.lpm(this, -1, -2, 12));

        statusTv = Ui.text(this, "", 13, 0xFFE0B9FF);
        statusTv.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 4));
        body.addView(statusTv);

        statsTv = Ui.text(this, "", 14.5f, Color.WHITE);
        statsTv.setTypeface(Typeface.DEFAULT_BOLD);
        body.addView(statsTv, Ui.lpm(this, -1, -2, 4));

        barRow = Ui.row(this);
        body.addView(barRow, Ui.lpm(this, -1, Ui.dp(this, 12), 6));

        gridBox = Ui.col(this);
        gridBox.setBackground(Ui.round(0xFF181222, Ui.dp(this, 16), Ui.dp(this, 1), 0x33C9A6FF));
        int gp = Ui.dp(this, 12); gridBox.setPadding(gp, gp, gp, gp);
        body.addView(gridBox, Ui.lpm(this, -1, -2, 10));

        selectedTv = Ui.text(this, "Toca cualquier punto de la grilla para leer su reacción.", 14, 0xFFEDE6F5);
        selectedTv.setBackground(Ui.round(0xFF221A30, Ui.dp(this, 12), Ui.dp(this, 1), 0x44C9A6FF));
        int sp = Ui.dp(this, 12); selectedTv.setPadding(sp, sp, sp, sp);
        body.addView(selectedTv, Ui.lpm(this, -1, -2, 10));

        body.addView(Ui.title(this, "💬 Reacciones de muestra"));
        listBox = Ui.col(this);
        body.addView(listBox, Ui.lpm(this, -1, -2, 4));

        loadLast();
        render();
    }

    @Override protected void onDestroy() { super.onDestroy(); exec.shutdownNow(); }

    static String fmtVar(int v) { return (v > 0 ? "+" : "") + v + "%"; }

    static int moodColor(String m) {
        if ("tranquilo".equals(m)) return GREEN;
        if ("molesto".equals(m)) return RED;
        return AMBER;
    }

    static String moodEmoji(String m) {
        if ("tranquilo".equals(m)) return "🟢 Tranquilo";
        if ("molesto".equals(m)) return "🔴 Molesto";
        return "🟡 Neutral";
    }

    private void loadLast() {
        citizens.clear();
        try {
            String raw = prefs.str(KEY, "");
            if (raw.isEmpty()) { eventEt.setText("Sube el precio del pan"); return; }
            JSONObject o = new JSONObject(raw);
            eventEt.setText(o.optString("ev", "Sube el precio del pan"));
            varVal = o.optInt("var", 5);
            slider.setProgress(Math.max(0, Math.min(150, varVal + 50)));
            JSONArray a = o.optJSONArray("c");
            if (a != null) {
                for (int i = 0; i < a.length(); i++) {
                    JSONObject j = a.getJSONObject(i);
                    Citizen c = new Citizen();
                    c.name = j.optString("n", "Persona " + (i + 1));
                    c.role = j.optString("r", "Ciudadano");
                    c.mood = normMood(j.optString("m", "neutral"));
                    c.quote = j.optString("q", "");
                    citizens.add(c);
                }
            }
        } catch (Exception ignored) { }
    }

    private void saveLast(String ev) {
        try {
            JSONArray a = new JSONArray();
            for (Citizen c : citizens) a.put(new JSONObject().put("n", c.name).put("r", c.role).put("m", c.mood).put("q", c.quote));
            prefs.put(KEY, new JSONObject().put("ev", ev).put("var", varVal).put("c", a).toString());
        } catch (Exception ignored) { }
    }

    static String normMood(String m) {
        String l = m == null ? "" : m.toLowerCase();
        if (l.contains("tranquil") || l.contains("positiv") || l.contains("feliz") || l.contains("bien") || l.contains("calm")) return "tranquilo";
        if (l.contains("molest") || l.contains("enoj") || l.contains("negativ") || l.contains("preocup") || l.contains("indign")) return "molesto";
        return "neutral";
    }

    private void render() {
        gridBox.removeAllViews();
        barRow.removeAllViews();
        listBox.removeAllViews();

        if (citizens.isEmpty()) {
            statsTv.setText("Aún no has corrido una simulación.");
            gridBox.addView(Ui.text(this, "Ajusta la noticia y el porcentaje, y toca Simular.", 13.5f, Ui.MUTED));
            return;
        }

        int g = 0, y = 0, r = 0;
        for (Citizen c : citizens) {
            if ("tranquilo".equals(c.mood)) g++;
            else if ("molesto".equals(c.mood)) r++;
            else y++;
        }
        int tot = citizens.size();
        int pg = Math.round(g * 100f / tot), py = Math.round(y * 100f / tot), pr = Math.max(0, 100 - pg - py);
        statsTv.setText("🟢 " + pg + "% tranquilos  ·  🟡 " + py + "% neutrales  ·  🔴 " + pr + "% molestos");

        if (g > 0) addBarSeg(GREEN, g);
        if (y > 0) addBarSeg(AMBER, y);
        if (r > 0) addBarSeg(RED, r);

        int cols = 5;
        int dotSize = Ui.dp(this, 34);
        int rows = (tot + cols - 1) / cols;
        for (int row = 0; row < rows; row++) {
            LinearLayout rr = Ui.row(this);
            rr.setGravity(Gravity.CENTER);
            for (int col = 0; col < cols; col++) {
                final int idx = row * cols + col;
                if (idx >= tot) break;
                Citizen c = citizens.get(idx);
                TextView dot = Ui.text(this, String.valueOf(idx + 1), 12, Color.WHITE);
                dot.setGravity(Gravity.CENTER);
                dot.setTypeface(Typeface.DEFAULT_BOLD);
                boolean sel = idx == selectedIdx;
                dot.setBackground(Ui.round(moodColor(c.mood), dotSize / 2f, sel ? Ui.dp(this, 3) : 0, Color.WHITE));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dotSize, dotSize);
                int mg = Ui.dp(this, 6); lp.setMargins(mg, mg, mg, mg);
                dot.setOnClickListener(v -> { selectedIdx = idx; showSelected(); render(); });
                rr.addView(dot, lp);
            }
            gridBox.addView(rr);
        }

        if (selectedIdx >= 0 && selectedIdx < tot) showSelected();
        else selectedTv.setText("Toca cualquier punto de la grilla para leer su reacción.");

        int shown = 0;
        for (int i = 0; i < tot && shown < 8; i++) {
            final int idx = i;
            Citizen c = citizens.get(i);
            LinearLayout card = Ui.col(this);
            card.setBackground(Ui.round(0xFF1C1526, Ui.dp(this, 12), Ui.dp(this, 1), 0x33C9A6FF));
            int p = Ui.dp(this, 10); card.setPadding(p, p, p, p);
            TextView hd = Ui.text(this, c.name + " (" + c.role + ") · " + moodEmoji(c.mood), 13.5f, Color.WHITE);
            hd.setTypeface(Typeface.DEFAULT_BOLD);
            TextView qt = Ui.text(this, "\"" + c.quote + "\"", 13.5f, 0xFFD9D0E3);
            qt.setPadding(0, Ui.dp(this, 3), 0, 0);
            card.addView(hd); card.addView(qt);
            card.setOnClickListener(v -> { selectedIdx = idx; showSelected(); render(); });
            listBox.addView(card, Ui.lpm(this, -1, -2, 6));
            shown++;
        }
    }

    private void addBarSeg(int color, int weight) {
        View v = new View(this);
        v.setBackgroundColor(color);
        barRow.addView(v, new LinearLayout.LayoutParams(0, -1, weight));
    }

    private void showSelected() {
        if (selectedIdx < 0 || selectedIdx >= citizens.size()) return;
        Citizen c = citizens.get(selectedIdx);
        selectedTv.setText("#" + (selectedIdx + 1) + " " + c.name + " — " + c.role + "\n" + moodEmoji(c.mood) + "\n\"" + c.quote + "\"");
    }

    private void runSim() {
        if (running) return;
        final String ev = eventEt.getText().toString().trim();
        if (ev.isEmpty()) { Toast.makeText(this, "Escribe una noticia o escenario", Toast.LENGTH_SHORT).show(); return; }
        final String vs = fmtVar(varVal);
        running = true;
        runBtn.setEnabled(false); runBtn.setText("⏳ Simulando…");
        statusTv.setText("Simulando 25 ciudadanos para: \"" + ev + "\" (" + vs + ")…");

        exec.execute(() -> {
            String sys = "Eres un simulador social de México. Genera exactamente 25 ciudadanos mexicanos diversos (amas de casa, estudiantes, repartidores, comerciantes, jubilados, oficinistas, dueños de tiendita, maestros, etc.) reaccionando al escenario y al porcentaje dado. "
                + "El sentimiento DEBE reflejar de forma realista el valor de la variable (por ejemplo, si el precio baja mucho habrá más tranquilos; si sube mucho habrá más molestos). "
                + "Responde ÚNICAMENTE con un arreglo JSON válido de 25 objetos, sin texto extra ni markdown:\n"
                + "[{\"n\":\"Nombre\",\"r\":\"ocupación\",\"m\":\"tranquilo|neutral|molesto\",\"q\":\"reacción corta natural en español de México (máx 18 palabras)\"}]";
            List<Ai.Msg> msgs = new ArrayList<>();
            msgs.add(new Ai.Msg("user", "Escenario: " + ev + "\nVariable / cambio: " + vs + "\nDevuelve el arreglo JSON con los 25 ciudadanos."));
            Ai.Opts o = new Ai.Opts(); o.smart = true; o.max = 1800; o.temp = 0.8;
            try {
                Ai.Result res = Ai.complete(MiroFishActivity.this, sys, msgs, o);
                JSONArray arr = parseJsonArr(res.text);
                if (arr == null || arr.length() == 0) throw new Exception("No se pudo leer la simulación");
                final List<Citizen> next = new ArrayList<>();
                for (int i = 0; i < arr.length() && next.size() < 25; i++) {
                    JSONObject j = arr.getJSONObject(i);
                    Citizen c = new Citizen();
                    c.name = j.optString("n", j.optString("name", "Persona " + (i + 1)));
                    c.role = j.optString("r", j.optString("role", "Ciudadano"));
                    c.mood = normMood(j.optString("m", j.optString("mood", "neutral")));
                    c.quote = j.optString("q", j.optString("quote", "A ver qué pasa."));
                    next.add(c);
                }
                h.post(() -> {
                    running = false;
                    runBtn.setEnabled(true); runBtn.setText("🐟 Simular 25 ciudadanos");
                    citizens.clear(); citizens.addAll(next);
                    selectedIdx = 0;
                    saveLast(ev);
                    statusTv.setText("✅ Listo (" + next.size() + " ciudadanos simulados · " + vs + ")");
                    render();
                });
            } catch (Exception e) {
                final String fe = e.getMessage();
                h.post(() -> {
                    running = false;
                    runBtn.setEnabled(true); runBtn.setText("🐟 Simular 25 ciudadanos");
                    statusTv.setText("⚠️ No se pudo simular" + (fe != null ? ": " + fe : ". Revisa tus llaves en Ajustes."));
                });
            }
        });
    }

    static JSONArray parseJsonArr(String raw) {
        if (raw == null) return null;
        int a = raw.indexOf('['), b = raw.lastIndexOf(']');
        if (a < 0 || b <= a) return null;
        try { return new JSONArray(raw.substring(a, b + 1)); } catch (Exception e) { return null; }
    }
}
