package com.a11ybox;

import android.content.Context;

import java.util.LinkedHashMap;
import java.util.Map;

public final class Runners {

    private static final Map<String, String> MAP = new LinkedHashMap<>();
    private static Context app;
    public static Runnable listener;

    private static void fire() {
        if (listener != null) {
            new android.os.Handler(android.os.Looper.getMainLooper()).post(listener);
        }
    }

    private Runners() {
    }

    public static synchronized void add(Context c, Module m) {
        if (m == null || m.id == null) return;
        if (c != null) app = c.getApplicationContext();
        String old = MAP.put(m.id, m.name);
        if (old == null || !old.equals(m.name)) {
            KeepAliveService.update(c);
            fire();
        }
    }

    public static synchronized void remove(Context c, String id) {
        if (id == null) return;
        if (MAP.remove(id) != null) {
            KeepAliveService.update(c != null ? c : app);
            fire();
        }
    }

    public static synchronized void clear() {
        MAP.clear();
    }

    public static synchronized boolean has(String id) {
        return id != null && MAP.containsKey(id);
    }

    public static synchronized int count() {
        return MAP.size();
    }

    public static synchronized String firstId() {
        for (String id : MAP.keySet()) return id;
        return null;
    }

    public static synchronized String firstName() {
        for (String n : MAP.values()) return n;
        return "";
    }

    public static synchronized String allNames() {
        StringBuilder sb = new StringBuilder();
        for (String n : MAP.values()) {
            if (sb.length() > 0) sb.append("、");
            sb.append(n);
        }
        return sb.toString();
    }
}
