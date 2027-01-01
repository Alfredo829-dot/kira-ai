package com.kiraai.app;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.ParcelFileDescriptor;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;

/**
 * Modo privilegiado OPCIONAL (2.6.0): Shizuku y root, solo para vigilar mejor
 * la red PROPIA de Alfredo (MACs reales con `ip neigh`, estado de interfaces,
 * ping a su módem, sockets, resumen de dumpsys wifi y, con root + tcpdump,
 * captura de su interfaz Wi-Fi). Nada de esto es requerido: sin Shizuku y sin
 * root, el resto de la herramienta funciona igual que en 2.5.0.
 *
 * Seguridad: solo se ejecutan comandos FIJOS de solo lectura escritos aquí en
 * el código (sin consola libre). El único dato variable es la IP de la puerta
 * de enlace para el ping y la ruta del .pcap, ambos validados antes.
 *
 * Shizuku: API oficial dev.rikka.shizuku 13.1.5 (Maven Central), jars en
 * app/libs/. En 13.x Shizuku.newProcess ya no es público, así que el proceso
 * shell se pide al servicio con IShizukuService.Stub.asInterface(
 * Shizuku.getBinder()).newProcess(...), que es la interfaz AIDL oficial.
 */
final class KismetPriv {
    private KismetPriv() { }

    static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";

    // Comandos fijos de solo lectura (sin entrada del usuario).
    static final String CMD_NEIGH = "ip neigh show";
    static final String CMD_ADDR = "ip addr show";
    static final String CMD_ROUTE = "ip route show";
    static final String CMD_SS = "ss -tulpn 2>/dev/null | head -n 60";
    static final String CMD_WIFI_DUMP =
            "dumpsys wifi 2>/dev/null | grep -iE 'mWifiInfo|SSID|BSSID|RSSI|frequency|link speed|IP address|supplicant state' | head -n 40";
    static final String CMD_TCPDUMP_WHICH = "command -v tcpdump || which tcpdump";
    static final String CMD_ID = "id";

    static final class Result {
        int exit = -1;
        String out = "";
        String err = "";
        boolean timeout = false;
        String error = ""; // error de infraestructura (sin binder, sin su, etc.)
        boolean ok() { return error.isEmpty() && !timeout; }
    }

