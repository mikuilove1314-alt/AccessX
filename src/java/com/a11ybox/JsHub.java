package com.a11ybox;

import android.content.Context;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import java.io.File;

public class JsHub {

    public interface Sink {
        void log(String s);
    }

    private final Context ctx;
    private final Module module;
    private final Sink sink;
    private final WebView web;

    public JsHub(Context ctx, Module module, Sink sink, WebView web) {
        this.ctx = ctx;
        this.module = module;
        this.sink = sink;
        this.web = web;
    }

    private void emit(String s) {
        if (sink != null) sink.log(s);
    }

    static boolean uiBool(java.util.function.Supplier<Boolean> f, boolean def) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            try {
                return f.get();
            } catch (Throwable t) {
                return def;
            }
        }
        final boolean[] box = new boolean[]{def};
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            try {
                box[0] = f.get();
            } catch (Throwable ignored) {
            } finally {
                latch.countDown();
            }
        });
        try {
            latch.await(2500, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (Throwable ignored) {
        }
        return box[0];
    }

    private void postJs(String js) {
        if (web == null) return;
        web.post(() -> {
            try {
                web.evaluateJavascript(js, null);
            } catch (Throwable ignored) {
            }
        });
    }

    @JavascriptInterface
    public String getScript() {
        StringBuilder sb = new StringBuilder();
        for (File f : module.jsFiles()) sb.append(ModuleStore.read(f)).append("\n;\n");
        return sb.toString();
    }

    @JavascriptInterface
    public void log(String s) {
        emit(s);
    }

    @JavascriptInterface
    public void toast(final String s) {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                android.widget.Toast.makeText(ctx, s, android.widget.Toast.LENGTH_SHORT).show());
    }

    @JavascriptInterface
    public String exec(String cmd) {
        String r = Shell.exec(cmd, 30000);
        emit(r);
        return r;
    }

    @JavascriptInterface
    public boolean back() {
        A11yService a = A11yService.get();
        if (a == null) {
            emit("无障碍未开启，back() 不可用");
            return false;
        }
        return a.back();
    }

    @JavascriptInterface
    public boolean click(int x, int y) {
        A11yService a = A11yService.get();
        if (a == null) {
            emit("无障碍未开启，click() 不可用");
            return false;
        }
        return a.click(x, y);
    }

    @JavascriptInterface
    public boolean swipe(int x1, int y1, int x2, int y2, int d) {
        A11yService a = A11yService.get();
        if (a == null) {
            emit("无障碍未开启，swipe() 不可用");
            return false;
        }
        return a.swipe(x1, y1, x2, y2, Math.max(80, d));
    }

    @JavascriptInterface
    public void sleep(int ms) {
        try {
            Thread.sleep(Math.min(Math.max(ms, 0), 10000));
        } catch (Throwable ignored) {
        }
    }

    @JavascriptInterface
    public void done() {
        emit("— 模块执行结束 —");
    }

    @JavascriptInterface
    public boolean tapOn() {
        A11yService a = A11yService.get();
        if (a == null) {
            emit("无障碍未开启，悬浮层开不了");
            return false;
        }
        boolean ok = uiBool(() -> {
            TapOverlay t = a.tap();
            t.setCallback(id -> postJs("window.__TAP_CB&&window.__TAP_CB("
                    + org.json.JSONObject.quote(id) + ")"));
            return t.showMarker() && t.showPanel();
        }, false);
        emit("悬浮点击器 => " + (ok ? "已打开" : "打开失败"));
        return ok;
    }

    @JavascriptInterface
    public boolean floatOpen(String html, int wDp, int hDp, int xDp, int yDp) {
        A11yService a = A11yService.get();
        if (a == null) {
            emit("无障碍未开启，悬浮窗开不了");
            return false;
        }
        boolean ok = uiBool(() -> FloatWeb.open(a, module.id, html, wDp, hDp, xDp, yDp), false);
        emit("悬浮窗 => " + (ok ? "已打开" : "打开失败"));
        return ok;
    }

    @JavascriptInterface
    public void stopSelf() {
        emit("模块自行结束");
        JsRuntime.stop(module.id);
    }

    @JavascriptInterface
    public void floatClose() {
        uiBool(() -> {
            FloatWeb.closeOwner(module.id);
            return true;
        }, false);
        emit("悬浮窗 => 已关闭");
    }

    @JavascriptInterface
    public void floatEval(String js) {
        FloatWeb.eval(js);
    }

    @JavascriptInterface
    public boolean floatShown() {
        return FloatWeb.alive();
    }

    @JavascriptInterface
    public void tapOff() {
        A11yService a = A11yService.get();
        if (a == null) return;
        uiBool(() -> {
            a.tapStopAll();
            return true;
        }, false);
        emit("悬浮点击器 => 已关闭");
    }

    @JavascriptInterface
    public void panel(String json) {
        A11yService a = A11yService.get();
        if (a == null) return;
        uiBool(() -> {
            a.tap().setPanel(json);
            return true;
        }, false);
    }

    @JavascriptInterface
    public void panelStatus(String text) {
        A11yService a = A11yService.get();
        if (a == null) return;
        uiBool(() -> {
            a.tap().setStatus(text);
            return true;
        }, false);
    }

    @JavascriptInterface
    public boolean clickStart(int x, int y, int ms) {
        A11yService a = A11yService.get();
        if (a == null) {
            emit("无障碍未开启，连点不可用");
            return false;
        }
        boolean ok = uiBool(() -> a.tap().start(x, y, ms), false);
        emit("连点 => " + (ok ? "开始 " + ms + "ms @" + x + "," + y : "启动失败"));
        return ok;
    }

    @JavascriptInterface
    public void clickStop() {
        A11yService a = A11yService.get();
        if (a == null) return;
        uiBool(() -> {
            a.tap().stop();
            return true;
        }, false);
        emit("连点 => 已停止");
    }

    @JavascriptInterface
    public boolean clickRunning() {
        A11yService a = A11yService.get();
        return a != null && uiBool(() -> a.tap().running(), false);
    }

    @JavascriptInterface
    public String markerPos() {
        A11yService a = A11yService.get();
        if (a == null) return "-1,-1";
        final String[] out = new String[]{"-1,-1"};
        uiBool(() -> {
            int[] p = a.tap().point();
            out[0] = p[0] + "," + p[1];
            return true;
        }, false);
        return out[0];
    }

    @JavascriptInterface
    public void tapUseMarker() {
        A11yService a = A11yService.get();
        if (a == null) return;
        uiBool(() -> {
            a.tap().useMarker();
            return true;
        }, false);
    }

    @JavascriptInterface
    public String apps() {
        return Sys.apps(ctx);
    }

    @JavascriptInterface
    public String appInfo(String pkg) {
        return Sys.appInfo(ctx, pkg);
    }

    @JavascriptInterface
    public String appStop(String pkg) {
        return Sys.stop(pkg);
    }

    @JavascriptInterface
    public String appDisable(String pkg, boolean off) {
        return Sys.disable(pkg, off);
    }

    @JavascriptInterface
    public String permGrant(String pkg, String perm, boolean on) {
        return Sys.grant(pkg, perm, on);
    }

    @JavascriptInterface
    public String setting(String ns, String key, String value) {
        return Sys.setting(ns, key, value);
    }

    @JavascriptInterface
    public String apkPath(String pkg) {
        return Sys.apkPath(pkg);
    }

    @JavascriptInterface
    public String apkExport(String pkg, String dest) {
        return Sys.exportApk(pkg, dest);
    }

    @JavascriptInterface
    public String apkInstall(String path) {
        return Sys.install(path);
    }

    @JavascriptInterface
    public String hook(String target) {
        emit(Sys.hook(target));
        return Sys.hook(target);
    }
}
