package com.kiraai.app;

import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** v1.9.0: Paperclip — empresa de agentes con rol, presupuesto, meta y tablero Kanban persistente. */
public class PaperclipActivity extends Screen {
    static final String KEY = "paperclip_state";
    static final String[] COLS = {"Por hacer", "En proceso", "Listo"};
    static final String[] COL_ICONS = {"📋", "⚙️", "✅"};

    static final class Agent {
        String name, role;
        int budget, spent;
    }
    static final class Card {
        String id, agent, title, body;
        int col, cost;
    }

    private Prefs prefs;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private EditText goalEt;
    private TextView statusTv, budgetTv;
    private Button runBtn;
    private LinearLayout agentsBox, boardBox;
    private final List<Agent> agents = new ArrayList<>();
    private final List<Card> cards = new ArrayList<>();
    private volatile boolean running;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        setup("🏢 Paperclip");
        note("Define una meta, ajusta a tus 4 agentes y corre rondas reales con tus llaves de Groq/Gemini.");

        goalEt = field("Meta (ej. Lanzar la app en 30 días)");
        body.addView(goalEt, Ui.lpm(this, -1, -2, 8));

        LinearLayout btns = Ui.row(this);
        runBtn = Ui.button(this, "▶ Correr ronda", 0xFF8A2BE2);
        runBtn.setOnClickListener(v -> runRound());
        Button rst = Ui.button(this, "🔄 Reiniciar", 0xFF3A2438);
        rst.setOnClickListener(v -> confirmReset());
        btns.addView(runBtn, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-2, -2); rlp.leftMargin = Ui.dp(this, 8);
        btns.addView(rst, rlp);
        body.addView(btns, Ui.lpm(this, -1, -2, 10));

