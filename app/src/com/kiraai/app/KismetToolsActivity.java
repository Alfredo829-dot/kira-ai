package com.kiraai.app;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.Toast;

/** Herramientas Kismet (2.3.0): acceso a la herramienta y su documentación. */
public class KismetToolsActivity extends Screen {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); setup("📡 Herramientas Kismet");
        note("Kismet es un detector/sniffer inalámbrico (Wi-Fi, Bluetooth y más). Desde aquí abres cada herramienta por separado.");
        note("⚠️ Kismet no se ejecuta dentro de Kira: la captura Wi-Fi en Android requeriría compilación nativa, root y modo monitor. Esto es acceso a la herramienta y a su documentación, no el programa corriendo en el cel.");

        body.addView(Ui.title(this, "📡 Kismet (código fuente)"));
        note("El programa principal: código fuente en C++ (kismet-master).");
        tool("Abrir repo de Kismet", "https://github.com/kismetwireless/kismet");

        body.addView(Ui.title(this, "📚 kismet-web-docs"));
        note("Documentación actual de Kismet (la vigente).");
        tool("Abrir kismet-web-docs", "https://github.com/kismetwireless/kismet-web-docs");

        body.addView(Ui.title(this, "🗂 kismet-docs"));
        note("Documentación anterior, marcada como deprecated: se fusionó en kismet-web-docs.");
        tool("Abrir kismet-docs", "https://github.com/kismetwireless/kismet-docs");
    }
    private void tool(String label, final String url) {
        Button btn = Ui.button(this, label, 0xFF8A2BE2);
        btn.setTextColor(Color.WHITE);
        btn.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
            catch (Exception e) { Toast.makeText(this, "No pude abrir el enlace", Toast.LENGTH_SHORT).show(); }
        });
        body.addView(btn, Ui.lpm(this, -1, -2, 8));
    }
}
