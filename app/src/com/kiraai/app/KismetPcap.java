package com.kiraai.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Visor de capturas sin root (2.5.0): parser propio de .pcap y .pcapng,
 * sin librerías externas. Resume paquetes, duración, protocolos, IPs,
 * puertos y consultas DNS, y lista los primeros paquetes.
 */
public final class KismetPcap {
    private KismetPcap() { }

    private static final class Stats {
        int packets = 0;
        long bytes = 0;
        double firstTs = -1, lastTs = -1;
        final Map<String, Integer> protocols = new HashMap<>();
        final Map<String, Integer> ips = new HashMap<>();
        final Map<String, Integer> ports = new HashMap<>();
        final List<String> dns = new ArrayList<>();
        final List<String> first = new ArrayList<>();
    }

    public static String summarize(byte[] data, String name) {
        if (data == null || data.length < 24) return "❌ Ese archivo es demasiado chico para ser una captura pcap/pcapng.";
        try {
            Stats st = new Stats();
            String format;
            if (isPcapng(data)) { format = "pcapng"; parsePcapng(data, st); }
            else { format = "pcap"; parsePcap(data, st); }
            if (st.packets == 0) return "❌ No encontré paquetes en " + name + ". ¿Seguro que es un .pcap o .pcapng?";
            StringBuilder sb = new StringBuilder();
            sb.append("🦈 ").append(name).append(" (").append(format).append(")\n");
            sb.append("Paquetes: ").append(st.packets).append(" · Bytes: ").append(humanBytes(st.bytes));
            if (st.firstTs >= 0 && st.lastTs > st.firstTs) {
                sb.append(" · Duración: ").append(String.format(Locale.US, "%.1f", st.lastTs - st.firstTs)).append(" s");
            }
            sb.append("\n\nProtocolos:\n").append(top(st.protocols, 8));
            sb.append("\nIPs más frecuentes:\n").append(top(st.ips, 10));
            if (!st.ports.isEmpty()) sb.append("\nPuertos más frecuentes:\n").append(top(st.ports, 10));
            if (!st.dns.isEmpty()) {
                sb.append("\nConsultas DNS (").append(st.dns.size()).append("):\n");
                for (int i = 0; i < Math.min(st.dns.size(), 30); i++) sb.append("• ").append(st.dns.get(i)).append('\n');
            }
            sb.append("\nPrimeros paquetes:\n");
            for (String line : st.first) sb.append(line).append('\n');
            return sb.toString().trim();
        } catch (Exception e) {
            return "❌ No pude leer esa captura: " + e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : " — " + e.getMessage())
                    + "\nPuede estar truncada o ser de un formato raro.";
        }
    }

    private static String humanBytes(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return String.format(Locale.US, "%.1f KB", b / 1024.0);
        return String.format(Locale.US, "%.1f MB", b / 1048576.0);
    }
    private static String top(Map<String, Integer> map, int n) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(map.entrySet());
        Collections.sort(list, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(list.size(), n); i++) {
            sb.append("• ").append(list.get(i).getKey()).append(": ").append(list.get(i).getValue()).append('\n');
        }
        return sb.toString();
    }
    private static void bump(Map<String, Integer> map, String key) {
        Integer v = map.get(key);
        map.put(key, v == null ? 1 : v + 1);
    }

    // ---------- pcap clásico ----------
    private static boolean isPcapng(byte[] d) {
        return d.length >= 4 && (d[0] & 0xFF) == 0x0A && (d[1] & 0xFF) == 0x0D && (d[2] & 0xFF) == 0x0D && (d[3] & 0xFF) == 0x0A;
    }
    private static void parsePcap(byte[] d, Stats st) throws Exception {
        long magic = u32le(d, 0);
        boolean le, nano;
        if (magic == 0xa1b2c3d4L) { le = false; nano = false; }
        else if (magic == 0xd4c3b2a1L) { le = true; nano = false; }
        else if (magic == 0xa1b23c4dL) { le = false; nano = true; }
        else if (magic == 0x4d3cb2a1L) { le = true; nano = true; }
        else throw new Exception("no es pcap ni pcapng (magic desconocido)");
        int linktype = (int) u32(d, 20, le);
        int pos = 24;
        while (pos + 16 <= d.length) {
            long sec = u32(d, pos, le), frac = u32(d, pos + 4, le);
            long incl = u32(d, pos + 8, le);
            pos += 16;
            if (incl < 0 || incl > 16 * 1024 * 1024 || pos + incl > d.length) break;
            double ts = sec + frac / (nano ? 1e9 : 1e6);
            addPacket(st, d, pos, (int) incl, linktype, ts);
            pos += (int) incl;
        }
    }

    // ---------- pcapng ----------
    private static void parsePcapng(byte[] d, Stats st) throws Exception {
        boolean le = true;
        int linktype = 1;
        double tsResol = 1e6;
        int pos = 0;
        while (pos + 12 <= d.length) {
            long type = u32(d, pos, le);
            if (type == 0x0A0D0D0AL) {
                // Section Header Block: el byte-order magic decide el orden
                long bomLe = u32le(d, pos + 8);
                if (bomLe == 0x1A2B3C4DL) le = true;
                else if (bomLe == 0x4D3C2B1AL) le = false;
                else throw new Exception("pcapng con byte-order magic inválido");
                type = u32(d, pos, le);
            }
            long total = u32(d, pos + 4, le);
            if (total < 12 || pos + total > d.length) break;
            int body = pos + 8;
            if (type == 1) { // Interface Description Block
                linktype = u16(d, body, le);
                tsResol = 1e6;
                // opciones: busca if_tsresol (código 9)
                int opt = body + 8, optEnd = (int) (pos + total - 4);
                while (opt + 4 <= optEnd) {
                    int code = u16(d, opt, le), olen = u16(d, opt + 2, le);
                    if (code == 0) break;
                    if (code == 9 && olen >= 1 && opt + 4 < optEnd) {
                        int v = d[opt + 4] & 0xFF;
                        tsResol = (v & 0x80) != 0 ? Math.pow(2, v & 0x7F) : Math.pow(10, v);
                    }
                    opt += 4 + ((olen + 3) / 4) * 4;
                }
            } else if (type == 6) { // Enhanced Packet Block
                long tsHigh = u32(d, body + 4, le), tsLow = u32(d, body + 8, le);
                long capLen = u32(d, body + 12, le);
                double ts = ((tsHigh << 32) | tsLow) / tsResol;
                int pktOff = body + 20;
                if (capLen >= 0 && pktOff + capLen <= pos + total) {
                    addPacket(st, d, pktOff, (int) capLen, linktype, ts);
                }
            } else if (type == 3) { // Simple Packet Block
                long origLen = u32(d, body, le);
                int capLen = (int) Math.min(origLen, total - 16);
                if (capLen > 0) addPacket(st, d, body + 4, capLen, linktype, -1);
            }
            pos += (int) total;
        }
    }

    // ---------- decodificación IP ----------
    private static void addPacket(Stats st, byte[] d, int off, int len, int linktype, double ts) {
        st.packets++;
        st.bytes += len;
        if (ts >= 0) {
            if (st.firstTs < 0) st.firstTs = ts;
            st.lastTs = Math.max(st.lastTs, ts);
        }
        int ipOff = off, ipLen = len;
        if (linktype == 1) { // Ethernet
            if (len < 14) { bump(st.protocols, "Ethernet (truncado)"); return; }
            int ethertype = u16be(d, off + 12);
            ipOff = off + 14; ipLen = len - 14;
            if (ethertype == 0x8100 && ipLen >= 4) { // VLAN
                ethertype = u16be(d, ipOff + 2);
                ipOff += 4; ipLen -= 4;
            }
            if (ethertype != 0x0800 && ethertype != 0x86DD) {
                bump(st.protocols, "Ethernet 0x" + Integer.toHexString(ethertype));
                if (st.first.size() < 30) st.first.add(st.packets + ". Ethernet tipo 0x" + Integer.toHexString(ethertype) + " · " + len + " B");
                return;
            }
        } else if (linktype == 113) { // Linux cooked
            if (len < 16) return;
            ipOff = off + 16; ipLen = len - 16;
        } else if (linktype == 276) { // Linux cooked v2
            if (len < 20) return;
            ipOff = off + 20; ipLen = len - 20;
        }
        // 101 = RAW (IP directo), 12/14 también IP en la práctica
        if (ipLen < 1) return;
        int version = (d[ipOff] >> 4) & 0xF;
        if (version == 6) {
            bump(st.protocols, "IPv6");
            if (ipLen >= 40) {
                bump(st.ips, ipv6(d, ipOff + 8));
                bump(st.ips, ipv6(d, ipOff + 24));
                int next = d[ipOff + 6] & 0xFF;
                decodeL4(st, d, ipOff + 40, ipLen - 40, next, ipv6(d, ipOff + 8), ipv6(d, ipOff + 24), len);
            }
            return;
        }
        if (version != 4 || ipLen < 20) {
            bump(st.protocols, "Otro");
            return;
        }
        int ihl = (d[ipOff] & 0xF) * 4;
        if (ihl < 20 || ipLen < ihl) return;
        int protocol = d[ipOff + 9] & 0xFF;
        String src = ipv4(d, ipOff + 12), dst = ipv4(d, ipOff + 16);
        bump(st.ips, src); bump(st.ips, dst);
        decodeL4(st, d, ipOff + ihl, ipLen - ihl, protocol, src, dst, len);
    }
    private static void decodeL4(Stats st, byte[] d, int off, int len, int protocol, String src, String dst, int frameLen) {
        String name;
        int srcPort = -1, dstPort = -1;
        if (protocol == 6) {
            name = "TCP";
            if (len >= 4) { srcPort = u16be(d, off); dstPort = u16be(d, off + 2); }
        } else if (protocol == 17) {
            name = "UDP";
            if (len >= 8) {
                srcPort = u16be(d, off); dstPort = u16be(d, off + 2);
                if (srcPort == 53 || dstPort == 53) {
                    String q = KismetVpnService.dnsQuestion(d, off + 8, len - 8);
                    if (q != null && !st.dns.contains(q)) st.dns.add(q);
                    name = "DNS (UDP)";
                }
            }
        } else if (protocol == 1 || protocol == 58) {
            name = "ICMP";
        } else {
            name = "IP proto " + protocol;
        }
        bump(st.protocols, name);
        if (srcPort > 0) bump(st.ports, String.valueOf(srcPort));
        if (dstPort > 0) bump(st.ports, String.valueOf(dstPort));
        if (st.first.size() < 30) {
            StringBuilder line = new StringBuilder();
            line.append(st.packets).append(". ").append(name).append(' ').append(src);
            if (srcPort > 0) line.append(':').append(srcPort);
            line.append(" → ").append(dst);
            if (dstPort > 0) line.append(':').append(dstPort);
            line.append(" · ").append(frameLen).append(" B");
            st.first.add(line.toString());
        }
    }

    private static String ipv4(byte[] d, int off) {
        return (d[off] & 0xFF) + "." + (d[off + 1] & 0xFF) + "." + (d[off + 2] & 0xFF) + "." + (d[off + 3] & 0xFF);
    }
    private static String ipv6(byte[] d, int off) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            if (i > 0) sb.append(':');
            sb.append(Integer.toHexString(u16be(d, off + i * 2)));
        }
        return sb.toString();
    }
    private static int u16be(byte[] d, int off) {
        return ((d[off] & 0xFF) << 8) | (d[off + 1] & 0xFF);
    }
    private static int u16(byte[] d, int off, boolean le) {
        return le ? (d[off] & 0xFF) | ((d[off + 1] & 0xFF) << 8) : u16be(d, off);
    }
    private static long u32le(byte[] d, int off) {
        return (d[off] & 0xFFL) | ((d[off + 1] & 0xFFL) << 8) | ((d[off + 2] & 0xFFL) << 16) | ((d[off + 3] & 0xFFL) << 24);
    }
    private static long u32(byte[] d, int off, boolean le) {
        if (le) return u32le(d, off);
        return ((d[off] & 0xFFL) << 24) | ((d[off + 1] & 0xFFL) << 16) | ((d[off + 2] & 0xFFL) << 8) | (d[off + 3] & 0xFFL);
    }
}
