package com.a11ybox;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

public class CapsuleSwitch extends View {

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float frac;
    private boolean on;
    private ValueAnimator anim;

    public CapsuleSwitch(Context c) {
        super(c);
        init();
    }

    public CapsuleSwitch(Context c, AttributeSet a) {
        super(c, a);
        init();
    }

    private void init() {
        setClickable(true);
        setFocusable(true);
        thumb.setColor(0xFFFFFFFF);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(dp(0.8f));
        edge.setColor(0x14000000);
    }

    public boolean isOn() {
        return on;
    }

    public boolean isAnimating() {
        return anim != null && anim.isRunning();
    }

    public void setOn(boolean value, boolean animate) {
        on = value;
        float target = value ? 1f : 0f;
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
        if (!animate || frac == target) {
            frac = target;
            invalidate();
            return;
        }
        anim = ValueAnimator.ofFloat(frac, target);
        anim.setDuration(210);
        anim.setInterpolator(new DecelerateInterpolator(1.6f));
        anim.addUpdateListener(a -> {
            frac = (Float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onDraw(Canvas cv) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float r = h / 2f;

        track.setColor(blend(0xFFE3E3E8, 0xFF22C55E, frac));
        cv.drawRoundRect(0f, 0f, w, h, r, r, track);

        float tr = Math.max(dp(7f), r - dp(2.2f));
        float cx = r + frac * (w - 2 * r);
        float cy = r;

        cv.drawCircle(cx, cy, tr, thumb);
        cv.drawCircle(cx, cy, tr, edge);
    }

    private static int blend(int a, int b, float t) {
        float k = Math.max(0f, Math.min(1f, t));
        int aa = Color.alpha(a), ba = Color.alpha(b);
        int ar = Color.red(a), br = Color.red(b);
        int ag = Color.green(a), bg = Color.green(b);
        int ab = Color.blue(a), bb = Color.blue(b);
        return Color.argb((int) (aa + (ba - aa) * k),
                (int) (ar + (br - ar) * k),
                (int) (ag + (bg - ag) * k),
                (int) (ab + (bb - ab) * k));
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
