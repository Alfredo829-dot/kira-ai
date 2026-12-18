package com.kiraai.app;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

/** v1.9.0: acceso a Paperclip (empresa de agentes) y MiroFish (simulador "¿Y si...?"). */
public class ReposHubActivity extends Screen {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setup("🧪 Paperclip y MiroFish");
        note("Dos herramientas listas para usar con tus mismas llaves de Groq y Gemini de Ajustes.");
        card("🏢 Paperclip", "Empresa de agentes con rol y presupuesto",
            "Pon una meta, edita a tus 4 agentes (CEO, Dev, Ventas, Diseño) con su presupuesto y déjalos mover tareas en un tablero Kanban.",
            0xFF3A2458, () -> go(PaperclipActivity.class));
        card("🐟 MiroFish", "Simulador \"¿Y si…?\" de 25 ciudadanos",
            "Escribe una noticia o cambio, mueve el porcentaje con la barra y ve en una grilla de colores cuántos quedan tranquilos, neutrales o molestos.",
            0xFF1E3A4A, () -> go(MiroFishActivity.class));
    }

    private void go(Class<?> cls) {
        startActivity(new Intent(this, cls));
        overridePendingTransition(R.anim.kira_in, R.anim.kira_stay);
    }

    private void card(String title, String sub, String desc, int bg, Runnable click) {
        LinearLayout c = Ui.col(this);
        c.setBackground(Ui.round(bg, Ui.dp(this, 16), Ui.dp(this, 1), 0x44C9A6FF));
        int p = Ui.dp(this, 16); c.setPadding(p, p, p, p);
        TextView t = Ui.text(this, title, 20, Color.WHITE); t.setTypeface(Typeface.DEFAULT_BOLD);
        TextView s = Ui.text(this, sub, 14, 0xFFE0B9FF); s.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 6));
        TextView d = Ui.text(this, desc, 13.5f, 0xFFD9D0E3);
        c.addView(t); c.addView(s); c.addView(d);
        c.setOnClickListener(v -> click.run());
        body.addView(c, Ui.lpm(this, -1, -2, 14));
    }
}
