package com.kiraai.app;

import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Lector interno de un documento de Kismet (2.4.0) + preguntarle a Kira con sus llaves guardadas. */
public class KismetDocActivity extends Screen {
    private String docText = "";
    private TextView answer;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String path = getIntent().getStringExtra("path");
        String title = getIntent().getStringExtra("title");
        setup("📄 " + (title == null ? "Documento" : title));
        note(path == null ? "" : "assets/kismet/" + path + " · leído dentro de Kira, sin internet");
        docText = readDoc(path);
        TextView t = Ui.text(this, docText, 14, Ui.TEXT);
        t.setTextIsSelectable(true);
        t.setBackground(Ui.round(0xFF171221, Ui.dp(this, 12), Ui.dp(this, 1), 0xFF3A3145));
        int q = Ui.dp(this, 12); t.setPadding(q, q, q, q);
        body.addView(t, Ui.lpm(this, -1, -2, 8));

        body.addView(Ui.title(this, "💬 Preguntarle a Kira sobre este documento"));
        note("Usa tus llaves guardadas de Groq/Gemini (o el modelo del cel si está listo).");
        final EditText question = new EditText(this);
        question.setHint("Ej. ¿Cómo configuro esto paso a paso?");
        question.setHintTextColor(0xFF9E8FB0); question.setTextColor(Color.WHITE); question.setTextSize(15);
        question.setBackground(Ui.round(0xFF221D29, Ui.dp(this, 10), Ui.dp(this, 1), 0xFF3A3145));
        question.setPadding(q, q, q, q);
        question.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        body.addView(question, Ui.lpm(this, -1, -2, 8));
        final Button ask = Ui.button(this, "💬 Preguntar", 0xFF8A2BE2);
        body.addView(ask, Ui.lpm(this, -1, -2, 8));
        answer = Ui.text(this, "", 14, Ui.LILAC);
        answer.setTextIsSelectable(true);
        body.addView(answer, Ui.lpm(this, -1, -2, 8));
        ask.setOnClickListener(v -> {
            final String qText = question.getText().toString().trim();
            if (qText.isEmpty()) { answer.setText("Escribe tu pregunta primero."); return; }
            ask.setEnabled(false); ask.setText("Kira está pensando…"); answer.setText("");
            new Thread(() -> {
                String out;
                try {
                    String excerpt = docText.length() > 7000 ? docText.substring(0, 7000) : docText;
                    List<Ai.Msg> msgs = new ArrayList<>();
                    msgs.add(new Ai.Msg("user", "Documento de Kismet («" + title + "»):\n\n" + excerpt
                            + "\n\nPregunta de Alfredo: " + qText
                            + "\nResponde en español, claro y práctico, basándote en el documento. Si el documento no lo cubre, dilo."));
                    Ai.Opts o = new Ai.Opts(); o.max = 700;
                    Ai.Result r = Ai.complete(this, "Eres Kira, la asistente de Alfredo. Ayudas con Kismet de forma clara y directa.", msgs, o);
                    out = r.text + (r.via == null || r.via.isEmpty() ? "" : "\n\n— vía " + r.via);
                } catch (Exception e) {
                    out = "❌ No pude preguntarle a Kira: " + e.getMessage() + "\nRevisa tus llaves en 🔑 Credenciales de Kira / Ajustes.";
                }
                final String f = out;
                runOnUiThread(() -> { ask.setEnabled(true); ask.setText("💬 Preguntar"); answer.setText(f); });
            }).start();
        });
    }
    private String readDoc(String path) {
        if (path == null) return "Sin documento.";
        try (InputStream in = getAssets().open("kismet/" + path)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return clean(new String(bos.toByteArray(), StandardCharsets.UTF_8));
        } catch (Exception e) {
            return "⚠️ No pude abrir el documento: " + e.getMessage();
        }
    }
    /** Quita frontmatter YAML, shortcodes de Hugo y markdown básico para leerlo como texto. */
    static String clean(String s) {
        if (s.startsWith("---")) {
            int end = s.indexOf("\n---", 3);
            if (end > 0) s = s.substring(end + 4);
        }
        s = s.replaceAll("(?s)\\{\\{<.*?}}", "");
        s = s.replaceAll("!\\[([^]]*)]\\([^)]*\\)", "[imagen: $1]");
        s = s.replaceAll("\\[([^]]+)]\\([^)]*\\)", "$1");
        s = s.replaceAll("(?m)^#{1,6}\\s*", "▸ ");
        s = s.replaceAll("(?m)^```[a-zA-Z]*\\s*$", "— — —");
        s = s.replace("**", "").replace("__", "");
        s = s.replaceAll("<[^>]+>", "");
        s = s.replaceAll("\n{3,}", "\n\n");
        return s.trim();
    }
}
