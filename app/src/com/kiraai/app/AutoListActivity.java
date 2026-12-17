package com.kiraai.app;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** v1.8: lista de recordatorios, pendientes y notas, con borrar. */
public class AutoListActivity extends Screen {
    LinearLayout box;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); setup("⏰ Recordatorios y pendientes");
        box = Ui.col(this); body.addView(box, Ui.lpm(this, -1, -2, 4));
        draw();
    }

    void draw() {
        box.removeAllViews();
        box.addView(Ui.title(this, "⏰ Recordatorios"));
        List<Auto.Rem> rs = Auto.reminders(this);
        if (rs.isEmpty()) note(box, "No tienes recordatorios. Pídele en el chat: \"recuérdame pagar la luz a las 5\".");
        for (final Auto.Rem r : rs) row(r.text + "\n" + Auto.fmt(r.at), () -> { Auto.deleteReminder(this, r.id); draw(); });
        if (!Auto.notifAllowed(this)) note(box, "⚠️ Las notificaciones están apagadas: sin ellas no te llegan los recordatorios.");

        box.addView(Ui.title(this, "📝 Pendientes"));
        final List<Auto.Todo> ts = Auto.todos(this);
        if (ts.isEmpty()) note(box, "Tu lista está vacía. Dile: \"apunta que tengo que comprar pilas\".");
        for (int i = 0; i < ts.size(); i++) {
            final int k = i; final Auto.Todo t = ts.get(i);
            LinearLayout rr = row((t.done ? "✅ " : "⬜ ") + t.text, () -> { List<Auto.Todo> l = Auto.todos(this); if (k < l.size()) l.remove(k); Auto.saveTodos(this, l); draw(); });
            rr.setOnClickListener(v -> { List<Auto.Todo> l = Auto.todos(this); if (k < l.size()) { l.get(k).done = !l.get(k).done; Auto.saveTodos(this, l); } draw(); });
        }

        box.addView(Ui.title(this, "🗒️ Notas"));
        final List<String> ns = Auto.notes(this);
        if (ns.isEmpty()) note(box, "No hay notas. Dile: \"anota que la moto necesita aceite\".");
        for (int i = 0; i < ns.size(); i++) { final int k = i; row(ns.get(i), () -> { List<String> l = Auto.notes(this); if (k < l.size()) l.remove(k); Auto.saveNotes(this, l); draw(); }); }
    }

    void note(LinearLayout parent, String s) { TextView t = Ui.text(this, s, 13.5f, 0xFFB9AEC8); t.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 6)); parent.addView(t); }

    LinearLayout row(String s, final Runnable del) {
        LinearLayout r = Ui.row(this); r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(Ui.round(0xFF1C1526, Ui.dp(this, 14), Ui.dp(this, 1), 0x33C9A6FF));
        int p = Ui.dp(this, 10); r.setPadding(p, p, p, p);
        TextView t = Ui.text(this, s, 15, 0xFFEDE6F5); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        Button d = Ui.button(this, "🗑", 0xFF3A2430);
        d.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage("¿Borrar esto?").setPositiveButton("Borrar", (dd, w) -> del.run()).setNegativeButton("No", null).show());
        r.addView(d);
        box.addView(r, Ui.lpm(this, -1, -2, 6));
        return r;
    }
}
