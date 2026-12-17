package com.kiraai.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** v1.7.2: fondo (video o foto) y foto de perfil elegidos por él, copiados al almacenamiento interno. */
final class Look {
    private Look() {}
    static final long MAX_MS = 120_000;
    static File bgVideo(Context c) { return new File(c.getFilesDir(), "bg_custom.mp4"); }
    static File bgPhoto(Context c) { return new File(c.getFilesDir(), "bg_custom.jpg"); }
    static File avatar(Context c) { return new File(c.getFilesDir(), "avatar_custom.jpg"); }
    static boolean hasBgVideo(Context c) { return bgVideo(c).exists(); }
    static boolean hasBgPhoto(Context c) { return bgPhoto(c).exists(); }
    static boolean hasAvatar(Context c) { return avatar(c).exists(); }

    static boolean copy(Context c, Uri u, File dst) {
        File tmp = new File(dst.getPath() + ".tmp");
        try (InputStream in = c.getContentResolver().openInputStream(u); OutputStream o = new FileOutputStream(tmp)) {
            if (in == null) return false; byte[] b = new byte[65536]; int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
        } catch (Exception e) { tmp.delete(); return false; }
        if (dst.exists()) dst.delete();
        return tmp.renameTo(dst);
    }
    /** Duración en ms, o -1 si no se pudo leer. */
    static long duration(File f) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try { r.setDataSource(f.getPath()); String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION); return d == null ? -1 : Long.parseLong(d); }
        catch (Exception e) { return -1; }
        finally { try { r.release(); } catch (Exception ignored) { } }
    }
    static Bitmap decode(File f, int maxSide) {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
        int s = 1; while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options(); o2.inSampleSize = s;
        Bitmap b = BitmapFactory.decodeFile(f.getPath(), o2);
        if (b == null) return null;
        try {   // respeta la orientación de la foto
            android.media.ExifInterface ex = new android.media.ExifInterface(f.getPath());
            int ori = ex.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1); int deg = ori == 6 ? 90 : ori == 3 ? 180 : ori == 8 ? 270 : 0;
            if (deg != 0) { android.graphics.Matrix m = new android.graphics.Matrix(); m.postRotate(deg); b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true); }
        } catch (Exception ignored) { }
        return b;
    }
    /** Guarda la imagen como fondo (foto). */
    static boolean saveBgPhoto(Context c, Uri u) {
        File tmp = new File(c.getCacheDir(), "bgpick.tmp");
        if (!copy(c, u, tmp)) return false;
        Bitmap b = decode(tmp, 1920); tmp.delete(); if (b == null) return false;
        try (OutputStream o = new FileOutputStream(bgPhoto(c))) { b.compress(Bitmap.CompressFormat.JPEG, 92, o); } catch (Exception e) { return false; }
        bgVideo(c).delete(); return true;
    }
    /** Recorta en cuadrado centrado y guarda como foto de perfil. */
    static boolean saveAvatar(Context c, Uri u) {
        File tmp = new File(c.getCacheDir(), "avpick.tmp");
        if (!copy(c, u, tmp)) return false;
        Bitmap b = decode(tmp, 1024); tmp.delete(); if (b == null) return false;
        int s = Math.min(b.getWidth(), b.getHeight());
        Bitmap sq = Bitmap.createBitmap(b, (b.getWidth() - s) / 2, (b.getHeight() - s) / 2, s, s);
        Bitmap out = Bitmap.createScaledBitmap(sq, 384, 384, true);
        try (OutputStream o = new FileOutputStream(avatar(c))) { out.compress(Bitmap.CompressFormat.JPEG, 92, o); } catch (Exception e) { return false; }
        return true;
    }
    static void resetBg(Context c) { bgVideo(c).delete(); bgPhoto(c).delete(); }
    static void resetAvatar(Context c) { avatar(c).delete(); }
}
