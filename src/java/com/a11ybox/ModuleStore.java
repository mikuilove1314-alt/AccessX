package com.a11ybox;

import android.content.Context;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class ModuleStore {

    private ModuleStore() {}

    public static File root(Context c) {
        File d = new File(c.getFilesDir(), "modules");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static String read(File f) {
        try {
            FileInputStream in = new FileInputStream(f);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) bos.write(b, 0, n);
            in.close();
            return bos.toString("UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    public static void write(File f, String s) {
        try {
            FileOutputStream out = new FileOutputStream(f);
            out.write(s.getBytes("UTF-8"));
            out.close();
        } catch (Throwable ignored) {
        }
    }

    public static String importZip(Context c, Uri uri) throws Exception {
        File tmp = new File(c.getCacheDir(), "import_" + System.currentTimeMillis());
        tmp.mkdirs();
        InputStream in = c.getContentResolver().openInputStream(uri);
        if (in == null) throw new Exception("无法读取文件");
        ZipInputStream zis = new ZipInputStream(in);
        ZipEntry e;
        while ((e = zis.getNextEntry()) != null) {
            String name = e.getName().replace('\\', '/');
            if (name.contains("..")) continue;
            File target = new File(tmp, name);
            if (e.isDirectory()) {
                target.mkdirs();
                continue;
            }
            File parent = target.getParentFile();
            if (parent != null) parent.mkdirs();
            FileOutputStream fos = new FileOutputStream(target);
            byte[] b = new byte[8192];
            int n;
            while ((n = zis.read(b)) > 0) fos.write(b, 0, n);
            fos.close();
        }
        zis.close();
        in.close();

        File moduleDir = findModuleDir(tmp);
        if (moduleDir == null) {
            deleteTree(tmp);
            throw new Exception("包内没有 module.prop");
        }
        String id = "m" + System.currentTimeMillis();
        File dest = new File(root(c), id);
        if (!moduleDir.renameTo(dest)) {
            copyTree(moduleDir, dest);
        }
        deleteTree(tmp);

        return id;
    }

    public static String importSingle(Context c, Uri uri, String displayName) throws Exception {
        String name = displayName == null ? "module" : displayName;
        boolean isJs = name.toLowerCase().endsWith(".js");
        if (!isJs) throw new Exception("只支持 .zip / .js，单个 .sh 请打包成 zip");

        InputStream in = c.getContentResolver().openInputStream(uri);
        if (in == null) throw new Exception("无法读取文件");
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) bos.write(b, 0, n);
        in.close();

        String id = "m" + System.currentTimeMillis();
        File dir = new File(root(c), id);
        dir.mkdirs();
        String base = name.replaceAll("[.][^.]+$", "");
        String prop = "name=" + base + "\n"
                + "version=1.0\n"
                + "author=本地导入\n"
                + "description=" + name + "\n"
                + "type=js\n";
        write(new File(dir, "module.prop"), prop);
        new File(dir, "js").mkdirs();
        FileOutputStream fo = new FileOutputStream(new File(dir, "js/" + base + ".js"));
        fo.write(bos.toByteArray());
        fo.close();
        return id;
    }

    private static File findModuleDir(File dir) {
        if (new File(dir, "module.prop").exists()) return dir;
        File[] fs = dir.listFiles();
        if (fs == null) return null;
        for (File f : fs) {
            if (f.isDirectory()) {
                if (new File(f, "module.prop").exists()) return f;
                File[] fs2 = f.listFiles();
                if (fs2 != null) {
                    for (File f2 : fs2) {
                        if (f2.isDirectory() && new File(f2, "module.prop").exists()) return f2;
                    }
                }
            }
        }
        return null;
    }

    public static void copyTree(File from, File to) {
        if (from.isDirectory()) {
            to.mkdirs();
            File[] fs = from.listFiles();
            if (fs != null) for (File f : fs) copyTree(f, new File(to, f.getName()));
        } else {
            try {
                FileInputStream in = new FileInputStream(from);
                FileOutputStream out = new FileOutputStream(to);
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0) out.write(b, 0, n);
                in.close();
                out.close();
            } catch (Throwable ignored) {
            }
        }
    }

    public static String deleteModule(Context c, Module m) {
        String out = "";
        try {
            File hook = new File(m.adbDir(), "on_remove.sh");
            if (!hook.isFile()) hook = new File(m.adbDir(), "cleanup.sh");
            if (hook.isFile()) {
                out = Shell.execScript(c, hook.getName(), read(hook), "");
            }
        } catch (Throwable t) {
            out = "回滚失败: " + t;
        }
        JsRuntime.stop(m.id);
        deleteTree(m.dir);
        return out;
    }

    public static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] fs = f.listFiles();
            if (fs != null) for (File c : fs) deleteTree(c);
        }
        f.delete();
    }
}
