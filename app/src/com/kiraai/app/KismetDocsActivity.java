package com.kiraai.app;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Documentos de Kismet offline (2.4.0): índice en assets/kismet/index.txt, buscador y lista interna. */
public class KismetDocsActivity extends Screen {
    private final List<String[]> docs = new ArrayList<>(); // {ruta, título}
    private LinearLayout listBox;
    private EditText search;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); setup("📚 Documentos Kismet");
        note("Todos los documentos van dentro de la app (sin internet): documentación actual en «web/» y la anterior, deprecated, en «old/». Toca uno para leerlo aquí y preguntarle a Kira sobre él.");
        search = new EditText(this);
        search.setHint("🔍 Buscar en títulos y rutas (ej. wifi, api, datasource…)");
        search.setHintTextColor(0xFF9E8FB0); search.setTextColor(Color.WHITE); search.setTextSize(15); search.setSingleLine();
        search.setBackground(Ui.round(0xFF221D29, Ui.dp(this, 10), Ui.dp(this, 1), 0xFF3A3145));
        int q = Ui.dp(this, 12); search.setPadding(q, q, q, q);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        body.addView(search, Ui.lpm(this, -1, -2, 8));
        listBox = Ui.col(this);
        body.addView(listBox);
        loadIndex();
        render("");
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            public void onTextChanged(CharSequence s, int a, int c, int d) { render(s.toString()); }
            public void afterTextChanged(Editable s) { }
        });
    }
    private void loadIndex() {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(getAssets().open("kismet/index.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab > 0) docs.add(new String[]{line.substring(0, tab), line.substring(tab + 1)});
            }
        } catch (Exception e) {
            note("⚠️ No pude leer el índice de documentos: " + e.getMessage());
        }
    }
    private void render(String query) {
        listBox.removeAllViews();
        String needle = query.trim().toLowerCase(Locale.US);
        int shown = 0;
        String lastSection = "";
        for (String[] d : docs) {
            String path = d[0], title = d[1];
            if (!needle.isEmpty() && !(title + " " + path).toLowerCase(Locale.US).contains(needle)) continue;
            String section = path.startsWith("web/") ? "📚 Documentación actual (kismet-web-docs)"
                    : path.startsWith("old/") ? "🗂 Documentación anterior (kismet-docs, deprecated)" : "📄 Licencias y otros";
            if (!section.equals(lastSection)) { listBox.addView(Ui.title(this, section)); lastSection = section; }
            Button btn = Ui.button(this, title + "\n" + path, 0xFF2E2440);
            btn.setTextSize(13); btn.setTextColor(Ui.LILAC);
            btn.setOnClickListener(v -> {
                Intent i = new Intent(this, KismetDocActivity.class);
                i.putExtra("path", path); i.putExtra("title", title);
                startActivity(i);
            });
            listBox.addView(btn, Ui.lpm(this, -1, -2, 6));
            if (++shown >= 300) break;
        }
        if (shown == 0) {
            android.widget.TextView t = Ui.text(this, "Nada con «" + query + "». Prueba con wifi, api, login, datasource, alerts…", 14, Ui.MUTED);
            listBox.addView(t, Ui.lpm(this, -1, -2, 8));
        }
    }
}
