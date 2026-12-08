package com.kiraai.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Ajustes. Las llaves se cifran con AES-GCM usando una clave del Android Keystore (no sale del cel). */
public final class Prefs {
    public static final int MAX_GROQ = 5;
    private static final String ALIAS = "kira_llaves_v1";
    private final SharedPreferences sp;

    public Prefs(Context c) { sp = c.getApplicationContext().getSharedPreferences("kira", Context.MODE_PRIVATE); }
    public SharedPreferences raw() { return sp; }

    // ---------- llaves cifradas ----------
    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        if (ks.containsAlias(ALIAS)) return ((KeyStore.SecretKeyEntry) ks.getEntry(ALIAS, null)).getSecretKey();
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build());
        return kg.generateKey();
    }
    static String enc(String plain) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key());
        byte[] iv = c.getIV(), ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
        byte[] all = new byte[iv.length + ct.length];
        System.arraycopy(iv, 0, all, 0, iv.length); System.arraycopy(ct, 0, all, iv.length, ct.length);
        return Base64.encodeToString(all, Base64.NO_WRAP);
    }
    static String dec(String b64) throws Exception {
        byte[] all = Base64.decode(b64, Base64.NO_WRAP);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, all, 0, 12));
        return new String(c.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8);
    }
    public String secret(String name) {
        String v = sp.getString("sec_" + name, null);
        if (v == null || v.isEmpty()) return "";
        try { return dec(v); } catch (Exception e) { return ""; }
    }
    /** commit() = se guarda al instante en disco. */
    public boolean setSecret(String name, String value) {
        SharedPreferences.Editor e = sp.edit();
        if (value == null || value.trim().isEmpty()) e.remove("sec_" + name);
        else { try { e.putString("sec_" + name, enc(value.trim())); } catch (Exception ex) { return false; } }
        return e.commit();
    }
    public static String mask(String k) {
        if (k == null || k.isEmpty()) return "";
        if (k.length() <= 8) return "••••";
        return k.substring(0, 4) + "••••••" + k.substring(k.length() - 4);
    }
    public static String cleanKey(String k) { return k == null ? "" : k.replaceAll("\\s+", "").replace("\"", "").replace("'", ""); }

    public static int maxKeys(String prov) {
        for (String[] p : Ai.OPENAI_PROVS) if (p[0].equals(prov)) return Integer.parseInt(p[3]);
        return prov.equals("gemini") ? 4 : 0;
    }
    /** Nombre interno de la llave i (compatible con 1.0: groq0..4 y "gemini"). */
    public static String keyName(String prov, int i) { return prov.equals("gemini") ? (i == 0 ? "gemini" : "gemini" + i) : prov + i; }
    public java.util.List<String> keys(String prov) {
        java.util.List<String> l = new java.util.ArrayList<>();
        for (int i = 0; i < maxKeys(prov); i++) { String k = secret(keyName(prov, i)); if (!k.isEmpty()) l.add(k); }
        return l;
    }
    public java.util.List<String> groqKeys() { return keys("groq"); }
    public java.util.List<String> geminiKeys() { return keys("gemini"); }
    public String geminiKey() { return secret("gemini"); }
    public boolean anyKey() {
        for (String[] p : Ai.OPENAI_PROVS) if (!keys(p[0]).isEmpty()) return true;
        return !geminiKeys().isEmpty() || !server().isEmpty();
    }

    // ---------- ajustes normales ----------
    public boolean adult() { return sp.getBoolean("adult", false); }
    public boolean voice() { return sp.getBoolean("voice", false); }
    public boolean multi() { return sp.getBoolean("multi", false); }
    public boolean handsPaused() { return sp.getBoolean("hands_paused", false); }
    public void setHandsPaused(boolean p) { sp.edit().putBoolean("hands_paused", p).commit(); }
    public String server() { return sp.getString("server", "").trim(); }
    public void put(String k, boolean v) { sp.edit().putBoolean(k, v).commit(); }
    public void put(String k, String v) { sp.edit().putString(k, v).commit(); }
    public void put(String k, int v) { sp.edit().putInt(k, v).commit(); }
    public String str(String k, String d) { return sp.getString(k, d); }
    public int num(String k, int d) { return sp.getInt(k, d); }
    public boolean flag(String k, boolean d) { return sp.getBoolean(k, d); }
    public boolean intense() { return adult() && sp.getBoolean("intense", false); }
    public String mood() { return sp.getString("mood", "auto"); }
    public String theme() { return sp.getString("theme", "noche"); }
}
