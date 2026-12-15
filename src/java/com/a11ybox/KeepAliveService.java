package com.a11ybox;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.IBinder;

import java.io.File;

public class KeepAliveService extends Service {

    public static final String CHANNEL = "modbox_alive_v2";
    private static final int NID = 1002;
    public static volatile boolean running = false;

    public static boolean permsOk(Context c) {
        try {
            if (!A11yService.ready()) return false;
            if (!Shell.shizukuReady()) return false;
            if (Build.VERSION.SDK_INT >= 33
                    && c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != PackageManager.PERMISSION_GRANTED) return false;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void startNow(Context c) {
        try {
            if (!permsOk(c) || !notifOn) return;
            if (Runners.count() == 0) {
                stopAll(c);
                return;
            }
            if (!fgsMode) {
                postPlain(c);
                return;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                c.startForegroundService(new Intent(c, KeepAliveService.class));
            } else {
                c.startService(new Intent(c, KeepAliveService.class));
            }
        } catch (Throwable ignored) {
        }
    }

    public static void update(Context c) {
        try {
            if (c == null) return;
            if (Runners.count() > 0) startNow(c);
            else stopAll(c);
        } catch (Throwable ignored) {
        }
    }

    public static void stopAll(Context c) {
        try {
            c.stopService(new Intent(c, KeepAliveService.class));
            running = false;
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.cancel(NID);
                nm.cancel(NID_TEST);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void sync(Context c) {
        try {
            if (permsOk(c) && notifOn && Runners.count() > 0) {
                if (!fgsMode) {
                    postPlain(c);
                    return;
                }
                if (!running) c.startForegroundService(new Intent(c, KeepAliveService.class));
            } else if (running) {
                c.stopService(new Intent(c, KeepAliveService.class));
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!permsOk(this)) {
            running = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        if (Runners.count() == 0) {
            running = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        if (fgsMode) {
            startWithNotification();
            return START_STICKY;
        }
        postPlain(this);
        stopSelf();
        return START_NOT_STICKY;
    }

    private void startWithNotification() {
        Notification n = build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NID, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NID, n);
        }
        running = true;
    }

    public static boolean fgsMode = true;

    public static String describe() {
        return "常驻服务 running=" + running + " fgsMode=" + fgsMode + " notifOn=" + notifOn
                + " channel=" + CHANNEL + " id=" + NID;
    }

    public static void loadMode(Context c) {
        try {
            fgsMode = c.getSharedPreferences("ax_pref", Context.MODE_PRIVATE).getBoolean("fgs", true);
        } catch (Throwable ignored) {
        }
    }

    private static void saveMode(Context c, boolean fgs) {
        try {
            c.getSharedPreferences("ax_pref", Context.MODE_PRIVATE).edit().putBoolean("fgs", fgs).apply();
        } catch (Throwable ignored) {
        }
    }

    public static void switchMode(Context c, boolean fgs) {
        try {
            fgsMode = fgs;
            saveMode(c, fgs);
            c.stopService(new Intent(c, KeepAliveService.class));
            running = false;
            if (fgs) {
                startNow(c);
            } else {
                postPlain(c);
            }
        } catch (Throwable ignored) {
        }
    }

    public static final int NID_TEST = 1003;
    public static boolean notifOn = true;

    public static void loadNotif(Context c) {
        try {
            notifOn = c.getSharedPreferences("ax_pref", Context.MODE_PRIVATE).getBoolean("notif", true);
        } catch (Throwable ignored) {
        }
    }

    public static void setNotifOn(Context c, boolean on) {
        try {
            notifOn = on;
            c.getSharedPreferences("ax_pref", Context.MODE_PRIVATE).edit().putBoolean("notif", on).apply();
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (!on) {
                c.stopService(new Intent(c, KeepAliveService.class));
                running = false;
                if (nm != null) {
                    nm.cancel(NID);
                    nm.cancel(NID_TEST);
                }
            } else {
                startNow(c);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void postTest(Context c) {
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel("ax_test",
                        "测试通知", NotificationManager.IMPORTANCE_DEFAULT);
                ch.setShowBadge(true);
                nm.createNotificationChannel(ch);
            }
            Intent open = new Intent(c, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int f = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) f |= PendingIntent.FLAG_IMMUTABLE;
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(c, "ax_test") : new Notification.Builder(c);
            b.setContentTitle("测试通知（非常驻）")
                    .setContentText("这条不是常驻，看左侧小图标")
                    .setSmallIcon(smallIcon(c))
                    .setShowWhen(true)
                    .setOngoing(false)
                    .setAutoCancel(true)
                    .setContentIntent(PendingIntent.getActivity(c, 0, open, f));
            nm.notify(NID_TEST, b.build());
        } catch (Throwable ignored) {
        }
    }

    public static void postPlain(Context c) {
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm == null) return;
            nm.notify(NID, build(c));
            running = true;
        } catch (Throwable ignored) {
        }
    }

    public static void refresh(Context c) {
        if (c == null) return;
        try {
            if (!running) return;
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm == null) return;
            nm.notify(NID, build(c));
        } catch (Throwable ignored) {
        }
    }

    private Notification build() {
        return build(this);
    }

    private static Notification build(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL,
                    "模块运行时", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            ch.setSound(null, null);
            ch.enableVibration(false);
            nm.createNotificationChannel(ch);
        }

        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) piFlags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(c, 0, open, piFlags);

        int n = Runners.count();
        String title;
        String text;
        if (n == 0) {
            title = "AccessX";
            text = "点击返回 AccessX";
        } else if (n == 1) {
            title = "AccessX 正在运行";
            text = Runners.firstName() + " · 点击返回 AccessX";
        } else {
            title = "AccessX 正在运行";
            text = Runners.allNames() + " · 点击返回";
        }

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CHANNEL)
                : new Notification.Builder(c);
        b.setContentTitle(title)
                .setContentText(text)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setSmallIcon(smallIcon(c))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setPriority(Notification.PRIORITY_LOW)
                .setContentIntent(pi);

        android.graphics.Bitmap ic = appIcon(c);
        if (ic != null) b.setLargeIcon(ic);
        if (n > 1) b.setStyle(new Notification.BigTextStyle().bigText(text));

        return b.build();
    }

