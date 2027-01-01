package com.kiraai.app;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.util.Base64;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * Herramienta Kismet (2.4.0): herramienta real dentro de Kira, no un atajo al repo.
 * - Credenciales del servidor Kismet cifradas (Prefs) + prueba de conexión real.
 * - Panel en vivo contra la API REST del servidor (puerto 2501, Basic auth o API key).
 * - Escaneo Wi-Fi normal de este cel (sin root, no es modo monitor).
 * - Documentos completos offline en assets/kismet (lector interno).
 * - Llaves de Kira (Groq/Gemini/HF) con prueba.
 * La captura en modo monitor la hace un servidor Kismet externo; Kira se conecta a él.
 */
public class KismetToolsActivity extends Screen {
    private Prefs p;
    private EditText hostF, portF, userF, passF, apiKeyF;
    private TextView credStatus, panelOut, wifiOut, keysOut;
    private BroadcastReceiver scanReceiver;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); setup("📡 Herramientas Kismet");
        p = new Prefs(this);
        note("Herramienta Kismet dentro de Kira: te conectas a tu servidor Kismet con tus credenciales, ves su panel en vivo, escaneas el Wi-Fi de este cel y lees todos los documentos sin internet. La captura en modo monitor la hace el servidor Kismet (compu/Raspberry con antena); el cel no captura en modo monitor sin root.");

        // ---------- 1. Credenciales ----------
        body.addView(Ui.title(this, "🔐 Credenciales del servidor Kismet"));
        note("Servidor donde corre Kismet (su IP en tu red local). Contraseña y API key se guardan cifradas solo en tu cel. Como Kismet local suele ir por HTTP en tu red, la app permite HTTP para esta conexión: úsala solo en redes de confianza.");
        hostF = field("Servidor / IP (ej. 192.168.1.50)", p.str("kismet_host", ""), false);
        portF = field("Puerto (2501)", String.valueOf(p.num("kismet_port", 2501)), false);
        portF.setInputType(InputType.TYPE_CLASS_NUMBER);
        userF = field("Usuario de Kismet", p.str("kismet_user", ""), false);
        passF = field(savedHint("Contraseña de Kismet", "kismet_pass"), "", true);
        apiKeyF = field(savedHint("API key (opcional, en vez de contraseña)", "kismet_apikey"), "", true);
        credStatus = note("");
        refreshCredStatus();
        Button save = btn("💾 Guardar credenciales", 0xFF8A2BE2);
        save.setOnClickListener(v -> { if (saveCreds()) toast("Credenciales guardadas ✓"); refreshCredStatus(); });
        Button test = btn("🧪 Probar conexión", 0xFF2E7D32);
        test.setOnClickListener(v -> { saveCreds(); refreshCredStatus(); runPanel("Probar conexión", true); });
        Button wipe = btn("🗑 Borrar credenciales guardadas", 0xFF5A2436);
        wipe.setOnClickListener(v -> {
            p.setSecret("kismet_pass", ""); p.setSecret("kismet_apikey", "");
            p.put("kismet_host", ""); p.put("kismet_user", ""); p.put("kismet_port", 2501);
            hostF.setText(""); userF.setText(""); portF.setText("2501"); passF.setText(""); apiKeyF.setText("");
            passF.setHint("Contraseña de Kismet"); apiKeyF.setHint("API key (opcional, en vez de contraseña)");
            refreshCredStatus(); toast("Credenciales borradas");
        });

        // ---------- 2. Panel en vivo ----------
        body.addView(Ui.title(this, "📡 Panel en vivo del servidor"));
        note("Con las credenciales guardadas, directo a la API de tu Kismet. Todo se muestra aquí dentro, sin navegador.");
        panelBtn("🖥 Estado del sistema", "/system/status.json", "status");
        panelBtn("📶 Fuentes de datos", "/datasource/all_sources.json", "sources");
        panelBtn("📍 Puntos de acceso Wi-Fi", "/devices/views/phydot11_accesspoints/devices.json", "aps");
        panelBtn("🚨 Alertas", "/alerts/all_alerts.json", "alerts");
        panelOut = outBox("Aquí saldrá el resultado del panel.");

        // ---------- 3. Wi-Fi de este cel ----------
        body.addView(Ui.title(this, "📶 Wi-Fi de este cel"));
        note("Escaneo normal de Android (sin root): redes cercanas con señal, canal y seguridad. No es modo monitor ni captura paquetes; para eso está el servidor Kismet.");
        Button scan = btn("🔍 Escanear redes cercanas", 0xFF1565C0);
        scan.setOnClickListener(v -> startWifiScan());
        wifiOut = outBox("Toca «Escanear redes cercanas». Android pide permiso de ubicación/dispositivos cercanos para mostrar redes; si lo niegas, no puedo listarlas.");

        // ---------- 4. Documentos offline ----------
        body.addView(Ui.title(this, "📚 Documentos de Kismet (offline)"));
        note("Todos los documentos incluidos en la app: la documentación actual (kismet-web-docs) y la anterior (kismet-docs, deprecated). Se leen aquí dentro, con buscador, sin internet.");
        Button docs = btn("📚 Abrir documentos offline", 0xFF6A1B9A);
        docs.setOnClickListener(v -> startActivity(new Intent(this, KismetDocsActivity.class)));

        // ---------- 5. Credenciales de Kira ----------
        body.addView(Ui.title(this, "🔑 Credenciales de Kira"));
        keysOut = note("");
        refreshKeys();
        Button testKeys = btn("🧪 Probar llaves de Kira", 0xFF2E7D32);
        testKeys.setOnClickListener(v -> testKiraKeys(testKeys));

        note("Créditos: Kismet y su documentación son de kismetwireless (licencias incluidas en los documentos offline).");
    }

    // ---------- helpers UI ----------
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private String savedHint(String base, String secretName) {
        String s = p.secret(secretName);
        return s.isEmpty() ? base : "✓ guardada " + Prefs.mask(s) + " (pega otra para cambiarla)";
    }
    private EditText field(String hint, String value, boolean password) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setHintTextColor(0xFF9E8FB0); e.setTextColor(Color.WHITE); e.setTextSize(15); e.setSingleLine();
        e.setText(value);
        e.setBackground(Ui.round(0xFF221D29, Ui.dp(this, 10), Ui.dp(this, 1), 0xFF3A3145));
        int q = Ui.dp(this, 12); e.setPadding(q, q, q, q);
        e.setInputType(password
                ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        body.addView(e, Ui.lpm(this, -1, -2, 8));
        return e;
    }
    private Button btn(String label, int color) {
        Button b = Ui.button(this, label, color);
        body.addView(b, Ui.lpm(this, -1, -2, 8));
        return b;
    }
    private TextView outBox(String initial) {
        TextView t = Ui.text(this, initial, 13, Ui.TEXT);
        t.setTextIsSelectable(true);
        t.setBackground(Ui.round(0xFF171221, Ui.dp(this, 12), Ui.dp(this, 1), 0xFF3A3145));
        int q = Ui.dp(this, 12); t.setPadding(q, q, q, q);
        body.addView(t, Ui.lpm(this, -1, -2, 8));
        return t;
    }

    // ---------- credenciales ----------
    private boolean saveCreds() {
        boolean ok = true;
        p.put("kismet_host", hostF.getText().toString().trim());
        p.put("kismet_user", userF.getText().toString().trim());
        int port = 2501;
        try { port = Integer.parseInt(portF.getText().toString().trim()); } catch (Exception ignored) { }
        if (port < 1 || port > 65535) port = 2501;
        p.put("kismet_port", port); portF.setText(String.valueOf(port));
        String pass = passF.getText().toString();
        if (!pass.isEmpty()) { ok &= p.setSecret("kismet_pass", pass); passF.setText(""); passF.setHint(savedHint("Contraseña de Kismet", "kismet_pass")); }
        String key = Prefs.cleanKey(apiKeyF.getText().toString());
        if (!key.isEmpty()) { ok &= p.setSecret("kismet_apikey", key); apiKeyF.setText(""); apiKeyF.setHint(savedHint("API key (opcional, en vez de contraseña)", "kismet_apikey")); }
        if (!ok) toast("⚠️ No se pudo guardar, intenta otra vez");
        return ok;
    }
    private void refreshCredStatus() {
        String host = p.str("kismet_host", ""), user = p.str("kismet_user", "");
        String pass = p.secret("kismet_pass"), key = p.secret("kismet_apikey");
        if (host.isEmpty() && user.isEmpty() && pass.isEmpty() && key.isEmpty()) {
            credStatus.setText("Sin credenciales guardadas todavía.");
        } else {
            credStatus.setText("Guardado: servidor " + (host.isEmpty() ? "—" : host) + ":" + p.num("kismet_port", 2501)
                    + " · usuario " + (user.isEmpty() ? "—" : user)
                    + " · contraseña " + (pass.isEmpty() ? "no" : "✓ " + Prefs.mask(pass))
                    + " · API key " + (key.isEmpty() ? "no" : "✓ " + Prefs.mask(key)));
        }
    }
    private String baseUrl() {
        String host = p.str("kismet_host", "").trim();
        if (host.isEmpty()) return null;
        if (!host.startsWith("http://") && !host.startsWith("https://")) host = "http://" + host;
        while (host.endsWith("/")) host = host.substring(0, host.length() - 1);
        // si ya trae puerto en la URL, no agregar otro
        String afterScheme = host.substring(host.indexOf("://") + 3);
        if (!afterScheme.contains(":")) host = host + ":" + p.num("kismet_port", 2501);
        return host;
    }

    // ---------- cliente API Kismet ----------
    private static final class Resp { int code; String body = ""; }
    private Resp get(String path) throws Exception {
        String base = baseUrl();
        if (base == null) throw new IllegalStateException("Falta el servidor: escribe la IP/host de tu Kismet y guarda.");
        HttpURLConnection c = (HttpURLConnection) new URL(base + path).openConnection();
        c.setConnectTimeout(5000); c.setReadTimeout(8000);
        c.setRequestMethod("GET");
        String key = p.secret("kismet_apikey");
        if (!key.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + key);
        else {
            String user = p.str("kismet_user", ""), pass = p.secret("kismet_pass");
            if (!user.isEmpty() || !pass.isEmpty()) {
                String basic = Base64.encodeToString((user + ":" + pass).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                c.setRequestProperty("Authorization", "Basic " + basic);
            }
        }
        Resp r = new Resp();
        r.code = c.getResponseCode();
        InputStream in = r.code >= 200 && r.code < 400 ? c.getInputStream() : c.getErrorStream();
        if (in != null) {
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line; int total = 0;
                while ((line = br.readLine()) != null && total < 2000000) { sb.append(line).append('\n'); total += line.length(); }
            }
            r.body = sb.toString();
        }
        c.disconnect();
        return r;
    }
    private void panelBtn(String label, final String path, final String kind) {
        Button b = btn(label, 0xFF37474F);
        b.setOnClickListener(v -> { saveCreds(); runPanel(label, false, path, kind); });
    }
    private void runPanel(String label, boolean isTest) { runPanel(label, isTest, null, null); }
    private void runPanel(final String label, final boolean isTest, final String path, final String kind) {
        panelOut.setText("⏳ " + label + "…");
        new Thread(() -> {
            String out;
            try {
                if (isTest) {
                    Resp chk = get("/session/check_session");
                    if (chk.code == 401 || chk.code == 403) {
                        out = "❌ El servidor respondió pero rechazó las credenciales (HTTP " + chk.code + "). Revisa usuario/contraseña o la API key.";
                    } else if (chk.code < 200 || chk.code >= 400) {
                        out = "❌ El servidor respondió HTTP " + chk.code + " en /session/check_session.\n" + trim(chk.body, 400);
                    } else {
                        StringBuilder sb = new StringBuilder("✅ Conectado a tu Kismet (" + baseUrl() + "), credenciales aceptadas.");
                        try {
                            Resp st = get("/system/status.json");
                            if (st.code >= 200 && st.code < 400) sb.append("\n\n").append(summarizeStatus(st.body));
                        } catch (Exception ignored) { }
                        out = sb.toString();
                    }
                } else {
                    Resp r = get(path);
                    if (r.code == 401 || r.code == 403) out = "❌ Credenciales rechazadas (HTTP " + r.code + "). Revisa usuario/contraseña o API key y vuelve a probar la conexión.";
                    else if (r.code < 200 || r.code >= 400) out = "❌ HTTP " + r.code + " en " + path + "\n" + trim(r.body, 500);
                    else out = summarize(kind, r.body);
                }
            } catch (Exception e) {
                out = "❌ No pude conectar: " + friendlyError(e) + "\nRevisa que Kismet esté corriendo, la IP/puerto, y que el cel esté en la misma red.";
            }
            final String f = out;
            runOnUiThread(() -> panelOut.setText(f));
        }).start();
    }
    private String friendlyError(Exception e) {
        String m = e.getMessage();
        if (e instanceof IllegalStateException && m != null) return m;
        String n = e.getClass().getSimpleName();
        if (n.contains("UnknownHost")) return "no se encontró ese servidor (IP/host mal escrito o sin red).";
        if (n.contains("ConnectException")) return "conexión rechazada (Kismet apagado o puerto equivocado).";
        if (n.contains("SocketTimeout")) return "se agotó el tiempo de espera (servidor lejos, apagado o firewall).";
        if (n.contains("SSL")) return "error TLS/HTTPS: si tu Kismet es HTTP local, escribe el host sin https://.";
        return n + (m == null ? "" : ": " + m);
    }
    private String trim(String s, int max) {
        if (s == null) return "";
        s = s.trim();
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    // ---------- resúmenes JSON (genéricos: la API usa claves kismet.*) ----------
    private String summarize(String kind, String body) {
        try {
            if ("status".equals(kind)) return summarizeStatus(body);
            JSONArray arr = new JSONArray(body);
            if ("sources".equals(kind)) return summarizeList(arr, "Fuentes de datos", new String[]{"name", "type", "interface", "uuid", "running", "packets"});
            if ("aps".equals(kind)) return summarizeList(arr, "Puntos de acceso", new String[]{"ssid", "macaddr", "channel", "signal", "rssi", "encryption", "type"});
            if ("alerts".equals(kind)) return summarizeList(arr, "Alertas", new String[]{"header", "text", "severity", "class", "time"});
            return trim(body, 3000);
        } catch (Exception e) {
            return "Respuesta del servidor (no la pude resumir como JSON):\n" + trim(body, 3000);
        }
    }
    private String summarizeStatus(String body) throws Exception {
        JSONObject o = new JSONObject(body);
        StringBuilder sb = new StringBuilder("🖥 Estado del sistema\n");
        String[] wanted = {"version", "hostname", "server", "uptime", "devices", "packets", "datasources", "memory", "cpu", "time"};
        int shown = 0;
        for (String w : wanted) {
            String v = findValue(o, w);
            if (v != null && !v.isEmpty()) { sb.append("• ").append(w).append(": ").append(trim(v, 120)).append('\n'); shown++; }
        }
        if (shown == 0) {
            Iterator<String> it = o.keys();
            while (it.hasNext() && shown < 15) {
                String k = it.next();
                Object v = o.opt(k);
                if (v instanceof JSONObject || v instanceof JSONArray) continue;
                sb.append("• ").append(k).append(": ").append(trim(String.valueOf(v), 120)).append('\n'); shown++;
            }
        }
        return sb.toString().trim();
    }
    private String summarizeList(JSONArray arr, String title, String[] fields) {
        StringBuilder sb = new StringBuilder();
        sb.append(title).append(": ").append(arr.length()).append(" en total");
        if (arr.length() > 30) sb.append(" (muestro 30)");
        sb.append("\n");
        for (int i = 0; i < Math.min(arr.length(), 30); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) { sb.append("• ").append(trim(String.valueOf(arr.opt(i)), 140)).append('\n'); continue; }
            List<String> parts = new ArrayList<>();
            for (String f : fields) {
                String v = findValue(o, f);
                if (v != null && !v.isEmpty() && !"0".equals(v)) parts.add(f + "=" + trim(v, 60));
            }
            if (parts.isEmpty()) parts.add(trim(o.toString(), 160));
            sb.append("• ").append(String.join(" · ", parts)).append('\n');
        }
        return sb.toString().trim();
    }
    /** Busca recursivamente la primera clave que contenga el fragmento (p. ej. "ssid"). */
    private String findValue(Object node, String fragment) {
        if (node instanceof JSONObject) {
            JSONObject o = (JSONObject) node;
            Iterator<String> it = o.keys();
            List<String> keys = new ArrayList<>();
            while (it.hasNext()) keys.add(it.next());
            for (String k : keys) {
                if (k.toLowerCase(Locale.US).contains(fragment)) {
                    Object v = o.opt(k);
                    if (v != null && !(v instanceof JSONObject) && !(v instanceof JSONArray)) return String.valueOf(v);
                }
            }
            for (String k : keys) {
                String v = findValue(o.opt(k), fragment);
                if (v != null && !v.isEmpty()) return v;
            }
        } else if (node instanceof JSONArray) {
            JSONArray a = (JSONArray) node;
            for (int i = 0; i < a.length(); i++) {
                String v = findValue(a.opt(i), fragment);
                if (v != null && !v.isEmpty()) return v;
            }
        }
        return null;
    }

    // ---------- Wi-Fi de este cel ----------
    private void startWifiScan() {
        String perm = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.NEARBY_WIFI_DEVICES : Manifest.permission.ACCESS_FINE_LOCATION;
        if (checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
            wifiOut.setText("Android pide permiso para listar redes Wi-Fi cercanas. Acéptalo y vuelve a tocar Escanear.");
            requestPermissions(new String[]{perm, Manifest.permission.ACCESS_FINE_LOCATION}, 77);
            return;
        }
        doWifiScan();
    }
    @Override public void onRequestPermissionsResult(int rq, String[] perms, int[] grants) {
        super.onRequestPermissionsResult(rq, perms, grants);
        if (rq != 77) return;
        boolean ok = false;
        for (int g : grants) if (g == PackageManager.PERMISSION_GRANTED) ok = true;
        if (ok) doWifiScan();
        else wifiOut.setText("❌ Permiso negado: sin ese permiso Android no deja listar redes cercanas. Puedes darlo en Ajustes del cel → Apps → Kira → Permisos.");
    }
    private void doWifiScan() {
        final WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm == null) { wifiOut.setText("❌ Este cel no reportó servicio Wi-Fi."); return; }
        if (!wm.isWifiEnabled()) { wifiOut.setText("❌ El Wi-Fi está apagado. Enciéndelo y vuelve a escanear."); return; }
        wifiOut.setText("⏳ Escaneando redes cercanas…");
        if (scanReceiver != null) { try { unregisterReceiver(scanReceiver); } catch (Exception ignored) { } }
        scanReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                try { unregisterReceiver(this); } catch (Exception ignored) { }
                boolean ok = i.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false);
                showWifi(wm, ok);
            }
        };
        registerReceiver(scanReceiver, new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION));
        boolean started;
        try { started = wm.startScan(); } catch (Exception e) { started = false; }
        if (!started) showWifi(wm, false);
    }
    private void showWifi(WifiManager wm, boolean updated) {
        StringBuilder sb = new StringBuilder();
        try {
            WifiInfo info = wm.getConnectionInfo();
            if (info != null && info.getNetworkId() != -1) {
                sb.append("Conectado a: ").append(cleanSsid(info.getSSID()))
                        .append(" · ").append(info.getRssi()).append(" dBm")
                        .append(" · ").append(info.getFrequency()).append(" MHz (canal ").append(channel(info.getFrequency())).append(")\n\n");
            }
        } catch (Exception ignored) { }
        List<ScanResult> results;
        try { results = wm.getScanResults(); } catch (Exception e) { results = null; }
        if (results == null || results.isEmpty()) {
            sb.append("No salieron redes. Puede ser que Android limite escaneos seguidos, que la ubicación del cel esté apagada, o que falte permiso. Espera un poco y reintenta.");
            wifiOut.setText(sb.toString());
            return;
        }
        Collections.sort(results, (a, b) -> Integer.compare(b.level, a.level));
        sb.append("Redes cercanas: ").append(results.size());
        if (!updated) sb.append(" (últimos resultados guardados; Android limitó un escaneo nuevo)");
        sb.append("\n");
        for (int i = 0; i < Math.min(results.size(), 40); i++) {
            ScanResult r = results.get(i);
            sb.append("• ").append(r.SSID == null || r.SSID.isEmpty() ? "(oculta)" : r.SSID)
                    .append(" · ").append(r.level).append(" dBm")
                    .append(" · canal ").append(channel(r.frequency))
                    .append(" (").append(r.frequency).append(" MHz)")
                    .append(" · ").append(security(r.capabilities))
                    .append("\n  ").append(r.BSSID).append('\n');
        }
        wifiOut.setText(sb.toString().trim());
    }
    private String cleanSsid(String s) {
        if (s == null || s.isEmpty() || "<unknown ssid>".equals(s)) return "(SSID no disponible sin permiso de ubicación)";
        return s.replace("\"", "");
    }
    private int channel(int freq) {
        if (freq >= 2412 && freq <= 2472) return (freq - 2407) / 5;
        if (freq == 2484) return 14;
        if (freq >= 5000 && freq < 5900) return (freq - 5000) / 5;
        if (freq >= 5955) return (freq - 5950) / 5;
        return 0;
    }
    private String security(String cap) {
        if (cap == null) return "?";
        if (cap.contains("WPA3") || cap.contains("SAE")) return "WPA3";
        if (cap.contains("WPA2")) return "WPA2";
        if (cap.contains("WPA")) return "WPA";
        if (cap.contains("WEP")) return "WEP";
        return "abierta";
    }

    // ---------- llaves de Kira ----------
    private void refreshKeys() {
        List<String> groq = p.keys("groq"), gem = p.geminiKeys();
        String hf = p.secret("hf_token");
        StringBuilder sb = new StringBuilder();
        sb.append("Groq: ").append(groq.size()).append(" llave(s)");
        for (String k : groq) sb.append(" · ").append(Prefs.mask(k));
        sb.append("\nGemini: ").append(gem.size()).append(" llave(s)");
        for (String k : gem) sb.append(" · ").append(Prefs.mask(k));
        sb.append("\nHugging Face: ").append(hf.isEmpty() ? "sin token" : "✓ " + Prefs.mask(hf));
        sb.append("\nSe guardan cifradas solo en tu cel (Ajustes para cambiarlas).");
        keysOut.setText(sb.toString());
    }
    private void testKiraKeys(final Button b) {
        b.setEnabled(false); b.setText("Probando llaves…");
        new Thread(() -> {
            StringBuilder sb = new StringBuilder();
            for (String[] pv : Ai.OPENAI_PROVS) {
                List<String> ks = p.keys(pv[0]);
                for (int i = 0; i < ks.size(); i++) {
                    String r = Ai.testKey(pv[0], ks.get(i));
                    sb.append(pv[1]).append(ks.size() > 1 ? " " + (i + 1) : "").append(": ").append(r == null ? "✅ sirve" : "❌ " + r).append('\n');
                }
            }
            List<String> g = p.geminiKeys();
            for (int i = 0; i < g.size(); i++) {
                String r = Ai.testKey("gemini", g.get(i));
                sb.append("Gemini ").append(i + 1).append(": ").append(r == null ? "✅ sirve" : "❌ " + r).append('\n');
            }
            String hf = p.secret("hf_token");
            if (!hf.isEmpty()) sb.append("Hugging Face: ").append(testHf(hf)).append('\n');
            if (sb.length() == 0) sb.append("No hay llaves guardadas todavía. Agrégalas en Ajustes de Kira.");
            final String out = sb.toString().trim();
            runOnUiThread(() -> { b.setEnabled(true); b.setText("🧪 Probar llaves de Kira"); keysOut.setText(out); refreshKeysAppend(out); });
        }).start();
    }
    private void refreshKeysAppend(String testOut) {
        // deja visible el resultado de la prueba debajo del resumen de llaves
        String cur = keysOut.getText().toString();
        keysOut.setText(cur + "\n\nResultado de la prueba:\n" + testOut);
    }
    private String testHf(String token) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL("https://huggingface.co/api/whoami-v2").openConnection();
            c.setConnectTimeout(5000); c.setReadTimeout(8000);
            c.setRequestProperty("Authorization", "Bearer " + token);
            int code = c.getResponseCode(); c.disconnect();
            if (code == 200) return "✅ sirve";
            if (code == 401 || code == 403) return "❌ token inválido";
            return "❌ error " + code;
        } catch (Exception e) { return "❌ sin internet"; }
    }

    @Override protected void onDestroy() {
        if (scanReceiver != null) { try { unregisterReceiver(scanReceiver); } catch (Exception ignored) { } }
        super.onDestroy();
    }
}
