package com.a11ybox;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Sys {

    private Sys() {
    }

    private static String q(String s) {
        return s == null ? "" : s.replace("'", "'\\''");
    }

    private static String run(String cmd) {
        if (!Shell.shizukuReady()) return "err: Shizuku 未授权";
        try {
            String r = Shell.exec(cmd, 20000);
            return r == null ? "" : r.trim();
        } catch (Throwable t) {
            return "err: " + t;
        }
    }

    public static String apps(Context c) {
        JSONArray out = new JSONArray();
        try {
            PackageManager pm = c.getPackageManager();
            List<PackageInfo> list = pm.getInstalledPackages(0);
            List<String[]> rows = new ArrayList<>();
            for (PackageInfo pi : list) {
                ApplicationInfo ai = pi.applicationInfo;
                if (ai == null) continue;
                boolean sys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                String label;
                try {
                    label = String.valueOf(pm.getApplicationLabel(ai));
                } catch (Throwable t) {
                    label = pi.packageName;
                }
                rows.add(new String[]{label, pi.packageName, String.valueOf(pi.versionName),
                        sys ? "1" : "0", ai.uid + ""});
            }
            Collections.sort(rows, (a, b) -> a[0].compareToIgnoreCase(b[0]));
            for (String[] r : rows) {
                JSONObject o = new JSONObject();
                o.put("label", r[0]);
                o.put("pkg", r[1]);
                o.put("version", r[2]);
                o.put("system", "1".equals(r[3]));
                o.put("uid", r[4]);
                out.put(o);
            }
        } catch (Throwable ignored) {
        }
        return out.toString();
    }

    public static String appInfo(Context c, String pkg) {
        JSONObject o = new JSONObject();
        try {
            PackageManager pm = c.getPackageManager();
            PackageInfo pi = pm.getPackageInfo(pkg, 0);
            ApplicationInfo ai = pi.applicationInfo;
            o.put("pkg", pkg);
            o.put("label", String.valueOf(pm.getApplicationLabel(ai)));
            o.put("version", pi.versionName);
            if (Build.VERSION.SDK_INT >= 28) {
                o.put("versionCode", pi.getLongVersionCode());
            } else {
                o.put("versionCode", pi.versionCode);
            }
            o.put("uid", ai.uid);
            o.put("system", (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0);
            o.put("enabled", ai.enabled);
            o.put("apk", ai.sourceDir);
            o.put("dataDir", ai.dataDir);
        } catch (Throwable t) {
            try {
                o.put("error", String.valueOf(t));
            } catch (Throwable ignored) {
            }
        }
        return o.toString();
    }

    public static String stop(String pkg) {
        return run("am force-stop " + q(pkg) + " ; echo done");
    }

    public static String disable(String pkg, boolean off) {
        return run((off ? "pm disable-user --user 0 " : "pm enable ") + q(pkg));
    }

    public static String grant(String pkg, String perm, boolean on) {
        String cmd = (on ? "pm grant " : "pm revoke ") + q(pkg) + " " + q(perm);
        String r = run(cmd);
        return r.isEmpty() ? "ok" : r;
    }

    public static String setting(String ns, String key, String value) {
        if (value == null) {
            return run("settings get " + q(ns) + " " + q(key));
        }
        run("settings put " + q(ns) + " " + q(key) + " " + q(value));
        return "ok";
    }

    public static String apkPath(String pkg) {
        String r = run("pm path " + q(pkg));
        int i = r.indexOf("package:");
        if (i < 0) return "";
        return r.substring(i + 8).trim();
    }

    public static String exportApk(String pkg, String dest) {
        String src = apkPath(pkg);
        if (src.isEmpty()) return "err: 找不到 APK";
        String out = dest == null || dest.isEmpty()
                ? "/data/local/tmp/" + pkg + ".apk" : dest;
        return run("cp -f " + q(src) + " " + q(out) + " ; ls -l " + q(out));
    }

    public static String install(String path) {
        return run("pm install -r -d " + q(path));
    }

    public static String res(String hint) {
        return "资源改写的可行路径：exportApk 导出 → 在 /data/local/tmp 改资源 → install 重装；"
                + "进程内改别人资源需要 root 或 ptrace，Shizuku（uid 2000）没有这个权限。";
    }

    public static String hook(String target) {
        return "注入 hook 需要 root（ptrace / zygote / 动态加载进目标进程），"
                + "Shizuku 只给 shell（uid 2000）级别，SELinux 会直接拒绝 attach 到应用进程，所以这条做不到。"
                + "能替代的：无障碍层操作界面、settings 改系统开关、pm 改应用状态、导出 APK 改完重装。";
    }
}
