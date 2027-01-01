package com.kiraai.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Captura de paquetes sin root estilo SharkDroid/PCAPdroid (2.5.0):
 * VPN local de Android (VpnService) que ve el tráfico IP de ESTE cel,
 * lo guarda en .pcap (LINKTYPE_RAW) y lo reenvía con sockets protegidos
 * para no dejar al cel sin internet: UDP completo (incluye DNS) y TCP
 * con un proxy básico propio (SYN/ACK/datos/FIN, ventana del cliente).
 * Kira se excluye del túnel para que su chat/llaves salgan directo.
 * Límites: no es modo monitor, no ve tráfico de otros dispositivos,
 * IPv6 e ICMP no se reenvían, y TLS/QUIC va cifrado (IPs/puertos/DNS sí).
 */
public class KismetVpnService extends VpnService {
    public static final String ACTION_START = "com.kiraai.app.KISMET_CAPTURE_START";
    public static final String ACTION_STOP = "com.kiraai.app.KISMET_CAPTURE_STOP";

    public static volatile boolean running = false;
    public static volatile long packetCount = 0, byteCount = 0, startedAt = 0;
    public static volatile String pcapPath = "", lastError = "";
    private static final List<String> FLOWS = new ArrayList<>();
    private static final List<String> DNS = new ArrayList<>();

    private ParcelFileDescriptor tun;
    private FileOutputStream tunOut;
    private BufferedOutputStream pcapOut;
    private Thread captureThread;
    private final AtomicInteger ipId = new AtomicInteger(1);
    private final Map<String, UdpNat> udpNat = new ConcurrentHashMap<>();
    private final Map<String, TcpFlow> tcpFlows = new ConcurrentHashMap<>();

    public static List<String> flowsSnapshot() {
        synchronized (FLOWS) { return new ArrayList<>(FLOWS); }
    }
    public static List<String> dnsSnapshot() {
        synchronized (DNS) { return new ArrayList<>(DNS); }
    }
    private static void addFlow(String s) {
        synchronized (FLOWS) {
            if (!FLOWS.contains(s)) {
                FLOWS.add(0, s);
                while (FLOWS.size() > 40) FLOWS.remove(FLOWS.size() - 1);
            }
        }
    }
    private static void addDns(String s) {
        synchronized (DNS) {
            if (!DNS.contains(s)) {
                DNS.add(0, s);
                while (DNS.size() > 40) DNS.remove(DNS.size() - 1);
            }
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopCapture();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_STICKY;
        startForegroundNotification();
        try {
            startCapture();
        } catch (Exception e) {
            lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
            running = false;
            stopForeground(true);
            stopSelf();
        }
        return START_STICKY;
    }

    private void startForegroundNotification() {
        String channelId = "kismet_capture";
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            nm.createNotificationChannel(new NotificationChannel(channelId, "Captura Kismet", NotificationManager.IMPORTANCE_LOW));
        }
        Intent open = new Intent(this, KismetToolsActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, channelId) : new Notification.Builder(this);
        Notification n = b.setContentTitle("🦈 Capturando paquetes (sin root)")
                .setContentText("VPN local de Kira activa. Toca para ver el estado o detenerla.")
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(77, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(77, n);
        }
    }

    private void startCapture() throws Exception {
        Builder builder = new Builder();
        builder.setSession("Kira Kismet");
        builder.setMtu(1500);
        builder.addAddress("10.8.0.2", 32);
        builder.addRoute("0.0.0.0", 0);
        builder.addDnsServer("8.8.8.8");
        try { builder.addDisallowedApplication(getPackageName()); } catch (Exception ignored) { }
        tun = builder.establish();
        if (tun == null) throw new IOException("Android no dejó crear la VPN local (¿permiso negado?)");
        tunOut = new FileOutputStream(tun.getFileDescriptor());

        File dir = new File(getFilesDir(), "capturas");
        dir.mkdirs();
        String name = "kira-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".pcap";
        File file = new File(dir, name);
        pcapOut = new BufferedOutputStream(new FileOutputStream(file));
        writePcapHeader(pcapOut);
        pcapPath = file.getAbsolutePath();

        packetCount = 0; byteCount = 0; startedAt = System.currentTimeMillis(); lastError = "";
        synchronized (FLOWS) { FLOWS.clear(); }
        synchronized (DNS) { DNS.clear(); }
        running = true;
        captureThread = new Thread(this::captureLoop, "kismet-capture");
        captureThread.start();
    }

