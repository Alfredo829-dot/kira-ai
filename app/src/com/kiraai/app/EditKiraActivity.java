package com.kiraai.app;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.LinkedHashSet;

/** v1.6: 🎭 Editar a Kira — nombre, personalidad (texto + chips) y Mujer / Hombre. */
public class EditKiraActivity extends Screen {
    EditText name, pers, look; LinearLayout chips, genderRow; final LinkedHashSet<String> sel = new LinkedHashSet<>(); boolean male;

    EditText field(String hint) {
        EditText e = new EditText(this); e.setHint(hint); e.setHintTextColor(0xFF7C7585); e.setTextColor(Color.WHITE);
        e.setBackground(Ui.round(0xFF221D29, Ui.dp(this, 10), Ui.dp(this, 1), 0xFF3A3145)); int q = Ui.dp(this, 12); e.setPadding(q, q, q, q); return e;
    }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); setup("🎭 Editar a " + Persona.name(this));
        male = Persona.male(this);
        for (String x : Persona.chips(this).split(",")) if (!x.trim().isEmpty()) sel.add(x.trim());
        note("Cambia su nombre, su forma de ser o hazla hombre. Su foto, su edad (23, adulta) y los límites duros no cambian.");
        body.addView(Ui.title(this, "✏️ Nombre"));
        name = field("Kira"); name.setSingleLine(); name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(Persona.NAME_MAX)});
        name.setText(Persona.name(this)); body.addView(name, Ui.lpm(this, -1, -2, 6));
        body.addView(Ui.title(this, "🎭 Personalidad"));
        note("Cómo es: carácter, gustos, cómo habla y muletillas. Reescribe lo que quieras.");
        pers = field("Cómo es…"); pers.setText(Persona.current(this)); pers.setMinLines(5); pers.setGravity(Gravity.TOP);
        pers.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        body.addView(pers, Ui.lpm(this, -1, -2, 6));
        note("Toques rápidos (opcional):");
        chips = Ui.col(this); body.addView(chips, Ui.lp(-1, -2)); drawChips();
        body.addView(Ui.title(this, "Género"));
        genderRow = Ui.row(this); body.addView(genderRow, Ui.lpm(this, -1, -2, 6)); drawGender();
        note("Con Hombre habla como vato de barrio, en masculino. La foto y la voz se quedan igual.");
        // 1.7.3: apariencia
        body.addView(Ui.title(this, "👀 Mi apariencia"));
        note("Cómo se ve Kira según su foto de perfil. Se llena sola al cambiar la foto; también la puedes escribir tú.");
        look = field("Así se ve…"); look.setText(LookVision.desc(this)); look.setMinLines(3); look.setGravity(Gravity.TOP);
        look.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        body.addView(look, Ui.lpm(this, -1, -2, 6));
        Button an = Ui.button(this, "🔄 Analizar foto otra vez", 0xFF2E2440); body.addView(an, Ui.lpm(this, -1, -2, 8));
        an.setOnClickListener(v -> {
            if (!Look.hasAvatar(this)) { Toast.makeText(this, "Primero cambia la foto de perfil en Ajustes.", Toast.LENGTH_LONG).show(); return; }
            an.setEnabled(false); an.setText("⏳ Analizando…");
            new Thread(() -> { String r = LookVision.analyze(this); runOnUiThread(() -> {
                if (isFinishing()) return;
                an.setEnabled(true); an.setText("🔄 Analizar foto otra vez");
                if (LookVision.MINOR.equals(r)) { Look.resetAvatar(this); LookVision.setDesc(this, ""); look.setText(""); Toast.makeText(this, "Esa foto parece de una persona menor de edad, así que no la uso. Volvió la foto original.", Toast.LENGTH_LONG).show(); }
                else if (r == null) Toast.makeText(this, "No pude analizarla. Motivo: " + LookVision.lastError() + ". Escríbela a mano.", Toast.LENGTH_LONG).show();
                else { LookVision.setDesc(this, r); LookVision.cleanMemory(this); LookVision.noteChange(this, "🖼️ Cambié mi foto, ahora me veo así: " + r); look.setText(r); Toast.makeText(this, "Listo, ahora me veo así: " + r, Toast.LENGTH_LONG).show(); }
            }); }).start();
        });
        Button lo = Ui.button(this, "↩ Foto original", 0xFF2E2440); body.addView(lo, Ui.lpm(this, -1, -2, 8));
        lo.setOnClickListener(v -> { Look.resetAvatar(this); LookVision.setDesc(this, ""); LookVision.noteChange(this, "🖼️ Volví a mi foto original, otra vez me veo como siempre."); look.setText(""); Toast.makeText(this, "Foto original ✅", Toast.LENGTH_SHORT).show(); });
        Button sv = Ui.button(this, "💾 Guardar", 0xFF8A2BE2); body.addView(sv, Ui.lpm(this, -1, -2, 16)); sv.setOnClickListener(v -> save());
        Button or = Ui.button(this, "↩ Original (Kira, su personalidad y mujer)", 0xFF2E2440); body.addView(or, Ui.lpm(this, -1, -2, 8));
        or.setOnClickListener(v -> { Persona.resetAll(this); sel.clear(); male = false; name.setText("Kira"); pers.setText(Persona.current(this)); drawChips(); drawGender(); Toast.makeText(this, "Volvió a lo original ✅", Toast.LENGTH_SHORT).show(); });
    }
    void drawChips() {
        chips.removeAllViews(); LinearLayout row = null; int i = 0;
        for (java.util.Map.Entry<String, String[]> e : Persona.CHIPS.entrySet()) {
            if (i % 4 == 0) { row = Ui.row(this); chips.addView(row, Ui.lpm(this, 0, -2, 6)); row.getLayoutParams().width = -1; } i++;
            final String key = e.getKey(); boolean on = sel.contains(key);
            TextView t = Ui.text(this, male ? e.getValue()[1] : e.getValue()[0], 13, on ? 0xFFFFFFFF : Ui.MUTED); t.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
            t.setBackground(Ui.round(on ? 0xFF8A2BE2 : 0xFF2A2234, Ui.dp(this, 14))); t.setOnClickListener(v -> { if (!sel.remove(key)) sel.add(key); drawChips(); });
            LinearLayout.LayoutParams lp = Ui.lp(-2, -2); lp.rightMargin = Ui.dp(this, 6); row.addView(t, lp);
        }
    }
    void drawGender() {
        genderRow.removeAllViews();
        for (String[] x : new String[][]{{"f", "👩 Mujer"}, {"m", "🧔 Hombre"}}) {
            final boolean m = x[0].equals("m"); TextView t = Ui.text(this, x[1], 14, Color.WHITE); t.setPadding(Ui.dp(this, 14), Ui.dp(this, 7), Ui.dp(this, 14), Ui.dp(this, 7));
            t.setBackground(Ui.round(male == m ? 0xFF8A2BE2 : 0xFF2A2234, Ui.dp(this, 14))); t.setOnClickListener(v -> { male = m; drawGender(); drawChips(); });
            LinearLayout.LayoutParams lp = Ui.lp(-2, -2); lp.rightMargin = Ui.dp(this, 8); genderRow.addView(t, lp);
        }
    }
    void save() {
        if (look != null) { String l = look.getText().toString().trim(); if (Ai.minorSignal(l)) { Toast.makeText(this, "Esa apariencia no se puede: nada de menores ni juvenil.", Toast.LENGTH_LONG).show(); return; } LookVision.setDesc(this, Look.hasAvatar(this) ? l : ""); }
        String t = pers.getText().toString().trim();
        if (Ai.minorSignal(t) || Ai.guard(t, false) != null) { Toast.makeText(this, "Esa personalidad no se puede: nada con menores ni juvenil.", Toast.LENGTH_LONG).show(); return; }
        String nm = Persona.cleanName(name.getText().toString());
        if (Ai.minorSignal(nm)) { Toast.makeText(this, "Ese nombre no se puede.", Toast.LENGTH_LONG).show(); return; }
        Persona.setName(this, nm);
        Persona.setPers(this, t.equals(Persona.current(this)) && Persona.pers(this).isEmpty() ? "" : t);
        StringBuilder sb = new StringBuilder(); for (String x : sel) { if (sb.length() > 0) sb.append(","); sb.append(x); } Persona.setChips(this, sb.toString());
        Persona.setMale(this, male);
        Toast.makeText(this, "Guardado ✅", Toast.LENGTH_SHORT).show(); finish();
    }
}
