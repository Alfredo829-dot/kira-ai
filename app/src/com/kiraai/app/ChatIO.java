package com.kiraai.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 1.5.3: exportar / importar la conversación (.txt legible o .json de respaldo con las fotos adentro). */
final class ChatIO {
    static final String MAGIC = "kira-ai-chat";
    static final class Msg { String role, text, via, reac, img, src, b64; long t; }

    static String stamp() { return new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date()); }

    // ---------- exportar ----------
    static String toTxt(List<Msg> l) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        StringBuilder sb = new StringBuilder("Cielo — conversación exportada\n\n");
        for (Msg m : l) {
            if (m.role.equals("system")) continue;
            String who = m.role.equals("user") ? "Tú" : "Kira";
            String tx = m.text == null ? "" : m.text.trim();
            if ((m.img != null || "foto perdida".equals(m.via)) && !tx.startsWith("[foto]")) tx = "[foto]" + (tx.isEmpty() ? "" : " " + tx);
            sb.append('[').append(f.format(new Date(m.t > 0 ? m.t : System.currentTimeMillis()))).append("] ").append(who).append(": ").append(tx.replace("\n", "\n    ")).append('\n');
        }
        return sb.toString();
    }

    static String toJson(android.content.Context c, List<Msg> l) throws Exception {
        JSONObject root = new JSONObject(); root.put("app", MAGIC); root.put("version", 2); root.put("appName", "Cielo"); root.put("exported", System.currentTimeMillis());
        JSONArray a = new JSONArray();
        for (Msg m : l) {
            if (m.role.equals("system")) continue;
            JSONObject o = new JSONObject().put("r", m.role).put("x", m.text == null ? "" : m.text).put("t", m.t);
            if (m.via != null && !m.via.isEmpty()) o.put("v", m.via);
            if (m.reac != null) o.put("re", m.reac);
            if (m.src != null) o.put("src", m.src);
            if (m.img != null) {
                o.put("im", m.img);
                File f = Img.file(c, m.img);
                if (f.exists() && f.length() < 4_000_000) { byte[] b = new byte[(int) f.length()]; try (FileInputStream in = new FileInputStream(f)) { int off = 0, n; while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n; } o.put("img64", Base64.encodeToString(b, Base64.NO_WRAP)); }
            }
            a.put(o);
        }
        root.put("messages", a);
        return root.toString(1);
    }

    // ---------- importar ----------
    /** Lee el contenido; detecta JSON o TXT. null si no se entiende. */
    static List<Msg> parse(android.content.Context c, String s) {
        if (s == null) return null;
        s = s.replace("\uFEFF", "").trim();
        if (s.startsWith("{") || s.startsWith("[")) { try { return parseJson(c, s); } catch (Exception e) { return null; } }
        return parseTxt(s);
    }

    static List<Msg> parseJson(android.content.Context c, String s) throws Exception {
        JSONArray a = s.startsWith("[") ? new JSONArray(s) : new JSONObject(s).getJSONArray("messages");
        List<Msg> out = new ArrayList<>();
        for (int i = 0; i < a.length() && out.size() < 400; i++) {   // 2.1: tope de mensajes importados
            JSONObject o = a.getJSONObject(i); Msg m = new Msg();
            m.role = o.optString("r", o.optString("role", "assistant")); if (!m.role.equals("user")) m.role = m.role.equals("system") ? "system" : "assistant";
            m.text = o.optString("x", o.optString("text", "")); if (m.text.length() > 20000) m.text = m.text.substring(0, 20000); m.t = o.optLong("t", 0);
            m.via = o.has("v") ? o.optString("v") : null; m.reac = o.has("re") ? o.optString("re") : null; m.src = o.has("src") ? o.optString("src") : null;
            String b64 = o.optString("img64", "");
            if (!b64.isEmpty() && b64.length() < 6_000_000) {
                try { byte[] b = Base64.decode(b64, Base64.DEFAULT);
                    boolean imgOk = b.length > 12 && ((b[0] == (byte)0xFF && b[1] == (byte)0xD8) || (b[0] == (byte)0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') || (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'));
                    if (imgOk) { String key = "i" + System.currentTimeMillis() + "_" + i + "_" + Math.abs(java.util.Arrays.hashCode(b) % 100000); try (java.io.FileOutputStream fo = new java.io.FileOutputStream(Img.file(c, key))) { fo.write(b); } m.img = key; }
                } catch (Exception ignored) { }
            }
            if (m.img == null && o.has("im") && !"foto perdida".equals(m.via)) m.via = "foto perdida";   // la foto venía pero no se pudo restaurar
            if (m.role.equals("system")) continue;
            if (m.text.isEmpty() && m.img == null && !"foto perdida".equals(m.via)) continue;
            out.add(m);
        }
        return out;
    }

    static final Pattern LINE = Pattern.compile("^\\s*(?:\\[([^\\]]{4,30})\\]\\s*)?(T[uú]|Yo|Kira|Alfredo)\\s*:\\s?(.*)$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    static List<Msg> parseTxt(String s) {
        List<Msg> out = new ArrayList<>(); Msg cur = null; boolean any = false;
        for (String line : s.split("\\r?\\n")) {
            Matcher m = LINE.matcher(line);
            if (m.matches()) {
                any = true; cur = new Msg();
                String who = m.group(2).toLowerCase(Locale.ROOT);
                cur.role = (who.equals("kira")) ? "assistant" : "user";
                cur.t = parseTime(m.group(1));
                String tx = m.group(3);
                if (tx.startsWith("[foto]")) { tx = tx.substring(6).trim(); cur.via = "foto perdida"; if (tx.isEmpty()) tx = "[foto]"; }
                cur.text = tx; out.add(cur);
            } else if (cur != null && !line.trim().isEmpty() && !line.startsWith("Kira AI —") && !line.startsWith("Cielo —")) {
                cur.text = cur.text + "\n" + line.trim();
            }
        }
        if (!any) return null;
        List<Msg> ok = new ArrayList<>(); for (Msg m : out) if (!m.text.trim().isEmpty()) ok.add(m);
        return ok;
    }
    static long parseTime(String s) {
        if (s == null) return 0;
        for (String fmt : new String[]{"yyyy-MM-dd HH:mm", "dd/MM/yyyy HH:mm", "d/M/yy HH:mm"}) { try { Date d = new SimpleDateFormat(fmt, Locale.US).parse(s.trim()); if (d != null) return d.getTime(); } catch (Exception ignored) { } }
        try { Date d = new SimpleDateFormat("HH:mm", Locale.US).parse(s.trim()); if (d != null) return 0; } catch (Exception ignored) { }
        return 0;
    }

    /** Proveedor mínimo para compartir el archivo exportado (content://<paquete>.share/<nombre>). */
    public static final class ShareProvider extends ContentProvider {
        @Override public boolean onCreate() { return true; }
        private File f(Uri u) { String n = u.getLastPathSegment(); if (n == null || !n.matches("[A-Za-z0-9._-]{1,80}")) n = "kira.txt"; File d = new File(getContext().getCacheDir(), "share"); d.mkdirs(); return new File(d, n); }   // 2.1: nombre seguro
        @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException { return ParcelFileDescriptor.open(f(u), ParcelFileDescriptor.MODE_READ_ONLY); }
        @Override public String getType(Uri u) { String n = String.valueOf(u.getLastPathSegment()); return n.endsWith(".json") ? "application/json" : (n.endsWith(".pcap") ? "application/vnd.tcpdump.pcap" : "text/plain"); }
        @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
            android.database.MatrixCursor c = new android.database.MatrixCursor(p != null ? p : new String[]{"_display_name", "_size"});
            File f = f(u); Object[] row = new Object[c.getColumnCount()];
            for (int i = 0; i < row.length; i++) { String col = c.getColumnName(i); row[i] = col.equals("_size") ? f.length() : f.getName(); }
            c.addRow(row); return c;
        }
        @Override public Uri insert(Uri u, ContentValues v) { return null; }
        @Override public int delete(Uri u, String s, String[] a) { return 0; }
        @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
    }
}
