package com.kiraai.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

/** v1.9.2: el Paperclip REAL (paperclipai/paperclip) corriendo en la compu, abierto dentro de Cielo por su link HTTPS. */
public class PaperclipWebActivity extends Activity {
    static final String DEFAULT_URL = "https://apart-greatly-guarantees-liked.trycloudflare.com";
    WebView web; ProgressBar prog; TextView err;

    String url() {
        String u = new Prefs(this).str("paperclip_url", "").trim();
        return u.isEmpty() ? DEFAULT_URL : u;
    }

    static String norm(String u) {
        u = u == null ? "" : u.trim();
        if (u.isEmpty()) return "";
        if (!u.matches("(?i)^https?://.*")) u = "https://" + u;
        return u;
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = Ui.col(this); root.setBackgroundColor(Ui.BG);

        LinearLayout bar = Ui.row(this); bar.setBackgroundColor(Ui.BAR);
        int p = Ui.dp(this, 6); bar.setPadding(p, p, p, p);
        TextView title = Ui.text(this, "🏢 Paperclip", 16, Color.WHITE); title.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 4), 0);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(btn("↻", "Recargar", () -> { err.setVisibility(View.GONE); web.reload(); }));
        bar.addView(btn("🔗 URL", "Cambiar URL", this::editUrl));
        bar.addView(btn("🌐", "Abrir en navegador", () -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url()))); } catch (Exception e) { Toast.makeText(this, "No hay navegador", Toast.LENGTH_SHORT).show(); }
        }));
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        prog = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); prog.setMax(100);
        root.addView(prog, new LinearLayout.LayoutParams(-1, Ui.dp(this, 3)));

        FrameLayout frame = new FrameLayout(this);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        s.setMediaPlaybackRequiresUserGesture(false);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setBackgroundColor(Color.WHITE);

        err = Ui.text(this, "", 15, Color.WHITE); err.setGravity(Gravity.CENTER); err.setBackgroundColor(0xEE1A1024); err.setPadding(Ui.dp(this, 24), 0, Ui.dp(this, 24), 0); err.setVisibility(View.GONE);
        err.setOnClickListener(v -> { err.setVisibility(View.GONE); web.loadUrl(url()); });

        web.setWebViewClient(new WebViewClient() {
            @Override public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError e) {
                if (req != null && req.isForMainFrame()) {
                    err.setText("No se pudo abrir Paperclip 😕\n\nPuede que el link haya cambiado (si se reinició la compu) o que no haya internet.\n\nToca 🔗 URL para pegar el link nuevo, o toca aquí para reintentar.");
                    err.setVisibility(View.VISIBLE);
                }
            }
            @Override public void onPageFinished(WebView v, String u) { CookieManager.getInstance().flush(); }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int n) { prog.setProgress(n); prog.setVisibility(n >= 100 ? View.GONE : View.VISIBLE); }
        });
        frame.addView(web, new FrameLayout.LayoutParams(-1, -1));
        frame.addView(err, new FrameLayout.LayoutParams(-1, -1));
        root.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        web.loadUrl(url());
    }

    TextView btn(String label, String desc, Runnable r) {
        TextView t = Ui.text(this, label, 15, Color.WHITE); t.setContentDescription(desc);
        t.setGravity(Gravity.CENTER); t.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        Ui.ripple(t, 0x33FFFFFF, Ui.dp(this, 12));
        t.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.leftMargin = Ui.dp(this, 4); t.setLayoutParams(lp);
        return t;
    }

    void editUrl() {
        final EditText in = new EditText(this); in.setSingleLine(true); in.setText(url()); in.setSelection(in.getText().length());
        in.setHint("https://...");
        new AlertDialog.Builder(this).setTitle("🔗 URL de Paperclip")
            .setMessage("Pega aquí el link nuevo si cambió. Déjalo vacío para volver al link original.")
            .setView(in)
            .setPositiveButton("Abrir", (d, w) -> {
                String u = norm(in.getText().toString());
                new Prefs(this).put("paperclip_url", u);
                err.setVisibility(View.GONE);
                web.loadUrl(url());
            })
            .setNeutralButton("Original", (d, w) -> { new Prefs(this).put("paperclip_url", ""); err.setVisibility(View.GONE); web.loadUrl(url()); })
            .setNegativeButton("Cancelar", null).show();
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    @Override protected void onPause() { super.onPause(); if (web != null) web.onPause(); CookieManager.getInstance().flush(); }
    @Override protected void onResume() { super.onResume(); if (web != null) web.onResume(); }
    @Override protected void onDestroy() {
        if (web != null) { ((ViewGroup) web.getParent()).removeView(web); web.destroy(); web = null; }
        super.onDestroy();
    }
}