    private static android.graphics.drawable.Icon smallIcon(Context c) {
        try {
            android.graphics.drawable.Drawable d = c.getResources().getDrawable(R.drawable.ic_stat);
            int w = Math.max(1, d.getIntrinsicWidth());
            int h = Math.max(1, d.getIntrinsicHeight());
            if (w > 192 || h > 192) {
                float k = 192f / Math.max(w, h);
                w = Math.round(w * k);
                h = Math.round(h * k);
            }
            android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(w, h,
                    android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(bm);
            d.setBounds(0, 0, w, h);
            d.draw(cv);
            return android.graphics.drawable.Icon.createWithBitmap(bm);
        } catch (Throwable t) {
            return android.graphics.drawable.Icon.createWithResource(c, R.drawable.ic_stat);
        }
    }

    private static android.graphics.Bitmap appIcon(Context c) {
        try {
            android.graphics.drawable.Drawable d = c.getApplicationInfo().loadIcon(c.getPackageManager());
            int w = Math.max(1, d.getIntrinsicWidth());
            int h = Math.max(1, d.getIntrinsicHeight());
            android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(w, h,
                    android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(bm);
            d.setBounds(0, 0, w, h);
            d.draw(cv);
            return bm;
        } catch (Throwable t) {
            return null;
        }
    }

    private static android.graphics.Bitmap moduleIcon(Context c) {
        try {
            String id = Runners.firstId();
            if (id == null) return null;
            Module m = null;
            for (Module x : Module.loadAll(c)) {
                if (x.id.equals(id)) {
                    m = x;
                    break;
                }
            }
            if (m == null) return null;
            File f = m.iconFile();
            if (f == null) return null;
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            int s = 1;
            while (o.outWidth / s > 192) s *= 2;
            android.graphics.BitmapFactory.Options o2 = new android.graphics.BitmapFactory.Options();
            o2.inSampleSize = s;
            return android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), o2);
        } catch (Throwable t) {
            return null;
        }
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        try {
            if (!permsOk(this)) return;
            android.app.AlarmManager am = getSystemService(android.app.AlarmManager.class);
            Intent i = new Intent(this, KeepAliveService.class);
            int f = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) f |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getService(this, 91, i, f);
            long at = System.currentTimeMillis() + 1200;
            try {
                if (Build.VERSION.SDK_INT >= 23) {
                    am.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, pi);
                } else {
                    am.set(android.app.AlarmManager.RTC_WAKEUP, at, pi);
                }
            } catch (Throwable t) {
                am.set(android.app.AlarmManager.RTC_WAKEUP, at, pi);
            }
            RestartJobService.schedule(this);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onDestroy() {
        if (fgsMode) {
            running = false;
            try {
                stopForeground(true);
            } catch (Throwable ignored) {
            }
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
