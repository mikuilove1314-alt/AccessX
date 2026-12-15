package com.a11ybox;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {

    private Pager pager;
    private NavWeb navWeb;

    private TextView a11yState, shizukuState, notifState, runState, runSub,
            infVer, infModel, infOs, infMods;
    private android.widget.ImageView stateIcon;
    private View heroCard;
    private TextView sA11y, sShizuku, sNotif;
    private TextView modCount;
    private View emptyBox;

    private final List<Module> mods = new ArrayList<>();
    private ListView moduleListRef;
    private BaseAdapter adapter;

    private static final int REQ_SHIZUKU = 2001;
    private static final int REQ_IMPORT = 1001;

    private final Shizuku.OnBinderReceivedListener binderIn = () -> {
        runOnUiThread(this::refresh);
    };

    private final Shizuku.OnBinderDeadListener binderOut = () -> {
        runOnUiThread(this::refresh);
    };

    private final Shizuku.OnRequestPermissionResultListener permListener =
            (requestCode, grantResult) -> {
                refresh();
                KeepAliveService.sync(this);
            };

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Shell.init(this);
        setContentView(R.layout.activity_pager);

        pager = findViewById(R.id.pagerView);
        navWeb = findViewById(R.id.navWeb);

        LayoutInflater inf = getLayoutInflater();
        View home = inf.inflate(R.layout.activity_main, pager, false);
        View modules = inf.inflate(R.layout.activity_modules, pager, false);
        View settings = inf.inflate(R.layout.activity_settings, pager, false);
        pager.addPage(home);
        pager.addPage(modules);
        pager.addPage(settings);

        navWeb.setSelector(new NavWeb.Selector() {
            @Override
            public void onSelect(int i) {
                pager.setPage(i, true);
            }

            @Override
            public void onDrag(float p) {
                pager.setProgressRaw(p);
            }

            @Override
            public void onRelease(float p, float vx) {
                int cur = pager.getCurrent();
                float delta = p - cur;
                boolean flick = Math.abs(vx) > 1300 && Math.abs(delta) > 0.16f;
                if (!flick && Math.abs(delta) < 0.33f) {
                    pager.setPage(cur, true);
                    return;
                }
                pager.setPage(Math.round(p), true);
            }
        });
        ScrollGuard.attach(home);
        ScrollGuard.attach(modules);
        ScrollGuard.attach(settings);
        navWeb.setDark(Theme.dark(this));
        navWeb.setSource(pager);
        navWeb.bindScrollables(home);
        navWeb.bindScrollables(modules);
        navWeb.bindScrollables(settings);

        int startPage = getIntent().getIntExtra("ax_page", 0);
        if (startPage > 0 && startPage < 3) {
            pager.setPage(startPage, false);
            navWeb.pushState(startPage);
        }

        KeepAliveService.loadMode(this);
        KeepAliveService.loadNotif(this);
        bindHome(home);
        bindModules(modules);
        bindSettings(settings);

        pager.setOnProgress(p -> {
            navWeb.pushState(p);
            navWeb.refreshThrottled();
        });

        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 3001);
            }
        }
        try {
            Shizuku.addRequestPermissionResultListener(permListener);
            Shizuku.addBinderReceivedListenerSticky(binderIn);
            Shizuku.addBinderDeadListener(binderOut);
        } catch (Throwable ignored) {
        }
    }

    private void bindHome(View v) {
        a11yState = v.findViewById(R.id.a11yState);
        shizukuState = v.findViewById(R.id.shizukuState);
        notifState = v.findViewById(R.id.notifState);
        runState = v.findViewById(R.id.runState);
        runSub = v.findViewById(R.id.runSub);
        heroCard = v.findViewById(R.id.heroCard);
        stateIcon = v.findViewById(R.id.stateIcon);
        infVer = v.findViewById(R.id.infVer);
        infModel = v.findViewById(R.id.infModel);
        infOs = v.findViewById(R.id.infOs);
        infMods = v.findViewById(R.id.infMods);
        v.findViewById(R.id.rowA11y).setOnClickListener(x -> {
            try {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } catch (Throwable t) {
                toast("打不开无障碍设置: " + t);
            }
        });

        v.findViewById(R.id.rowShizuku).setOnClickListener(x -> {
            if (Shell.shizukuReady()) {
                toast("Shizuku 已经授权了");
                return;
            }
            if (!Shell.binderAlive()) {
                if (!Shell.shizukuInstalled(this)) {
                    toast("没装 Shizuku，先装官方 Shizuku");
                    return;
                }
                toast("Shizuku 服务没在跑，去它里面点「启动」");
                shellOpenShizuku(this);
                return;
            }
            try {
                Shizuku.requestPermission(REQ_SHIZUKU);
            } catch (Throwable t) {
                toast("请求授权失败: " + t);
            }
        });

        v.findViewById(R.id.rowNotif).setOnClickListener(x -> {
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 3001);
                return;
            }
            try {
                Intent it = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                it.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                startActivity(it);
            } catch (Throwable t) {
                toast("打不开通知设置: " + t);
            }
        });
    }

    private void shellOpenShizuku(android.content.Context c) {
        String[] pkgs = {"moe.shizuku.privileged.api", "moe.shizuku.manager", "rikka.shizuku.manager"};
        for (String p : pkgs) {
            try {
                Intent i = c.getPackageManager().getLaunchIntentForPackage(p);
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    c.startActivity(i);
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
        toast("打不开 Shizuku，去桌面点一下它");
    }

    private void bindModules(View v) {
        modCount = v.findViewById(R.id.modCount);
        emptyBox = v.findViewById(R.id.emptyBox);
        ListView list = v.findViewById(R.id.moduleList);
        moduleListRef = list;
        Runners.listener = this::refreshSoon;

        adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return mods.size();
            }

            @Override
            public Object getItem(int i) {
                return mods.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(int i, View cv, ViewGroup parent) {
                if (cv == null) cv = getLayoutInflater().inflate(R.layout.item_module, parent, false);
                Module m = mods.get(i);
                ((TextView) cv.findViewById(R.id.mName)).setText(m.name);
                String kind = m.kind();
                String typeText = kind.equals("ui") ? "UI" : kind.equals("js") ? "JS 常驻" : kind.equals("adb") ? "ADB" : "空";
                boolean live = Runners.has(m.id);
                TextView tvType = cv.findViewById(R.id.mType);
                tvType.setText(live ? typeText + " · 运行中" : typeText);
                tvType.setTextColor(live ? 0xFF12A150 : getColor(R.color.dim));
                String meta = "v" + (m.version.isEmpty() ? "1.0" : m.version);
                if (!m.author.isEmpty()) meta += " · " + m.author;
                ((TextView) cv.findViewById(R.id.mMeta)).setText(meta);
                ((TextView) cv.findViewById(R.id.mDesc)).setText(m.desc.isEmpty() ? "（无描述）" : m.desc);

                View runBtn = cv.findViewById(R.id.mRun);
                View delBtn = cv.findViewById(R.id.mDel);
                ViewGroup.LayoutParams dlp = delBtn.getLayoutParams();
                if (m.hasUi()) {
                    runBtn.setVisibility(View.VISIBLE);
                    dlp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                } else {

                    runBtn.setVisibility(View.GONE);
                    dlp.width = 0;
                    if (dlp instanceof android.widget.LinearLayout.LayoutParams) {
                        ((android.widget.LinearLayout.LayoutParams) dlp).weight = 1f;
                    }
                }
                delBtn.setLayoutParams(dlp);

                final CapsuleSwitch sw = cv.findViewById(R.id.mSwitch);
                final boolean canToggle = !m.hasUi() && !m.jsFiles().isEmpty();
                if (canToggle) {
                    sw.setVisibility(View.VISIBLE);
                    if (!sw.isAnimating()) sw.setOn(live, false);
                    sw.setOnClickListener(x -> {
                        boolean on = !sw.isOn();
                        sw.setOn(on, true);
                        if (!on) {
                            JsRuntime.stop(m.id);
                            toast("已关闭 " + m.name);
                        } else {
                            if (!NeedPerms(MainActivity.this)) {
                                sw.setOn(false, true);
                                return;
                            }
                            JsRuntime.ensure(MainActivity.this, m);
                            toast("已启动 " + m.name);
                        }
                    });
                } else {
                    sw.setVisibility(View.GONE);
                }

                runBtn.setOnClickListener(x -> {
                    if (!NeedPerms(MainActivity.this)) return;
                    Intent it = new Intent(MainActivity.this,
                            m.hasUi() ? ModuleRunActivity.class : ConsoleActivity.class);
                    it.putExtra("id", m.id);
                    startActivity(it);
                });
                cv.findViewById(R.id.mDel).setOnClickListener(x ->
                        confirm("删除模块", "确定删除「" + m.name + "」？"
                                + (m.hasCleanup() ? "会先执行 adb/on_remove.sh 回滚改动。" : "模块没有回滚脚本，对系统的改动不会自动还原。"),
                                "删除", () -> {
                                    ModuleStore.deleteModule(MainActivity.this, m);
                                    loadModules();
                                }));
                return cv;
            }
        };
        list.setAdapter(adapter);

        v.findViewById(R.id.importBtn).setOnClickListener(x -> {
            if (!NeedPerms(this)) return;
            Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            it.addCategory(Intent.CATEGORY_OPENABLE);
            it.setType("*/*");
            try {
                startActivityForResult(it, REQ_IMPORT);
            } catch (Throwable t) {
                toast("打不开文件选择器: " + t);
            }
        });
    }

    private void refreshSoon() {
        if (adapter != null) adapter.notifyDataSetChanged();
        if (moduleListRef != null) {
            moduleListRef.postDelayed(() -> {
                if (adapter != null) adapter.notifyDataSetChanged();
            }, 400);
        }
    }

    private void loadModules() {
        mods.clear();
        mods.addAll(Module.loadAll(this));
        if (adapter != null) adapter.notifyDataSetChanged();
        if (modCount != null) modCount.setText(mods.size() + " 个已导入");
        if (infMods != null) infMods.setText(mods.size() + " 个模块");
        if (emptyBox != null) emptyBox.setVisibility(mods.isEmpty() ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent dataIntent) {
        super.onActivityResult(req, res, dataIntent);
        if (req != REQ_IMPORT || res != RESULT_OK || dataIntent == null) return;
        Uri uri = dataIntent.getData();
        if (uri == null) return;
        String name = queryName(uri);
        String lower = name == null ? "" : name.toLowerCase();
        try {
            if (lower.endsWith(".sh") || lower.endsWith(".js") || lower.endsWith(".bash")) {
                ModuleStore.importSingle(this, uri, name);
            } else {
                ModuleStore.importZip(this, uri);
            }
            loadModules();
            JsRuntime.sync(this, mods);
            toast("导入成功");
        } catch (Throwable t) {
            toast("导入失败: " + t.getMessage());
        }
    }

    private String queryName(Uri uri) {
        try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (i >= 0) return c.getString(i);
            }
        } catch (Throwable ignored) {
        }
        String p = uri.getLastPathSegment();
        return p == null ? "module" : p;
    }

    private void bindSettings(View v) {
        sA11y = v.findViewById(R.id.sA11y);
        sShizuku = v.findViewById(R.id.sShizuku);
        sNotif = v.findViewById(R.id.sNotif);

        try {
            ((TextView) v.findViewById(R.id.sVersion)).setText(
                    getPackageManager().getPackageInfo(getPackageName(), 0).versionName);
        } catch (Throwable ignored) {
        }

        TextView path = v.findViewById(R.id.sPath);
        path.setText("模块目录：" + ModuleStore.root(this).getAbsolutePath());

        v.findViewById(R.id.sNotifBtn).setOnClickListener(x -> {
            if (Build.VERSION.SDK_INT >= 33) {
                if (checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 3001);
                    return;
                }
            }
            try {
                Intent it = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                it.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                startActivity(it);
            } catch (Throwable t) {
                toast("打不开通知设置: " + t);
            }
        });

        CapsuleSwitch dsw = v.findViewById(R.id.sDarkSw);
        if (dsw != null) {
            boolean dk = Theme.dark(this);
            dsw.setOn(dk, false);
            TextView tip = v.findViewById(R.id.sDarkTip);
            if (tip != null) tip.setText(dk ? "已开启：全黑玻璃" : "全黑玻璃，夜间更护眼");
            dsw.setOnClickListener(x -> {
                boolean on = !dsw.isOn();
                dsw.setOn(on, true);
                Theme.setDark(MainActivity.this, on);
                navWeb.setDark(on);
                getIntent().putExtra("ax_page", 2);
                v.postDelayed(this::recreate, 220);
            });
        }

        v.findViewById(R.id.sRepo).setOnClickListener(x -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/mikuilove1314-alt/AccessX")));
            } catch (Throwable t) {
                toast("打不开浏览器: " + t);
            }
        });

        v.findViewById(R.id.sDocs).setOnClickListener(x ->
                startActivity(new Intent(MainActivity.this, DocsActivity.class)));

        v.findViewById(R.id.sClear).setOnClickListener(x ->
                confirm("清空模块", "删除所有已导入模块？此操作不可撤销。", "清空", () -> {
                    ModuleStore.deleteTree(ModuleStore.root(this));
                    loadModules();
                    toast("已清空");
                }));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        loadModules();
        KeepAliveService.sync(this);
    }

    private void refresh() {
        boolean a11y = A11yService.ready();
        if (a11yState != null) {
            a11yState.setText(a11y ? "已开启" : "未开启");
            a11yState.setTextColor(getColor(a11y ? R.color.text : R.color.warn));
        }
        if (sA11y != null) {
            sA11y.setText(a11y ? "已开启" : "未开启");
            sA11y.setTextColor(getColor(a11y ? R.color.text : R.color.warn));
        }

        boolean shizuku = Shell.shizukuReady();
        String shText;
        if (shizuku) shText = "已授权";
        else if (Shell.binderAlive()) shText = "服务在跑 · 未授权";
        else if (Shell.shizukuInstalled(this)) shText = "Shizuku 未运行";
        else shText = "未安装 Shizuku";
        if (shizukuState != null) {
            shizukuState.setText(shText);
            shizukuState.setTextColor(getColor(shizuku ? R.color.text : R.color.warn));
        }
        if (sShizuku != null) {
            sShizuku.setText(shizuku ? "已授权" : "未授权");
            sShizuku.setTextColor(getColor(shizuku ? R.color.text : R.color.warn));
        }

        boolean notif = true;
        if (Build.VERSION.SDK_INT >= 33) {
            notif = checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    == PackageManager.PERMISSION_GRANTED;
        }
        if (sNotif != null) {
            sNotif.setText(notif ? "已允许" : "已拒绝");
            sNotif.setTextColor(getColor(notif ? R.color.text : R.color.warn));
        }

        boolean ok = KeepAliveService.permsOk(this);
        if (runState != null) runState.setText(ok ? "工作中" : "未就绪");
        if (heroCard != null) {
            heroCard.setBackgroundResource(ok
                    ? R.drawable.bg_card_hero_green : R.drawable.bg_card_hero);
        }
        if (stateIcon != null) {
            stateIcon.setImageResource(ok ? R.drawable.ic_check_big : R.drawable.ic_warn_big);
            stateIcon.setAlpha(ok ? 1f : 0.85f);
        }
        if (notifState != null) {
            notifState.setText(notif ? "已允许" : "已拒绝");
            notifState.setTextColor(getColor(notif ? R.color.text : R.color.warn));
        }
        String ver = "1.0";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
        }
        if (runSub != null) runSub.setText("版本：" + ver);
        if (infVer != null) infVer.setText(ver + "  (com.a11ybox)");
        if (infModel != null) {
            infModel.setText(android.os.Build.BRAND + " " + android.os.Build.MODEL);
        }
        if (infOs != null) {
            infOs.setText("Android " + android.os.Build.VERSION.RELEASE
                    + " (SDK " + android.os.Build.VERSION.SDK_INT + ")");
        }
    }

    private boolean NeedPerms(Activity a) {
        if (KeepAliveService.permsOk(a)) return true;
        toast("请先开启无障碍与 Shizuku 授权");
        try {
            pager.setPage(0, true);
        } catch (Throwable ignored) {
        }
        return false;
    }

    private void confirm(String title, String msg, String okText, Runnable ok) {
        final android.app.Dialog d = new android.app.Dialog(this);
        View v = LayoutInflater.from(this).inflate(R.layout.dialog_confirm, null);
        ((TextView) v.findViewById(R.id.dTitle)).setText(title);
        ((TextView) v.findViewById(R.id.dMsg)).setText(msg);
        TextView btn = v.findViewById(R.id.dOk);
        btn.setText(okText);
        btn.setOnClickListener(x -> {
            d.dismiss();
            ok.run();
        });
        v.findViewById(R.id.dCancel).setOnClickListener(x -> d.dismiss());
        d.setContentView(v);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            int width = getResources().getDisplayMetrics().widthPixels - dp(52);
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            android.view.WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.42f;
            w.setAttributes(lp);
        }
        d.show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onBackPressed() {
        if (pager.getCurrent() != 0) {
            pager.setPage(0, true);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        try {
            Shizuku.removeRequestPermissionResultListener(permListener);
            Shizuku.removeBinderReceivedListener(binderIn);
            Shizuku.removeBinderDeadListener(binderOut);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }
}
