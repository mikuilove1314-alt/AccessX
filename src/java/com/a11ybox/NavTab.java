package com.a11ybox;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public class NavTab extends LinearLayout {

    private ImageView icon;
    private TextView label;
    private boolean active;

    public NavTab(Context c) {
        this(c, null);
    }

    public NavTab(Context c, AttributeSet a) {
        super(c, a);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        setClickable(true);
        setFocusable(true);

        icon = new ImageView(c);
        LayoutParams ip = new LayoutParams(dp(21), dp(21));
        ip.bottomMargin = dp(3);
        icon.setLayoutParams(ip);

        label = new TextView(c);
        label.setTextSize(11);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LayoutParams tp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        label.setLayoutParams(tp);

        addView(icon);
        addView(label);
        paint();
    }

    private int dp(int v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }

    public NavTab set(String text, int iconRes) {
        label.setText(text);
        icon.setImageResource(iconRes);
        paint();
        return this;
    }

    public NavTab active(boolean on) {
        active = on;
        paint();
        return this;
    }

    private void paint() {
        int tint = active ? Color.WHITE : 0xFF46464B;
        if (icon != null) {
            icon.setColorFilter(tint, PorterDuff.Mode.SRC_IN);
        }
        if (label != null) {
            label.setTextColor(tint);
        }
    }
}
