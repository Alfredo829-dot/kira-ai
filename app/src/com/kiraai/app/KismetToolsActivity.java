package com.kiraai.app;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.DhcpInfo;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.Base64;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Herramienta Kismet (2.6.0): modo SOLO CEL como base (sin servidor, sin root
 * y sin Shizuku funciona todo lo de 2.5.0), más panel de seguridad de tu
 * propio Wi-Fi y un modo privilegiado OPCIONAL con Shizuku/root para vigilar
 * mejor tu red (MACs reales, interfaces, tcpdump si existe). Es para tu red,
 * a la que estás conectado por las buenas; no es para redes ajenas.
 * El servidor Kismet externo sigue opcional, apagado por defecto.
 * Límites honestos: sin modo monitor garantizado (depende del hardware/driver)
 * y sin ver el contenido del tráfico de otros dispositivos.
 */
public class KismetToolsActivity extends Screen {
    private Prefs p;
    private EditText hostF, portF, userF, passF, apiKeyF;
    private TextView credStatus, panelOut, wifiOut, btOut, lanOut, capOut, keysOut;
    private TextView secOut, privOut;
    private BroadcastReceiver scanReceiver;
    private BluetoothLeScanner bleScanner;
    private ScanCallback bleCallback;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean bleScanning = false, lanScanning = false, secScanning = false;
    private boolean rootReady = false, privBusy = false;
    private final List<Device> lastDevices = new ArrayList<>();
    private String rootPcapPath = "";
    private rikka.shizuku.Shizuku.OnRequestPermissionResultListener shizukuPermListener;
    private rikka.shizuku.Shizuku.OnBinderReceivedListener shizukuBinderListener;

    /** Un dispositivo visto en tu red local (panel de seguridad). */
    private static final class Device {
        String ip = "", mac = "", host = "";
        final List<Integer> ports = new ArrayList<>();
        boolean self = false, gateway = false;
        long firstSeen = 0, lastSeen = 0;
        String key() { return !mac.isEmpty() ? "mac:" + mac : "ip:" + ip + "|" + host; }
        String altKey() { return "ip:" + ip + "|" + host; }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); setup("📡 Herramientas Kismet");
        p = new Prefs(this);
        note("📱 Modo solo cel: todo esto funciona con tu teléfono, sin servidor, sin root y sin Shizuku. Si tienes Shizuku o root, el modo privilegiado opcional te deja vigilar tu Wi-Fi más a fondo. El servidor Kismet es opcional y está hasta abajo, apagado.");

        // ---------- 0. Panel de seguridad de mi Wi-Fi ----------
        body.addView(Ui.title(this, "🛡️ Seguridad de mi Wi-Fi"));
        note("Control de TU red, a la que estás conectado por las buenas: qué dispositivos hay, cuáles no reconoces, puertos sensibles abiertos y desde cuándo se ve cada uno. Funciona sin root; con Shizuku/root además salen las MAC reales.");
        Button sec = btn(body, "🛡️ Escanear mi Wi-Fi (seguridad)", 0xFF2E7D32);
        sec.setOnClickListener(v -> startSecurityScan(sec));
        Button mine = btn(body, "✅ Estos son los míos (marcar conocidos)", 0xFF00695C);
        mine.setOnClickListener(v -> markMine());
        Button secShare = btn(body, "📤 Compartir reporte de seguridad", 0xFF6A1B9A);
        secShare.setOnClickListener(v -> shareSecurity());
        Button forget = btn(body, "🗑 Olvidar dispositivos conocidos", 0xFF5A2436);
        forget.setOnClickListener(v -> {
            p.put("kismet_known_devices", "[]");
            toast("Lista de conocidos borrada; el próximo escaneo marcará todo como desconocido");
            if (!lastDevices.isEmpty()) renderSecurity(false);
        });
        secOut = outBox(body, savedOr("kismet_last_security",
                "Toca «Escanear mi Wi-Fi». La primera vez marca «Estos son los míos» y después te aviso si aparece un dispositivo nuevo."));

        // ---------- 0b. Modo privilegiado opcional (Shizuku / root) ----------
        body.addView(Ui.title(this, "⚡ Modo privilegiado (opcional)"));
        note("Shizuku y root NO son necesarios: son un extra para ver más de tu propia red (MACs reales con ip neigh, interfaces, ping a tu módem, sockets, y con root + tcpdump capturar tu interfaz Wi-Fi). Solo comandos fijos de lectura, sin consola libre.");
        Button shPerm = btn(body, "⚡ Pedir permiso Shizuku", 0xFF283593);
        shPerm.setOnClickListener(v -> requestShizuku());
        Button shRun = btn(body, "🔍 Revisar mi red con Shizuku", 0xFF1565C0);
        shRun.setOnClickListener(v -> privReview(false));
        Button rootTest = btn(body, "👑 Probar root", 0xFF6A1B9A);
        rootTest.setOnClickListener(v -> testRoot());
        Button rootRun = btn(body, "🔍 Revisar mi red con root", 0xFF4A148C);
        rootRun.setOnClickListener(v -> privReview(true));
        Button rootCap = btn(body, "🦈 Captura root con tcpdump (15 s)", 0xFFAD1457);
        rootCap.setOnClickListener(v -> rootTcpdump(rootCap));
        Button rootShare = btn(body, "📤 Compartir captura root (.pcap)", 0xFF37474F);
        rootShare.setOnClickListener(v -> shareRootPcap());
        privOut = outBox(body, "");
        refreshPrivStatus();
        shizukuPermListener = (requestCode, grantResult) -> runOnUiThread(() -> {
            refreshPrivStatus();
            toast(grantResult == PackageManager.PERMISSION_GRANTED
                    ? "Shizuku: permiso aceptado ✓" : "Shizuku: permiso negado");
        });
        shizukuBinderListener = () -> runOnUiThread(this::refreshPrivStatus);
        try {
            rikka.shizuku.Shizuku.addRequestPermissionResultListener(shizukuPermListener);
            rikka.shizuku.Shizuku.addBinderReceivedListenerSticky(shizukuBinderListener);
        } catch (Throwable ignored) { }

        // ---------- 1. Wi-Fi de este cel ----------
        body.addView(Ui.title(this, "📶 Wi-Fi de este cel"));
        note("Redes cercanas con señal, canal, banda y seguridad, más el canal que te conviene. Escaneo normal de Android: no es modo monitor ni captura paquetes.");
        Button conn = btn(body, "📡 Ver mi conexión", 0xFF37474F);
        conn.setOnClickListener(v -> wifiOut.setText(connectionInfo()));
        Button scan = btn(body, "🔍 Escanear redes cercanas", 0xFF1565C0);
        scan.setOnClickListener(v -> startWifiScan());
        wifiOut = outBox(body, savedOr("kismet_last_wifi",
                "Toca «Escanear redes cercanas». Android pide permiso de ubicación/dispositivos cercanos para mostrar redes; si lo niegas, no puedo listarlas."));

        // ---------- 2. Bluetooth cercano ----------
        body.addView(Ui.title(this, "🔵 Bluetooth cercano"));
        note("Dispositivos Bluetooth LE que estén anunciándose cerca de ti, más los que ya tienes vinculados.");
        Button bt = btn(body, "🔍 Escanear Bluetooth (8 s)", 0xFF283593);
        bt.setOnClickListener(v -> startBleScan());
        btOut = outBox(body, savedOr("kismet_last_bt", "Toca «Escanear Bluetooth». Android pide permiso de dispositivos cercanos."));

        // ---------- 3. Dispositivos en tu red ----------
        body.addView(Ui.title(this, "🏠 Dispositivos en tu red"));
        note("Busca equipos conectados a tu misma Wi-Fi y qué puertos comunes tienen abiertos. Úsalo solo en tu red.");
        Button lan = btn(body, "🔍 Buscar dispositivos en mi red", 0xFF00695C);
        lan.setOnClickListener(v -> startLanScan(lan));
        lanOut = outBox(body, savedOr("kismet_last_lan", "Toca «Buscar dispositivos en mi red». Tarda unos segundos."));

