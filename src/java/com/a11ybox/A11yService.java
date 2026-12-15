package com.a11ybox;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.view.accessibility.AccessibilityEvent;

public class A11yService extends AccessibilityService {

    private static volatile A11yService instance;

    private Inspect.Overlay inspect;
    private TapOverlay tap;
    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable refreshTask = () -> {
        Inspect.Overlay o = inspect;
        if (o != null) o.refresh();
    };

    public static A11yService get() {
        return instance;
    }

    public static boolean ready() {
        return instance != null;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onDestroy() {
        try {
            if (tap != null) {
                tap.stop();
                tap.hideMarker();
                tap.hidePanel();
            }
        } catch (Throwable ignored) {
        }
        try {
            if (inspect != null) inspect.hide();
        } catch (Throwable ignored) {
        }
        h.removeCallbacks(refreshTask);
        instance = null;
        super.onDestroy();
    }

    private <T> T onMain(java.util.concurrent.Callable<T> c, T def) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            try {
                return c.call();
            } catch (Throwable t) {
                lastError = String.valueOf(t);
                return def;
            }
        }
        final Object[] box = new Object[1];
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        h.post(() -> {
            try {
                box[0] = c.call();
            } catch (Throwable t) {
                lastError = String.valueOf(t);
            } finally {
                latch.countDown();
            }
        });
        try {
            latch.await(2500, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (Throwable ignored) {
        }
        return box[0] == null ? def : (T) box[0];
    }

    public volatile String lastError = "";

    public TapOverlay tap() {
        if (tap == null) tap = new TapOverlay(this);
        return tap;
    }

    public void tapStopAll() {
        if (tap != null) {
            tap.stop();
            tap.hideMarker();
            tap.hidePanel();
        }
    }

    public String selfTest() {
        String r = onMain(() -> {
            StringBuilder sb = new StringBuilder();
            sb.append("无障碍服务：").append(ready() ? "已连接" : "未连接").append('\n');
            int wc = 0;
            try {
                java.util.List<android.view.accessibility.AccessibilityWindowInfo> ws = getWindows();
                wc = ws == null ? 0 : ws.size();
            } catch (Throwable t) {
                sb.append("getWindows 异常：").append(t).append('\n');
            }
            sb.append("窗口数量：").append(wc).append('\n');
            java.util.List<Inspect.Node> ns = Inspect.collect(this);
            int click = 0, edit = 0;
            for (Inspect.Node n : ns) {
                if (n.clickable) click++;
                if (n.editable) edit++;
            }
            sb.append("组件总数：").append(ns.size())
                    .append("（可点 ").append(click).append(" / 可输入 ").append(edit).append("）\n");
            if (!ns.isEmpty()) {
                Inspect.Node f = ns.get(0);
                sb.append("首个节点：").append(f.cls).append(' ').append(f.pkg).append('\n');
            }
            try {
                android.view.View probe = new android.view.View(this);
                android.view.WindowManager wm =
                        (android.view.WindowManager) getSystemService(android.content.Context.WINDOW_SERVICE);
                android.view.WindowManager.LayoutParams lp = new android.view.WindowManager.LayoutParams(
                        1, 1, android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                        android.graphics.PixelFormat.TRANSLUCENT);
                wm.addView(probe, lp);
                wm.removeView(probe);
                sb.append("加窗测试：成功\n");
            } catch (Throwable t) {
                sb.append("加窗测试：失败 ").append(t).append('\n');
            }
            sb.append("悬浮层：").append(inspect != null && inspect.visible() ? "显示中" : "未显示").append('\n');
            if (lastError != null && !lastError.isEmpty()) sb.append("最近错误：").append(lastError);
            return sb.toString();
        }, "主线程超时，未拿到结果");
        return r == null ? "自检失败" : r;
    }

    public boolean overlayShow() {
        Boolean ok = onMain(() -> {
            if (inspect == null) inspect = new Inspect.Overlay(this);
            boolean r = inspect.show();
            if (!r) {
                lastError = inspect.err;
                inspect = null;
            }
            return r;
        }, Boolean.FALSE);
        return ok != null && ok;
    }

    public void overlayHide() {
        onMain(() -> {
            if (inspect != null) inspect.hide();
            return Boolean.TRUE;
        }, Boolean.FALSE);
    }

    public boolean overlayVisible() {
        Boolean v = onMain(() -> inspect != null && inspect.visible(), Boolean.FALSE);
        return v != null && v;
    }

    public boolean overlayRefresh() {
        Boolean v = onMain(() -> inspect != null && inspect.refresh(), Boolean.FALSE);
        return v != null && v;
    }

    public String nodesJson() {
        String s = onMain(() -> Inspect.toJson(Inspect.collect(this)), "[]");
        return s == null ? "[]" : s;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {

        if (inspect != null && inspect.visible()) {
            h.removeCallbacks(refreshTask);
            h.postDelayed(refreshTask, 400);
        }
    }

    @Override
    public void onInterrupt() {
    }

    public boolean back() {
        return performGlobalAction(GLOBAL_ACTION_BACK);
    }

    public boolean home() {
        return performGlobalAction(GLOBAL_ACTION_HOME);
    }

    public boolean recents() {
        return performGlobalAction(GLOBAL_ACTION_RECENTS);
    }

    public boolean click(float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription.Builder b = new GestureDescription.Builder();
        b.addStroke(new GestureDescription.StrokeDescription(p, 0, 60));
        return dispatchGesture(b.build(), null, null);
    }

    public boolean swipe(float x1, float y1, float x2, float y2, int duration) {
        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        GestureDescription.Builder b = new GestureDescription.Builder();
        b.addStroke(new GestureDescription.StrokeDescription(p, 0, Math.max(50, duration)));
        return dispatchGesture(b.build(), null, null);
    }
}
