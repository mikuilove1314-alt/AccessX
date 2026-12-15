package com.a11ybox;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.AbsListView;
import android.widget.ScrollView;

import java.io.ByteArrayOutputStream;

public class NavWeb extends WebView {

    public interface Selector {
        void onSelect(int index);

        void onDrag(float progress);

        void onRelease(float progress, float velocity);
    }

    private View source;
    private Selector selector;
    private boolean ready;
    private String pendingShot;
    private float lastProgress = -1f;

    private final Handler h = new Handler(Looper.getMainLooper());
    private long last;
    private Runnable pending;

    public NavWeb(Context c) {
        this(c, null);
    }

    public NavWeb(Context c, AttributeSet a) {
        super(c, a);
        setBackgroundColor(Color.TRANSPARENT);
        setVerticalScrollBarEnabled(false);
        setHorizontalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
        setLayerType(View.LAYER_TYPE_HARDWARE, null);

        WebSettings st = getSettings();
        st.setJavaScriptEnabled(true);
        st.setAllowFileAccess(true);
        st.setDomStorageEnabled(true);
        st.setSupportZoom(false);
        st.setBuiltInZoomControls(false);

        addJavascriptInterface(new Bridge(), "Nav");
        setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                ready = true;
                if (pendingShot != null) {
                    evaluateJavascript("setBackdrop('" + pendingShot + "')", null);
                    pendingShot = null;
                }
                if (dark) evaluateJavascript("setDark(true)", null);
                if (lastProgress >= 0) {
                    evaluateJavascript("setProgress(" + lastProgress + ")", null);
                }
            }
        });
        loadUrl("file:///android_asset/nav.html");
    }

    private boolean dark;

    public void setDark(boolean on) {
        dark = on;
        if (ready) evaluateJavascript(on ? "setDark(true)" : "setDark(false)", null);
    }

    public void setSelector(Selector s) {
        selector = s;
    }

    public void setSource(View v) {
        source = v;
        refresh();
    }

    public void pushState(final float progress) {
        final float p = Math.max(0f, Math.min(2f, progress));
        if (Math.abs(p - lastProgress) < 0.001f) return;
        lastProgress = p;
        if (ready) evaluateJavascript("setProgress(" + p + ")", null);
    }

    public void refresh() {
        capture();
    }

    public void refreshThrottled() {
        long now = System.currentTimeMillis();
        if (now - last < 130) {
            if (pending == null) {
                pending = () -> {
                    pending = null;
                    last = System.currentTimeMillis();
                    capture();
                };
                h.postDelayed(pending, 140);
            }
            return;
        }
        last = now;
        capture();
    }

    public void bindScrollables(View root) {
        if (root == null) return;
        if (root instanceof ScrollView) {
            ((ScrollView) root).setOnScrollChangeListener(
                    (v, x, y, ox, oy) -> refreshThrottled());
        } else if (root instanceof AbsListView) {
            ((AbsListView) root).setOnScrollListener(new AbsListView.OnScrollListener() {
                @Override
                public void onScrollStateChanged(AbsListView v, int state) {
                    refreshThrottled();
                }

                @Override
                public void onScroll(AbsListView v, int a, int b, int c) {
                    refreshThrottled();
                }
            });
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) bindScrollables(g.getChildAt(i));
        }
    }

    private void capture() {
        final View s = source;
        int w = getWidth();
        int ht = getHeight();
        if (s == null || w <= 0 || ht <= 0) return;

        int[] sl = new int[2];
        int[] gl = new int[2];
        s.getLocationInWindow(sl);
        getLocationInWindow(gl);
        float dx = gl[0] - sl[0];
        float dy = gl[1] - sl[1];

        int bw = Math.max(8, w / 4);
        int bh = Math.max(4, ht / 4);
        Bitmap bm = null;
        try {
            bm = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bm);
            cv.drawColor(0xFFFAFAFC);
            float k = (float) bw / w;
            cv.scale(k, k);
            cv.translate(-dx, -dy);
            s.draw(cv);

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            bm.compress(Bitmap.CompressFormat.JPEG, 58, bos);
            String shot = "data:image/jpeg;base64,"
                    + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
            if (!ready) {
                pendingShot = shot;
            } else {
                evaluateJavascript("setBackdrop('" + shot + "')", null);
            }
        } catch (Throwable ignored) {
        } finally {
            if (bm != null) bm.recycle();
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        refresh();
    }

    private final class Bridge {

        @JavascriptInterface
        public void select(final int i) {
            if (selector != null) h.post(() -> selector.onSelect(i));
        }

        @JavascriptInterface
        public void drag(final float p) {
            if (selector != null) h.post(() -> selector.onDrag(p));
        }

        @JavascriptInterface
        public void release(final float p, final float vx) {
            if (selector != null) h.post(() -> selector.onRelease(p, vx));
        }

        @JavascriptInterface
        public void log(String s) {
            android.util.Log.i("AXNav", String.valueOf(s));
        }
    }
}
