package com.a11ybox;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebSettings;
import android.webkit.WebView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class JsRuntime {

    private static final Map<String, WebView> RUNNING = new HashMap<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private JsRuntime() {
    }

    public static boolean running(String id) {
        return RUNNING.containsKey(id);
    }

    public static void sync(final Context c, final List<Module> mods) {
        MAIN.post(() -> {
            for (Module m : mods) {
                if (!m.hasUi() && !m.jsFiles().isEmpty()) ensure(c, m);
            }
        });
    }

    public static void ensure(final Context c, final Module m) {
        if (m.hasUi() || m.jsFiles().isEmpty()) return;
        MAIN.post(() -> {
            if (RUNNING.containsKey(m.id)) return;
            try {
                WebView w = new WebView(c.getApplicationContext());
                WebSettings st = w.getSettings();
                st.setJavaScriptEnabled(true);
                st.setAllowFileAccess(true);
                st.setDomStorageEnabled(true);
                w.addJavascriptInterface(new JsHub(c, m, s -> {
                    android.util.Log.i("ModBoxJS/" + m.name, s);
                }, w), "JSBridge");
                w.loadUrl("file:///android_asset/runner.html");
                RUNNING.put(m.id, w);
                Runners.add(c, m);
            } catch (Throwable t) {
                android.util.Log.e("ModBoxJS", "常驻失败 " + m.name + " : " + t);
            }
        });
    }

    public static void stop(final String id) {
        MAIN.post(() -> {
            WebView w = RUNNING.remove(id);
            FloatWeb.closeOwner(id);
            Runners.remove(null, id);
            if (w != null) {
                try {
                    w.loadUrl("about:blank");
                    w.destroy();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    public static void stopAll() {
        MAIN.post(() -> {
            for (WebView w : RUNNING.values()) {
                try {
                    w.destroy();
                } catch (Throwable ignored) {
                }
            }
            RUNNING.clear();
        });
    }
}
