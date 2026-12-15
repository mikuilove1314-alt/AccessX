package com.a11ybox;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.ShizukuRemoteProcess;

public final class Shell {

    private Shell() {}

    public static final int CH_APP = 0;
    public static final int CH_SHIZUKU = 1;
    public static final int CH_ROOT = 2;
    public static final int CH_US = 3;

    private static final int FORCE_AUTO = -1;
    private static volatile int forced = FORCE_AUTO;
    private static volatile boolean shizukuBroken = false;
    private static volatile String lastError = "";
    private static volatile long lastMs = 0;

    private static final ExecutorService POOL = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "ax-shell");
        t.setDaemon(true);
        return t;
    });

    private static final AtomicInteger TASK_ID = new AtomicInteger(1);
    private static final ConcurrentHashMap<Integer, Future<String>> TASKS = new ConcurrentHashMap<>();

    public static boolean shizukuReady() {
        try {
            return Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean binderAlive() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean permGranted() {
        try {
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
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

    private static volatile int rootState = -1;

    public static boolean rootReady() {
        if (rootState == 0) return false;
        if (rootState == 1) return true;
        boolean ok;
        try {
            Future<Boolean> f = POOL.submit(() -> {
                try {
                    Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "id"});
                    boolean fin = p.waitFor(2500, TimeUnit.MILLISECONDS);
                    if (!fin) {
                        p.destroy();
                        return false;
                    }
                    return drain(p.getInputStream()).contains("uid=0");
                } catch (Throwable t) {
                    return false;
                }
            });
            ok = Boolean.TRUE.equals(f.get(4, TimeUnit.SECONDS));
        } catch (Throwable t) {
            ok = false;
        }
        rootState = ok ? 1 : 0;
        return ok;
    }

    public static void setChannel(String name) {
        if (name == null) {
            forced = FORCE_AUTO;
            return;
        }
        String n = name.trim().toLowerCase();
        if (n.startsWith("root")) forced = CH_ROOT;
        else if (n.startsWith("shizuku")) forced = CH_SHIZUKU;
        else if (n.startsWith("app")) forced = CH_APP;
        else forced = FORCE_AUTO;
        shizukuBroken = false;
    }

    public static String channelName(int ch) {
        if (ch == CH_SHIZUKU) return "shizuku";
        if (ch == CH_US) return "uservice";
        if (ch == CH_ROOT) return "root";
        return "app";
    }

    public static int channel() {
        if (forced == CH_ROOT) return rootReady() ? CH_ROOT : CH_APP;
        if (forced == CH_SHIZUKU) return shizukuReady() ? CH_SHIZUKU : (rootReady() ? CH_ROOT : CH_APP);
        if (forced == CH_APP) return CH_APP;
        if (userSvc != null) return CH_US;
        if (shizukuReady() && !shizukuBroken) return CH_SHIZUKU;
        if (rootReady()) return CH_ROOT;
        return CH_APP;
    }

    private static volatile Context APP;
    private static volatile IUserSvc userSvc;
    private static volatile boolean usBinding = false;
    private static final android.content.ComponentName US_COMP =
            new android.content.ComponentName("com.a11ybox", "com.a11ybox.ShizukuSvc");
    private static rikka.shizuku.Shizuku.UserServiceArgs usArgs;

    private static final android.content.ServiceConnection US_CONN =
            new android.content.ServiceConnection() {
                @Override
                public void onServiceConnected(android.content.ComponentName n, android.os.IBinder b) {
                    userSvc = IUserSvc.Stub.asInterface(b);
                    usBinding = false;
                    lastError = "";
                }

                @Override
                public void onServiceDisconnected(android.content.ComponentName n) {
                    userSvc = null;
                    usBinding = false;
                }
            };

    public static boolean userServiceReady() {
        return userSvc != null;
    }

    public static void bindUserService() {
        if (userSvc != null || usBinding) return;
        if (!shizukuReady()) return;
        try {
            if (usArgs == null) {
                usArgs = new rikka.shizuku.Shizuku.UserServiceArgs(US_COMP)
                        .daemon(false).processNameSuffix("shizuku").debuggable(false).version(1);
            }
            usBinding = true;
            rikka.shizuku.Shizuku.bindUserService(usArgs, US_CONN);
        } catch (Throwable t) {
            usBinding = false;
            lastError = "bindUserService 失败: " + t;
        }
    }

    public static void init(Context c) {
        if (APP == null && c != null) APP = c.getApplicationContext();
        try {
            bindUserService();
        } catch (Throwable ignored) {
        }
    }

    public static void openShizuku() {
        Context c = APP;
        if (c == null) return;
        try {
            android.content.Intent i = c.getPackageManager()
                    .getLaunchIntentForPackage("moe.shizuku.privileged.api");
            if (i == null) i = new android.content.Intent("moe.shizuku.manager.intent.action.MAIN");
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable t) {
            lastError = "打不开 Shizuku: " + t;
        }
    }

    public static boolean requestPerm() {
        try {
            Shizuku.requestPermission(0);
            return true;
        } catch (Throwable t) {
            lastError = "请求授权失败: " + t;
            return false;
        }
    }

    private static int svcCache = -2;

    private static int safeInt(java.util.concurrent.Callable<Integer> c, int dft) {
        try {
            Future<Integer> f = POOL.submit(c);
            return f.get(1500, TimeUnit.MILLISECONDS);
        } catch (Throwable t) {
            return dft;
        }
    }

    public static int serverVersion() {
        if (svcCache != -2) return svcCache;
        svcCache = safeInt(() -> Shizuku.getVersion(), -1);
        return svcCache;
    }

    public static int serverUid() {
        return safeInt(() -> Shizuku.getUid(), -1);
    }

    public static String info() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"channel\":\"").append(channelName(channel())).append("\"");
        sb.append(",\"forced\":\"").append(forced == CH_ROOT ? "root" : forced == CH_SHIZUKU ? "shizuku"
                : forced == CH_APP ? "app" : "auto").append("\"");
        sb.append(",\"binder\":").append(binderAlive());
        sb.append(",\"perm\":").append(permGranted());
        sb.append(",\"broken\":").append(shizukuBroken);
        sb.append(",\"root\":").append(rootReady());
        sb.append(",\"us\":").append(userServiceReady());
        sb.append(",\"installed\":").append(shizukuInstalled(APP));
        sb.append(",\"svcVersion\":").append(serverVersion());
        sb.append(",\"svcUid\":").append(serverUid());
        sb.append(",\"lastMs\":").append(lastMs);
        sb.append(",\"lastError\":\"").append(esc(lastError)).append("\"");
        sb.append("}");
        return sb.toString();
    }

    public static String resetChannel() {
        shizukuBroken = false;
        rootState = -1;
        lastError = "";
        userSvc = null;
        usBinding = false;
        bindUserService();
        return info();
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ");
    }

    private static Process shizukuProcess(String[] cmd) throws Exception {
        IShizukuService svc = IShizukuService.Stub.asInterface(new ShizukuBinderWrapper(Shizuku.getBinder()));
        IRemoteProcess rp = svc.newProcess(cmd, null, null);
        Constructor<ShizukuRemoteProcess> c = ShizukuRemoteProcess.class.getDeclaredConstructor(IRemoteProcess.class);
        c.setAccessible(true);
        return c.newInstance(rp);
    }

    public static String exec(String cmd) {
        return exec(cmd, 12000);
    }

    public static String exec(String cmd, long timeoutMs) {
        long t0 = System.currentTimeMillis();
        int ch = channel();
        StringBuilder sb = new StringBuilder();
        try {
            String[] argv = {"sh", "-c", cmd};
            Process p;
            if (ch == CH_US) {
                final IUserSvc svc = userSvc;
                Future<String> uf = POOL.submit(() -> svc.run(cmd));
                try {
                    String r = uf.get(timeoutMs, TimeUnit.MILLISECONDS);
                    lastMs = System.currentTimeMillis() - t0;
                    return "$ " + cmd + "\n(user service, uid 2000)\n" + r;
                } catch (TimeoutException te) {
                    uf.cancel(true);
                    lastError = "user service 超时 " + timeoutMs + "ms";
                    lastMs = System.currentTimeMillis() - t0;
                    return "$ " + cmd + "\n[通道故障] user service " + timeoutMs + "ms 无响应\n";
                }
            }
            if (ch == CH_SHIZUKU) {
                Future<Process> f = POOL.submit(() -> shizukuProcess(argv));
                try {
                    p = f.get(8000, TimeUnit.MILLISECONDS);
                } catch (java.util.concurrent.ExecutionException ee) {
                    Throwable cause = ee.getCause() == null ? ee : ee.getCause();
                    shizukuBroken = true;
                    lastError = "newProcess 异常: " + cause;
                    lastMs = System.currentTimeMillis() - t0;
                    return "$ " + cmd + "\n[通道故障] newProcess 抛异常：" + cause
                            + "\n服务端版本 = " + serverVersion() + "\n";
                } catch (TimeoutException te) {
                    f.cancel(true);
                    shizukuBroken = true;
                    lastError = "Shizuku newProcess 8s 无响应，已降级";
                    lastMs = System.currentTimeMillis() - t0;
                    return "$ " + cmd + "\n[通道故障] Shizuku 8 秒内没能建立进程，已自动降级：下一通道 = "
                            + channelName(channel()) + "。重新执行即可。\n";
                }
                sb.append("$ ").append(cmd).append("\n");
            } else if (ch == CH_ROOT) {
                p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
                sb.append("$ ").append(cmd).append("\n(root)\n");
            } else {
                p = Runtime.getRuntime().exec(argv);
                sb.append("$ ").append(cmd).append("\n(应用 uid，无特权)\n");
            }

            final InputStream es = p.getErrorStream();
            final InputStream is = p.getInputStream();
            final String[] errBox = {""};
            Thread tErr = new Thread(() -> errBox[0] = drain(es));
            tErr.setDaemon(true);
            tErr.start();
            final StringBuilder outBox = new StringBuilder();
            Thread tOut = new Thread(() -> outBox.append(drain(is)));
            tOut.setDaemon(true);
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
                if (ch == CH_SHIZUKU) {
                    shizukuBroken = true;
                    lastError = "Shizuku 命令 " + timeoutMs + "ms 无输出，已降级";
                }
                sb.append("(超时 ").append(timeoutMs).append("ms，已中断)\n");
                if (shizukuBroken) {
                    sb.append("[通道故障] 已标记 Shizuku 不可用，下一通道 = ")
                            .append(channelName(channel())).append("\n");
                }
            }
            try {
                tOut.join(800);
                tErr.join(800);
            } catch (Throwable ignored) {
            }
            if (outBox.length() > 0) sb.append(outBox);
            if (errBox[0].length() > 0) sb.append(errBox[0]);
            if (sb.length() < 4) sb.append("(无输出)\n");
        } catch (Throwable t) {
            lastError = String.valueOf(t);
            sb.append("执行失败: ").append(t).append("\n");
        }
        lastMs = System.currentTimeMillis() - t0;
        return sb.toString();
    }

    public static int execStart(String cmd, long timeoutMs) {
        int id = TASK_ID.getAndIncrement();
        Future<String> f = POOL.submit(() -> exec(cmd, timeoutMs));
        TASKS.put(id, f);
        return id;
    }

    public static String execPoll(int id) {
        Future<String> f = TASKS.get(id);
        if (f == null) return "null";
        if (!f.isDone()) return "null";
        TASKS.remove(id);
        try {
            String r = f.get(200, TimeUnit.MILLISECONDS);
            return r == null ? "(无输出)" : r;
        } catch (Throwable t) {
            return "执行失败: " + t;
        }
    }

    public static String execScript(android.content.Context c, String tag, String code, String args) {
        String a = (args == null || args.trim().isEmpty()) ? "" : " " + args.trim();
        if (channel() != CH_APP) {
            String safe = tag.replaceAll("[^A-Za-z0-9_]", "_");
            String cmd = "cat > /data/local/tmp/modbox_" + safe + ".sh <<'MODBOX_EOF'\n"
                    + code + "\nMODBOX_EOF\nchmod 700 /data/local/tmp/modbox_" + safe + ".sh\n"
                    + "sh /data/local/tmp/modbox_" + safe + ".sh" + a;
            return exec(cmd, 30000);
        }
        try {
            String safe = tag.replaceAll("[^A-Za-z0-9_]", "_");
            File f = new File(c.getCacheDir(), "modbox_" + safe + ".sh");
            FileOutputStream fo = new FileOutputStream(f);
            fo.write(code.getBytes("UTF-8"));
            fo.close();
            return exec("sh " + f.getAbsolutePath() + a, 30000);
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
