package com.kiraai.app;

import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Mosaico de ajustes rápidos: prende/pausa las manos al instante. */
public class HandsTile extends TileService {
    @Override public void onStartListening() { update(); }
    @Override public void onClick() {
        Prefs p = new Prefs(this); boolean paused = !p.handsPaused(); p.setHandsPaused(paused);
        if (paused) Actions.cancel();
        HandsService.postNotif(this); update();
    }
    void update() {
        Tile t = getQsTile(); if (t == null) return;
        boolean on = HandsService.instance != null && !new Prefs(this).handsPaused();
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel(on ? "Manos Kira ON" : "Manos Kira OFF");
        if (Build.VERSION.SDK_INT >= 29) t.setSubtitle(HandsService.instance == null ? "Accesibilidad apagada" : on ? "toca pa pausar" : "en pausa");
        t.updateTile();
    }
    static void refresh(Context c) { try { TileService.requestListeningState(c, new ComponentName(c, HandsTile.class)); } catch (Exception ignored) { } }
}