        // ---------- 4. Captura de paquetes sin root (tipo SharkDroid) ----------
        body.addView(Ui.title(this, "🦈 Captura de paquetes (sin root)"));
        note("Como SharkDroid pero sin root: una VPN local captura el tráfico de ESTE cel, lo guarda en .pcap y lo reenvía para que no te quedes sin internet (UDP/DNS y TCP; Kira sale directo, fuera del túnel). No es modo monitor: no ve tráfico de otros dispositivos, y el contenido TLS/QUIC va cifrado (se ven IPs, puertos y DNS, no el contenido). IPv6 e ICMP no se reenvían durante la captura.");
        Button capStart = btn(body, "▶️ Iniciar captura", 0xFFAD1457);
        capStart.setOnClickListener(v -> startCapture());
        Button capStop = btn(body, "⏹ Detener captura", 0xFF5A2436);
        capStop.setOnClickListener(v -> {
            startService(new Intent(this, KismetVpnService.class).setAction(KismetVpnService.ACTION_STOP));
            handler.postDelayed(this::refreshCaptureStatus, 600);
        });
        Button capShare = btn(body, "📤 Compartir .pcap", 0xFF6A1B9A);
        capShare.setOnClickListener(v -> sharePcap());
        Button capOpen = btn(body, "📂 Abrir captura .pcap / .pcapng", 0xFF37474F);
        capOpen.setOnClickListener(v -> openPcapPicker());
        capOut = outBox(body, "");
        refreshCaptureStatus();
        handler.postDelayed(captureTicker, 1000);

        // ---------- 5. Historial y reporte ----------
        body.addView(Ui.title(this, "💾 Historial y reporte"));
        note("Tu último escaneo Wi-Fi, Bluetooth y de red se guardan en el cel con fecha y se ven al abrir la herramienta.");
        Button share = btn(body, "📤 Compartir reporte", 0xFF6A1B9A);
        share.setOnClickListener(v -> shareReport());

        // ---------- 6. Documentos offline ----------
        body.addView(Ui.title(this, "📚 Documentos de Kismet (offline)"));
        note("Todos los documentos incluidos en la app: la documentación actual (kismet-web-docs) y la anterior (kismet-docs, deprecated). Se leen aquí dentro, con buscador, sin internet.");
        Button docs = btn(body, "📚 Abrir documentos offline", 0xFF6A1B9A);
        docs.setOnClickListener(v -> startActivity(new Intent(this, KismetDocsActivity.class)));

        // ---------- 7. Credenciales de Kira ----------
        body.addView(Ui.title(this, "🔑 Credenciales de Kira"));
        keysOut = note("");
        refreshKeys();
        Button testKeys = btn(body, "🧪 Probar llaves de Kira", 0xFF2E7D32);
        testKeys.setOnClickListener(v -> testKiraKeys(testKeys));

        // ---------- 8. Servidor opcional (apagado por defecto) ----------
        body.addView(Ui.title(this, "🖥 Servidor Kismet (opcional)"));
        note("Solo si tienes una compu/Raspberry con Kismet corriendo. Si no tienes servidor, déjalo apagado: todo lo de arriba funciona solo con tu cel.");
        Switch sw = new Switch(this);
        sw.setText("Tengo un servidor Kismet");
        sw.setTextColor(Color.WHITE); sw.setTextSize(16);
        boolean hasServer = p.flag("kismet_has_server", false);
        sw.setChecked(hasServer);
        body.addView(sw, Ui.lpm(this, -1, -2, 8));
        final LinearLayout serverBox = Ui.col(this);
        body.addView(serverBox);
        serverBox.setVisibility(hasServer ? View.VISIBLE : View.GONE);
        sw.setOnCheckedChangeListener((v, on) -> {
            p.put("kismet_has_server", on);
            serverBox.setVisibility(on ? View.VISIBLE : View.GONE);
        });
        buildServerSection(serverBox);

