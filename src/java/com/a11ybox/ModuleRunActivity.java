package com.a11ybox;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.List;

public class ModuleRunActivity extends Activity {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }

    private WebView web;
    private TextView logView, title;
    private ScrollView logWrap;
    private Module module;
    private final StringBuilder logBuf = new StringBuilder();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private static ModuleRunActivity LIVE;

    public static void finishLive(String id) {
        if (LIVE != null && LIVE.module != null && LIVE.module.id.equals(id)) {
            try {
                LIVE.finish();
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_run);

        web = findViewById(R.id.rWeb);
        logView = findViewById(R.id.rLog);
        logWrap = findViewById(R.id.rLogWrap);
        title = findViewById(R.id.rTitle);

        String id = getIntent().getStringExtra("id");
        for (Module m : Module.loadAll(this)) if (m.id.equals(id)) module = m;
        if (module == null) {
            finish();
            return;
        }
        title.setText(module.name);
        LIVE = this;
        Runners.add(this, module);

        findViewById(R.id.rClose).setOnClickListener(v -> finish());
        findViewById(R.id.rLogBtn).setOnClickListener(v ->
                logWrap.setVisibility(logWrap.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));

        if (!module.hasUi()) {

            Intent it = new Intent(this, ConsoleActivity.class);
            it.putExtra("id", module.id);
            startActivity(it);
            finish();
            return;
        }

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        try {
            s.setAllowFileAccessFromFileURLs(true);
            s.setAllowUniversalAccessFromFileURLs(true);
        } catch (Throwable ignored) {
        }
        s.setMediaPlaybackRequiresUserGesture(false);
        web.setBackgroundColor(Color.parseColor("#FFFFFF"));
        web.addJavascriptInterface(new Bridge(), "MB");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return false;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                injectRuntime();
            }
        });

        web.loadUrl("file://" + module.uiIndex().getAbsolutePath());
        log("模块已启动：" + module.name);
        log("目录 ui/ js/ adb/ 已挂载，桥接对象 = MB");
    }

    private void injectRuntime() {
        String helper =
                "(function(){\n" +
                "  if (window.__MB_HELPER__) return; window.__MB_HELPER__ = true;\n" +
                "  window.MbApi = {\n" +
                "    log: function(s){ MB.log(String(s)); },\n" +
                "    toast: function(s){ MB.toast(String(s)); },\n" +
                "    adb: function(name, args){ return MB.adb(String(name), args == null ? '' : String(args)); },\n" +
                "    adbList: function(){ return JSON.parse(MB.adbList()); },\n" +
                "    sh: function(c){ return MB.sh(String(c)); },\n" +
                "    sh2: function(c,sec){ return MB.sh2(String(c), sec|0); },\n" +
                "    start: function(c,sec){ return MB.shStart(String(c), sec|0); },\n" +
                "    poll: function(id){ return MB.shPoll(id|0); },\n" +
                "    chInfo: function(){ return JSON.parse(MB.shellInfo()); },\n" +
                "    chReset: function(){ return JSON.parse(MB.shellReset()); },\n" +
                "    chSet: function(n){ MB.setChannel(String(n)); },\n" +
                "    openShizuku: function(){ MB.openShizuku(); },\n" +
                "    requestPerm: function(){ return MB.requestPerm(); },\n" +
                "    back: function(){ return MB.back(); },\n" +
                "    home: function(){ return MB.home(); },\n" +
                "    recents: function(){ return MB.recents(); },\n" +
                "    click: function(x,y){ return MB.click(x|0, y|0); },\n" +
                "    swipe: function(a,b,c,d,t){ return MB.swipe(a|0,b|0,c|0,d|0,(t|0)||300); },\n" +
                "    sleep: function(ms){ MB.sleep(ms|0); },\n" +
                "    close: function(){ MB.close(); },\n" +
                "    meta: function(){ return JSON.parse(MB.meta()); },\n" +
                "    text: function(f){ return MB.readFile(String(f)); },\n" +
                "    overlay: function(on){ return MB.overlay(on ? true : false); },\n" +
                "    overlayRefresh: function(){ return JSON.parse(MB.overlayRefresh()); },\n" +
                "    overlayVisible: function(){ return MB.overlayVisible(); },\n" +
                "    nodes: function(){ return JSON.parse(MB.nodes()); },\n" +
                "    apps: function(){ return JSON.parse(MB.apps()); },\n" +
                "    appInfo: function(p){ return JSON.parse(MB.appInfo(String(p))); },\n" +
                "    appStop: function(p){ return MB.appStop(String(p)); },\n" +
                "    appDisable: function(p,off){ return MB.appDisable(String(p), off ? true : false); },\n" +
                "    permGrant: function(p,perm,on){ return MB.permGrant(String(p), String(perm), on ? true : false); },\n" +
                "    setting: function(ns,k,v){ return MB.setting(String(ns), String(k), v == null ? null : String(v)); },\n" +
                "    apkPath: function(p){ return MB.apkPath(String(p)); },\n" +
                "    apkExport: function(p,d){ return MB.apkExport(String(p), d == null ? '' : String(d)); },\n" +
                "    apkInstall: function(path){ return MB.apkInstall(String(path)); },\n" +
                "    hook: function(t){ return MB.hook(String(t)); }\n" +
                "  };\n" +
                "  window.MB_A11Y = function(){ return MB.a11yReady(); };\n" +
                "})();";
        web.evaluateJavascript(helper, null);
        log("运行时已注入：MbApi（含 apps/appInfo/setting/apkExport 等系统接口）");

        String html = ModuleStore.read(module.uiIndex());
        boolean selfLinked = html.contains("js/") || html.contains("adb/");
        if (!selfLinked) {
            List<File> files = module.jsFiles();
            for (File f : files) {
                String code = ModuleStore.read(f);
                log("自动加载 js/" + f.getName());
                web.evaluateJavascript("(function(){try{\n" + code + "\n}catch(e){MB.log('[js/'"
                        + f.getName() + "] ' + e);}})();", null);
            }
            if (files.isEmpty()) log("js/ 为空，UI 只走 adb/ 与无障碍");
        } else {
            log("页面已自行引入 js/ 或 adb/，跳过自动加载");
        }
    }

    @Override
    protected void onDestroy() {
        try {
            A11yService a = A11yService.get();
            if (a != null) a.overlayHide();
        } catch (Throwable ignored) {
        }
        try {
            web.destroy();
        } catch (Throwable ignored) {
        }
        if (LIVE == this) LIVE = null;
        if (module != null) Runners.remove(this, module.id);
        super.onDestroy();
    }

    private void log(final String s) {
        ui.post(() -> {
            logBuf.append(s).append("\n");
            logView.setText(logBuf.toString());
            logWrap.post(() -> logWrap.fullScroll(ScrollView.FOCUS_DOWN));
        });
    }

    private String readScript(File f) {
        return ModuleStore.read(f);
    }

    private File findAdb(String name) {
        if (name == null) return null;
        name = name.trim();
        File direct = new File(module.adbDir(), name);
        if (direct.isFile()) return direct;
        File sh = new File(module.adbDir(), name.endsWith(".sh") ? name : name + ".sh");
        if (sh.isFile()) return sh;

        File legacy = new File(module.dir, name);
        return legacy.isFile() ? legacy : null;
    }

    public class Bridge {

        @JavascriptInterface
        public String meta() {
            try {
                JSONObject o = new JSONObject();
                o.put("id", module.id);
                o.put("name", module.name);
                o.put("version", module.version);
                o.put("author", module.author);
                o.put("desc", module.desc);
                JSONArray js = new JSONArray();
                for (File f : module.jsFiles()) js.put(f.getName());
                JSONArray adb = new JSONArray();
                for (File f : module.adbFiles()) adb.put(f.getName());
                o.put("js", js);
                o.put("adb", adb);
                o.put("a11y", A11yService.ready());
                o.put("overlay", true);
                o.put("shizuku", Shell.shizukuReady());
                return o.toString();
            } catch (Throwable t) {
                return "{}";
            }
        }

        @JavascriptInterface
        public boolean a11yReady() {
            return A11yService.ready();
        }

        @JavascriptInterface
        public void log(String s) {
            ModuleRunActivity.this.log(s);
        }

        @JavascriptInterface
        public void toast(String s) {
            ui.post(() -> android.widget.Toast.makeText(ModuleRunActivity.this, s,
                    android.widget.Toast.LENGTH_SHORT).show());
        }

        @JavascriptInterface
        public String adbList() {
            JSONArray a = new JSONArray();
            for (File f : module.adbFiles()) a.put(f.getName());
            return a.toString();
        }

        @JavascriptInterface
        public String adb(String name, String args) {
            File f = findAdb(name);
            if (f == null) {
                log("没有 adb/" + name);
                return "缺少 adb/" + name;
            }
            log("▶ adb/" + f.getName() + (args.isEmpty() ? "" : " " + args));
            String out = Shell.execScript(ModuleRunActivity.this, f.getName(), readScript(f), args);
            log(out);
            return out;
        }

        @JavascriptInterface
        public String sh(String cmd) {
            log("▶ sh -c " + cmd);
            String out = Shell.exec(cmd, 12000);
            log(out);
            return out;
        }

        @JavascriptInterface
        public String sh2(String cmd, int sec) {
            log("▶ sh -c " + cmd);
            String out = Shell.exec(cmd, sec <= 0 ? 12000 : sec * 1000L);
            log(out);
            return out;
        }

        @JavascriptInterface
        public int shStart(String cmd, int sec) {
            log("▶ sh -c " + cmd);
            return Shell.execStart(cmd, sec <= 0 ? 12000 : sec * 1000L);
        }

        @JavascriptInterface
        public String shPoll(int id) {
            String r = Shell.execPoll(id);
            if (!"null".equals(r)) log(r);
            return r;
        }

        @JavascriptInterface
        public void openShizuku() {
            Shell.init(ModuleRunActivity.this);
            Shell.openShizuku();
            log("跳转 Shizuku");
        }

        @JavascriptInterface
        public boolean requestPerm() {
            boolean r = Shell.requestPerm();
            log("请求 Shizuku 授权 => " + r);
            return r;
        }

        @JavascriptInterface
        public String shellInfo() {
            String r = Shell.info();
            log("通道：" + r);
            return r;
        }

        @JavascriptInterface
        public String shellReset() {
            String r = Shell.resetChannel();
            log("通道已重置：" + r);
            return r;
        }

        @JavascriptInterface
        public void setChannel(String name) {
            Shell.setChannel(name);
            log("执行通道 → " + Shell.channelName(Shell.channel()));
        }

        @JavascriptInterface
        public boolean back() {
            A11yService a = A11yService.get();
            if (a == null) { log("无障碍未开启"); return false; }
            boolean r = a.back();
            log("back() => " + r);
            return r;
        }

        @JavascriptInterface
        public boolean home() {
            A11yService a = A11yService.get();
            if (a == null) { log("无障碍未开启"); return false; }
            return a.home();
        }

        @JavascriptInterface
        public boolean recents() {
            A11yService a = A11yService.get();
            if (a == null) { log("无障碍未开启"); return false; }
            return a.recents();
        }

        @JavascriptInterface
        public boolean click(int x, int y) {
            A11yService a = A11yService.get();
            if (a == null) { log("无障碍未开启"); return false; }
            return a.click(x, y);
        }

        @JavascriptInterface
        public boolean swipe(int x1, int y1, int x2, int y2, int d) {
            A11yService a = A11yService.get();
            if (a == null) { log("无障碍未开启"); return false; }
            return a.swipe(x1, y1, x2, y2, Math.max(80, d));
        }

        @JavascriptInterface
        public void sleep(int ms) {
            try {
                Thread.sleep(Math.min(Math.max(ms, 0), 15000));
            } catch (Throwable ignored) {
            }
        }

        @JavascriptInterface
        public boolean overlay(boolean on) {
            A11yService a = A11yService.get();
            if (a == null) {
                log("无障碍未开启，不能画悬浮层");
                return false;
            }
            if (on) {
                boolean r = a.overlayShow();
                log("悬浮绘制 => " + (r ? "已开启" : "开启失败 " + a.lastError));
                return r;
            }
            a.overlayHide();
            log("悬浮绘制 => 已关闭");
            return true;
        }

        @JavascriptInterface
        public String overlayRefresh() {
            A11yService a = A11yService.get();
            if (a == null) return "[]";
            a.overlayRefresh();
            return Inspect.toJson(Inspect.collect(a));
        }

        @JavascriptInterface
        public boolean overlayVisible() {
            A11yService a = A11yService.get();
            return a != null && a.overlayVisible();
        }

        @JavascriptInterface
        public String nodes() {
            A11yService a = A11yService.get();
            return a == null ? "[]" : a.nodesJson();
        }

        @JavascriptInterface
        public String readFile(String rel) {
            File f = new File(module.dir, rel);
            return f.isFile() ? ModuleStore.read(f) : "";
        }

        @JavascriptInterface
        public void close() {
            ui.post(ModuleRunActivity.this::finish);
        }

        @JavascriptInterface
        public String apps() {
            return Sys.apps(ModuleRunActivity.this);
        }

        @JavascriptInterface
        public String appInfo(String pkg) {
            return Sys.appInfo(ModuleRunActivity.this, pkg);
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
            log(Sys.hook(target));
            return Sys.hook(target);
        }
    }
}
