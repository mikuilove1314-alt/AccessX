package com.a11ybox;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

public class NavBar extends FrameLayout {

    public interface Listener {
        void onNavDrag(float progress);

        void onNavRelease(float velocityX, boolean dragged, float progress);
    }

    private Listener listener;
    private final int slop;
    private float downX, lastX;
    private boolean dragging;
    private VelocityTracker vt;

    public NavBar(Context c) {
        this(c, null);
    }

    public NavBar(Context c, AttributeSet a) {
        super(c, a);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    public void setListener(Listener l) {
        listener = l;
    }

    private int dp(int v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }

    private int slot() {
        return Math.max(1, (getWidth() - getPaddingLeft() - getPaddingRight()) / 3);
    }

    private float progressForX(float x) {
        int s = slot();
        float p = (x - getPaddingLeft()) / s;
        return Math.max(0f, Math.min(2f, p));
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                lastX = downX;
                dragging = false;
                if (vt != null) vt.recycle();
                vt = VelocityTracker.obtain();
                vt.addMovement(e);
                break;
            case MotionEvent.ACTION_MOVE: {
                if (vt != null) vt.addMovement(e);
                if (Math.abs(e.getX() - downX) > Math.max(slop * 3.2f, dp(22))) {
                    dragging = true;
                    lastX = e.getX();
                    return true;
                }
                break;
            }
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (vt != null) vt.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                lastX = downX;
                return true;
            case MotionEvent.ACTION_MOVE: {
                lastX = e.getX();
                if (dragging && listener != null) listener.onNavDrag(progressForX(lastX));
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                float vx = 0;
                if (vt != null) {
                    vt.computeCurrentVelocity(1000, 6000);
                    vx = vt.getXVelocity();
                    vt.recycle();
                    vt = null;
                }
                if (listener != null) listener.onNavRelease(vx, dragging, progressForX(lastX));
                dragging = false;
                return true;
            }
        }
        return true;
    }
}
