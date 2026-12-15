package com.a11ybox;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class Inspect {

    private Inspect() {
    }

    public static final class Node {
        public String cls = "";
        public String pkg = "";
        public String text = "";
        public String desc = "";
        public String vid = "";
        public int x, y, r, b, depth, kids;
        public boolean clickable, editable, scrollable, enabled;
    }

    public static List<Node> collect(AccessibilityService s) {
        List<Node> out = new ArrayList<>();
        try {
            List<AccessibilityWindowInfo> wins = s.getWindows();
            if (wins != null) {
                for (AccessibilityWindowInfo w : wins) {
                    AccessibilityNodeInfo root = w.getRoot();
                    if (root != null) walk(root, 0, out, true);
                }
                if (out.isEmpty()) {

                    for (AccessibilityWindowInfo w : wins) {
                        AccessibilityNodeInfo root = w.getRoot();
                        if (root != null) walk(root, 0, out, false);
                    }
                }
            }
            if (out.isEmpty()) {
                AccessibilityNodeInfo root = s.getRootInActiveWindow();
                if (root != null) walk(root, 0, out, false);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void walk(AccessibilityNodeInfo n, int depth, List<Node> out, boolean needVisible) {
        if (n == null || depth > 60 || out.size() >= 1500) return;
        Rect rc = new Rect();
        try {
            n.getBoundsInScreen(rc);
        } catch (Throwable ignored) {
        }
        boolean visible = true;
        try {
            visible = n.isVisibleToUser();
        } catch (Throwable ignored) {
        }
        if ((!needVisible || visible) && rc.width() > 0 && rc.height() > 0 && rc.right > 0 && rc.bottom > 0) {
            Node x = new Node();
            CharSequence c = n.getClassName();
            CharSequence t = n.getText();
            CharSequence d = n.getContentDescription();
            CharSequence v = n.getViewIdResourceName();
            CharSequence p = n.getPackageName();
            x.cls = shortName(c);
            x.text = t == null ? "" : t.toString();
            x.desc = d == null ? "" : d.toString();
            x.vid = v == null ? "" : v.toString();
            x.pkg = p == null ? "" : p.toString();
            x.x = rc.left;
            x.y = rc.top;
            x.r = rc.right;
            x.b = rc.bottom;
            x.depth = depth;
            x.kids = n.getChildCount();
            x.clickable = n.isClickable();
            x.editable = n.isEditable();
            x.scrollable = n.isScrollable();
            x.enabled = n.isEnabled();
            out.add(x);
        }
        try {
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo ch = n.getChild(i);
                if (ch == null) continue;
                walk(ch, depth + 1, out, needVisible);
                if (Build.VERSION.SDK_INT < 33) {
                    try {
                        ch.recycle();
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static String shortName(CharSequence c) {
        if (c == null) return "";
        String s = c.toString();
        int i = s.lastIndexOf('.');
        return i >= 0 && i + 1 < s.length() ? s.substring(i + 1) : s;
    }

    public static String toJson(List<Node> ns) {
        JSONArray a = new JSONArray();
        for (Node n : ns) {
            try {
                JSONObject o = new JSONObject();
                o.put("c", n.cls);
                o.put("t", n.text);
                o.put("d", n.desc);
                o.put("i", n.vid);
                o.put("p", n.pkg);
                JSONArray bb = new JSONArray();
                bb.put(n.x);
                bb.put(n.y);
                bb.put(n.r);
                bb.put(n.b);
                o.put("b", bb);
                o.put("h", n.depth);
                o.put("k", n.kids);
                o.put("clk", n.clickable);
                o.put("edt", n.editable);
                o.put("scr", n.scrollable);
                o.put("en", n.enabled);
                a.put(o);
            } catch (Throwable ignored) {
            }
        }
        return a.toString();
    }

    public static final class Overlay {

        private final AccessibilityService s;
        private final WindowManager wm;
        private final DrawView draw;
        private final LinearLayout pill;
        private final TextView count;
        private final WindowManager.LayoutParams lpDraw;
        private final WindowManager.LayoutParams lpPill;
        private final float den;
        private boolean shown;
        private List<Node> nodes = new ArrayList<>();

        public Overlay(AccessibilityService s) {
            this.s = s;
            this.den = s.getResources().getDisplayMetrics().density;
            this.wm = (WindowManager) s.getSystemService(Context.WINDOW_SERVICE);

            draw = new DrawView(s);
            draw.setFocusable(false);

            int type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
            lpDraw = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    android.graphics.PixelFormat.TRANSLUCENT);
            lpDraw.gravity = Gravity.TOP | Gravity.START;

            pill = new LinearLayout(s);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFFFFFFFF);
            bg.setCornerRadius(22 * den);
            pill.setBackground(bg);
            pill.setPadding((int) (14 * den), (int) (8 * den), (int) (8 * den), (int) (8 * den));
            pill.setElevation(10 * den);

            count = new TextView(s);
            count.setTextColor(0xFF111114);
            count.setTextSize(12);
            count.setText("正在检测…");
            pill.addView(count, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

            pill.addView(btn("刷新", 0xFFF3F3F6, 0xFF111114), gap());
            pill.addView(btn("关闭", 0xFFFDECEC, 0xFFE5484D), gap());

            lpPill = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    android.graphics.PixelFormat.TRANSLUCENT);
            lpPill.gravity = Gravity.TOP | Gravity.START;
            lpPill.x = (int) (18 * den);
            lpPill.y = (int) (140 * den);

            pill.setOnTouchListener(new View.OnTouchListener() {
                float sx, sy;
                int ox, oy;
                boolean moved;

                @Override
                public boolean onTouch(View v, MotionEvent e) {
                    switch (e.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            sx = e.getRawX();
                            sy = e.getRawY();
                            ox = lpPill.x;
                            oy = lpPill.y;
                            moved = false;
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            int dx = (int) (e.getRawX() - sx);
                            int dy = (int) (e.getRawY() - sy);
                            if (Math.abs(dx) > 6 * den || Math.abs(dy) > 6 * den) moved = true;
                            lpPill.x = ox + dx;
                            lpPill.y = oy + dy;
                            try {
                                wm.updateViewLayout(pill, lpPill);
                            } catch (Throwable ignored) {
                            }
                            return true;
                        default:
                            return moved;
                    }
                }
            });
        }

        private LinearLayout.LayoutParams gap() {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            p.leftMargin = (int) (8 * den);
            return p;
        }

        private TextView btn(String label, int bg, int fg) {
            TextView t = new TextView(s);
            t.setText(label);
            t.setTextSize(12);
            t.setTextColor(fg);
            t.setGravity(Gravity.CENTER);
            t.setPadding((int) (12 * den), (int) (6 * den), (int) (12 * den), (int) (6 * den));
            GradientDrawable g = new GradientDrawable();
            g.setColor(bg);
            g.setCornerRadius(14 * den);
            t.setBackground(g);
            t.setOnClickListener(v -> {
                if ("刷新".equals(label)) {
                    refresh();
                } else {
                    hide();
                }
            });
            return t;
        }

        public boolean visible() {
            return shown;
        }

        public String err = "";

        public boolean show() {
            if (shown) {
                refresh();
                return true;
            }
            try {
                wm.addView(draw, lpDraw);
                wm.addView(pill, lpPill);
                shown = true;
                refresh();
                return true;
            } catch (Throwable t) {
                shown = false;
                err = String.valueOf(t);
                return false;
            }
        }

        public void hide() {
            shown = false;
            try {
                wm.removeView(draw);
            } catch (Throwable ignored) {
            }
            try {
                wm.removeView(pill);
            } catch (Throwable ignored) {
            }
        }

        public boolean refresh() {
            if (!shown) return false;
            try {
                nodes = collect(s);
                draw.setNodes(nodes);
                int click = 0;
                for (Node n : nodes) if (n.clickable) click++;
                count.setText(nodes.size() + " 个组件 · " + click + " 个可点");
                return !nodes.isEmpty();
            } catch (Throwable t) {
                count.setText("检测失败");
                return false;
            }
        }

        public List<Node> nodes() {
            return nodes;
        }
    }

    static final class DrawView extends View {

        private List<Node> nodes = new ArrayList<>();
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float den;

        DrawView(Context c) {
            super(c);
            den = c.getResources().getDisplayMetrics().density;
            tp.setTypeface(Typeface.MONOSPACE);
            tp.setTextSize(8.5f * den);
            tp.setColor(0xFF111114);
            p.setStrokeWidth(Math.max(1f, 1.1f * den));
        }

        void setNodes(List<Node> l) {
            nodes = l;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            for (Node n : nodes) {
                int col = n.clickable ? 0xFF12B76A
                        : n.editable ? 0xFFF79009
                        : n.scrollable ? 0xFF7A5AF8
                        : 0xFF1570EF;
                p.setStyle(Paint.Style.FILL);
                p.setColor(col);
                p.setAlpha(n.clickable ? 30 : 14);
                cv.drawRect(n.x, n.y, n.r, n.b, p);

                p.setStyle(Paint.Style.STROKE);
                p.setAlpha(n.clickable ? 240 : 170);
                cv.drawRect(n.x + 0.5f, n.y + 0.5f, n.r - 0.5f, n.b - 0.5f, p);

                if (n.b - n.y < 11 * den) continue;
                String label = n.cls;
                if (!n.text.isEmpty()) label = label + " " + n.text;
                else if (!n.desc.isEmpty()) label = label + " " + n.desc;
                else if (!n.vid.isEmpty()) label = label + " #" + n.vid.substring(n.vid.lastIndexOf('/') + 1);
                if (label.length() > 26) label = label.substring(0, 26) + "…";
                float w = tp.measureText(label);
                float tx = n.x + 2 * den;
                float ty = n.y + 10 * den;
                if (tx + w + 4 * den > getWidth()) tx = Math.max(0, getWidth() - w - 4 * den);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFFFFFF);
                p.setAlpha(215);
                cv.drawRect(tx - 1.5f * den, ty - 9 * den, tx + w + 2 * den, ty + 2.5f * den, p);
                tp.setColor(col);
                cv.drawText(label, tx, ty, tp);
            }
        }
    }
}
