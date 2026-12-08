package com.kiraai.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

public class ToggleReceiver extends BroadcastReceiver {
    static final String TOGGLE = "com.kiraai.app.TOGGLE_MANOS", LOOK = "com.kiraai.app.MIRAR";
    @Override public void onReceive(Context c, Intent i) {
        if (TOGGLE.equals(i.getAction())) {
            Prefs p = new Prefs(c); boolean now = !p.handsPaused(); p.setHandsPaused(now);
            if (now) Actions.cancel();
            HandsService.postNotif(c); HandsTile.refresh(c);
            Toast.makeText(c, now ? "✋ Manos en pausa" : "✋ Manos activas", Toast.LENGTH_SHORT).show();
        } else if (LOOK.equals(i.getAction())) {
            HandsService.dismissShade();
            if (CaptureService.active()) { Toast.makeText(c, "👁 Kira mira en 2 s…", Toast.LENGTH_SHORT).show(); CaptureService.captureLater(c, 2000, true); }
            else c.startActivity(new Intent(c, MainActivity.class).setAction(MainActivity.ACTION_LOOK).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }
}
