package com.lite.launcher;

import android.app.Activity;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Toast;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public class LauncherActivity extends Activity {
    static final String[] DAYS = {"Chủ nhật", "Thứ hai", "Thứ ba", "Thứ tư", "Thứ năm", "Thứ sáu", "Thứ bảy"};
    static final int REQ_PERM = 1;
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    SharedPreferences sp;
    float d;
    boolean land, drawerOpen;
    List<Apps.App> all = new ArrayList<>();
    FrameLayout root;
    TextView time, date, title;
    Ico prev, play, next, rep, bgIco, list, volD, volU;
    Wave wave;
    DockView dock;
    View drawer;
    BaseAdapter gridAd;
    final Handler h = new Handler();
    BroadcastReceiver clockRx, pkgRx;
    final Runnable reload = this::loadApps;

    // ------------------------------------------------------------ vòng đời
    @Override protected void onCreate(android.os.Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("l", MODE_PRIVATE);
        d = getResources().getDisplayMetrics().density;
        Player.I.init(this, sp);
        Player.I.listener = this::refresh;

        pkgRx = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { h.removeCallbacks(reload); h.postDelayed(reload, 600); }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(pkgRx, f);

        build();
        loadApps();
    }

    @Override protected void onStart() {
        super.onStart();
        clockRx = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { tick(); } };
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(Intent.ACTION_DATE_CHANGED);
        registerReceiver(clockRx, f);
        tick();
        refresh();
    }

    @Override protected void onStop() {
        super.onStop();
        try { unregisterReceiver(clockRx); } catch (Exception ignored) { }
        if (!Player.I.bg) Player.I.pause(); // tắt phát nền: rời launcher thì nhạc tạm dừng
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        try { unregisterReceiver(pkgRx); } catch (Exception ignored) { }
        Player.I.listener = null;
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (Intent.ACTION_MAIN.equals(i.getAction())) { closeDrawer(); if (dock != null) dock.smoothScrollTo(0, 0); }
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        build();
        tick();
        refresh();
    }

    @Override public void onBackPressed() { if (drawerOpen) closeDrawer(); /* launcher: không thoát */ }

    // ------------------------------------------------------------ giao diện
    int dp(float v) { return (int) (v * d + 0.5f); }

    TextView tv(float sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setShadowLayer(dp(3), 0, dp(1), 0xAA000000);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        return g;
    }

    void build() {
        land = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        root = new FrameLayout(this);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(col, new FrameLayout.LayoutParams(MATCH, MATCH));

        // --- đồng hồ + ngày
        time = tv(land ? 44 : 64, Color.WHITE);
        time.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        time.setPadding(0, dp(land ? 4 : 24), 0, 0);
        date = tv(land ? 15 : 17, 0xDDFFFFFF);
        col.addView(time, new LinearLayout.LayoutParams(MATCH, WRAP));
        col.addView(date, new LinearLayout.LayoutParams(MATCH, WRAP));

        // --- khu điều khiển nhạc: [vol−] sóng nhạc [vol+] / tên bài / dãy nút (dịch xuống thấp, sát dock)
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setGravity(Gravity.CENTER);
        mid.setPadding(0, dp(land ? 14 : 56), 0, 0);
        col.addView(mid, new LinearLayout.LayoutParams(MATCH, 0, 1));

        int boxW = Math.min(dm.widthPixels - dp(24), dp(460));
        int bh = dp(land ? 46 : 54);

        LinearLayout waveRow = new LinearLayout(this);
        waveRow.setOrientation(LinearLayout.HORIZONTAL);
        waveRow.setGravity(Gravity.CENTER_VERTICAL);
        volD = new Ico(this, Ico.VOLD, false);
        volU = new Ico(this, Ico.VOLU, false);
        wave = new Wave(this);
        waveRow.addView(volD, new LinearLayout.LayoutParams(dp(land ? 52 : 60), dp(land ? 40 : 48)));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, dp(land ? 34 : 44), 1);
        wl.leftMargin = wl.rightMargin = dp(6);
        waveRow.addView(wave, wl);
        waveRow.addView(volU, new LinearLayout.LayoutParams(dp(land ? 52 : 60), dp(land ? 40 : 48)));
        mid.addView(waveRow, new LinearLayout.LayoutParams(boxW, WRAP));

        title = tv(16, 0xFFFFFFFF);
        title.setSelected(true);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(boxW, WRAP);
        tl.topMargin = dp(land ? 2 : 8);
        tl.bottomMargin = dp(land ? 4 : 10);
        mid.addView(title, tl);

        LinearLayout ctl = new LinearLayout(this);
        ctl.setOrientation(LinearLayout.HORIZONTAL);
        prev = new Ico(this, Ico.PREV, false);
        play = new Ico(this, Ico.PLAY, true);
        next = new Ico(this, Ico.NEXT, false);
        rep = new Ico(this, Ico.REPEAT, false);
        bgIco = new Ico(this, Ico.BG, false);
        list = new Ico(this, Ico.LIST, false);
        for (Ico i : new Ico[]{prev, play, next, rep, bgIco, list})
            ctl.addView(i, new LinearLayout.LayoutParams(0, bh, i == play ? 1.3f : 1f));
        mid.addView(ctl, new LinearLayout.LayoutParams(boxW, WRAP));

        prev.setOnClickListener(v -> Player.I.prev());
        next.setOnClickListener(v -> Player.I.next());
        rep.setOnClickListener(v -> Player.I.toggleRepeat());
        bgIco.setOnClickListener(v -> Player.I.toggleBg());
        list.setOnClickListener(v -> pickFolder());
        play.setOnClickListener(v -> { if (Player.I.hasQueue()) Player.I.toggle(); else pickFolder(); });
        volD.setOnClickListener(v -> volume(AudioManager.ADJUST_LOWER));
        volU.setOnClickListener(v -> volume(AudioManager.ADJUST_RAISE));

        // --- dock sát mép dưới
        dock = new DockView(this, dp(land ? 104 : 112));
        dock.setBackgroundColor(0x44000000);
        dock.saver = keys -> sp.edit().putString("order", TextUtils.join("\n", keys)).apply();
        col.addView(dock, new LinearLayout.LayoutParams(MATCH, dp(land ? 116 : 140)));

        buildDrawer();
        setContentView(root);
        populateDock();
    }

    View cell(Apps.App a, View v, int iconPx) {
        if (v == null) {
            LinearLayout l = new LinearLayout(this);
            l.setOrientation(LinearLayout.VERTICAL);
            l.setGravity(Gravity.CENTER);
            l.setPadding(dp(2), dp(4), dp(2), dp(4));
            l.setBackground(Ico.pressBg(dp(12)));
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            l.addView(iv, new LinearLayout.LayoutParams(iconPx, iconPx));
            TextView t = tv(11, Color.WHITE);
            t.setPadding(0, dp(2), 0, 0);
            l.addView(t, new LinearLayout.LayoutParams(MATCH, WRAP));
            v = l;
        }
        ViewGroup g = (ViewGroup) v;
        ((ImageView) g.getChildAt(0)).setImageDrawable(a.icon);
        ((TextView) g.getChildAt(1)).setText(a.label);
        v.setTag(a.key);
        return v;
    }

    void populateDock() {
        LinearLayout row = dock.row;
        row.removeAllViews();
        int icon = dp(land ? 80 : 92); // gấp đôi trước đây (40/46)
        int w = dp(land ? 104 : 112);

        // ô đầu tiên: mở App drawer
        LinearLayout first = new LinearLayout(this);
        first.setOrientation(LinearLayout.VERTICAL);
        first.setGravity(Gravity.CENTER);
        first.setBackground(Ico.pressBg(dp(12)));
        Ico gi = new Ico(this, Ico.GRID, true);
        gi.setClickable(false);
        first.addView(gi, new LinearLayout.LayoutParams(icon, icon));
        TextView ft = tv(11, Color.WHITE);
        ft.setText("Ứng dụng");
        ft.setPadding(0, dp(2), 0, 0);
        first.addView(ft, new LinearLayout.LayoutParams(MATCH, WRAP));
        first.setOnClickListener(v -> openDrawer());
        row.addView(first, new LinearLayout.LayoutParams(w, MATCH));

        for (final Apps.App a : ordered()) {
            View c = cell(a, null, icon);
            c.setOnClickListener(v -> Apps.launch(this, a.cn));
            c.setOnLongClickListener(v -> { dock.beginDrag(v); return true; });
            row.addView(c, new LinearLayout.LayoutParams(w, MATCH));
        }
    }

    List<Apps.App> ordered() {
        Map<String, Apps.App> m = new LinkedHashMap<>();
        for (Apps.App a : all) m.put(a.key, a);
        List<Apps.App> out = new ArrayList<>();
        String s = sp.getString("order", "");
        if (s.length() > 0) for (String k : s.split("\n")) { Apps.App a = m.remove(k); if (a != null) out.add(a); }
        out.addAll(m.values());
        return out;
    }

    void loadApps() {
        final Context ctx = getApplicationContext();
        new Thread(() -> {
            final List<Apps.App> l = Apps.load(ctx);
            runOnUiThread(() -> {
                all = l;
                if (dock != null) populateDock();
                if (gridAd != null) gridAd.notifyDataSetChanged();
            });
        }).start();
    }

    // ------------------------------------------------------------ App drawer
    void buildDrawer() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(0xF0101418);
        box.setClickable(true);
        TextView head = tv(18, Color.WHITE);
        head.setText("Tất cả ứng dụng");
        head.setPadding(0, dp(land ? 8 : 28), 0, dp(8));
        box.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

        GridView grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(84));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(dp(6));
        grid.setSelector(new ColorDrawable(0));
        grid.setVerticalScrollBarEnabled(false);
        gridAd = new BaseAdapter() {
            @Override public int getCount() { return all.size(); }
            @Override public Object getItem(int p) { return all.get(p); }
            @Override public long getItemId(int p) { return p; }
            @Override public View getView(int p, View cv, ViewGroup parent) {
                View v = cell(all.get(p), cv, dp(52));
                v.setLayoutParams(new AbsListView.LayoutParams(MATCH, dp(92)));
                return v;
            }
        };
        grid.setAdapter(gridAd);
        grid.setOnItemClickListener((p, v, pos, id) -> { Apps.launch(this, all.get(pos).cn); closeDrawer(); });
        box.addView(grid, new LinearLayout.LayoutParams(MATCH, 0, 1));

        drawer = box;
        drawer.setVisibility(drawerOpen ? View.VISIBLE : View.GONE);
        root.addView(drawer, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    void openDrawer() {
        drawerOpen = true;
        drawer.setAlpha(0f);
        drawer.setVisibility(View.VISIBLE);
        drawer.animate().alpha(1f).setDuration(160).start();
    }

    void closeDrawer() {
        if (!drawerOpen) return;
        drawerOpen = false;
        drawer.animate().alpha(0f).setDuration(140).withEndAction(() -> drawer.setVisibility(View.GONE)).start();
    }

    // ------------------------------------------------------------ đồng hồ & trạng thái nhạc
    void tick() {
        Calendar c = Calendar.getInstance();
        time.setText(String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)));
        date.setText(String.format(Locale.US, "%s - %02d/%02d/%d", DAYS[c.get(Calendar.DAY_OF_WEEK) - 1],
                c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR)));
    }

    void refresh() {
        if (play == null) return;
        Player P = Player.I;
        play.set(P.playing ? Ico.PAUSE : Ico.PLAY, true);
        rep.setRepeat(P.repeat);
        bgIco.set(Ico.BG, P.bg);
        wave.setActive(P.playing);
        title.setText(P.title());
    }

    void volume(int dir) {
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI);
        } catch (Exception e) {
            Toast.makeText(this, "Không chỉnh được âm lượng", Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------ chọn thư mục nhạc
    void pickFolder() {
        if (Build.VERSION.SDK_INT >= 23) {
            String perm = Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_AUDIO"
                    : android.Manifest.permission.READ_EXTERNAL_STORAGE;
            if (checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
                String[] req = Build.VERSION.SDK_INT >= 33
                        ? new String[]{perm, "android.permission.POST_NOTIFICATIONS"} : new String[]{perm};
                requestPermissions(req, REQ_PERM);
                return;
            }
        }
        showPicker();
    }

    @Override public void onRequestPermissionsResult(int rc, String[] perms, int[] res) {
        if (rc != REQ_PERM) return;
        String perm = Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_AUDIO"
                : android.Manifest.permission.READ_EXTERNAL_STORAGE;
        if (Build.VERSION.SDK_INT < 23 || checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) showPicker();
        else Toast.makeText(this, "Cần cấp quyền truy cập nhạc để chọn thư mục", Toast.LENGTH_LONG).show();
    }

    List<File> storageRoots() {
        List<File> r = new ArrayList<>();
        r.add(Environment.getExternalStorageDirectory());
        if (Build.VERSION.SDK_INT >= 19) {
            File[] fs = getExternalFilesDirs(null);
            if (fs != null) for (File f : fs) {
                if (f == null) continue;
                String p = f.getAbsolutePath();
                int i = p.indexOf("/Android/");
                if (i <= 0) continue;
                File root = new File(p.substring(0, i));
                boolean dup = false;
                for (File x : r) if (x.getAbsolutePath().equals(root.getAbsolutePath())) dup = true;
                if (!dup && root.exists()) r.add(root);
            }
        }
        return r;
    }

    /** Adapter cây thư mục: bấm +/− để mở rộng, bấm tên để chọn. */
    final class Tree extends BaseAdapter {
        final List<Object[]> rows = new ArrayList<>(); // {File, depth, hasKids}
        final Set<String> open = new HashSet<>();
        final List<File> roots;
        final Map<String, Set<String>> media = Media.dirTree(LauncherActivity.this); // thư mục có nhạc theo MediaStore

        Tree(List<File> r) { roots = r; if (!r.isEmpty()) open.add(r.get(0).getPath()); rebuild(); }

        File[] subs(File f) {
            File[] a = f.listFiles(x -> x.isDirectory() && !x.getName().startsWith(".") && !x.getName().equals("Android"));
            Set<String> paths = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            if (a != null) for (File x : a) paths.add(x.getPath());
            Set<String> m = media.get(f.getPath());
            if (m != null) for (String x : m) {
                String n = new File(x).getName();
                if (!n.startsWith(".") && !n.equals("Android")) paths.add(x);
            }
            File[] out = new File[paths.size()];
            int i = 0;
            for (String x : paths) out[i++] = new File(x);
            return out;
        }

        void rebuild() { rows.clear(); for (File r : roots) add(r, 0); notifyDataSetChanged(); }

        void add(File f, int dep) {
            File[] k = subs(f);
            rows.add(new Object[]{f, dep, k.length > 0});
            if (open.contains(f.getPath())) for (File c : k) add(c, dep + 1);
        }

        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int p) { return rows.get(p); }
        @Override public long getItemId(int p) { return p; }

        @Override public View getView(int p, View cv, ViewGroup parent) {
            Object[] r = rows.get(p);
            final File f = (File) r[0];
            int dep = (Integer) r[1];
            boolean kids = (Boolean) r[2];
            LinearLayout l = new LinearLayout(LauncherActivity.this);
            l.setOrientation(LinearLayout.HORIZONTAL);
            l.setGravity(Gravity.CENTER_VERTICAL);
            l.setPadding(dp(4 + 14 * dep), 0, dp(4), 0);
            l.setBackground(Ico.pressBg(dp(8)));
            TextView t = new TextView(LauncherActivity.this);
            t.setTextColor(0xFF4FC3F7);
            t.setTextSize(20);
            t.setGravity(Gravity.CENTER);
            t.setText(!kids ? " " : (open.contains(f.getPath()) ? "−" : "+"));
            if (kids) t.setOnClickListener(v -> {
                if (!open.remove(f.getPath())) open.add(f.getPath());
                rebuild();
            });
            l.addView(t, new LinearLayout.LayoutParams(dp(36), dp(44)));
            TextView n = new TextView(LauncherActivity.this);
            n.setTextColor(Color.WHITE);
            n.setTextSize(15);
            n.setSingleLine();
            n.setEllipsize(TextUtils.TruncateAt.END);
            int ri = roots.indexOf(f);
            n.setText(ri == 0 ? "Bộ nhớ trong" : ri > 0 ? "Thẻ nhớ " + ri : f.getName());
            l.addView(n, new LinearLayout.LayoutParams(0, WRAP, 1));
            l.setLayoutParams(new AbsListView.LayoutParams(MATCH, dp(44)));
            return l;
        }
    }

    void showPicker() {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(14), dp(12), dp(10));
        box.setBackground(round(0xF01E252D, dp(18)));
        TextView t = new TextView(this);
        t.setText("Chọn thư mục nhạc");
        t.setTextColor(Color.WHITE);
        t.setTextSize(17);
        t.setPadding(dp(8), 0, 0, dp(8));
        box.addView(t, new LinearLayout.LayoutParams(MATCH, WRAP));
        ListView lv = new ListView(this);
        lv.setDivider(null);
        final Tree tree = new Tree(storageRoots());
        lv.setAdapter(tree);
        lv.setOnItemClickListener((AdapterView<?> p, View v, int pos, long id) -> {
            Player.I.loadFolder((File) tree.rows.get(pos)[0]);
            dlg.dismiss(); // chọn xong tự biến mất
        });
        box.addView(lv, new LinearLayout.LayoutParams(MATCH, 0, 1));
        dlg.setContentView(box);
        dlg.show();
        DisplayMetrics dm = getResources().getDisplayMetrics();
        Window w = dlg.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setLayout(Math.min(dp(340), (int) (dm.widthPixels * 0.9f)), Math.min(dp(420), (int) (dm.heightPixels * 0.7f)));
    }
}
