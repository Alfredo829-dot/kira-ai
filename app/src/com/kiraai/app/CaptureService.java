package com.kiraai.app;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

/** "Ojos" de Kira: MediaProjection con el permiso oficial de Android. Solo toma captura cuando tú le pides. */
public class CaptureService extends Service {
    static final String EXTRA_CODE = "code", EXTRA_DATA = "data", STOP = "com.kiraai.app.STOP_OJOS";
    static final int NID = 42, NID_DONE = 43;
    static volatile CaptureService inst;
    static volatile String pendingShot;
    private MediaProjection mp; private VirtualDisplay vd; private ImageReader reader; private Image latest;
    private HandlerThread ht; private Handler bg; private int w, hgt;

    public static boolean active() { return inst != null && inst.mp != null; }
    public static synchronized String takePending() { String s = pendingShot; pendingShot = null; return s; }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && STOP.equals(i.getAction())) { stopAll(); return START_NOT_STICKY; }
        HandsService.ensureChannel(this);
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent stop = PendingIntent.getService(this, 5, new Intent(this, CaptureService.class).setAction(STOP), fl);
        PendingIntent look = PendingIntent.getBroadcast(this, 6, new Intent(this, ToggleReceiver.class).setAction(ToggleReceiver.LOOK), fl);
        Notification n = new Notification.Builder(this, HandsService.CH).setSmallIcon(R.drawable.ic_eye)
                .setContentTitle("👁 Kira puede ver tu pantalla").setContentText("Solo toma captura cuando tú le pides.")
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "👁 Mirar ahora", look).build())
                .addAction(new Notification.Action.Builder(null, "Dejar de compartir", stop).build()).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION); else startForeground(NID, n);
        if (i == null || mp != null) return START_NOT_STICKY;
        int code = i.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED); Intent data = i.getParcelableExtra(EXTRA_DATA);
        if (code != Activity.RESULT_OK || data == null) { stopAll(); return START_NOT_STICKY; }
        try {
            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            mp = mpm.getMediaProjection(code, data);
            ht = new HandlerThread("ojos"); ht.start(); bg = new Handler(ht.getLooper());
            mp.registerCallback(new MediaProjection.Callback() { @Override public void onStop() { new Handler(Looper.getMainLooper()).post(CaptureService.this::stopAll); } }, bg);
            DisplayMetrics m = new DisplayMetrics(); ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);
            float s = Math.min(1f, 720f / m.widthPixels); w = Math.round(m.widthPixels * s); hgt = Math.round(m.heightPixels * s);
            reader = ImageReader.newInstance(w, hgt, PixelFormat.RGBA_8888, 3);
            reader.setOnImageAvailableListener(r -> { synchronized (CaptureService.this) { Image img = null; try { img = r.acquireLatestImage(); } catch (Exception ignored) { } if (img != null) { if (latest != null) latest.close(); latest = img; } } }, bg);
            vd = mp.createVirtualDisplay("kira-ojos", w, hgt, Math.max(120, Math.round(m.densityDpi * s)), DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, bg);
            inst = this;
        } catch (Exception e) { stopAll(); }
        return START_NOT_STICKY;
    }

    synchronized String grab() {
        if (latest == null) return null;
        Image.Plane p = latest.getPlanes()[0]; ByteBuffer buf = p.getBuffer();
        int ps = p.getPixelStride(), rs = p.getRowStride(), pad = rs - ps * w;
        Bitmap b = Bitmap.createBitmap(w + pad / ps, hgt, Bitmap.Config.ARGB_8888); buf.rewind(); b.copyPixelsFromBuffer(buf);
        Bitmap c = Bitmap.createBitmap(b, 0, 0, w, hgt); if (c != b) b.recycle();
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); c.compress(Bitmap.CompressFormat.JPEG, 80, bo); c.recycle();
        return Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
    }

    /** Toma captura después de `delay` ms y la manda al chat de Kira. */
    public static void captureLater(Context ctx, long delay, boolean openApp) {
        final Context c = ctx.getApplicationContext();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            CaptureService s = inst; if (s == null) return;
            s.bg.post(() -> {
                String shot = s.grab();
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (shot == null) { KiraLog.add("⚠️ No me llegó imagen de la pantalla, intenta otra vez."); return; }
                    pendingShot = shot;
                    if (MainActivity.resumed) { MainActivity.onShotReady(); return; }
                    if (openApp) {
                        try { c.startActivity(new Intent(c, MainActivity.class).setAction(MainActivity.ACTION_SHOT).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)); } catch (Exception ignored) { }
                        new Handler(Looper.getMainLooper()).postDelayed(() -> { if (!MainActivity.resumed) notifyDone(c); }, 1500);
                    }
                });
            });
        }, delay);
    }
    static void notifyDone(Context c) {
        PendingIntent pi = PendingIntent.getActivity(c, 7, new Intent(c, MainActivity.class).setAction(MainActivity.ACTION_SHOT), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, HandsService.CH).setSmallIcon(R.drawable.ic_eye).setContentTitle("👁 Kira ya vio tu pantalla").setContentText("Toca para ver qué dice").setAutoCancel(true).setContentIntent(pi).build();
        try { c.getSystemService(NotificationManager.class).notify(NID_DONE, n); } catch (Exception ignored) { }
    }

    private boolean stopping;
    void stopAll() {
        if (stopping) return; stopping = true;
        inst = null;
        try { if (vd != null) vd.release(); } catch (Exception ignored) { }
        synchronized (this) { if (latest != null) { latest.close(); latest = null; } }
        try { if (reader != null) reader.close(); } catch (Exception ignored) { }
        MediaProjection m = mp; mp = null; vd = null; reader = null;
        try { if (m != null) m.stop(); } catch (Exception ignored) { }
        if (ht != null) ht.quitSafely();
        stopForeground(true); stopSelf();
    }
    @Override public void onDestroy() { if (inst == this) inst = null; super.onDestroy(); }
}
