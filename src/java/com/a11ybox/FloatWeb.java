package com.a11ybox;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

public final class FloatWeb {

    private static FloatWeb cur;

    private final A11yService s;
    private final WindowManager wm;
    private final float den;
    private final String owner;
    private FrameLayout box;
    private WindowManager.LayoutParams lp;
    private WebView web;
    private boolean shown;

    private FloatWeb(A11yService s, String owner) {
        this.s = s;
        this.owner = owner == null ? "" : owner;
        this.den = s.getResources().getDisplayMetrics().density;
        this.wm = (WindowManager) s.getSystemService(Context.WINDOW_SERVICE);
    }

    public static boolean open(A11yService s, String owner, String html, int wDp, int hDp, int xDp, int yDp) {
        if (s == null) return false;
        close();
        FloatWeb f = new FloatWeb(s, owner);
        boolean ok = f.show(html, wDp, hDp, xDp, yDp);
        if (ok) cur = f;
        return ok;
    }

    public static void close() {
        FloatWeb f = cur;
        cur = null;
        if (f != null) f.hide();
    }

    public static void closeOwner(String id) {
        if (cur != null && (id == null || cur.owner.equals(id))) close();
    }

    public static boolean alive() {
        return cur != null && cur.shown;
    }

    public static void eval(final String js) {
        final FloatWeb f = cur;
        if (f == null || f.web == null) return;
        f.web.post(() -> {
            try {
                f.web.evaluateJavascript(js, null);
            } catch (Throwable ignored) {
            }
        });
    }

    private boolean show(String html, int wDp, int hDp, int xDp, int yDp) {
        try {
            web = new WebView(s);
            web.setBackgroundColor(0x00000000);
            WebSettings st = web.getSettings();
            st.setJavaScriptEnabled(true);
            st.setDomStorageEnabled(true);
            st.setAllowFileAccess(true);
            web.setVerticalScrollBarEnabled(false);
            web.setHorizontalScrollBarEnabled(false);
            web.setOverScrollMode(View.OVER_SCROLL_NEVER);
            web.addJavascriptInterface(new Bridge(), "AX");

            LinearLayout col = new LinearLayout(s);
            col.setOrientation(LinearLayout.VERTICAL);

            View handle = new View(s);
            GradientDrawable hd = new GradientDrawable();
            hd.setColor(0x40000000);
            hd.setCornerRadius(3 * den);
            handle.setBackground(hd);
            LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(
                    (int) (40 * den), (int) (5 * den));
            hp.topMargin = (int) (6 * den);
            hp.gravity = Gravity.CENTER_HORIZONTAL;
            col.addView(handle, hp);

            LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
            wp.topMargin = (int) (4 * den);
            col.addView(web, wp);

            box = new FrameLayout(s);
            box.addView(col, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

            int w = (int) ((wDp <= 0 ? 240 : wDp) * den);
            int h = (int) ((hDp <= 0 ? 140 : hDp) * den);
            lp = new WindowManager.LayoutParams(w, h,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    android.graphics.PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.x = xDp >= 0 ? (int) (xDp * den) : (int) (24 * den);
            lp.y = yDp >= 0 ? (int) (yDp * den) : (int) (300 * den);

            drag(handle);
            wm.addView(box, lp);
            shown = true;
            web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
            return true;
        } catch (Throwable t) {
            hide();
            return false;
        }
    }

    private void drag(View handle) {
        handle.setOnTouchListener(new View.OnTouchListener() {
            float sx, sy;
            int ox, oy;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX();
                        sy = e.getRawY();
                        ox = lp.x;
                        oy = lp.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        lp.x = ox + (int) (e.getRawX() - sx);
                        lp.y = oy + (int) (e.getRawY() - sy);
                        try {
                            wm.updateViewLayout(box, lp);
                        } catch (Throwable ignored) {
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    private void hide() {
        shown = false;
        if (box != null && wm != null) {
            try {
                wm.removeView(box);
            } catch (Throwable ignored) {
            }
        }
        if (web != null) {
            try {
                web.loadUrl("about:blank");
                web.destroy();
            } catch (Throwable ignored) {
            }
        }
        box = null;
        web = null;
    }

    private void resize(int wDp, int hDp) {
        if (lp == null || box == null) return;
        lp.width = (int) ((wDp <= 0 ? 240 : wDp) * den);
        lp.height = (int) ((hDp <= 0 ? 140 : hDp) * den);
        try {
            wm.updateViewLayout(box, lp);
        } catch (Throwable ignored) {
        }
    }

    private void move(int xDp, int yDp) {
        if (lp == null || box == null) return;
        lp.x = (int) (xDp * den);
        lp.y = (int) (yDp * den);
        try {
            wm.updateViewLayout(box, lp);
        } catch (Throwable ignored) {
        }
    }

    private final class Bridge {

        @JavascriptInterface
        public void toast(final String t) {
            JsHub.uiBool(() -> {
                android.widget.Toast.makeText(s, t, android.widget.Toast.LENGTH_SHORT).show();
                return true;
            }, false);
        }

        @JavascriptInterface
        public void log(String t) {
            android.util.Log.i("AXFloat", String.valueOf(t));
        }

        @JavascriptInterface
        public boolean back() {
            return JsHub.uiBool(() -> s.back(), false);
        }

        @JavascriptInterface
        public boolean click(final int x, final int y) {
            return JsHub.uiBool(() -> s.click(x, y), false);
        }

        @JavascriptInterface
        public boolean swipe(final int x1, final int y1, final int x2, final int y2, final int d) {
            return JsHub.uiBool(() -> s.swipe(x1, y1, x2, y2, Math.max(80, d)), false);
        }

        @JavascriptInterface
        public String exec(String cmd) {
            return Shell.exec(cmd, 30000);
        }

        @JavascriptInterface
        public void close() {
            final String o = owner;
            JsHub.uiBool(() -> {
                FloatWeb.close();
                JsRuntime.stop(o);
                return true;
            }, false);
        }

        @JavascriptInterface
        public void resize(int wDp, int hDp) {
            JsHub.uiBool(() -> {
                FloatWeb.this.resize(wDp, hDp);
                return true;
            }, false);
        }

        @JavascriptInterface
        public void move(int xDp, int yDp) {
            JsHub.uiBool(() -> {
                FloatWeb.this.move(xDp, yDp);
                return true;
            }, false);
        }

        @JavascriptInterface
        public String screen() {
            android.util.DisplayMetrics m = s.getResources().getDisplayMetrics();
            return m.widthPixels + "x" + m.heightPixels + "@" + m.density;
        }
    }
}
