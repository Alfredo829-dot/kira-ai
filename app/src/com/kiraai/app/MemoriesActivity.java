package com.kiraai.app;

import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Recuerdos (los que pides), lo que Kira aprendió sola, y tus notas/recordatorios. */
public class MemoriesActivity extends Screen {
    private LinearLayout listBox; private String tab = "recuerdos"; private TextView[] tabs;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); setup("💜 Recuerdos y notas");
        if (getIntent().getStringExtra("tab") != null) tab = getIntent().getStringExtra("tab");
        LinearLayout tr = Ui.row(this); String[][] T = {{"recuerdos", "💜 Recuerdos"}, {"aprendido", "🧠 Aprendido"}, {"notas", "📝 Notas"}};
        tabs = new TextView[T.length];
        for (int i = 0; i < T.length; i++) { final String id = T[i][0]; TextView t = Ui.text(this, T[i][1], 14, Color.WHITE); t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10)); t.setTag(id); t.setOnClickListener(v -> { tab = id; render(); MainActivity.pop(v); }); tabs[i] = t;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1); lp.rightMargin = Ui.dp(this, 4); tr.addView(t, lp); }
        body.addView(tr, Ui.lpm(this, -1, -2, 10));
        listBox = Ui.col(this); body.addView(listBox);
        render();
    }
    private EditText input(String hint) {
        EditText e = new EditText(this); e.setHint(hint); e.setHintTextColor(0xFF7C7585); e.setTextColor(Color.WHITE);
        e.setBackground(Ui.round(0xFF221D29, Ui.dp(this, 10), Ui.dp(this, 1), 0xFF3A3145)); int q = Ui.dp(this, 12); e.setPadding(q, q, q, q); return e;
    }
    private void row(String text, String sub, Runnable del) {
        LinearLayout r = Ui.row(this); r.setBackground(Ui.round(0xFF1E1825, Ui.dp(this, 12))); int q = Ui.dp(this, 12); r.setPadding(q, q, Ui.dp(this, 4), q);
        LinearLayout c = Ui.col(this); c.addView(Ui.text(this, text, 15, Color.WHITE)); if (sub != null) c.addView(Ui.text(this, sub, 11, Ui.MUTED));
        r.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
        TextView x = Ui.text(this, "🗑", 20, Color.WHITE); x.setGravity(Gravity.CENTER); x.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        x.setOnClickListener(v -> { r.animate().alpha(0f).translationX(r.getWidth()).setDuration(220).withEndAction(() -> { del.run(); render(); }).start(); });
        r.addView(x); listBox.addView(r, Ui.lpm(this, -1, -2, 8));
    }
    private void render() {
        for (TextView t : tabs) t.setBackground(Ui.round(t.getTag().equals(tab) ? 0xFF6A1FA8 : 0xFF2A2234, Ui.dp(this, 12)));
        listBox.removeAllViews();
        SimpleDateFormat f = new SimpleDateFormat("d MMM yyyy HH:mm", new Locale("es", "MX"));
        if (tab.equals("recuerdos")) {
            listBox.addView(Ui.text(this, "Lo que tú le pides recordar. En el chat: \"Kira, recuerda: …\".", 14, Ui.MUTED));
            EditText e = input("Nuevo recuerdo (ej. mi color favorito es el morado)"); listBox.addView(e, Ui.lpm(this, -1, -2, 10));
            Button add = Ui.button(this, "Guardar recuerdo", 0xFF8A2BE2); listBox.addView(add, Ui.lpm(this, -1, -2, 8));
            add.setOnClickListener(v -> { String t = e.getText().toString().trim(); if (t.length() < 2) return; Memories.add(this, t); render(); });
            List<Memories.Mem> l = Memories.list(this);
            if (l.isEmpty()) listBox.addView(Ui.text(this, "\nTodavía no hay recuerdos.", 15, Ui.MUTED));
            for (Memories.Mem m : l) row(m.content, f.format(new Date(m.t)), () -> Memories.delete(this, m.id));
            if (!l.isEmpty()) { Button clear = Ui.button(this, "🗑 Borrar todos", 0xFF4A2030); listBox.addView(clear, Ui.lpm(this, -1, -2, 18));
                clear.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage("¿Borrar todos los recuerdos?").setPositiveButton("Borrar", (d, w) -> { Memories.clear(this); render(); }).setNegativeButton("No", null).show()); }
        } else if (tab.equals("aprendido")) {
            listBox.addView(Ui.text(this, "Cosas que Kira pescó sola de la plática (\"me encantó…\", \"la próxima…\"). Máx 30. Bórralas si quieres.", 14, Ui.MUTED));
            List<String> l = Brain.autoMemories(this);
            if (l.isEmpty()) listBox.addView(Ui.text(this, "\nTodavía nada.", 15, Ui.MUTED));
            for (int i = l.size() - 1; i >= 0; i--) { final int idx = i; row(l.get(i), null, () -> Brain.deleteAutoMemory(this, idx)); }
        } else {
            listBox.addView(Ui.text(this, "Tus notas. En el chat: \"Kira, anota: …\". Recordatorios: botón ⏰ o pídeselo a Kira.", 14, Ui.MUTED));
            EditText e = input("Nueva nota"); listBox.addView(e, Ui.lpm(this, -1, -2, 10));
            Button add = Ui.button(this, "Guardar nota", 0xFF8A2BE2); listBox.addView(add, Ui.lpm(this, -1, -2, 8));
            add.setOnClickListener(v -> { String t = e.getText().toString().trim(); if (t.length() < 1) return; Notes.add(this, t, 0); render(); });
            List<Notes.Note> l = Notes.list(this);
            if (l.isEmpty()) listBox.addView(Ui.text(this, "\nSin notas todavía.", 15, Ui.MUTED));
            for (int i = l.size() - 1; i >= 0; i--) { Notes.Note n = l.get(i);
                String sub = n.remindAt > 0 ? (n.remindAt > System.currentTimeMillis() ? "⏰ suena " : "⏰ sonó ") + Notes.fmt(n.remindAt) : f.format(new Date(n.t));
                row(n.text, sub, () -> Notes.delete(this, n.t)); }
        }
    }
}