    private void writePcapHeader(OutputStream out) throws IOException {
        // magic LE, versión 2.4, snaplen 65535, LINKTYPE_RAW (101)
        writeIntLE(out, 0xa1b2c3d4);
        writeShortLE(out, 2); writeShortLE(out, 4);
        writeIntLE(out, 0); writeIntLE(out, 0);
        writeIntLE(out, 65535); writeIntLE(out, 101);
        out.flush();
    }
    private void writePcapPacket(byte[] pkt, int len) {
        if (pcapOut == null) return;
        try {
            long now = System.currentTimeMillis();
            synchronized (pcapOut) {
                writeIntLE(pcapOut, (int) (now / 1000));
                writeIntLE(pcapOut, (int) ((now % 1000) * 1000));
                writeIntLE(pcapOut, len);
                writeIntLE(pcapOut, len);
                pcapOut.write(pkt, 0, len);
                if (packetCount % 50 == 0) pcapOut.flush();
            }
        } catch (Exception ignored) { }
    }
    private static void writeIntLE(OutputStream out, int v) throws IOException {
        out.write(v & 0xFF); out.write((v >> 8) & 0xFF); out.write((v >> 16) & 0xFF); out.write((v >> 24) & 0xFF);
    }
    private static void writeShortLE(OutputStream out, int v) throws IOException {
        out.write(v & 0xFF); out.write((v >> 8) & 0xFF);
    }