    // ---------- estado Shizuku ----------
    static boolean shizukuInstalled(Context c) {
        try {
            c.getPackageManager().getPackageInfo(SHIZUKU_PKG, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    static boolean shizukuRunning() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean shizukuGranted() {
        if (!shizukuRunning()) return false;
        try {
            if (Shizuku.isPreV11()) return false;
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean shizukuReady() {
        return shizukuRunning() && shizukuGranted();
    }

    static String shizukuStatus(Context c) {
        if (!shizukuInstalled(c)) {
            return "⚡ Shizuku: no instalado.\n"
                    + "Es opcional. Si lo quieres: instala la app Shizuku, actívalo con depuración inalámbrica "
                    + "(Ajustes → Opciones de desarrollador → Depuración inalámbrica → emparejar con código) "
                    + "y vuelve aquí a pedir permiso. Sin Shizuku todo lo demás sigue funcionando.";
        }
        if (!shizukuRunning()) {
            return "⚡ Shizuku: instalado pero no está corriendo.\n"
                    + "Abre la app Shizuku y actívalo (depuración inalámbrica o por computadora). "
                    + "Cuando esté corriendo, vuelve aquí y pide permiso.";
        }
        if (!shizukuGranted()) {
            return "⚡ Shizuku: corriendo, pero Kira aún no tiene permiso. Toca «Pedir permiso Shizuku» y acéptalo en la ventana de Shizuku.";
        }
        String extra = "";
        try {
            extra = " (uid " + Shizuku.getUid() + ", versión del servicio " + Shizuku.getVersion() + ")";
        } catch (Throwable ignored) { }
        return "⚡ Shizuku: listo ✓" + extra + ". Ya puedo leer las MAC reales de tu red y el estado de tus interfaces.";
    }

    // ---------- ejecución ----------
    /** Ejecuta un comando fijo vía Shizuku (shell). Bloquea: llamar en hilo de fondo. */
    static Result runShizuku(String cmd, int timeoutSec) {
        Result r = new Result();
        if (!shizukuReady()) {
            r.error = "Shizuku no está listo (no corre o falta permiso).";
            return r;
        }
        IRemoteProcess proc = null;
        try {
            IShizukuService svc = IShizukuService.Stub.asInterface(Shizuku.getBinder());
            if (svc == null) {
                r.error = "No pude hablar con el servicio de Shizuku.";
                return r;
            }
            proc = svc.newProcess(new String[]{"sh", "-c", cmd}, null, null);
            if (proc == null) {
                r.error = "Shizuku no pudo crear el proceso shell.";
                return r;
            }
            final StringBuilder outSb = new StringBuilder();
            final StringBuilder errSb = new StringBuilder();
            Thread tOut = readerThread(pfdStream(proc.getInputStream()), outSb);
            Thread tErr = readerThread(pfdStream(proc.getErrorStream()), errSb);
            tOut.start(); tErr.start();
            long deadline = System.currentTimeMillis() + timeoutSec * 1000L;
            while (proc.alive()) {
                if (System.currentTimeMillis() > deadline) {
                    r.timeout = true;
                    try { proc.destroy(); } catch (Exception ignored) { }
                    break;
                }
                Thread.sleep(100);
            }
            tOut.join(2000); tErr.join(2000);
            r.out = outSb.toString();
            r.err = errSb.toString();
            if (!r.timeout) {
                try { r.exit = proc.exitValue(); } catch (Exception ignored) { }
            }
        } catch (Throwable t) {
            r.error = "Shizuku falló: " + t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : " — " + t.getMessage());
        }
        return r;
    }

    /** Ejecuta un comando fijo vía root (su -c). Bloquea: llamar en hilo de fondo. */
    static Result runRoot(String cmd, int timeoutSec) {
        return runProcess(new String[]{"su", "-c", cmd}, timeoutSec,
                "No hay root disponible (no se encontró `su` o fue denegado).");
    }

    /** Ejecuta un comando fijo como la app (sin privilegios). */
    static Result runLocal(String cmd, int timeoutSec) {
        return runProcess(new String[]{"sh", "-c", cmd}, timeoutSec, "No pude ejecutar el comando local.");
    }

    private static Result runProcess(String[] argv, int timeoutSec, String failMsg) {
        Result r = new Result();
        Process proc = null;
        try {
            proc = new ProcessBuilder(argv).start();
            final StringBuilder outSb = new StringBuilder();
            final StringBuilder errSb = new StringBuilder();
            Thread tOut = readerThread(proc.getInputStream(), outSb);
            Thread tErr = readerThread(proc.getErrorStream(), errSb);
            tOut.start(); tErr.start();
            boolean done = proc.waitFor(timeoutSec, TimeUnit.SECONDS);
            if (!done) {
                r.timeout = true;
                proc.destroyForcibly();
            } else {
                r.exit = proc.exitValue();
            }
            tOut.join(2000); tErr.join(2000);
            r.out = outSb.toString();
            r.err = errSb.toString();
        } catch (Exception e) {
            r.error = failMsg + " (" + e.getClass().getSimpleName() + ")";
            if (proc != null) proc.destroyForcibly();
        }
        return r;
    }

    private static InputStream pfdStream(ParcelFileDescriptor pfd) {
        if (pfd == null) return null;
        return new ParcelFileDescriptor.AutoCloseInputStream(pfd);
    }

    private static Thread readerThread(final InputStream in, final StringBuilder sb) {
        return new Thread(() -> {
            if (in == null) return;
            try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                char[] buf = new char[4096];
                int n;
                while ((n = br.read(buf)) > 0) {
                    synchronized (sb) {
                        if (sb.length() < 200000) sb.append(buf, 0, n);
                    }
                }
            } catch (Exception ignored) { }
        });
    }

    // ---------- root ----------
    /** Prueba root con `su -c id`. Devuelve texto de estado; ready[0] = true si hay root. */
    static String testRoot(boolean[] ready) {
        Result r = runRoot(CMD_ID, 20);
        if (r.timeout) {
            ready[0] = false;
            return "👑 Root: la petición tardó demasiado (¿quedó esperando que aceptaras en Magisk?). Revisa tu gestor de root y reintenta.";
        }
        if (!r.error.isEmpty()) {
            ready[0] = false;
            return "👑 Root: no disponible. " + r.error + " No pasa nada: el modo sin root sigue completo.";
        }
        if (r.exit == 0 && r.out.contains("uid=0")) {
            ready[0] = true;
            return "👑 Root: listo ✓ (" + r.out.trim() + "). Ya puedo leer MACs reales y, si hay tcpdump, capturar tu interfaz Wi-Fi.";
        }
        ready[0] = false;
        String detail = (r.err + r.out).trim();
        return "👑 Root: denegado o sin root" + (detail.isEmpty() ? "." : " — " + firstLine(detail))
                + " Si tienes Magisk, acepta el permiso para Kira y reintenta. Sin root todo lo demás sigue igual.";
    }

    // ---------- parsers ----------
    private static final Pattern MAC = Pattern.compile("(?i)\\b([0-9a-f]{2}(?::[0-9a-f]{2}){5})\\b");
    private static final Pattern IPV4 = Pattern.compile("\\b(\\d{1,3}(?:\\.\\d{1,3}){3})\\b");

    /** Parsea `ip neigh show`: IP -> MAC (solo entradas con lladdr y MAC no nula). */
    static Map<String, String> parseNeigh(String out) {
        Map<String, String> map = new LinkedHashMap<>();
        if (out == null) return map;
        for (String line : out.split("\n")) {
            if (!line.contains("lladdr")) continue;
            Matcher ip = IPV4.matcher(line);
            Matcher mac = MAC.matcher(line);
            if (ip.find() && mac.find()) {
                String m = mac.group(1).toLowerCase();
                if (!m.equals("00:00:00:00:00:00")) map.put(ip.group(1), m);
            }
        }
        return map;
    }

    /** Lee /proc/net/arp sin privilegios (en muchos Android viene restringido/vacío). */
    static Map<String, String> arpTable() {
        Map<String, String> map = new LinkedHashMap<>();
        try (BufferedReader br = new BufferedReader(new FileReader(new File("/proc/net/arp")))) {
            String line;
            boolean first = true;
            while ((line = br.readLine()) != null) {
                if (first) { first = false; continue; }
                String[] parts = line.trim().split("\\s+");
                if (parts.length >= 4) {
                    String mac = parts[3].toLowerCase();
                    if (MAC.matcher(mac).matches() && !mac.equals("00:00:00:00:00:00")) {
                        map.put(parts[0], mac);
                    }
                }
            }
        } catch (Exception ignored) { }
        return map;
    }

    /** MACs de la red por la mejor vía disponible: Shizuku > root > /proc/net/arp. */
    static Map<String, String> neighMacs(boolean rootReady) {
        if (shizukuReady()) {
            Result r = runShizuku(CMD_NEIGH, 10);
            if (r.ok() && r.exit == 0) {
                Map<String, String> m = parseNeigh(r.out);
                if (!m.isEmpty()) return m;
            }
        }
        if (rootReady) {
            Result r = runRoot(CMD_NEIGH, 10);
            if (r.ok() && r.exit == 0) {
                Map<String, String> m = parseNeigh(r.out);
                if (!m.isEmpty()) return m;
            }
        }
        return arpTable();
    }

    static boolean validIpv4(String ip) {
        if (ip == null || !IPV4.matcher(ip).matches()) return false;
        for (String part : ip.split("\\.")) {
            try {
                int v = Integer.parseInt(part);
                if (v < 0 || v > 255) return false;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return true;
    }

    static String pingCmd(String gateway) {
        return "ping -c 3 -W 2 " + gateway;
    }

    /** Resumen corto de `ip addr` + `ip route`: interfaces con IP y ruta por defecto. */
    static String summarizeAddrRoute(String addr, String route) {
        StringBuilder sb = new StringBuilder();
        String iface = "";
        if (addr != null) {
            for (String line : addr.split("\n")) {
                Matcher m = Pattern.compile("^\\d+:\\s+(\\S+):").matcher(line);
                if (m.find()) iface = m.group(1);
                String t = line.trim();
                if (t.startsWith("inet ") && !t.startsWith("inet 127.")) {
                    sb.append("• ").append(iface).append(": ").append(t.split("\\s+")[1]).append('\n');
                }
            }
        }
        if (route != null) {
            for (String line : route.split("\n")) {
                if (line.startsWith("default")) {
                    sb.append("• Ruta por defecto: ").append(line.trim()).append('\n');
                    break;
                }
            }
        }
        return sb.toString().trim();
    }

    /** Deja solo las líneas útiles del resumen de dumpsys wifi (ya filtrado por grep). */
    static String summarizeWifiDump(String out) {
        if (out == null || out.trim().isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        int lines = 0;
        for (String line : out.split("\n")) {
            String t = line.trim();
            if (t.isEmpty() || t.length() > 220) continue;
            sb.append("• ").append(t).append('\n');
            if (++lines >= 15) break;
        }
        return sb.toString().trim();
    }

    static String firstLine(String s) {
        if (s == null) return "";
        String t = s.trim();
        int i = t.indexOf('\n');
        return i < 0 ? t : t.substring(0, i).trim();
    }

    static String trim(String s, int max) {
        if (s == null) return "";
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max) + "…";
    }
}
