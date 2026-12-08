package com.kiraai.app;
import java.util.ArrayList;
import java.util.List;
/** Mensajes de sistema que pasan mientras la app está en segundo plano; se muestran al volver. */
public final class KiraLog {
    private static final List<String> pending = new ArrayList<>();
    public static synchronized void add(String m) { pending.add(m); }
    public static synchronized List<String> drain() { List<String> l = new ArrayList<>(pending); pending.clear(); return l; }
}