    private void captureLoop() {
        byte[] buf = new byte[32767];
        try (FileInputStream in = new FileInputStream(tun.getFileDescriptor())) {
            int len;
            while (running && (len = in.read(buf)) > 0) {
                byte[] pkt = new byte[len];
                System.arraycopy(buf, 0, pkt, 0, len);
                packetCount++; byteCount += len;
                writePcapPacket(pkt, len);
                handlePacket(pkt, len);
            }
        } catch (Exception e) {
            if (running) lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }

    private void handlePacket(byte[] pkt, int len) {
        if (len < 20) return;
        int version = (pkt[0] >> 4) & 0xF;
        if (version != 4) return; // IPv6 no se reenvía (no hay ruta v6 en el túnel)
        int ihl = (pkt[0] & 0xF) * 4;
        if (ihl < 20 || len < ihl) return;
        int protocol = pkt[9] & 0xFF;
        String src = ip(pkt, 12), dst = ip(pkt, 16);
        try {
            if (protocol == 17 && len >= ihl + 8) handleUdp(pkt, len, ihl, src, dst);
            else if (protocol == 6 && len >= ihl + 20) handleTcp(pkt, len, ihl, src, dst);
            else if (protocol == 1) addFlow("ICMP " + src + " → " + dst + " (no se reenvía)");
            else addFlow("IP proto " + protocol + " " + src + " → " + dst);
        } catch (Exception ignored) { }
    }

    // ---------- UDP con NAT ----------
    private final class UdpNat {
        DatagramSocket socket;
        String srcIp, dstIp; int srcPort, dstPort;
        volatile long lastUse = System.currentTimeMillis();
    }
    private void handleUdp(byte[] pkt, int len, int ihl, String src, String dst) throws Exception {
        int srcPort = u16(pkt, ihl), dstPort = u16(pkt, ihl + 2);
        int udpLen = u16(pkt, ihl + 4);
        int payloadOff = ihl + 8;
        int payloadLen = Math.max(0, Math.min(len - payloadOff, udpLen - 8));
        addFlow("UDP " + src + ":" + srcPort + " → " + dst + ":" + dstPort);
        if (dstPort == 53) {
            String q = dnsQuestion(pkt, payloadOff, payloadLen);
            if (q != null) addDns(q);
        }
        String key = src + ":" + srcPort + ">" + dst + ":" + dstPort;
        UdpNat nat = udpNat.get(key);
        if (nat == null) {
            nat = new UdpNat();
            nat.srcIp = src; nat.srcPort = srcPort; nat.dstIp = dst; nat.dstPort = dstPort;
            nat.socket = new DatagramSocket();
            protect(nat.socket);
            udpNat.put(key, nat);
            final UdpNat fnat = nat;
            Thread t = new Thread(() -> udpReplyLoop(fnat), "kismet-udp");
            t.setDaemon(true); t.start();
        }
        nat.lastUse = System.currentTimeMillis();
        DatagramPacket dp = new DatagramPacket(pkt, payloadOff, payloadLen, InetAddress.getByName(dst), dstPort);
        nat.socket.send(dp);
    }
    private void udpReplyLoop(UdpNat nat) {
        byte[] buf = new byte[65535];
        try {
            nat.socket.setSoTimeout(120000);
            while (running && !nat.socket.isClosed()) {
                DatagramPacket dp = new DatagramPacket(buf, buf.length);
                nat.socket.receive(dp);
                nat.lastUse = System.currentTimeMillis();
                byte[] payload = new byte[dp.getLength()];
                System.arraycopy(dp.getData(), dp.getOffset(), payload, 0, dp.getLength());
                if (nat.srcPort == 53 || nat.dstPort == 53) {
                    String q = dnsQuestion(payload, 0, payload.length);
                    if (q != null) addDns(q);
                }
                byte[] pkt = buildUdpPacket(nat.dstIp, nat.dstPort, nat.srcIp, nat.srcPort, payload);
                packetCount++; byteCount += pkt.length;
                writePcapPacket(pkt, pkt.length);
                writeTun(pkt);
            }
        } catch (Exception ignored) {
        } finally {
            udpNat.remove(nat.srcIp + ":" + nat.srcPort + ">" + nat.dstIp + ":" + nat.dstPort);
            try { nat.socket.close(); } catch (Exception ignored) { }
        }
    }

    // ---------- TCP: proxy básico ----------
    private final class TcpFlow {
        String srcIp, dstIp; int srcPort, dstPort;
        long clientNext, serverNext, lastClientAck;
        int clientWindow = 65535;
        Socket socket; OutputStream out;
        volatile boolean connected = false, closed = false;
    }
    private void handleTcp(byte[] pkt, int len, int ihl, String src, String dst) throws Exception {
        int srcPort = u16(pkt, ihl), dstPort = u16(pkt, ihl + 2);
        long seq = u32(pkt, ihl + 4), ack = u32(pkt, ihl + 8);
        int tcpHl = ((pkt[ihl + 12] >> 4) & 0xF) * 4;
        if (tcpHl < 20 || len < ihl + tcpHl) return;
        int flags = pkt[ihl + 13] & 0xFF;
        int window = u16(pkt, ihl + 14);
        int payloadOff = ihl + tcpHl;
        int payloadLen = Math.max(0, len - payloadOff);
        boolean syn = (flags & 0x02) != 0, ackF = (flags & 0x10) != 0;
        boolean fin = (flags & 0x01) != 0, rst = (flags & 0x04) != 0;
        String key = src + ":" + srcPort + ">" + dst + ":" + dstPort;
        addFlow("TCP " + src + ":" + srcPort + " → " + dst + ":" + dstPort);

        if (rst) {
            TcpFlow f = tcpFlows.remove(key);
            if (f != null) closeFlow(f);
            return;
        }
        TcpFlow flow = tcpFlows.get(key);
        if (syn && !ackF) {
            if (flow != null) {
                if (flow.connected) sendTcp(flow, 0x12, null, 0, 0); // retransmite SYN-ACK
                return;
            }
            flow = new TcpFlow();
            flow.srcIp = src; flow.srcPort = srcPort; flow.dstIp = dst; flow.dstPort = dstPort;
            flow.clientNext = seq + 1;
            flow.serverNext = 1000 + (System.nanoTime() & 0xFFFFF);
            flow.lastClientAck = flow.serverNext;
            flow.clientWindow = Math.max(4096, window);
            tcpFlows.put(key, flow);
            final TcpFlow ff = flow;
            Thread t = new Thread(() -> connectTcp(ff, key), "kismet-tcp-connect");
            t.setDaemon(true); t.start();
            return;
        }
        if (flow == null) return;
        if (ackF) {
            flow.lastClientAck = ack;
            flow.clientWindow = Math.max(4096, window);
        }
        if (payloadLen > 0 && flow.connected && flow.out != null) {
            long expected = flow.clientNext;
            if (seq + payloadLen > expected) {
                int skip = (int) Math.max(0, expected - seq);
                if (skip < payloadLen) {
                    try {
                        flow.out.write(pkt, payloadOff + skip, payloadLen - skip);
                        flow.out.flush();
                    } catch (Exception e) { closeFlow(flow); tcpFlows.remove(key); return; }
                    flow.clientNext = seq + payloadLen;
                }
            }
            sendTcp(flow, 0x10, null, 0, 0); // ACK
        }
        if (fin) {
            flow.clientNext = Math.max(flow.clientNext, seq + payloadLen + 1);
            sendTcp(flow, 0x10, null, 0, 0);
            try { if (flow.socket != null) flow.socket.shutdownOutput(); } catch (Exception ignored) { }
        }
    }
    private void connectTcp(TcpFlow flow, String key) {
        try {
            Socket s = new Socket();
            protect(s);
            s.connect(new InetSocketAddress(flow.dstIp, flow.dstPort), 8000);
            s.setTcpNoDelay(true);
            flow.socket = s;
            flow.out = s.getOutputStream();
            flow.connected = true;
            sendTcp(flow, 0x12, null, 0, 0); // SYN-ACK
            flow.serverNext++; // el SYN consume un número de secuencia
            Thread reader = new Thread(() -> tcpReplyLoop(flow, key), "kismet-tcp-read");
            reader.setDaemon(true); reader.start();
        } catch (Exception e) {
            // destino inalcanzable: RST al cliente para que no se quede colgado
            try { sendTcp(flow, 0x14, null, 0, 0); } catch (Exception ignored) { }
            tcpFlows.remove(key);
            closeFlow(flow);
        }
    }
    private void tcpReplyLoop(TcpFlow flow, String key) {
        byte[] buf = new byte[1200];
        try {
            java.io.InputStream in = flow.socket.getInputStream();
            int n;
            while (running && !flow.closed && (n = in.read(buf)) > 0) {
                // respeta la ventana que anunció el cliente
                long waitStart = System.currentTimeMillis();
                while (!flow.closed && flow.serverNext - flow.lastClientAck > flow.clientWindow
                        && System.currentTimeMillis() - waitStart < 5000) {
                    Thread.sleep(20);
                }
                sendTcp(flow, 0x18, buf, 0, n); // PSH+ACK
                flow.serverNext += n;
            }
            if (!flow.closed) {
                sendTcp(flow, 0x11, null, 0, 0); // FIN+ACK
                flow.serverNext++;
            }
        } catch (Exception ignored) {
        } finally {
            tcpFlows.remove(key);
            closeFlow(flow);
        }
    }
    private void closeFlow(TcpFlow f) {
        f.closed = true;
        try { if (f.socket != null) f.socket.close(); } catch (Exception ignored) { }
    }
    private void sendTcp(TcpFlow flow, int flags, byte[] payload, int off, int len) {
        byte[] pkt = buildTcpPacket(flow.dstIp, flow.dstPort, flow.srcIp, flow.srcPort,
                flow.serverNext, flow.clientNext, flags, payload, off, len);
        packetCount++; byteCount += pkt.length;
        writePcapPacket(pkt, pkt.length);
        writeTun(pkt);
    }

    // ---------- construcción de paquetes IPv4 ----------
    private synchronized void writeTun(byte[] pkt) {
        if (tunOut == null) return;
        try { tunOut.write(pkt); tunOut.flush(); } catch (Exception ignored) { }
    }
    private byte[] buildUdpPacket(String src, int srcPort, String dst, int dstPort, byte[] payload) {
        int total = 20 + 8 + payload.length;
        byte[] pkt = new byte[total];
        ipHeader(pkt, total, 17, src, dst);
        put16(pkt, 20, srcPort); put16(pkt, 22, dstPort);
        put16(pkt, 24, 8 + payload.length); put16(pkt, 26, 0); // checksum UDP 0 = sin checksum (válido en IPv4)
        System.arraycopy(payload, 0, pkt, 28, payload.length);
        return pkt;
    }
    private byte[] buildTcpPacket(String src, int srcPort, String dst, int dstPort,
                                  long seq, long ack, int flags, byte[] payload, int off, int len) {
        boolean syn = (flags & 0x02) != 0;
        int tcpHl = syn ? 24 : 20; // con opción MSS en el SYN-ACK
        int total = 20 + tcpHl + len;
        byte[] pkt = new byte[total];
        ipHeader(pkt, total, 6, src, dst);
        put16(pkt, 20, srcPort); put16(pkt, 22, dstPort);
        put32(pkt, 24, seq); put32(pkt, 28, ack);
        pkt[32] = (byte) ((tcpHl / 4) << 4);
        pkt[33] = (byte) flags;
        put16(pkt, 34, 65535); // ventana
        put16(pkt, 36, 0); put16(pkt, 38, 0);
        if (syn) { pkt[40] = 2; pkt[41] = 4; put16(pkt, 42, 1200); }
        if (payload != null && len > 0) System.arraycopy(payload, off, pkt, 20 + tcpHl, len);
        put16(pkt, 36, tcpChecksum(pkt, tcpHl + len));
        return pkt;
    }
    private void ipHeader(byte[] pkt, int total, int protocol, String src, String dst) {
        pkt[0] = 0x45;
        put16(pkt, 2, total);
        put16(pkt, 4, ipId.getAndIncrement() & 0xFFFF);
        put16(pkt, 6, 0x4000); // Don't Fragment
        pkt[8] = 64;
        pkt[9] = (byte) protocol;
        putIp(pkt, 12, src); putIp(pkt, 16, dst);
        put16(pkt, 10, checksum(pkt, 0, 20));
    }
    private int tcpChecksum(byte[] pkt, int tcpLen) {
        long sum = 0;
        // pseudo-cabecera
        sum += u16(pkt, 12) + u16(pkt, 14) + u16(pkt, 16) + u16(pkt, 18);
        sum += 6 + tcpLen;
        for (int i = 0; i < tcpLen - 1; i += 2) sum += u16(pkt, 20 + i);
        if (tcpLen % 2 == 1) sum += (pkt[20 + tcpLen - 1] & 0xFF) << 8;
        while ((sum >> 16) != 0) sum = (sum & 0xFFFF) + (sum >> 16);
        return (int) (~sum & 0xFFFF);
    }
    private static int checksum(byte[] data, int off, int len) {
        long sum = 0;
        for (int i = 0; i < len - 1; i += 2) sum += u16(data, off + i);
        if (len % 2 == 1) sum += (data[off + len - 1] & 0xFF) << 8;
        while ((sum >> 16) != 0) sum = (sum & 0xFFFF) + (sum >> 16);
        return (int) (~sum & 0xFFFF);
    }
    private static int u16(byte[] b, int off) {
        return ((b[off] & 0xFF) << 8) | (b[off + 1] & 0xFF);
    }
    private static long u32(byte[] b, int off) {
        return ((long) (b[off] & 0xFF) << 24) | ((b[off + 1] & 0xFF) << 16) | ((b[off + 2] & 0xFF) << 8) | (b[off + 3] & 0xFF);
    }
    private static void put16(byte[] b, int off, int v) {
        b[off] = (byte) (v >> 8); b[off + 1] = (byte) v;
    }
    private static void put32(byte[] b, int off, long v) {
        b[off] = (byte) (v >> 24); b[off + 1] = (byte) (v >> 16); b[off + 2] = (byte) (v >> 8); b[off + 3] = (byte) v;
    }
    private static String ip(byte[] b, int off) {
        return (b[off] & 0xFF) + "." + (b[off + 1] & 0xFF) + "." + (b[off + 2] & 0xFF) + "." + (b[off + 3] & 0xFF);
    }
    private static void putIp(byte[] b, int off, String ip) {
        String[] parts = ip.split("\\.");
        for (int i = 0; i < 4 && i < parts.length; i++) {
            try { b[off + i] = (byte) Integer.parseInt(parts[i]); } catch (Exception ignored) { }
        }
    }
    static String dnsQuestion(byte[] data, int off, int len) {
        try {
            if (len < 13) return null;
            int qd = u16(data, off + 4);
            if (qd < 1) return null;
            StringBuilder sb = new StringBuilder();
            int pos = off + 12, end = off + len, guard = 0;
            while (pos < end && guard++ < 40) {
                int l = data[pos] & 0xFF;
                if (l == 0) break;
                if ((l & 0xC0) == 0xC0) break; // puntero de compresión: no seguir
                if (pos + 1 + l > end) return null;
                if (sb.length() > 0) sb.append('.');
                sb.append(new String(data, pos + 1, l, java.nio.charset.StandardCharsets.US_ASCII));
                pos += 1 + l;
            }
            return sb.length() == 0 ? null : sb.toString();
        } catch (Exception e) { return null; }
    }

    private void stopCapture() {
        running = false;
        for (UdpNat nat : udpNat.values()) { try { nat.socket.close(); } catch (Exception ignored) { } }
        udpNat.clear();
        for (TcpFlow f : tcpFlows.values()) closeFlow(f);
        tcpFlows.clear();
        try { if (pcapOut != null) { pcapOut.flush(); pcapOut.close(); } } catch (Exception ignored) { }
        pcapOut = null;
        try { if (tunOut != null) tunOut.close(); } catch (Exception ignored) { }
        tunOut = null;
        try { if (tun != null) tun.close(); } catch (Exception ignored) { }
        tun = null;
    }
    @Override public void onRevoke() {
        stopCapture();
        stopForeground(true);
        stopSelf();
        super.onRevoke();
    }
    @Override public void onDestroy() {
        stopCapture();
        super.onDestroy();
    }
}
