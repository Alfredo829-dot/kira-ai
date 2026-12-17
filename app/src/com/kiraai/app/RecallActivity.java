package com.kiraai.app;

import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

/** v1.6: 🧠 Lo que recuerdo de ti — ver, editar y borrar la memoria de Kira. */
public class RecallActivity extends Screen {
    EditText ed;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); setup("🧠 Lo que recuerdo de ti");
        note(Persona.name(this) + " va guardando sola lo que le cuentas, los momentos que pasan juntos y sus chistes internos. Aquí lo puedes ver, corregir o borrar.");
        ed = new EditText(this); ed.setHint("Todavía no recuerda nada: platiquen y lo irá guardando"); ed.setHintTextColor(0xFF7C7585); ed.setTextColor(Color.WHITE);
        ed.setBackground(Ui.round(0xFF221D29, Ui.dp(this, 10), Ui.dp(this, 1), 0xFF3A3145)); int q = Ui.dp(this, 12); ed.setPadding(q, q, q, q);
        ed.setText(Recall.get(this)); ed.setMinLines(10); ed.setGravity(Gravity.TOP);
        ed.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        body.addView(ed, Ui.lpm(this, -1, -2, 8));
        Button sv = Ui.button(this, "💾 Guardar", 0xFF8A2BE2); body.addView(sv, Ui.lpm(this, -1, -2, 10));
        sv.setOnClickListener(v -> { Recall.set(this, ed.getText().toString()); Toast.makeText(this, "Guardado ✅", Toast.LENGTH_SHORT).show(); finish(); });
        Button up = Ui.button(this, "🔄 Que lo actualice ahora", 0xFF2E2440); body.addView(up, Ui.lpm(this, -1, -2, 8));
        up.setOnClickListener(v -> { up.setEnabled(false); up.setText("⏳ Pensando…"); final android.content.Context app = getApplicationContext();
            new Thread(() -> { Recall.maybeUpdate(app, true); runOnUiThread(() -> { if (isFinishing()) return; ed.setText(Recall.get(this)); up.setEnabled(true); up.setText("🔄 Que lo actualice ahora"); }); }).start(); });
        Button del = Ui.button(this, "🗑 Borrar todo lo que recuerda", 0xFF4A2030); body.addView(del, Ui.lpm(this, -1, -2, 8));
        del.setOnClickListener(v -> new android.app.AlertDialog.Builder(this).setMessage("¿Borrar todo lo que " + Persona.name(this) + " recuerda de ti?").setPositiveButton("Borrar", (x, w) -> { Recall.set(this, ""); ed.setText(""); }).setNegativeButton("No", null).show());
        note("Los recuerdos que tú le pides guardar (\"Kira, recuerda: …\") siguen en ⋮ → 💜 Recuerdos.");
    }
}
