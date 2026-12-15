package com.a11ybox;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

public final class ScrollGuard implements View.OnTouchListener {

    private final float slop;
    private float downX;
    private float downY;

    public ScrollGuard(float slop) {
        this.slop = slop;
    }

    @Override
    public boolean onTouch(View v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                break;
            case MotionEvent.ACTION_MOVE: {
                float dx = Math.abs(e.getX() - downX);
                float dy = Math.abs(e.getY() - downY);
                if (dy > slop && dy > dx * 1.15f) {
                    lockParent(v, true);
                }
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                lockParent(v, false);
                break;
        }
        return false;
    }

    private static void lockParent(View v, boolean lock) {
        ViewGroup p = v.getParent() instanceof ViewGroup ? (ViewGroup) v.getParent() : null;
        if (p == null) return;
        p.requestDisallowInterceptTouchEvent(lock);
    }

    public static void attach(View root) {
        if (root == null) return;
        if (root instanceof android.widget.ScrollView
                || root instanceof android.widget.ListView
                || root instanceof android.widget.HorizontalScrollView
                || root instanceof android.widget.GridView) {
            if (!(root.getTag() instanceof String)) {
                root.setTag("guarded");
                root.setOnTouchListener(new ScrollGuard(
                        root.getResources().getDisplayMetrics().density * 6f));
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) attach(g.getChildAt(i));
        }
    }
}
