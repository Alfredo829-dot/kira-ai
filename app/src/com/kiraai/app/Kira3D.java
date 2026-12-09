package com.kiraai.app;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.MotionEvent;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.InputStream;
import java.util.function.BooleanSupplier;

/**
 * Kira 3D (v1.5): WebView transparente encima del fondo de Stage. Dibuja a Kira en 3D con three.js (todo va dentro del
 * APK en assets/kira3d, sin internet). Stage le reenvía humor, gestos, toques, "ocupada" y la voz.
 * Si algo falla (sin WebGL, error), avisa con onFail y Stage regresa al modo 2D ligero.
 */
public class Kira3D extends WebView {
    static final String HOST = "https://kira.local/";
    private final Handler h = new Handler(Looper.getMainLooper());
    private volatile boolean ready; private boolean failed, lastTalk;
    private final float[] box = {0.25f, 0.08f, 0.75f, 0.95f};
    private BooleanSupplier talk; private Runnable onFail;
    private final StringBuilder pending = new StringBuilder();

    @SuppressLint("SetJavaScriptEnabled")
    public Kira3D(Context c) {
        super(c);
        setBackgroundColor(Color.TRANSPARENT);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        setVerticalScrollBarEnabled(false); setHorizontalScrollBarEnabled(false); setOverScrollMode(OVER_SCROLL_NEVER);
        setFocusable(false); setClickable(false); setLongClickable(false);
        WebSettings ws = getSettings();
        ws.setJavaScriptEnabled(true); ws.setAllowFileAccess(false); ws.setAllowContentAccess(false);
        ws.setMediaPlaybackRequiresUserGesture(true); ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
        addJavascriptInterface(new Bridge(), "KiraNative");
        setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (!u.startsWith(HOST)) return new WebResourceResponse("text/plain", "utf-8", 404, "no", null, null); // nada de internet
                String path = u.substring(HOST.length()); int q = path.indexOf('?'); if (q >= 0) path = path.substring(0, q);
                if (path.isEmpty()) path = "index.html";
                try {
                    InputStream in = getContext().getAssets().open("kira3d/" + path);
                    String mime = path.endsWith(".html") ? "text/html" : path.endsWith(".js") ? "application/javascript" : path.endsWith(".glb") ? "model/gltf-binary" : "application/octet-stream";
                    return new WebResourceResponse(mime, "utf-8", in);
                } catch (Exception e) { return new WebResourceResponse("text/plain", "utf-8", 404, "no", null, null); }
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
            @Override public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail d) { fail("render gone"); return true; }
        });
        loadUrl(HOST + "index.html");
        h.postDelayed(() -> { if (!ready) fail("timeout"); }, 25000);
        h.post(talkTick);
    }
    public void setTalk(BooleanSupplier t) { talk = t; }
    public void setOnFail(Runnable r) { onFail = r; }
    public boolean ok() { return !failed; }
    public boolean isReady() { return ready; }

    private final Runnable talkTick = new Runnable() { @Override public void run() {
        boolean t = talk != null && talk.getAsBoolean(); if (t != lastTalk) { lastTalk = t; js("kira.setTalk(" + t + ")"); }
        if (!failed) h.postDelayed(this, 90);
    } };
    private void fail(String why) {
        if (failed) return; failed = true; Log.w("Kira3D", "3D apagado: " + why);
        h.post(() -> { setVisibility(GONE); if (onFail != null) onFail.run(); });
    }
    /** Llama a la API JS (si todavía no carga, se forma y se manda al estar lista). */
    public void js(String code) {
        if (failed) return;
        h.post(() -> { if (!ready) { pending.append(code).append(';'); return; } evaluateJavascript(code, null); });
    }
    public static String q(String s) { return "'" + s.replace("\\", "").replace("'", "") + "'"; }

    /** ¿El toque cae sobre Kira? (caja que manda JS) Si sí, le pasa el toque al 3D. */
    public boolean tap(float nx, float ny) {
        if (!ready || failed) return false;
        if (nx < box[0] || nx > box[2] || ny < box[1] || ny > box[3]) return false;
        js("kira.tap(" + nx + "," + ny + ")"); return true;
    }
    @Override public boolean onTouchEvent(MotionEvent e) { return false; }      // los toques los maneja MainActivity → Stage

    private class Bridge {
        @JavascriptInterface public void log(String m) { Log.i("Kira3D", m); }
        @JavascriptInterface public void ready() { h.post(() -> { ready = true; Log.i("Kira3D", "listo"); if (pending.length() > 0) { evaluateJavascript(pending.toString(), null); pending.setLength(0); } }); }
        @JavascriptInterface public void error(String m) { Log.w("Kira3D", "error JS: " + m); fail(m); }
        @JavascriptInterface public void bbox(String s) {
            try { String[] p = s.split(","); for (int i = 0; i < 4; i++) box[i] = Float.parseFloat(p[i]); } catch (Exception ignored) { }
        }
    }
}
