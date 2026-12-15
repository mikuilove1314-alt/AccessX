package com.a11ybox;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.util.concurrent.TimeUnit;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.ShizukuRemoteProcess;

public final class Shell {

    private Shell() {}

    public static boolean shizukuReady() {
        try {
            return Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean shizukuInstalled(Context c) {
        String[] pkgs = {"moe.shizuku.privileged.api", "moe.shizuku.manager", "rikka.shizuku.manager"};
        for (String p : pkgs) {
            try {
                c.getPackageManager().getPackageInfo(p, 0);
                return true;
            } catch (Throwable ignored) {
            }
        }
        try {
            android.content.Intent i = new android.content.Intent("moe.shizuku.manager.intent.action.MAIN");
            if (!c.getPackageManager().queryIntentActivities(i, 0).isEmpty()) return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static boolean binderAlive() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    private static Process shizukuProcess(String[] cmd) throws Exception {
        IShizukuService svc = IShizukuService.Stub.asInterface(new ShizukuBinderWrapper(Shizuku.getBinder()));
        IRemoteProcess rp = svc.newProcess(cmd, null, null);
        Constructor<ShizukuRemoteProcess> c = ShizukuRemoteProcess.class.getDeclaredConstructor(IRemoteProcess.class);
        c.setAccessible(true);
        return c.newInstance(rp);
    }

    public static String exec(String cmd) {
        return exec(cmd, 15000);
    }

    public static String exec(String cmd, long timeoutMs) {
        StringBuilder sb = new StringBuilder();
        try {
            String[] argv = {"sh", "-c", cmd};
            boolean viaShizuku = shizukuReady();
            Process p;
            if (viaShizuku) {
                p = shizukuProcess(argv);
                sb.append("$ ").append(cmd).append("\n");
            } else {
                p = Runtime.getRuntime().exec(argv);
                sb.append("$ ").append(cmd).append("\n(本应用 uid，无 ADB)\n");
            }
            final InputStream es = p.getErrorStream();
            final InputStream is = p.getInputStream();
            final String[] errBox = {""};
            Thread tErr = new Thread(() -> errBox[0] = drain(es));
            tErr.start();
            final StringBuilder outBox = new StringBuilder();
            Thread tOut = new Thread(() -> outBox.append(drain(is)));
            tOut.start();

            boolean finished;
            try {
                finished = p.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
            } catch (Throwable t) {
                finished = false;
            }
            if (!finished) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
                sb.append("(超时 ").append(timeoutMs).append("ms，已中断)\n");
            }
            try {
                tOut.join(1500);
                tErr.join(1500);
            } catch (Throwable ignored) {
            }
            if (outBox.length() > 0) sb.append(outBox);
            if (errBox[0].length() > 0) sb.append(errBox[0]);
            if (sb.length() < 4) sb.append("(无输出)\n");
        } catch (Throwable t) {
            sb.append("执行失败: ").append(t).append("\n");
        }
        return sb.toString();
    }

    public static String execScript(android.content.Context c, String tag, String code, String args) {
        String a = (args == null || args.trim().isEmpty()) ? "" : " " + args.trim();
        if (shizukuReady()) {
            String safe = tag.replaceAll("[^A-Za-z0-9_]", "_");
            String cmd = "cat > /data/local/tmp/modbox_" + safe + ".sh <<'MODBOX_EOF'\n"
                    + code + "\nMODBOX_EOF\nchmod 700 /data/local/tmp/modbox_" + safe + ".sh\n"
                    + "sh /data/local/tmp/modbox_" + safe + ".sh" + a;
            return exec(cmd, 60000);
        }
        try {
            String safe = tag.replaceAll("[^A-Za-z0-9_]", "_");
            File f = new File(c.getCacheDir(), "modbox_" + safe + ".sh");
            FileOutputStream fo = new FileOutputStream(f);
            fo.write(code.getBytes("UTF-8"));
            fo.close();
            return exec("sh " + f.getAbsolutePath() + a, 60000);
        } catch (Throwable t) {
            return "无法写入临时脚本: " + t;
        }
    }

    private static String drain(InputStream in) {
        if (in == null) return "";
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
                if (bos.size() > 200000) break;
            }
            in.close();
            return bos.toString("UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }
}
