package com.kiraai.app;

import android.content.Intent;
import android.graphics.Color;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class SetupActivity extends Screen {
    private TextView st; private Switch pause; private Prefs p;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); p = new Prefs(this); setup("👁✋ Ojos y manos");
        st = Ui.text(this, "", 16, Color.WHITE); st.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 4)); body.addView(st);

        pause = new Switch(this); pause.setText("⏸  PAUSAR MANOS (no toca nada)"); pause.setTextSize(19); pause.setTextColor(Color.WHITE);
        pause.setBackground(Ui.round(0xFF3B1A55, Ui.dp(this, 14))); int q = Ui.dp(this, 16); pause.setPadding(q, q, q, q);
        pause.setOnCheckedChangeListener((v, on) -> { p.setHandsPaused(on); if (on) Actions.cancel(); HandsService.postNotif(this); HandsTile.refresh(this); refresh(); });
        body.addView(pause, Ui.lpm(this, -1, -2, 10));

        TextView ff = Ui.text(this, "🎮 OJO: cuando juegues Free Fire APAGA la Accesibilidad de Kira (no solo pausa). Los anti-trampas a veces detectan apps con Accesibilidad y te pueden banear.", 15, 0xFFFFD6E0);
        ff.setBackground(Ui.round(0xFF4A1A2A, Ui.dp(this, 12))); ff.setPadding(q, q, q, q); body.addView(ff, Ui.lpm(this, -1, -2, 12));

        body.addView(Ui.title(this, "✋ Manos (tocar, escribir, deslizar)"));
        note("1. Toca \"Abrir Accesibilidad\" → Apps instaladas / Servicios → Kira AI → actívalo → Permitir.\n" +
             "2. Si sale \"Configuración restringida\" o no te deja activarlo (pasa con APKs instaladas a mano en Android 13+): toca \"Abrir info de la app\" → arriba a la derecha ⋮ → \"Permitir configuración restringida\" → pon tu PIN. Luego repite el paso 1.\n" +
             "3. Kira SIEMPRE te pregunta \"¿Permitir?\" antes de cada toque. Si dices No, no hace nada.");
        Button acc = Ui.button(this, "Abrir Accesibilidad", 0xFF8A2BE2); body.addView(acc, Ui.lpm(this, -1, -2, 8));
        acc.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        Button info = Ui.button(this, "Abrir info de la app (⋮ → Permitir configuración restringida)", 0xFF3A3340); body.addView(info, Ui.lpm(this, -1, -2, 8));
        info.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
        note("Botón rápido: baja la barra de notificaciones → lápiz ✏️ (editar) → arrastra \"Manos Kira\" a tus mosaicos. Así las pausas en 1 toque. También la notificación fija tiene \"⏸ Pausar manos\".");
        if (Build.VERSION.SDK_INT >= 33) {
            Button n = Ui.button(this, "Permitir notificaciones", 0xFF3A3340); body.addView(n, Ui.lpm(this, -1, -2, 8));
            n.setOnClickListener(v -> requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 9));
        }

        body.addView(Ui.title(this, "👁 Ojos (ver tu pantalla)"));
        note("Kira usa el permiso oficial de Android para compartir pantalla. Solo toma una captura cuando tú le pides: en el chat toca la cámara 📹 de arriba, escribe \"Kira, mira mi pantalla\", o usa \"👁 Mirar\" en la notificación. La captura se manda a tu IA (Groq/Gemini) para que la vea.\n" +
             "Con las manos activas, Kira también lee el TEXTO de la última app que abriste y lo manda junto con tu mensaje, para entender dónde estás.");
        Button eye = Ui.button(this, "Activar ojos", 0xFF8A2BE2); body.addView(eye, Ui.lpm(this, -1, -2, 8));
        eye.setOnClickListener(v -> startActivityForResult(((MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE)).createScreenCaptureIntent(), 3));
        Button stop = Ui.button(this, "Dejar de compartir pantalla", 0xFF3A3340); body.addView(stop, Ui.lpm(this, -1, -2, 8));
        stop.setOnClickListener(v -> { startService(new Intent(this, CaptureService.class).setAction(CaptureService.STOP)); body.postDelayed(this::refresh, 500); });
    }
    @Override protected void onResume() { super.onResume(); refresh(); }
    private void refresh() {
        boolean hands = HandsService.instance != null, paused = p.handsPaused();
        st.setText("Manos: " + (hands ? (paused ? "⏸ en pausa" : "✅ activas") : "❌ apagadas (Accesibilidad)") + "\nOjos: " + (CaptureService.active() ? "✅ compartiendo (solo captura si pides)" : "❌ apagados"));
        if (pause.isChecked() != paused) pause.setChecked(paused);
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 3 && res == RESULT_OK && data != null) {
            Intent s = new Intent(this, CaptureService.class).putExtra(CaptureService.EXTRA_CODE, res).putExtra(CaptureService.EXTRA_DATA, data);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(s); else startService(s);
            body.postDelayed(this::refresh, 900); Toast.makeText(this, "👁 Ojos activos", Toast.LENGTH_SHORT).show();
        }
    }
}