        statusTv = Ui.text(this, "", 13, 0xFFE0B9FF);
        statusTv.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 2));
        body.addView(statusTv);

        budgetTv = Ui.text(this, "", 13.5f, 0xFFC5B8D6);
        budgetTv.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 6));
        body.addView(budgetTv);

        body.addView(Ui.title(this, "👥 Equipo (toca para editar)"));
        agentsBox = Ui.col(this);
        body.addView(agentsBox, Ui.lpm(this, -1, -2, 4));

        body.addView(Ui.title(this, "📌 Tablero Kanban (toca una tarjeta)"));
        boardBox = Ui.col(this);
        body.addView(boardBox, Ui.lpm(this, -1, -2, 4));

        load();
        render();
    }

    @Override protected void onPause() { super.onPause(); save(); }
    @Override protected void onDestroy() { super.onDestroy(); exec.shutdownNow(); }

    private EditText field(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setHintTextColor(0xFF8D829E); e.setTextColor(Color.WHITE); e.setTextSize(15);
        e.setBackground(Ui.round(0xFF221D29, Ui.dp(this, 12), Ui.dp(this, 1), 0xFF3A3145));
        int q = Ui.dp(this, 12); e.setPadding(q, q, q, q);
        return e;
    }

    private void defaults() {
        agents.clear();
        String[][] def = {
            {"CEO", "Estrategia, prioridades y coordinación general", "40"},
            {"Dev", "Arquitectura, desarrollo técnico y entregas", "25"},
            {"Ventas", "Clientes, oferta, precios y cierre comercial", "15"},
            {"Diseño", "UX, marca, visuales y textos claros", "10"}
        };
        for (String[] d : def) {
            Agent a = new Agent(); a.name = d[0]; a.role = d[1]; a.budget = Integer.parseInt(d[2]); a.spent = 0;
            agents.add(a);
        }
    }

    private void load() {
        agents.clear(); cards.clear();
        try {
            String raw = prefs.str(KEY, "");
            if (raw.isEmpty()) { defaults(); goalEt.setText("Lanzar la app en 30 días"); return; }
            JSONObject o = new JSONObject(raw);
            goalEt.setText(o.optString("goal", "Lanzar la app en 30 días"));
            JSONArray aa = o.optJSONArray("agents");
            if (aa != null && aa.length() > 0) {
                for (int i = 0; i < aa.length(); i++) {
                    JSONObject j = aa.getJSONObject(i);
                    Agent a = new Agent();
                    a.name = j.optString("n", "Agente"); a.role = j.optString("r", "");
                    a.budget = j.optInt("b", 20); a.spent = j.optInt("s", 0);
                    agents.add(a);
                }
            } else defaults();
            JSONArray ca = o.optJSONArray("cards");
            if (ca != null) {
                for (int i = 0; i < ca.length(); i++) {
                    JSONObject j = ca.getJSONObject(i);
                    Card c = new Card();
                    c.id = j.optString("id", "c" + i); c.agent = j.optString("a", "CEO");
                    c.title = j.optString("t", "Tarea"); c.body = j.optString("b", "");
                    c.col = Math.max(0, Math.min(2, j.optInt("c", 0))); c.cost = j.optInt("k", 3);
                    cards.add(c);
                }
            }
        } catch (Exception e) { defaults(); }
    }

    private void save() {
        try {
            JSONObject o = new JSONObject();
            o.put("goal", goalEt.getText().toString().trim());
            JSONArray aa = new JSONArray();
            for (Agent a : agents) aa.put(new JSONObject().put("n", a.name).put("r", a.role).put("b", a.budget).put("s", a.spent));
            o.put("agents", aa);
            JSONArray ca = new JSONArray();
            for (Card c : cards) ca.put(new JSONObject().put("id", c.id).put("a", c.agent).put("t", c.title).put("b", c.body).put("c", c.col).put("k", c.cost));
            o.put("cards", ca);
            prefs.put(KEY, o.toString());
        } catch (Exception ignored) { }
    }

    private void confirmReset() {
        if (running) { toast("Espera a que termine la ronda actual"); return; }
        new AlertDialog.Builder(this).setTitle("Reiniciar Paperclip")
            .setMessage("¿Borrar todas las tarjetas y reiniciar el presupuesto gastado?")
            .setPositiveButton("Reiniciar", (d, w) -> {
                cards.clear();
                for (Agent a : agents) a.spent = 0;
                statusTv.setText("");
                save(); render();
            }).setNegativeButton("Cancelar", null).show();
    }

    private void editAgentDialog(final Agent a) {
        if (running) return;
        LinearLayout box = Ui.col(this); int p = Ui.dp(this, 16); box.setPadding(p, p, p, p);
        EditText en = field("Nombre"); en.setText(a.name);
        EditText er = field("Rol"); er.setText(a.role);
        EditText eb = field("Presupuesto ($)"); eb.setInputType(InputType.TYPE_CLASS_NUMBER); eb.setText(String.valueOf(a.budget));
        box.addView(en, Ui.lpm(this, -1, -2, 4));
        box.addView(er, Ui.lpm(this, -1, -2, 8));
        box.addView(eb, Ui.lpm(this, -1, -2, 8));
        new AlertDialog.Builder(this).setTitle("Editar agente").setView(box)
            .setPositiveButton("Guardar", (d, w) -> {
                String nm = en.getText().toString().trim(); if (!nm.isEmpty()) a.name = nm;
                a.role = er.getText().toString().trim();
                try { a.budget = Math.max(1, Integer.parseInt(eb.getText().toString().trim())); } catch (Exception ignored) { }
                save(); render();
            }).setNegativeButton("Cancelar", null).show();
    }

    private void cardDialog(final Card c) {
        String msg = "Agente: " + c.agent + " · Costo simulado: $" + c.cost + "\nColumna: " + COLS[c.col] + "\n\n" + c.body;
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(c.title).setMessage(msg);
        if (c.col < 2) b.setPositiveButton("Mover a " + COLS[c.col + 1], (d, w) -> { c.col++; save(); render(); });
        if (c.col > 0) b.setNeutralButton("Regresar a " + COLS[c.col - 1], (d, w) -> { c.col--; save(); render(); });
        b.setNegativeButton("🗑 Borrar", (d, w) -> { cards.remove(c); save(); render(); });
        b.show();
    }

    private void render() {
        int totB = 0, totS = 0;
        for (Agent a : agents) { totB += a.budget; totS += a.spent; }
        budgetTv.setText("💰 Presupuesto total: $" + totS + " gastado de $" + totB + " · Tarjetas: " + cards.size());

        agentsBox.removeAllViews();
        for (final Agent a : agents) {
            LinearLayout r = Ui.row(this); r.setGravity(Gravity.CENTER_VERTICAL);
            r.setBackground(Ui.round(0xFF1C1526, Ui.dp(this, 12), Ui.dp(this, 1), 0x33C9A6FF));
            int p = Ui.dp(this, 10); r.setPadding(p, p, p, p);
            LinearLayout left = Ui.col(this);
            TextView nt = Ui.text(this, a.name + "  ($" + a.spent + " / $" + a.budget + ")", 15, Color.WHITE);
            nt.setTypeface(Typeface.DEFAULT_BOLD);
            TextView rt = Ui.text(this, a.role, 12.5f, Ui.MUTED);
            left.addView(nt); left.addView(rt);
            r.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
            int rem = Math.max(0, a.budget - a.spent);
            TextView badge = Ui.text(this, rem == 0 ? "Sin $" : "Quedan $" + rem, 12, rem == 0 ? 0xFFFF8A80 : 0xFF86EFAC);
            badge.setPadding(Ui.dp(this, 8), 0, 0, 0);
            r.addView(badge);
            r.setOnClickListener(v -> editAgentDialog(a));
            agentsBox.addView(r, Ui.lpm(this, -1, -2, 6));
        }

        boardBox.removeAllViews();
        int[] colBg = {0xFF1F1A2E, 0xFF28203A, 0xFF192B24};
        for (int col = 0; col < 3; col++) {
            List<Card> list = new ArrayList<>();
            for (Card c : cards) if (c.col == col) list.add(c);
            TextView ch = Ui.text(this, COL_ICONS[col] + " " + COLS[col] + " (" + list.size() + ")", 15, 0xFFE0B9FF);
            ch.setTypeface(Typeface.DEFAULT_BOLD);
            ch.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
            boardBox.addView(ch);
            if (list.isEmpty()) boardBox.addView(Ui.text(this, "Sin tarjetas aquí.", 13, Ui.MUTED));
            for (final Card c : list) {
                LinearLayout cc = Ui.col(this);
                cc.setBackground(Ui.round(colBg[col], Ui.dp(this, 12), Ui.dp(this, 1), 0x33C9A6FF));
                int p = Ui.dp(this, 10); cc.setPadding(p, p, p, p);
                TextView ct = Ui.text(this, "[" + c.agent + "] " + c.title, 14.5f, Color.WHITE);
                ct.setTypeface(Typeface.DEFAULT_BOLD);
                String preview = c.body.length() > 110 ? c.body.substring(0, 110) + "…" : c.body;
                TextView cb = Ui.text(this, preview + "\n$" + c.cost + " · Toca para leer completo", 12.5f, 0xFFCFC5DA);
                cb.setPadding(0, Ui.dp(this, 3), 0, 0);
                cc.addView(ct); cc.addView(cb);
                cc.setOnClickListener(v -> cardDialog(c));
                boardBox.addView(cc, Ui.lpm(this, -1, -2, 6));
            }
        }
    }

    private void runRound() {
        if (running) return;
        final String goal = goalEt.getText().toString().trim();
        if (goal.isEmpty()) { toast("Escribe una meta primero"); return; }
        save();
        running = true;
        runBtn.setEnabled(false); runBtn.setText("⏳ Trabajando…");
        statusTv.setText("Arrancando ronda con tus agentes…");

        exec.execute(() -> {
            int doneCount = 0;
            String lastErr = null;
            for (int i = 0; i < agents.size(); i++) {
                final Agent a = agents.get(i);
                int rem = a.budget - a.spent;
                if (rem <= 0) continue;
                h.post(() -> statusTv.setText("🤖 Turno de " + a.name + " (presupuesto libre: $" + (a.budget - a.spent) + ")…"));

                StringBuilder boardSummary = new StringBuilder();
                if (cards.isEmpty()) boardSummary.append("(tablero vacío)");
                else for (Card c : cards) boardSummary.append("- [").append(COLS[c.col]).append("] (").append(c.agent).append(") ").append(c.title).append("\n");

                String sys = "Eres " + a.name + ", un agente dentro de una mini empresa. Tu rol es: " + a.role + ". "
                    + "Trabajas en español de México claro y directo, orientado a resultados concretos y reales. "
                    + "Responde ÚNICAMENTE con un objeto JSON válido, sin texto extra ni markdown, con esta forma:\n"
                    + "{\"titulo\":\"tarea corta concreta\",\"entregable\":\"plan, texto, lista o avance real y útil de 3 a 6 líneas\",\"columna\":1,\"costo\":4,\"avanzar_titulo\":\"\"}\n"
                    + "columna: 0=Por hacer, 1=En proceso, 2=Listo. costo: entero entre 2 y " + Math.min(8, rem) + ". "
                    + "Si ya hay una tarjeta tuya o relacionada en el tablero que quieres avanzar a la siguiente columna, pon su título en avanzar_titulo; si no, déjalo vacío.";
                List<Ai.Msg> msgs = new ArrayList<>();
                msgs.add(new Ai.Msg("user", "Meta de la empresa: " + goal + "\nTablero actual:\n" + boardSummary + "\nEntrega tu siguiente avance concreto ahora."));
                Ai.Opts o = new Ai.Opts(); o.smart = true; o.max = 500; o.temp = 0.6;
                try {
                    Ai.Result res = Ai.complete(PaperclipActivity.this, sys, msgs, o);
                    JSONObject j = parseJsonObj(res.text);
                    if (j != null) {
                        final String title = j.optString("titulo", "Avance de " + a.name).trim();
                        final String bodyTx = j.optString("entregable", res.text.trim()).trim();
                        final int col = Math.max(0, Math.min(2, j.optInt("columna", 1)));
                        final int cost = Math.max(1, Math.min(rem, j.optInt("costo", Math.min(4, rem))));
                        final String adv = j.optString("avanzar_titulo", "").trim();
                        h.post(() -> {
                            if (!adv.isEmpty()) {
                                String al = adv.toLowerCase();
                                for (Card c : cards) if (c.col < 2 && c.title.toLowerCase().contains(al)) { c.col++; break; }
                            }
                            Card nc = new Card();
                            nc.id = "c" + System.currentTimeMillis() + "_" + a.name;
                            nc.agent = a.name; nc.title = title; nc.body = bodyTx; nc.col = col; nc.cost = cost;
                            cards.add(nc);
                            a.spent += cost;
                            save(); render();
                        });
                        doneCount++;
                    }
                } catch (Exception e) { lastErr = e.getMessage(); }
            }
            final int dc = doneCount; final String fe = lastErr;
            h.post(() -> {
                running = false;
                runBtn.setEnabled(true); runBtn.setText("▶ Correr ronda");
                if (dc == 0) statusTv.setText("⚠️ Ningún agente pudo contestar" + (fe != null ? ": " + fe : ". Revisa tus llaves en Ajustes o si se acabó el presupuesto."));
                else statusTv.setText("✅ Ronda terminada: " + dc + " agente(s) entregaron trabajo.");
            });
        });
    }

    static JSONObject parseJsonObj(String raw) {
        if (raw == null) return null;
        int a = raw.indexOf('{'), b = raw.lastIndexOf('}');
        if (a < 0 || b <= a) return null;
        try { return new JSONObject(raw.substring(a, b + 1)); } catch (Exception e) { return null; }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
