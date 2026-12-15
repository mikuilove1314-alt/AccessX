package com.a11ybox;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

public class Pager extends FrameLayout {

    public interface OnProgress {
        void onProgress(float progress);
    }

    private final List<View> pages = new ArrayList<>();
    private float progress = 0f;
    private int current = 0;
    private OnProgress listener;

    private final int touchSlop;
    private float downX, downY, lastX;
    private boolean dragging;
    private VelocityTracker vt;
    private final int minFling;

    public Pager(Context c) {
        this(c, null);
    }

    public Pager(Context c, AttributeSet a) {
        super(c, a);
        ViewConfiguration vc = ViewConfiguration.get(c);
        touchSlop = vc.getScaledTouchSlop();
        minFling = (int) (vc.getScaledMinimumFlingVelocity() * 3.5f);
        setWillNotDraw(false);
    }

    public void addPage(View v) {
        pages.add(v);
        addView(v, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        applyPositions();
    }

    public void setOnProgress(OnProgress l) {
        listener = l;
        l.onProgress(progress);
    }

    public int getCurrent() {
        return current;
    }

    public float getProgress() {
        return progress;
    }

    public void setProgressRaw(float p) {
        float max = pages.size() - 1;
        progress = Math.max(0f, Math.min(max, p));
        applyPositions();
    }

    public void setPage(int index, boolean animate) {
        if (pages.isEmpty()) return;
        index = Math.max(0, Math.min(pages.size() - 1, index));
        current = index;
        float target = index;
        if (animate) animateTo(target);
        else {
            progress = target;
            applyPositions();
        }
    }

    public void settle(float velocityX) {
        int target;
        if (Math.abs(velocityX) > minFling) {
            target = velocityX < 0 ? (int) Math.ceil(progress) : (int) Math.floor(progress);
            if (target == Math.round(progress)) target = velocityX < 0
                    ? (int) Math.floor(progress) + 1 : (int) Math.ceil(progress) - 1;
        } else {
            target = Math.round(progress);
        }
        target = Math.max(0, Math.min(pages.size() - 1, target));
        current = target;
        animateTo(target);
    }

    private void animateTo(float target) {
        final float from = progress;
        final long dur = (long) (240 * Math.min(1f, Math.abs(target - from) + 0.35f));
        final long start = System.currentTimeMillis();
        postOnAnimation(new Runnable() {
            @Override
            public void run() {
                float t = Math.min(1f, (System.currentTimeMillis() - start) / (float) dur);
                float e = 1f - (1f - t) * (1f - t) * (1f - t);
                progress = from + (target - from) * e;
                applyPositions();
                if (t < 1f) postOnAnimation(this);
                else {
                    progress = target;
                    applyPositions();
                }
            }
        });
    }

    private void applyPositions() {
        int w = getWidth();
        if (w == 0) {
            post(this::applyPositions);
            return;
        }
        for (int i = 0; i < pages.size(); i++) {
            View p = pages.get(i);
            p.setTranslationX((i - progress) * w);

            float d = Math.abs(i - progress);
            float scale = 1f - Math.min(0.06f, d * 0.06f);
            p.setScaleX(scale);
            p.setScaleY(scale);
            p.setAlpha(d > 1.2f ? 0f : 1f - Math.min(0.25f, d * 0.25f));
        }
        if (listener != null) listener.onProgress(progress);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                lastX = downX;
                dragging = false;
                if (vt != null) vt.recycle();
                vt = VelocityTracker.obtain();
                vt.addMovement(e);
                break;
            case MotionEvent.ACTION_MOVE: {
                if (vt != null) vt.addMovement(e);
                float dx = Math.abs(e.getX() - downX);
                float dy = Math.abs(e.getY() - downY);
                if (dx > Math.max(touchSlop * 3.4f, 30f * getResources().getDisplayMetrics().density)
                        && dx > dy * 2.1f) {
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
                int w = Math.max(1, getWidth());
                float dx = e.getX() - lastX;
                lastX = e.getX();
                float next = progress - dx / w;
                float max = pages.size() - 1;

                if (next < 0) next = next * 0.35f;
                if (next > max) next = max + (next - max) * 0.35f;
                progress = Math.max(-0.25f, Math.min(max + 0.25f, next));
                applyPositions();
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
                settle(vx);
                downX = 0;
                return true;
            }
        }
        return true;
    }
}
