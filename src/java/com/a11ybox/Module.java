package com.a11ybox;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class Module {
    public String id;
    public String name = "未命名模块";
    public String version = "";
    public String author = "";
    public String desc = "";
    public String type = "";
    public String icon = "";
    public File dir;

    public File uiIndex() {
        return new File(dir, "ui/index.html");
    }

    public File jsDir() {
        return new File(dir, "js");
    }

    public File adbDir() {
        return new File(dir, "adb");
    }

    public File iconFile() {
        if (icon != null && !icon.isEmpty()) {
            File f = new File(dir, icon);
            if (f.isFile()) return f;
        }
        String[] names = {"icon.png", "icon.webp", "icon.jpg", "icon.jpeg", "logo.png"};
        for (String n : names) {
            File f = new File(dir, n);
            if (f.isFile()) return f;
            File g = new File(new File(dir, "ui"), n);
            if (g.isFile()) return g;
        }
        return null;
    }

    public boolean hasCleanup() {
        File f = new File(adbDir(), "on_remove.sh");
        return f.isFile() || new File(adbDir(), "cleanup.sh").isFile();
    }

    public boolean hasUi() {
        return uiIndex().isFile();
    }

    public List<File> jsFiles() {
        List<File> out = new ArrayList<>();
        File[] fs = jsDir().listFiles();
        if (fs != null) {
            Arrays.sort(fs);
            for (File f : fs) if (f.isFile() && f.getName().endsWith(".js")) out.add(f);
        }
        File legacy = new File(dir, "script.js");
        if (out.isEmpty() && legacy.isFile()) out.add(legacy);
        return out;
    }

    public List<File> adbFiles() {
        List<File> out = new ArrayList<>();
        File[] fs = adbDir().listFiles();
        if (fs != null) {
            Arrays.sort(fs);
            for (File f : fs) if (f.isFile()) out.add(f);
        }
        File legacy = new File(dir, "action.sh");
        if (out.isEmpty() && legacy.isFile()) out.add(legacy);
        return out;
    }

    public String kind() {
        if (hasUi()) return "ui";
        if (!jsFiles().isEmpty()) return "js";
        if (!adbFiles().isEmpty()) return "adb";
        return "empty";
    }

    public static List<Module> loadAll(android.content.Context c) {
        List<Module> out = new ArrayList<>();
        File root = ModuleStore.root(c);
        File[] dirs = root.listFiles();
        if (dirs == null) return out;
        Arrays.sort(dirs);
        for (File d : dirs) {
            if (!d.isDirectory()) continue;
            Module m = new Module();
            m.id = d.getName();
            m.dir = d;
            File prop = new File(d, "module.prop");
            if (prop.exists()) {
                for (String line : ModuleStore.read(prop).split("\n")) {
                    int i = line.indexOf('=');
                    if (i <= 0) continue;
                    String k = line.substring(0, i).trim();
                    String v = line.substring(i + 1).trim();
                    if (k.equals("name")) m.name = v;
                    else if (k.equals("version")) m.version = v;
                    else if (k.equals("author")) m.author = v;
                    else if (k.equals("description")) m.desc = v;
                    else if (k.equals("type")) m.type = v;
                    else if (k.equals("icon")) m.icon = v;
                }
            }
            out.add(m);
        }
        return out;
    }

    public String getDescription() {
        return desc;
    }
}
