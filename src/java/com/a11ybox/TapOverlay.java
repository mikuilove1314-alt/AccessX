package com.a11ybox;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

public final class TapOverlay {

    public interface Cb {
        void onClick(String id);
    }

    private static final int SIZE = 68;

    private final A11yService s;
    private final WindowManager wm;
    private final float den;
    private final Handler h = new Handler(Looper.getMainLooper());

    private final MarkerView marker;
    private final WindowManager.LayoutParams lpMarker;
    private final LinearLayout panel;
    private final WindowManager.LayoutParams lpPanel;
    private final TextView titleTv;
    private final TextView statusTv;
    private final LinearLayout btnRow;

    private boolean markerShown, panelShown, running;
    private int interval = 150;
    private int fixedX = -1, fixedY = -1;
    private Cb cb;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            int[] p = point();
            if (p[0] >= 0) s.click(p[0], p[1]);
            h.postDelayed(this, Math.max(40, interval));
        }
    };

    public TapOverlay(A11yService s) {
        this.s = s;
        this.den = s.getResources().getDisplayMetrics().density;
        this.wm = (WindowManager) s.getSystemService(Context.WINDOW_SERVICE);
        int type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;

        int size = (int) (SIZE * den);
        marker = new MarkerView(s);
        lpMarker = new WindowManager.LayoutParams(size, size, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lpMarker.gravity = Gravity.TOP | Gravity.START;
        int sw = s.getResources().getDisplayMetrics().widthPixels;
        int sh = s.getResources().getDisplayMetrics().heightPixels;
        lpMarker.x = sw / 2 - size / 2;
        lpMarker.y = sh / 2 - size / 2;

        panel = new LinearLayout(s);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFFFFFFF);
        bg.setCornerRadius(20 * den);
        panel.setBackground(bg);
        panel.setPadding((int) (14 * den), (int) (10 * den), (int) (14 * den), (int) (12 * den));
        panel.setElevation(10 * den);

        titleTv = new TextView(s);
        titleTv.setTextColor(0xFF111114);
        titleTv.setTextSize(13);
        titleTv.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        titleTv.setText("悬浮点击器");
        panel.addView(titleTv);

        statusTv = new TextView(s);
        statusTv.setTextColor(0xFF8A8A8E);
        statusTv.setTextSize(11);
        statusTv.setText("就绪");
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sp.topMargin = (int) (3 * den);
        panel.addView(statusTv, sp);

        btnRow = new LinearLayout(s);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bp.topMargin = (int) (9 * den);
        panel.addView(btnRow, bp);

        lpPanel = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lpPanel.gravity = Gravity.TOP | Gravity.START;
        lpPanel.x = (int) (16 * den);
        lpPanel.y = (int) (110 * den);

        drag(panel, lpPanel);
        drag(marker, lpMarker);
    }

    private void drag(final View v, final WindowManager.LayoutParams lp) {
        v.setOnTouchListener(new View.OnTouchListener() {
            float sx, sy;
            int ox, oy;

            @Override
            public boolean onTouch(View view, MotionEvent e) {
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
                            wm.updateViewLayout(v, lp);
                        } catch (Throwable ignored) {
                        }
                        if (v == marker) updateStatus();
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    public void setCallback(Cb c) {
        cb = c;
    }

    public boolean showMarker() {
        if (markerShown) return true;
        try {
            wm.addView(marker, lpMarker);
            markerShown = true;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public void hideMarker() {
        if (!markerShown) return;
        try {
            wm.removeView(marker);
        } catch (Throwable ignored) {
        }
        markerShown = false;
    }

    public boolean showPanel() {
        if (panelShown) return true;
        try {
            wm.addView(panel, lpPanel);
            panelShown = true;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public void hidePanel() {
        if (!panelShown) return;
        try {
            wm.removeView(panel);
        } catch (Throwable ignored) {
        }
        panelShown = false;
    }

    public boolean visible() {
        return markerShown || panelShown;
    }

    public void setPanel(String json) {
        try {
            JSONObject o = new JSONObject(json);
            if (o.has("title")) titleTv.setText(o.optString("title"));
            if (o.has("status")) statusTv.setText(o.optString("status"));
            JSONArray bs = o.optJSONArray("buttons");
            if (bs != null) {
                btnRow.removeAllViews();
                for (int i = 0; i < bs.length() && i < 5; i++) {
                    JSONObject b = bs.optJSONObject(i);
                    if (b == null) continue;
                    final String id = b.optString("id");
                    String text = b.optString("text");
                    boolean danger = b.optBoolean("danger", false);
                    TextView t = chip(text, danger);
                    t.setOnClickListener(v -> {
                        if (cb != null) cb.onClick(id);
                    });
                    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
                    if (i > 0) p.leftMargin = (int) (7 * den);
                    btnRow.addView(t, p);
                }
            }
        } catch (Throwable ignored) {
        }
        showPanel();
    }

    public void setStatus(String text) {
        if (statusTv != null) statusTv.setText(text);
    }

    private TextView chip(String text, boolean danger) {
        TextView t = new TextView(s);
        t.setText(text);
        t.setTextSize(12);
        t.setTextColor(danger ? 0xFFE5484D : 0xFF111114);
        t.setGravity(Gravity.CENTER);
        t.setPadding((int) (12 * den), (int) (6 * den), (int) (12 * den), (int) (6 * den));
        GradientDrawable g = new GradientDrawable();
        g.setColor(danger ? 0xFFFDECEC : 0xFFF3F3F6);
        g.setCornerRadius(14 * den);
        t.setBackground(g);
        return t;
    }

    public boolean start(int x, int y, int ms) {
        interval = Math.max(40, ms);
        fixedX = x;
        fixedY = y;
        if (!running) {
            running = true;
            passThrough(true);
            h.post(tick);
        }
        updateStatus();
        return true;
    }

    public void stop() {
        running = false;
        h.removeCallbacks(tick);
        passThrough(false);
        updateStatus();
    }

    public boolean running() {
        return running;
    }

    private void passThrough(boolean on) {
        if (!markerShown) return;
        if (on) {
            lpMarker.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        } else {
            lpMarker.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        try {
            wm.updateViewLayout(marker, lpMarker);
        } catch (Throwable ignored) {
        }
    }

    public int[] point() {
        int size = (int) (SIZE * den);
        int x = fixedX >= 0 ? fixedX : lpMarker.x + size / 2;
        int y = fixedY >= 0 ? fixedY : lpMarker.y + size / 2;
        return new int[]{x, y};
    }

    public void useMarker() {
        fixedX = -1;
        fixedY = -1;
        updateStatus();
    }

    private void updateStatus() {
        if (statusTv == null) return;
        int[] p = point();
        statusTv.setText((running ? "连点中 · " : "就绪 · ") + interval + "ms · " + p[0] + "," + p[1]);
    }

    public int interval() {
        return interval;
    }

    public void setInterval(int ms) {
        interval = Math.max(40, ms);
        updateStatus();
        if (running) {
            h.removeCallbacks(tick);
            h.post(tick);
        }
    }

    static final class MarkerView extends View {

        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cross = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float den;

        MarkerView(Context c) {
            super(c);
            den = c.getResources().getDisplayMetrics().density;
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(2.2f * den);
            ring.setColor(0xE612B76A);
            cross.setStyle(Paint.Style.STROKE);
            cross.setStrokeWidth(1.6f * den);
            cross.setColor(0xCC12B76A);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float r = Math.min(w, h) / 2f - 4 * den;

            ring.setColor(0x33FFFFFF);
            ring.setStrokeWidth(4 * den);
            cv.drawCircle(cx, cy, r, ring);

            ring.setColor(0xE612B76A);
            ring.setStrokeWidth(2.2f * den);
            cv.drawCircle(cx, cy, r, ring);

            cv.drawLine(cx - r, cy, cx + r, cy, cross);
            cv.drawLine(cx, cy - r, cx, cy + r, cross);

            Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            dot.setColor(Color.parseColor("#12B76A"));
            cv.drawCircle(cx, cy, 2.6f * den, dot);
        }
    }
}