        note("Créditos: Kismet y su documentación son de kismetwireless (licencias incluidas en los documentos offline).");
    }

    private void buildServerSection(LinearLayout box) {
        box.addView(Ui.title(this, "🔐 Credenciales del servidor Kismet"));
        noteIn(box, "Servidor donde corre Kismet (su IP en tu red local). Contraseña y API key se guardan cifradas solo en tu cel. Como Kismet local suele ir por HTTP en tu red, la app permite HTTP para esta conexión: úsala solo en redes de confianza.");
        hostF = field(box, "Servidor / IP (ej. 192.168.1.50)", p.str("kismet_host", ""), false);
        portF = field(box, "Puerto (2501)", String.valueOf(p.num("kismet_port", 2501)), false);
        portF.setInputType(InputType.TYPE_CLASS_NUMBER);
        userF = field(box, "Usuario de Kismet", p.str("kismet_user", ""), false);
        passF = field(box, savedHint("Contraseña de Kismet", "kismet_pass"), "", true);
        apiKeyF = field(box, savedHint("API key (opcional, en vez de contraseña)", "kismet_apikey"), "", true);
        credStatus = noteIn(box, "");
        refreshCredStatus();
        Button save = btn(box, "💾 Guardar credenciales", 0xFF8A2BE2);
        save.setOnClickListener(v -> { if (saveCreds()) toast("Credenciales guardadas ✓"); refreshCredStatus(); });
        Button test = btn(box, "🧪 Probar conexión", 0xFF2E7D32);
        test.setOnClickListener(v -> { saveCreds(); refreshCredStatus(); runPanel("Probar conexión", true); });
        Button wipe = btn(box, "🗑 Borrar credenciales guardadas", 0xFF5A2436);
        wipe.setOnClickListener(v -> {
            p.setSecret("kismet_pass", ""); p.setSecret("kismet_apikey", "");
            p.put("kismet_host", ""); p.put("kismet_user", ""); p.put("kismet_port", 2501);
            hostF.setText(""); userF.setText(""); portF.setText("2501"); passF.setText(""); apiKeyF.setText("");
            passF.setHint("Contraseña de Kismet"); apiKeyF.setHint("API key (opcional, en vez de contraseña)");
            refreshCredStatus(); toast("Credenciales borradas");
        });

        box.addView(Ui.title(this, "📡 Panel en vivo del servidor"));
        noteIn(box, "Con las credenciales guardadas, directo a la API de tu Kismet. Todo se muestra aquí dentro, sin navegador.");
        panelBtn(box, "🖥 Estado del sistema", "/system/status.json", "status");
        panelBtn(box, "📶 Fuentes de datos", "/datasource/all_sources.json", "sources");
        panelBtn(box, "📍 Puntos de acceso Wi-Fi", "/devices/views/phydot11_accesspoints/devices.json", "aps");
        panelBtn(box, "🚨 Alertas", "/alerts/all_alerts.json", "alerts");
        panelOut = outBox(box, "Aquí saldrá el resultado del panel.");
    }

    // ---------- helpers UI ----------
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private String savedOr(String key, String fallback) {
        String s = p.str(key, "");
        return s.isEmpty() ? fallback : s;
    }
    private String now() {
        return new SimpleDateFormat("d MMM yyyy, HH:mm", Locale.forLanguageTag("es")).format(new Date());
    }
    private String savedHint(String base, String secretName) {
        String s = p.secret(secretName);
        return s.isEmpty() ? base : "✓ guardada " + Prefs.mask(s) + " (pega otra para cambiarla)";
    }
    private TextView noteIn(LinearLayout parent, String s) {
        TextView t = Ui.text(this, s, 14, Ui.MUTED);
        t.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        parent.addView(t);
        return t;
    }
    private EditText field(LinearLayout parent, String hint, String value, boolean password) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setHintTextColor(0xFF9E8FB0); e.setTextColor(Color.WHITE); e.setTextSize(15); e.setSingleLine();
        e.setText(value);
        e.setBackground(Ui.round(0xFF221D29, Ui.dp(this, 10), Ui.dp(this, 1), 0xFF3A3145));
        int q = Ui.dp(this, 12); e.setPadding(q, q, q, q);
        e.setInputType(password
                ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        parent.addView(e, Ui.lpm(this, -1, -2, 8));
        return e;
    }
    private Button btn(LinearLayout parent, String label, int color) {
        Button b = Ui.button(this, label, color);
        parent.addView(b, Ui.lpm(this, -1, -2, 8));
        return b;
    }
    private TextView outBox(LinearLayout parent, String initial) {
        TextView t = Ui.text(this, initial, 13, Ui.TEXT);
        t.setTextIsSelectable(true);
        t.setBackground(Ui.round(0xFF171221, Ui.dp(this, 12), Ui.dp(this, 1), 0xFF3A3145));
        int q = Ui.dp(this, 12); t.setPadding(q, q, q, q);
        parent.addView(t, Ui.lpm(this, -1, -2, 8));
        return t;
    }

    // ---------- Wi-Fi de este cel ----------
    private WifiManager wifiManager() {
        return (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
    }
    private String ipStr(int ip) {
        return (ip & 0xFF) + "." + ((ip >> 8) & 0xFF) + "." + ((ip >> 16) & 0xFF) + "." + ((ip >> 24) & 0xFF);
    }
    private String connectionInfo() {
        WifiManager wm = wifiManager();
        if (wm == null) return "❌ Este cel no reportó servicio Wi-Fi.";
        if (!wm.isWifiEnabled()) return "❌ El Wi-Fi está apagado. Enciéndelo para ver tu conexión y escanear.";
        StringBuilder sb = new StringBuilder("📡 Tu conexión\n");
        try {
            WifiInfo info = wm.getConnectionInfo();
            if (info == null || info.getNetworkId() == -1) {
                sb.append("No estás conectado a ninguna red Wi-Fi.\n");
            } else {
                sb.append("Red: ").append(cleanSsid(info.getSSID())).append('\n');
                if (info.getBSSID() != null) sb.append("BSSID: ").append(info.getBSSID()).append('\n');
                sb.append("Señal: ").append(bars(info.getRssi())).append(' ').append(info.getRssi()).append(" dBm\n");
                sb.append("Frecuencia: ").append(info.getFrequency()).append(" MHz (").append(band(info.getFrequency()))
                        .append(", canal ").append(channel(info.getFrequency())).append(")\n");
                if (info.getLinkSpeed() > 0) sb.append("Velocidad de enlace: ").append(info.getLinkSpeed()).append(" Mbps\n");
                if (Build.VERSION.SDK_INT >= 29) {
                    if (info.getTxLinkSpeedMbps() > 0) sb.append("Subida (TX): ").append(info.getTxLinkSpeedMbps()).append(" Mbps\n");
                    if (info.getRxLinkSpeedMbps() > 0) sb.append("Bajada (RX): ").append(info.getRxLinkSpeedMbps()).append(" Mbps\n");
                }
            }
            DhcpInfo d = wm.getDhcpInfo();
            if (d != null && d.ipAddress != 0) {
                sb.append("Tu IP: ").append(ipStr(d.ipAddress)).append('\n');
                if (d.gateway != 0) sb.append("Puerta de enlace: ").append(ipStr(d.gateway)).append('\n');
                if (d.dns1 != 0) sb.append("DNS: ").append(ipStr(d.dns1));
                if (d.dns2 != 0) sb.append(", ").append(ipStr(d.dns2));
                if (d.dns1 != 0) sb.append('\n');
                if (d.netmask != 0) sb.append("Máscara: ").append(ipStr(d.netmask)).append('\n');
            }
        } catch (Exception e) {
            sb.append("No pude leer todo: ").append(e.getClass().getSimpleName())
                    .append(". Android a veces esconde el SSID sin permiso de ubicación.");
        }
        return sb.toString().trim();
    }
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
        boolean ok = false;
        for (int g : grants) if (g == PackageManager.PERMISSION_GRANTED) ok = true;
        if (rq == 77) {
            if (ok) doWifiScan();
            else wifiOut.setText("❌ Permiso negado: sin ese permiso Android no deja listar redes cercanas. Puedes darlo en Ajustes del cel → Apps → Kira → Permisos.");
        } else if (rq == 78) {
            if (ok) doBleScan();
            else btOut.setText("❌ Permiso negado: sin permiso de dispositivos cercanos no puedo escanear Bluetooth. Puedes darlo en Ajustes del cel → Apps → Kira → Permisos.");
        }
    }
    private void doWifiScan() {
        final WifiManager wm = wifiManager();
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
        sb.append(connectionInfo()).append("\n\n");
        List<ScanResult> results;
        try { results = wm.getScanResults(); } catch (Exception e) { results = null; }
        if (results == null || results.isEmpty()) {
            sb.append("No salieron redes. Puede ser que Android limite escaneos seguidos, que la ubicación del cel esté apagada, o que falte permiso. Espera un poco y reintenta.");
            wifiOut.setText(sb.toString());
            return;
        }
        Collections.sort(results, (a, b) -> Integer.compare(b.level, a.level));
        int n24 = 0, n5 = 0, n6 = 0, insecure = 0;
        for (ScanResult r : results) {
            if (r.frequency < 3000) n24++; else if (r.frequency < 5900) n5++; else n6++;
            String sec = security(r.capabilities);
            if (sec.equals("abierta") || sec.equals("WEP")) insecure++;
        }
        sb.append("Redes cercanas: ").append(results.size())
                .append(" (2.4 GHz: ").append(n24).append(" · 5 GHz: ").append(n5).append(" · 6 GHz: ").append(n6).append(")");
        if (!updated) sb.append(" — últimos resultados guardados; Android limitó un escaneo nuevo");
        sb.append('\n');
        sb.append("💡 Mejor canal 2.4 GHz: ").append(bestChannel24(results));
        String best5 = bestChannel5(results);
        if (best5 != null) sb.append(" · Mejor canal 5 GHz: ").append(best5);
        sb.append('\n');
        if (insecure > 0) sb.append("⚠️ ").append(insecure).append(" red(es) abierta(s) o WEP cerca: no te conectes a esas sin VPN.\n");
        sb.append('\n');
        for (int i = 0; i < Math.min(results.size(), 40); i++) {
            ScanResult r = results.get(i);
            String sec = security(r.capabilities);
            boolean bad = sec.equals("abierta") || sec.equals("WEP");
            sb.append(bad ? "⚠️ " : "• ")
                    .append(r.SSID == null || r.SSID.isEmpty() ? "(oculta)" : r.SSID)
                    .append("  ").append(bars(r.level)).append(' ').append(r.level).append(" dBm")
                    .append(" · canal ").append(channel(r.frequency))
                    .append(" · ").append(band(r.frequency))
                    .append(" · ").append(sec)
                    .append("\n  ").append(r.BSSID).append(" · ").append(r.frequency).append(" MHz\n");
        }
        String report = "📶 Wi-Fi — " + now() + "\n" + sb.toString().trim();
        p.put("kismet_last_wifi", report);
        wifiOut.setText(report);
    }
    private String bars(int rssi) {
        if (rssi >= -50) return "▂▄▆█";
        if (rssi >= -60) return "▂▄▆░";
        if (rssi >= -70) return "▂▄░░";
        if (rssi >= -80) return "▂░░░";
        return "░░░░";
    }
    private String band(int freq) {
        if (freq < 3000) return "2.4 GHz";
        if (freq < 5900) return "5 GHz";
        return "6 GHz";
    }
    private String bestChannel24(List<ScanResult> results) {
        int[] candidates = {1, 6, 11};
        int best = 1; double bestScore = Double.MAX_VALUE;
        for (int c : candidates) {
            double score = 0;
            for (ScanResult r : results) {
                if (r.frequency >= 3000) continue;
                int overlap = Math.max(0, 5 - Math.abs(c - channel(r.frequency)));
                score += overlap * Math.max(0, r.level + 100);
            }
            if (score < bestScore) { bestScore = score; best = c; }
        }
        return String.valueOf(best);
    }
    private String bestChannel5(List<ScanResult> results) {
        int[] candidates = {36, 40, 44, 48, 52, 56, 60, 64, 100, 104, 108, 112, 116, 120, 124, 128, 132, 136, 140, 144, 149, 153, 157, 161, 165};
        boolean any = false;
        int best = 36; double bestScore = Double.MAX_VALUE;
        for (int c : candidates) {
            double score = 0;
            for (ScanResult r : results) {
                if (r.frequency < 5000 || r.frequency >= 5900) continue;
                any = true;
                int d = Math.abs(c - channel(r.frequency));
                double w = d == 0 ? 1.0 : (d <= 4 ? 0.5 : 0);
                score += w * Math.max(0, r.level + 100);
            }
            if (score < bestScore) { bestScore = score; best = c; }
        }
        return any ? String.valueOf(best) : null;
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

    // ---------- Bluetooth cercano ----------
    private void startBleScan() {
        if (Build.VERSION.SDK_INT >= 31) {
            boolean scanOk = checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED;
            boolean connOk = checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
            if (!scanOk || !connOk) {
                btOut.setText("Android pide permiso de dispositivos cercanos para escanear Bluetooth. Acéptalo y vuelve a tocar Escanear.");
                requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}, 78);
                return;
            }
        } else if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            btOut.setText("Android pide permiso de ubicación para escanear Bluetooth en esta versión. Acéptalo y vuelve a tocar Escanear.");
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 78);
            return;
        }
        doBleScan();
    }
    private void doBleScan() {
        if (bleScanning) { btOut.setText("⏳ Ya estoy escaneando Bluetooth, espera a que termine…"); return; }
        BluetoothManager bm = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = bm == null ? null : bm.getAdapter();
        if (adapter == null) { btOut.setText("❌ Este cel no reportó Bluetooth."); return; }
        if (!adapter.isEnabled()) {
            btOut.setText("❌ El Bluetooth está apagado. Enciéndelo en los ajustes rápidos y vuelve a escanear.");
            try { startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)); } catch (Exception ignored) { }
            return;
        }
        bleScanner = adapter.getBluetoothLeScanner();
        if (bleScanner == null) { btOut.setText("❌ No pude iniciar el escáner Bluetooth LE."); return; }
        final Map<String, String[]> found = new LinkedHashMap<>();
        bleCallback = new ScanCallback() {
            @Override public void onScanResult(int type, android.bluetooth.le.ScanResult r) { addBle(found, r); }
            @Override public void onBatchScanResults(List<android.bluetooth.le.ScanResult> rs) {
                for (android.bluetooth.le.ScanResult r : rs) addBle(found, r);
            }
            @Override public void onScanFailed(int error) {
                bleScanning = false;
                btOut.setText("❌ El escaneo Bluetooth falló (código " + error + "). Revisa que el Bluetooth y la ubicación estén encendidos.");
            }
        };
        bleScanning = true;
        btOut.setText("⏳ Escaneando Bluetooth cercano durante 8 segundos…");
        try {
            bleScanner.startScan(bleCallback);
        } catch (SecurityException e) {
            bleScanning = false;
            btOut.setText("❌ Android negó el escaneo Bluetooth por permisos. Dales permiso en Ajustes del cel → Apps → Kira → Permisos.");
            return;
        }
        handler.postDelayed(() -> finishBleScan(adapter, found), 8000);
    }
    private void addBle(Map<String, String[]> found, android.bluetooth.le.ScanResult r) {
        try {
            BluetoothDevice d = r.getDevice();
            String addr = d.getAddress();
            String name = null;
            if (r.getScanRecord() != null) name = r.getScanRecord().getDeviceName();
            if (name == null || name.isEmpty()) {
                try { name = d.getName(); } catch (SecurityException ignored) { }
            }
            String[] cur = found.get(addr);
            if (cur == null || r.getRssi() > Integer.parseInt(cur[1])) {
                found.put(addr, new String[]{name == null || name.isEmpty() ? "(sin nombre)" : name, String.valueOf(r.getRssi())});
            }
        } catch (Exception ignored) { }
    }
    private void finishBleScan(BluetoothAdapter adapter, Map<String, String[]> found) {
        if (!bleScanning) return;
        bleScanning = false;
        try { if (bleScanner != null && bleCallback != null) bleScanner.stopScan(bleCallback); } catch (Exception ignored) { }
        List<Map.Entry<String, String[]>> list = new ArrayList<>(found.entrySet());
        Collections.sort(list, (a, b) -> Integer.compare(Integer.parseInt(b.getValue()[1]), Integer.parseInt(a.getValue()[1])));
        StringBuilder sb = new StringBuilder();
        sb.append("Dispositivos Bluetooth LE cercanos: ").append(list.size()).append('\n');
        if (list.isEmpty()) sb.append("No se anunció ninguno. Muchos aparatos solo se anuncian al encenderlos o en modo emparejamiento.\n");
        for (Map.Entry<String, String[]> e : list) {
            int rssi = Integer.parseInt(e.getValue()[1]);
            sb.append("• ").append(e.getValue()[0]).append("  ").append(bars(rssi)).append(' ').append(rssi)
                    .append(" dBm\n  ").append(e.getKey()).append('\n');
        }
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded != null && !bonded.isEmpty()) {
                sb.append("\nVinculados con tu cel: ").append(bonded.size()).append('\n');
                for (BluetoothDevice d : bonded) {
                    String name;
                    try { name = d.getName(); } catch (SecurityException ex) { name = null; }
                    sb.append("• ").append(name == null || name.isEmpty() ? "(sin nombre)" : name)
                            .append("\n  ").append(d.getAddress()).append('\n');
                }
            }
        } catch (SecurityException ignored) {
            sb.append("\n(Sin permiso de conexión no puedo listar los vinculados.)");
        }
        String report = "🔵 Bluetooth — " + now() + "\n" + sb.toString().trim();
        p.put("kismet_last_bt", report);
        btOut.setText(report);
    }

    // ---------- Dispositivos en tu red local ----------
    private void startLanScan(final Button btn) {
        if (lanScanning) { lanOut.setText("⏳ Ya estoy buscando dispositivos, espera a que termine…"); return; }
        WifiManager wm = wifiManager();
        if (wm == null || !wm.isWifiEnabled()) {
            lanOut.setText("❌ El Wi-Fi está apagado o no disponible. Conéctate a tu red Wi-Fi y reintenta.");
            return;
        }
        DhcpInfo d = wm.getDhcpInfo();
        if (d == null || d.ipAddress == 0) {
            lanOut.setText("❌ No tienes IP local todavía. Conéctate a tu Wi-Fi y reintenta.");
            return;
        }
        final String myIp = ipStr(d.ipAddress);
        final String gateway = d.gateway == 0 ? "" : ipStr(d.gateway);
        final String prefix = myIp.substring(0, myIp.lastIndexOf('.') + 1);
        lanScanning = true;
        btn.setEnabled(false); btn.setText("Buscando dispositivos…");
        lanOut.setText("⏳ Buscando en tu red " + prefix + "0/24 (tu IP " + myIp + ")… 0/254");
        new Thread(() -> {
            final int[] ports = {80, 443, 22, 53, 8080, 2501};
            final ConcurrentLinkedQueue<String[]> alive = new ConcurrentLinkedQueue<>();
            final AtomicInteger done = new AtomicInteger(0);
            ExecutorService pool = Executors.newFixedThreadPool(40);
            for (int i = 1; i <= 254; i++) {
                final int last = i;
                final String ip = prefix + i;
                pool.submit(() -> {
                    try {
                        boolean self = ip.equals(myIp), gw = ip.equals(gateway);
                        boolean reach = self || gw;
                        if (!reach) {
                            try { reach = InetAddress.getByName(ip).isReachable(300); } catch (Exception ignored) { }
                        }
                        List<Integer> open = new ArrayList<>();
                        if (reach) {
                            for (int port : ports) if (portOpen(ip, port, 250)) open.add(port);
                        } else {
                            // muchos equipos no responden ping pero sí tienen web/servicios
                            for (int port : new int[]{80, 443, 2501}) {
                                if (portOpen(ip, port, 180)) { open.add(port); reach = true; }
                            }
                            if (reach) {
                                for (int port : ports) {
                                    if (!open.contains(port) && portOpen(ip, port, 250)) open.add(port);
                                }
                                Collections.sort(open);
                            }
                        }
                        if (reach) {
                            String host = "";
                            try {
                                String h = InetAddress.getByName(ip).getCanonicalHostName();
                                if (h != null && !h.equals(ip)) host = h;
                            } catch (Exception ignored) { }
                            StringBuilder line = new StringBuilder("• ").append(ip);
                            if (self) line.append(" (este cel)");
                            if (gw) line.append(" (puerta de enlace / módem)");
                            if (!host.isEmpty()) line.append(" · ").append(host);
                            if (!open.isEmpty()) {
                                line.append("\n  Puertos abiertos: ");
                                for (int j = 0; j < open.size(); j++) {
                                    if (j > 0) line.append(", ");
                                    line.append(open.get(j)).append(" (").append(portName(open.get(j))).append(')');
                                }
                                if (open.contains(2501)) line.append("  ← ¡puerto de Kismet!");
                            }
                            alive.add(new String[]{String.valueOf(last), line.toString()});
                        }
                    } catch (Exception ignored) {
                    } finally {
                        int n = done.incrementAndGet();
                        if (n % 32 == 0 || n == 254) {
                            final int fn = n;
                            runOnUiThread(() -> lanOut.setText("⏳ Buscando en tu red " + prefix + "0/24… " + fn + "/254 · encontrados: " + alive.size()));
                        }
                    }
                });
            }
            pool.shutdown();
            try { pool.awaitTermination(30, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
            pool.shutdownNow();
            List<String[]> list = new ArrayList<>(alive);
            Collections.sort(list, (a, b) -> Integer.compare(Integer.parseInt(a[0]), Integer.parseInt(b[0])));
            StringBuilder sb = new StringBuilder();
            sb.append("Dispositivos en tu red ").append(prefix).append("0/24: ").append(list.size()).append('\n');
            if (list.isEmpty()) sb.append("No respondió ninguno. Puede que tu módem aisle clientes Wi-Fi entre sí, o que estés en datos móviles en vez de tu Wi-Fi.\n");
            for (String[] e : list) sb.append(e[1]).append('\n');
            sb.append("\nNota: algunos equipos no responden ping ni tienen puertos comunes abiertos, así que pueden no salir.");
            final String report = "🏠 Red local — " + now() + "\n" + sb.toString().trim();
            runOnUiThread(() -> {
                lanScanning = false;
                btn.setEnabled(true); btn.setText("🔍 Buscar dispositivos en mi red");
                p.put("kismet_last_lan", report);
                lanOut.setText(report);
            });
        }).start();
    }
    private boolean portOpen(String ip, int port, int timeoutMs) {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(ip, port), timeoutMs);
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            try { s.close(); } catch (Exception ignored) { }
        }
    }
    private String portName(int port) {
        switch (port) {
            case 80: return "web";
            case 443: return "web segura";
            case 22: return "SSH";
            case 53: return "DNS";
            case 8080: return "web alterno";
            case 2501: return "Kismet";
            default: return "?";
        }
    }

    // ---------- Panel de seguridad de mi Wi-Fi ----------
    private static final int[] SEC_PORTS = {21, 22, 23, 53, 80, 139, 443, 445, 3389, 5900, 8080, 8443, 2501};
    private static final Set<Integer> SENSITIVE_PORTS = new HashSet<>(java.util.Arrays.asList(21, 23, 139, 445, 3389, 5900));

    private Set<String> knownKeys() {
        Set<String> set = new HashSet<>();
        try {
            JSONArray a = new JSONArray(p.str("kismet_known_devices", "[]"));
            for (int i = 0; i < a.length(); i++) set.add(a.getString(i));
        } catch (Exception ignored) { }
        return set;
    }
    private void saveKnownKeys(Set<String> set) {
        JSONArray a = new JSONArray();
        for (String k : set) a.put(k);
        p.put("kismet_known_devices", a.toString());
    }
    private boolean isKnown(Device d, Set<String> known) {
        return d.self || known.contains(d.key()) || known.contains(d.altKey());
    }
    private JSONObject history() {
        try { return new JSONObject(p.str("kismet_device_history", "{}")); }
        catch (Exception e) { return new JSONObject(); }
    }

    private void startSecurityScan(final Button btn) {
        if (secScanning) { toast("Ya estoy escaneando tu Wi-Fi, espera…"); return; }
        WifiManager wm = wifiManager();
        if (wm == null || !wm.isWifiEnabled()) {
            secOut.setText("❌ El Wi-Fi está apagado o no disponible. Conéctate a TU Wi-Fi y reintenta.");
            return;
        }
        DhcpInfo d = wm.getDhcpInfo();
        if (d == null || d.ipAddress == 0) {
            secOut.setText("❌ No tienes IP local todavía. Conéctate a tu Wi-Fi y reintenta.");
            return;
        }
        final String myIp = ipStr(d.ipAddress);
        final String gateway = d.gateway == 0 ? "" : ipStr(d.gateway);
        final String prefix = myIp.substring(0, myIp.lastIndexOf('.') + 1);
        secScanning = true;
        btn.setEnabled(false); btn.setText("Escaneando tu Wi-Fi…");
        secOut.setText("⏳ Revisando tu red " + prefix + "0/24… 0/254");
        new Thread(() -> {
            final ConcurrentLinkedQueue<Device> found = new ConcurrentLinkedQueue<>();
            final AtomicInteger done = new AtomicInteger(0);
            ExecutorService pool = Executors.newFixedThreadPool(40);
            for (int i = 1; i <= 254; i++) {
                final String ip = prefix + i;
                pool.submit(() -> {
                    try {
                        Device dev = new Device();
                        dev.ip = ip;
                        dev.self = ip.equals(myIp);
                        dev.gateway = ip.equals(gateway);
                        boolean reach = dev.self || dev.gateway;
                        if (!reach) {
                            try { reach = InetAddress.getByName(ip).isReachable(300); } catch (Exception ignored) { }
                        }
                        if (reach) {
                            for (int port : SEC_PORTS) if (portOpen(ip, port, 220)) dev.ports.add(port);
                        } else {
                            for (int port : new int[]{80, 443, 22, 445, 2501}) {
                                if (portOpen(ip, port, 160)) { dev.ports.add(port); reach = true; }
                            }
                            if (reach) {
                                for (int port : SEC_PORTS) {
                                    if (!dev.ports.contains(port) && portOpen(ip, port, 220)) dev.ports.add(port);
                                }
                                Collections.sort(dev.ports);
                            }
                        }
                        if (reach) {
                            try {
                                String h = InetAddress.getByName(ip).getCanonicalHostName();
                                if (h != null && !h.equals(ip)) dev.host = h;
                            } catch (Exception ignored) { }
                            found.add(dev);
                        }
                    } catch (Exception ignored) {
                    } finally {
                        int n = done.incrementAndGet();
                        if (n % 32 == 0 || n == 254) {
                            final int fn = n;
                            runOnUiThread(() -> secOut.setText("⏳ Revisando tu red " + prefix + "0/24… " + fn + "/254 · dispositivos: " + found.size()));
                        }
                    }
                });
            }
            pool.shutdown();
            try { pool.awaitTermination(40, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
            pool.shutdownNow();
            // MACs reales si hay privilegios; si no, tabla ARP (puede venir vacía sin root)
            Map<String, String> macs = KismetPriv.neighMacs(rootReady);
            List<Device> list = new ArrayList<>(found);
            for (Device dev : list) {
                String mac = macs.get(dev.ip);
                if (mac != null) dev.mac = mac;
            }
            Collections.sort(list, (a, b) -> Integer.compare(lastOctet(a.ip), lastOctet(b.ip)));
            runOnUiThread(() -> {
                secScanning = false;
                btn.setEnabled(true); btn.setText("🛡️ Escanear mi Wi-Fi (seguridad)");
                lastDevices.clear();
                lastDevices.addAll(list);
                renderSecurity(true);
            });
        }).start();
    }
    private int lastOctet(String ip) {
        try { return Integer.parseInt(ip.substring(ip.lastIndexOf('.') + 1)); }
        catch (Exception e) { return 0; }
    }

    /** Pinta el panel y (si updateHistory) actualiza primera/última vez visto. */
    private void renderSecurity(boolean updateHistory) {
        Set<String> known = knownKeys();
        JSONObject hist = history();
        long nowMs = System.currentTimeMillis();
        int unknown = 0, sensitive = 0;
        StringBuilder devs = new StringBuilder();
        for (Device dev : lastDevices) {
            // historial por clave estable; si antes era ip|host y ahora hay MAC, hereda
            try {
                JSONObject h = hist.optJSONObject(dev.key());
                if (h == null && !dev.mac.isEmpty()) h = hist.optJSONObject(dev.altKey());
                if (h == null) h = new JSONObject();
                if (!h.has("first")) h.put("first", nowMs);
                if (updateHistory) h.put("last", nowMs);
                else if (!h.has("last")) h.put("last", nowMs);
                h.put("ip", dev.ip); h.put("mac", dev.mac); h.put("host", dev.host);
                dev.firstSeen = h.optLong("first", nowMs);
                dev.lastSeen = h.optLong("last", nowMs);
                hist.put(dev.key(), h);
            } catch (Exception ignored) { }
            boolean isKnown = isKnown(dev, known);
            if (!isKnown) unknown++;
            devs.append(isKnown ? "• " : "⚠️ DESCONOCIDO ").append(dev.ip);
            if (dev.self) devs.append(" (este cel)");
            if (dev.gateway) devs.append(" (puerta de enlace / módem)");
            if (!dev.host.isEmpty()) devs.append(" · ").append(dev.host);
            if (!dev.mac.isEmpty()) devs.append("\n  MAC: ").append(dev.mac);
            if (!dev.ports.isEmpty()) {
                devs.append("\n  Puertos: ");
                for (int j = 0; j < dev.ports.size(); j++) {
                    int port = dev.ports.get(j);
                    if (j > 0) devs.append(", ");
                    devs.append(port).append(" (").append(secPortName(port)).append(')');
                    if (SENSITIVE_PORTS.contains(port)) { devs.append(" ⚠️"); sensitive++; }
                }
            }
            devs.append("\n  Visto desde: ").append(fmtDate(dev.firstSeen))
                    .append(" · última vez: ").append(fmtDate(dev.lastSeen)).append('\n');
        }
        p.put("kismet_device_history", hist.toString());

        StringBuilder sb = new StringBuilder();
        sb.append("🛡️ Seguridad de mi Wi-Fi — ").append(now()).append("\n\n");
        sb.append(ownNetworkSummary()).append('\n');
        sb.append("Dispositivos en tu red: ").append(lastDevices.size())
                .append(" · conocidos: ").append(lastDevices.size() - unknown)
                .append(" · desconocidos: ").append(unknown).append('\n');
        if (unknown > 0) {
            sb.append("🚨 Apareció ").append(unknown == 1 ? "un dispositivo nuevo" : unknown + " dispositivos nuevos")
                    .append(" que no marcaste como tuyos. Si no lo reconoces, cambia la contraseña de tu Wi-Fi desde tu módem.\n");
        } else if (!lastDevices.isEmpty()) {
            sb.append("✅ Todos los dispositivos son conocidos.\n");
        }
        if (sensitive > 0) {
            sb.append("⚠️ Puertos sensibles abiertos: ").append(sensitive)
                    .append(" (FTP/Telnet/SMB/RDP/VNC). Si no los usas, ciérralos en ese aparato.\n");
        }
        if (lastDevices.isEmpty()) {
            sb.append("\nNo respondió ningún dispositivo. Puede que tu módem aisle clientes Wi-Fi entre sí, o que estés en datos móviles.\n");
        } else {
            sb.append('\n').append(devs);
        }
        sb.append("\nNota: algunos equipos no responden ping ni tienen puertos comunes abiertos y pueden no salir. Sin Shizuku/root las MAC pueden no aparecer.");
        String report = sb.toString().trim();
        p.put("kismet_last_security", report);
        secOut.setText(report);
    }
    private String fmtDate(long ms) {
        if (ms <= 0) return "—";
        return new SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag("es")).format(new Date(ms));
    }
    private String secPortName(int port) {
        switch (port) {
            case 21: return "FTP";
            case 23: return "Telnet";
            case 139: return "NetBIOS";
            case 445: return "SMB";
            case 3389: return "RDP";
            case 5900: return "VNC";
            case 8443: return "web segura alt";
            default: return portName(port);
        }
    }
    /** Seguridad/canal de la red actual según el último escaneo Wi-Fi disponible. */
    private String ownNetworkSummary() {
        WifiManager wm = wifiManager();
        if (wm == null || !wm.isWifiEnabled()) return "Tu red: Wi-Fi apagado.";
        try {
            WifiInfo info = wm.getConnectionInfo();
            if (info == null || info.getNetworkId() == -1) return "Tu red: no estás conectado a un Wi-Fi.";
            String ssid = cleanSsid(info.getSSID());
            int ch = channel(info.getFrequency());
            String sec = null;
            int sameChannel = 0;
            try {
                List<ScanResult> results = wm.getScanResults();
                if (results != null) {
                    for (ScanResult r : results) {
                        if (r.BSSID != null && r.BSSID.equalsIgnoreCase(info.getBSSID())) sec = security(r.capabilities);
                        if (channel(r.frequency) == ch && band(r.frequency).equals(band(info.getFrequency()))) sameChannel++;
                    }
                }
            } catch (Exception ignored) { }
            StringBuilder sb = new StringBuilder("Tu red: ").append(ssid)
                    .append(" · ").append(band(info.getFrequency())).append(" canal ").append(ch)
                    .append(" · señal ").append(bars(info.getRssi())).append(' ').append(info.getRssi()).append(" dBm");
            if (sec != null) {
                sb.append(" · seguridad ").append(sec);
                if (sec.equals("abierta") || sec.equals("WEP")) sb.append(" ⚠️ ¡tu red está desprotegida!");
                else if (sec.equals("WPA")) sb.append(" ⚠️ WPA viejo, mejor WPA2/WPA3");
            } else {
                sb.append(" · seguridad: escanea redes cercanas para confirmarla");
            }
            if (sameChannel > 1) sb.append("\nCanal compartido con ").append(sameChannel - 1).append(" red(es) vecina(s); si va lento, prueba el canal recomendado en la sección Wi-Fi.");
            return sb.toString();
        } catch (Exception e) {
            return "Tu red: no pude leerla completa (" + e.getClass().getSimpleName() + ").";
        }
    }
    private void markMine() {
        if (lastDevices.isEmpty()) {
            toast("Primero escanea tu Wi-Fi y luego marca los tuyos");
            return;
        }
        Set<String> known = knownKeys();
        for (Device d : lastDevices) {
            known.add(d.key());
            known.add(d.altKey());
        }
        saveKnownKeys(known);
        toast("✅ " + lastDevices.size() + " dispositivos marcados como tuyos");
        renderSecurity(false);
    }
    private void shareSecurity() {
        String report = p.str("kismet_last_security", "");
        if (report.isEmpty()) {
            toast("Primero escanea tu Wi-Fi (seguridad)");
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "Reporte de seguridad de mi Wi-Fi");
        send.putExtra(Intent.EXTRA_TEXT, report);
        try { startActivity(Intent.createChooser(send, "Compartir reporte de seguridad")); }
        catch (Exception e) { toast("No pude abrir el menú de compartir"); }
    }

    // ---------- Modo privilegiado opcional (Shizuku / root) ----------
    private void refreshPrivStatus() {
        if (privOut == null) return;
        StringBuilder sb = new StringBuilder(KismetPriv.shizukuStatus(this));
        sb.append("\n\n").append(rootReady
                ? "👑 Root: listo ✓ (probado en esta sesión)."
                : "👑 Root: sin probar o no disponible. Toca «Probar root» si tu cel tiene root; si no, no pasa nada.");
        privOut.setText(sb.toString());
    }
    private void requestShizuku() {
        if (!KismetPriv.shizukuInstalled(this)) {
            privOut.setText(KismetPriv.shizukuStatus(this));
            toast("Shizuku no está instalado");
            return;
        }
        if (!KismetPriv.shizukuRunning()) {
            privOut.setText(KismetPriv.shizukuStatus(this));
            toast("Shizuku no está corriendo: actívalo en su app");
            return;
        }
        if (KismetPriv.shizukuGranted()) {
            refreshPrivStatus();
            toast("Shizuku ya te dio permiso ✓");
            return;
        }
        try {
            rikka.shizuku.Shizuku.requestPermission(1001);
            privOut.setText("⚡ Pedí permiso a Shizuku: acéptalo en la ventana que aparece.");
        } catch (Throwable t) {
            privOut.setText("❌ No pude pedir permiso a Shizuku: " + t.getClass().getSimpleName()
                    + ". Revisa que Shizuku esté corriendo y reintenta.");
        }
    }
    private String gatewayIp() {
        WifiManager wm = wifiManager();
        if (wm == null) return "";
        DhcpInfo d = wm.getDhcpInfo();
        return d == null || d.gateway == 0 ? "" : ipStr(d.gateway);
    }
    /** Revisión de solo lectura de tu red/cel vía Shizuku o root. */
    private void privReview(final boolean useRoot) {
        if (privBusy) { toast("Ya estoy revisando, espera…"); return; }
        if (useRoot && !rootReady) {
            privOut.setText("👑 Primero toca «Probar root». Si tu cel no tiene root, usa Shizuku o el panel sin root.");
            return;
        }
        if (!useRoot && !KismetPriv.shizukuReady()) {
            privOut.setText(KismetPriv.shizukuStatus(this));
            return;
        }
        privBusy = true;
        privOut.setText("⏳ Revisando tu red con " + (useRoot ? "root" : "Shizuku") + "…");
        final String gw = gatewayIp();
        new Thread(() -> {
            java.util.function.Function<String, KismetPriv.Result> run = cmd ->
                    useRoot ? KismetPriv.runRoot(cmd, 15) : KismetPriv.runShizuku(cmd, 15);
            StringBuilder sb = new StringBuilder();
            sb.append(useRoot ? "👑 Revisión con root" : "⚡ Revisión con Shizuku")
                    .append(" — ").append(now()).append("\n\n");

            KismetPriv.Result neigh = run.apply(KismetPriv.CMD_NEIGH);
            Map<String, String> macs = new HashMap<>();
            if (neigh.ok() && neigh.exit == 0) {
                macs = KismetPriv.parseNeigh(neigh.out);
                sb.append("📍 Vecinos de tu red (ip neigh): ").append(macs.size()).append('\n');
                for (Map.Entry<String, String> e : macs.entrySet()) {
                    sb.append("• ").append(e.getKey()).append(" · MAC ").append(e.getValue()).append('\n');
                }
                if (macs.isEmpty()) sb.append("(Sin entradas con MAC todavía; escanea tu Wi-Fi y reintenta.)\n");
            } else {
                sb.append("📍 ip neigh no salió: ").append(privErr(neigh)).append('\n');
            }

            KismetPriv.Result addr = run.apply(KismetPriv.CMD_ADDR);
            KismetPriv.Result route = run.apply(KismetPriv.CMD_ROUTE);
            String addrSummary = KismetPriv.summarizeAddrRoute(
                    addr.ok() ? addr.out : "", route.ok() ? route.out : "");
            if (!addrSummary.isEmpty()) sb.append("\n🌐 Tus interfaces y ruta:\n").append(addrSummary).append('\n');

            if (KismetPriv.validIpv4(gw)) {
                KismetPriv.Result ping = run.apply(KismetPriv.pingCmd(gw));
                sb.append("\n📶 Ping a tu módem (").append(gw).append("): ");
                if (ping.ok() && ping.exit == 0) {
                    String line = "";
                    for (String l : ping.out.split("\n")) if (l.contains("packets transmitted") || l.contains("rtt")) line += l.trim() + " ";
                    sb.append(line.isEmpty() ? "responde ✓" : line.trim()).append('\n');
                } else {
                    sb.append("no respondió (").append(privErr(ping)).append(")\n");
                }
            }

            KismetPriv.Result ss = run.apply(KismetPriv.CMD_SS);
            if (ss.ok() && !ss.out.trim().isEmpty()) {
                String[] lines = ss.out.trim().split("\n");
                sb.append("\n🔌 Sockets escuchando/activos (ss): ").append(Math.max(0, lines.length - 1)).append('\n');
                for (int i = 0; i < Math.min(lines.length, 12); i++) sb.append("• ").append(lines[i].trim()).append('\n');
            } else {
                sb.append("\n🔌 ss no salió: ").append(privErr(ss)).append('\n');
            }

            KismetPriv.Result dump = run.apply(KismetPriv.CMD_WIFI_DUMP);
            String dumpSummary = dump.ok() ? KismetPriv.summarizeWifiDump(dump.out) : "";
            if (!dumpSummary.isEmpty()) sb.append("\n📡 Wi-Fi según el sistema (dumpsys):\n").append(dumpSummary).append('\n');

            final String out = sb.toString().trim();
            final Map<String, String> fMacs = macs;
            runOnUiThread(() -> {
                privBusy = false;
                privOut.setText(out);
                // las MAC alimentan el panel de seguridad
                if (!fMacs.isEmpty() && !lastDevices.isEmpty()) {
                    boolean changed = false;
                    for (Device d : lastDevices) {
                        String mac = fMacs.get(d.ip);
                        if (mac != null && !mac.equals(d.mac)) { d.mac = mac; changed = true; }
                    }
                    if (changed) {
                        renderSecurity(false);
                        toast("MACs reales agregadas al panel de seguridad ✓");
                    }
                }
            });
        }).start();
    }
    private String privErr(KismetPriv.Result r) {
        if (r.timeout) return "tardó demasiado";
        if (!r.error.isEmpty()) return r.error;
        String detail = KismetPriv.firstLine((r.err + r.out).trim());
        return "salió con código " + r.exit + (detail.isEmpty() ? "" : " — " + detail);
    }
    private void testRoot() {
        if (privBusy) { toast("Espera a que termine lo anterior…"); return; }
        privBusy = true;
        privOut.setText("⏳ Probando root (si sale la ventana de Magisk, acéptala)…");
        new Thread(() -> {
            boolean[] ready = {false};
            String status = KismetPriv.testRoot(ready);
            runOnUiThread(() -> {
                privBusy = false;
                rootReady = ready[0];
                privOut.setText(status + "\n\n" + KismetPriv.shizukuStatus(this));
            });
        }).start();
    }
    private void rootTcpdump(final Button btn) {
        if (privBusy) { toast("Espera a que termine lo anterior…"); return; }
        if (!rootReady) {
            privOut.setText("👑 La captura con tcpdump necesita root: primero toca «Probar root». Sin root tienes la captura 🦈 por VPN local de abajo.");
            return;
        }
        privBusy = true;
        btn.setEnabled(false);
        privOut.setText("⏳ Buscando tcpdump en tu cel…");
        new Thread(() -> {
            KismetPriv.Result which = KismetPriv.runRoot(KismetPriv.CMD_TCPDUMP_WHICH, 10);
            String tcpdump = which.ok() ? KismetPriv.firstLine(which.out) : "";
            if (tcpdump.isEmpty() || !tcpdump.startsWith("/")) {
                runOnUiThread(() -> {
                    privBusy = false; btn.setEnabled(true);
                    privOut.setText("👑 Root listo, pero tu cel no trae tcpdump instalado, así que no puedo capturar la interfaz Wi-Fi con root. "
                            + "No pasa nada: la captura 🦈 por VPN local (sin root) sigue funcionando abajo.");
                });
                return;
            }
            java.io.File dir = new java.io.File(getExternalFilesDir(null), "capturas");
            dir.mkdirs();
            String name = "root-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".pcap";
            java.io.File file = new java.io.File(dir, name);
            String path = file.getAbsolutePath();
            if (!path.matches("[A-Za-z0-9/._-]+")) {
                runOnUiThread(() -> {
                    privBusy = false; btn.setEnabled(true);
                    privOut.setText("❌ Ruta de captura no válida; no capturo por seguridad.");
                });
                return;
            }
            runOnUiThread(() -> privOut.setText("🔴 Capturando tu interfaz Wi-Fi con tcpdump (máx 15 s o 500 paquetes)…"));
            // interfaz Wi-Fi típica wlan0; si no existe, tcpdump falla y se reporta tal cual
            String cmd = "timeout 15 " + tcpdump + " -i wlan0 -c 500 -w " + path + " 2>&1; chmod 644 " + path;
            KismetPriv.Result cap = KismetPriv.runRoot(cmd, 30);
            runOnUiThread(() -> {
                privBusy = false; btn.setEnabled(true);
                if (file.exists() && file.length() > 24) {
                    rootPcapPath = path;
                    privOut.setText("✅ Captura root guardada: " + name + " (" + file.length() / 1024 + " KB).\n"
                            + "Toca «Compartir captura root» para exportarla o ábrela con el visor .pcap de abajo.\n"
                            + "Nota: es el tráfico de tu interfaz Wi-Fi; el modo monitor depende del hardware/driver y no está garantizado.");
                } else {
                    privOut.setText("❌ tcpdump no capturó nada útil. Salida: "
                            + KismetPriv.trim((cap.out + cap.err).trim(), 400)
                            + "\nPuede que tu interfaz no se llame wlan0 o que el driver no deje capturar así. La captura 🦈 por VPN local sigue disponible.");
                }
            });
        }).start();
    }
    private void shareRootPcap() {
        if (rootPcapPath.isEmpty() || !new java.io.File(rootPcapPath).exists()) {
            toast("Todavía no hay captura root: haz una primero");
            return;
        }
        try {
            java.io.File src = new java.io.File(rootPcapPath);
            java.io.File dir = new java.io.File(getCacheDir(), "share");
            dir.mkdirs();
            java.io.File dst = new java.io.File(dir, src.getName());
            try (java.io.FileInputStream in = new java.io.FileInputStream(src);
                 java.io.FileOutputStream out = new java.io.FileOutputStream(dst)) {
                byte[] buf = new byte[65536]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            android.net.Uri u = android.net.Uri.parse("content://" + getPackageName() + ".share/" + dst.getName());
            Intent send = new Intent(Intent.ACTION_SEND)
                    .setType("application/vnd.tcpdump.pcap")
                    .putExtra(Intent.EXTRA_STREAM, u)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(android.content.ClipData.newRawUri(dst.getName(), u));
            startActivity(Intent.createChooser(send, "Compartir captura root .pcap"));
        } catch (Exception e) {
            toast("No pude compartir la captura root");
        }
    }

    // ---------- Historial / reporte ----------
    private void shareReport() {
        StringBuilder sb = new StringBuilder("📡 Reporte Kismet de Kira — ").append(now()).append("\n\n");
        String wifi = p.str("kismet_last_wifi", "");
        String bt = p.str("kismet_last_bt", "");
        String lan = p.str("kismet_last_lan", "");
        if (wifi.isEmpty() && bt.isEmpty() && lan.isEmpty()) {
            toast("Primero escanea algo (Wi-Fi, Bluetooth o tu red)");
            return;
        }
        if (!wifi.isEmpty()) sb.append(wifi).append("\n\n");
        if (!bt.isEmpty()) sb.append(bt).append("\n\n");
        if (!lan.isEmpty()) sb.append(lan).append('\n');
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "Reporte Kismet de Kira");
        send.putExtra(Intent.EXTRA_TEXT, sb.toString().trim());
        try {
            startActivity(Intent.createChooser(send, "Compartir reporte"));
        } catch (Exception e) {
            toast("No pude abrir el menú de compartir");
        }
    }


    // ---------- Captura de paquetes sin root ----------
    private final Runnable captureTicker = new Runnable() {
        @Override public void run() {
            refreshCaptureStatus();
            handler.postDelayed(this, 1000);
        }
    };
    private void startCapture() {
        if (KismetVpnService.running) { toast("La captura ya está corriendo"); return; }
        Intent prepare = android.net.VpnService.prepare(this);
        if (prepare != null) {
            capOut.setText("Android te va a pedir permiso para la VPN local de captura. Acéptalo: es solo en tu cel, no manda tu tráfico a ningún servidor.");
            startActivityForResult(prepare, 79);
        } else {
            launchCaptureService();
        }
    }
    private void launchCaptureService() {
        Intent i = new Intent(this, KismetVpnService.class).setAction(KismetVpnService.ACTION_START);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        handler.postDelayed(this::refreshCaptureStatus, 800);
    }
    private void refreshCaptureStatus() {
        if (capOut == null) return;
        if (!KismetVpnService.running) {
            StringBuilder sb = new StringBuilder("Captura detenida.");
            if (!KismetVpnService.pcapPath.isEmpty()) {
                java.io.File f = new java.io.File(KismetVpnService.pcapPath);
                sb.append("\nÚltima captura: ").append(f.getName()).append(" (")
                        .append(KismetVpnService.packetCount).append(" paquetes, ")
                        .append(KismetVpnService.byteCount / 1024).append(" KB). Toca «Compartir .pcap» para exportarla.");
            }
            if (!KismetVpnService.lastError.isEmpty()) sb.append("\n⚠️ ").append(KismetVpnService.lastError);
            capOut.setText(sb.toString());
            return;
        }
        long secs = Math.max(0, (System.currentTimeMillis() - KismetVpnService.startedAt) / 1000);
        StringBuilder sb = new StringBuilder();
        sb.append("🔴 Capturando… ").append(secs).append(" s · ")
                .append(KismetVpnService.packetCount).append(" paquetes · ")
                .append(KismetVpnService.byteCount / 1024).append(" KB\n");
        java.util.List<String> dns = KismetVpnService.dnsSnapshot();
        if (!dns.isEmpty()) {
            sb.append("\nDominios DNS recientes:\n");
            for (int i = 0; i < Math.min(dns.size(), 10); i++) sb.append("• ").append(dns.get(i)).append('\n');
        }
        java.util.List<String> flows = KismetVpnService.flowsSnapshot();
        if (!flows.isEmpty()) {
            sb.append("\nFlujos recientes:\n");
            for (int i = 0; i < Math.min(flows.size(), 15); i++) sb.append("• ").append(flows.get(i)).append('\n');
        }
        capOut.setText(sb.toString().trim());
    }
    private void sharePcap() {
        String path = KismetVpnService.pcapPath;
        if (path.isEmpty() || !new java.io.File(path).exists()) {
            toast("Todavía no hay captura guardada: inicia una primero");
            return;
        }
        try {
            java.io.File src = new java.io.File(path);
            java.io.File dir = new java.io.File(getCacheDir(), "share");
            dir.mkdirs();
            java.io.File dst = new java.io.File(dir, src.getName());
            try (java.io.FileInputStream in = new java.io.FileInputStream(src);
                 java.io.FileOutputStream out = new java.io.FileOutputStream(dst)) {
                byte[] buf = new byte[65536]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            android.net.Uri u = android.net.Uri.parse("content://" + getPackageName() + ".share/" + dst.getName());
            Intent send = new Intent(Intent.ACTION_SEND)
                    .setType("application/vnd.tcpdump.pcap")
                    .putExtra(Intent.EXTRA_STREAM, u)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(android.content.ClipData.newRawUri(dst.getName(), u));
            startActivity(Intent.createChooser(send, "Compartir captura .pcap"));
        } catch (Exception e) {
            toast("No pude compartir el .pcap");
        }
    }
    private void openPcapPicker() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*");
            startActivityForResult(i, 80);
        } catch (Exception e) {
            toast("Este cel no deja abrir archivos así");
        }
    }
    @Override protected void onActivityResult(int rq, int rc, Intent data) {
        super.onActivityResult(rq, rc, data);
        if (rq == 79) {
            if (rc == RESULT_OK) launchCaptureService();
            else capOut.setText("❌ Permiso de VPN local negado: sin ese permiso Android no deja capturar sin root.");
            return;
        }
        if (rq == 80 && rc == RESULT_OK && data != null && data.getData() != null) {
            final android.net.Uri uri = data.getData();
            capOut.setText("⏳ Leyendo captura…");
            new Thread(() -> {
                String out;
                try {
                    String name = "captura";
                    try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null)) {
                        if (c != null && c.moveToFirst()) {
                            int idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                            if (idx >= 0 && c.getString(idx) != null) name = c.getString(idx);
                        }
                    }
                    java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                    try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                        if (in == null) throw new java.io.IOException("no pude abrir el archivo");
                        byte[] buf = new byte[65536]; int n; long total = 0;
                        while ((n = in.read(buf)) > 0) {
                            total += n;
                            if (total > 32L * 1024 * 1024) throw new java.io.IOException("captura demasiado grande para el visor (máx 32 MB)");
                            bos.write(buf, 0, n);
                        }
                    }
                    out = KismetPcap.summarize(bos.toByteArray(), name);
                } catch (Exception e) {
                    out = "❌ No pude leer ese archivo: " + e.getClass().getSimpleName()
                            + (e.getMessage() == null ? "" : " — " + e.getMessage());
                }
                final String f = out;
                runOnUiThread(() -> capOut.setText(f));
            }).start();
        }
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
    private void panelBtn(LinearLayout parent, String label, final String path, final String kind) {
        Button b = btn(parent, label, 0xFF37474F);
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
        try {
            if (shizukuPermListener != null) rikka.shizuku.Shizuku.removeRequestPermissionResultListener(shizukuPermListener);
            if (shizukuBinderListener != null) rikka.shizuku.Shizuku.removeBinderReceivedListener(shizukuBinderListener);
        } catch (Throwable ignored) { }
        if (scanReceiver != null) { try { unregisterReceiver(scanReceiver); } catch (Exception ignored) { } }
        if (bleScanning) {
            bleScanning = false;
            try { if (bleScanner != null && bleCallback != null) bleScanner.stopScan(bleCallback); } catch (Exception ignored) { }
        }
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
