package com.a11ybox;

import android.content.Context;
import android.content.res.Configuration;

public final class Theme {

    private Theme() {
    }

    public static boolean dark(Context c) {
        try {
            return c.getSharedPreferences("ax_pref", Context.MODE_PRIVATE).getBoolean("dark", false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setDark(Context c, boolean on) {
        try {
            c.getSharedPreferences("ax_pref", Context.MODE_PRIVATE).edit().putBoolean("dark", on).apply();
        } catch (Throwable ignored) {
        }
    }

    public static Context wrap(Context base) {
        if (base == null || !dark(base)) return base;
        try {
            Configuration cfg = new Configuration(base.getResources().getConfiguration());
            cfg.uiMode = (cfg.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                    | Configuration.UI_MODE_NIGHT_YES;
            return base.createConfigurationContext(cfg);
        } catch (Throwable t) {
            return base;
        }
    }
}
