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
import java.util.Locale;

public class MemoriesActivity extends Screen {
    private LinearLayout listBox;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); setup("💜 Recuerdos de Kira");
        note("Kira solo recuerda lo que tú le pides. En el chat escribe: \"Kira, recuerda: …\". Todo se queda en tu cel.");
        EditText e = new EditText(this); e.setHint("Nuevo recuerdo (ej. mi color favorito es el morado)"); e.setHintTextColor(0xFF7C7585); e.setTextColor(Color.WHITE);
        e.setBackground(Ui.round(0xFF221D29, Ui.dp(this, 10), Ui.dp(this, 1), 0xFF3A3145)); int q = Ui.dp(this, 12); e.setPadding(q, q, q, q);
        body.addView(e, Ui.lpm(this, -1, -2, 10));
        Button add = Ui.button(this, "Guardar recuerdo", 0xFF8A2BE2); body.addView(add, Ui.lpm(this, -1, -2, 8));
        add.setOnClickListener(v -> { String t = e.getText().toString().trim(); if (t.length() < 2) return; Memories.add(this, t); e.setText(""); render(); });
        listBox = Ui.col(this); body.addView(listBox);
        Button clear = Ui.button(this, "🗑 Borrar todos", 0xFF4A2030); body.addView(clear, Ui.lpm(this, -1, -2, 18));
        clear.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage("¿Borrar todos los recuerdos?").setPositiveButton("Borrar", (d, w) -> { Memories.clear(this); render(); }).setNegativeButton("No", null).show());
        render();
    }
    private void render() {
        listBox.removeAllViews();
        java.util.List<Memories.Mem> l = Memories.list(this);
        if (l.isEmpty()) { TextView t = Ui.text(this, "\nTodavía no hay recuerdos.", 15, Ui.MUTED); listBox.addView(t); return; }
        for (Memories.Mem m : l) {
            LinearLayout r = Ui.row(this); r.setBackground(Ui.round(0xFF1E1825, Ui.dp(this, 12))); int q = Ui.dp(this, 12); r.setPadding(q, q, Ui.dp(this, 4), q);
            LinearLayout c = Ui.col(this);
            c.addView(Ui.text(this, m.content, 15, Color.WHITE));
            c.addView(Ui.text(this, new SimpleDateFormat("d MMM yyyy HH:mm", new Locale("es", "MX")).format(new Date(m.t)), 11, Ui.MUTED));
            r.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
            TextView x = Ui.text(this, "🗑", 20, Color.WHITE); x.setGravity(Gravity.CENTER); x.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
            x.setOnClickListener(v -> { Memories.delete(this, m.id); render(); });
            r.addView(x); listBox.addView(r, Ui.lpm(this, -1, -2, 8));
        }
    }
}
