package com.a11ybox;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;

public class ConsoleActivity extends Activity {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }

    private TextView out;
    private ScrollView scroll;
    private WebView web;
    private Module module;
    private StringBuilder buffer = new StringBuilder();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_console);
        out = findViewById(R.id.cOut);
        scroll = findViewById(R.id.cScroll);
        web = findViewById(R.id.cWeb);

        String id = getIntent().getStringExtra("id");
        for (Module m : Module.loadAll(this)) {
            if (m.id.equals(id)) module = m;
        }
        if (module == null) {
            out.setText("模块不存在");
            return;
        }
        ((TextView) findViewById(R.id.cTitle)).setText(module.name);
        findViewById(R.id.cStop).setOnClickListener(v -> finish());

        if (!module.jsFiles().isEmpty()) runJs(); else runShell();
    }

    private void runShell() {
        final java.util.List<File> adb = module.adbFiles();
        if (adb.isEmpty()) {
            log("这个模块里没有 js/ 也没有 adb/");
            return;
        }
        final File script = adb.get(0);
        new Thread(() -> {
            final String result = Shell.execScript(ConsoleActivity.this,
                    script.getName(), ModuleStore.read(script), "");
            runOnUiThread(() -> log(result));
        }).start();
    }

    private void runJs() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(true);
        s.setDomStorageEnabled(true);
        web.addJavascriptInterface(new JsHub(this, module, this::log, web), "JSBridge");
        web.loadUrl("file:///android_asset/runner.html");
    }

    private void log(final String s) {
        runOnUiThread(() -> {
            buffer.append(s).append("\n");
            out.setText(buffer.toString());
            scroll.post(() -> scroll.fullScroll(ScrollView.FOCUS_DOWN));
        });
    }

}
