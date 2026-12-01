package com.lite.launcher;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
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
import android.widget.ScrollView;
import android.widget.SeekBar;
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
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public class LauncherActivity extends Activity {
    static final String[] DAYS = {"Chủ nhật", "Thứ hai", "Thứ ba", "Thứ tư", "Thứ năm", "Thứ sáu", "Thứ bảy"};
    static final int REQ_PERM = 1, REQ_IMG = 2;
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    SharedPreferences sp;
    float d;
    boolean land, drawerOpen;
    List<Apps.App> all = new ArrayList<>();
    FrameLayout root;
    TextView time, date, title;
    Ico prev, play, next, rep, bgIco, list, volD, volU;
    Wave wave;
    int iconPx, cellW, dockH;
    int scale = 100; // % phóng to/thu nhỏ dock + icon (giữ lâu nút Ứng dụng để chỉnh)
    Bitmap wallBmp;
    DockView dock;
    View drawer;
    BaseAdapter gridAd;
    final Handler h = new Handler();
    BroadcastReceiver clockRx, pkgRx;
    final Runnable reload = this::loadApps;
    final Player.Listener lis = this::refresh;

    // ------------------------------------------------------------ vòng đời
    @Override protected void onCreate(android.os.Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("l", MODE_PRIVATE);
        d = getResources().getDisplayMetrics().density;
        scale = sp.getInt("scale", 100);
        Player.I.init(this, sp);
        Player.I.listener = lis;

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
        String w = sp.getString("wall", null);
        if (w != null) loadWall(w, false);
    }

    @Override protected void onStart() {
        super.onStart();
        clockRx = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { tick(); } };
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(Intent.ACTION_DATE_CHANGED);
        registerReceiver(clockRx, f);
        Player.I.listener = lis;
        tick();
        refresh();
    }

    @Override protected void onResume() {
        super.onResume();
        Player.I.listener = lis;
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
        if (Player.I.listener == lis) Player.I.listener = null; // chỉ gỡ nếu chưa bị bản Activity mới thay thế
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

        // màn ngang: hàng trên = [nửa trái: nhạc | nửa phải: đồng hồ], không có đường ngăn; dock nằm dưới cùng
        LinearLayout leftHalf = null, rightHalf = null;
        if (land) {
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            col.addView(top, new LinearLayout.LayoutParams(MATCH, 0, 1));
            leftHalf = new LinearLayout(this);
            leftHalf.setGravity(Gravity.CENTER);
            rightHalf = new LinearLayout(this);
            rightHalf.setGravity(Gravity.CENTER);
            top.addView(leftHalf, new LinearLayout.LayoutParams(0, MATCH, 1));
            top.addView(rightHalf, new LinearLayout.LayoutParams(0, MATCH, 1));
        }

        // --- đồng hồ + ngày: chung 1 khung viền, nền tối trong suốt, căn giữa
        LinearLayout clock = new LinearLayout(this);
        clock.setOrientation(LinearLayout.VERTICAL);
        clock.setGravity(Gravity.CENTER);
        GradientDrawable cb = round(0x66000000, dp(20));
        cb.setStroke(dp(1), 0x77FFFFFF);
        clock.setBackground(cb);
        clock.setPadding(dp(34), dp(land ? 4 : 10), dp(34), dp(land ? 8 : 12));
        time = tv(land ? 66 : 64, Color.WHITE);
        time.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        date = tv(land ? 20 : 17, 0xDDFFFFFF);
        clock.addView(time, new LinearLayout.LayoutParams(MATCH, WRAP));
        clock.addView(date, new LinearLayout.LayoutParams(MATCH, WRAP));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(WRAP, WRAP);
        if (land) rightHalf.addView(clock, clp);
        else { clp.topMargin = dp(28); col.addView(clock, clp); }

        // kích thước dock
        int H = dm.heightPixels;
        iconPx = dp((land ? 52 : 58) * scale / 100f); // cỡ gốc nhân với tỉ lệ người dùng chọn
        dockH = iconPx + dp(32);
        cellW = iconPx + dp(20);

        // --- khu điều khiển nhạc: [vol−] sóng nhạc [vol+] / tên bài / dãy nút (dịch xuống thấp, sát dock)
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setGravity(Gravity.CENTER);
        if (land) leftHalf.addView(mid, new LinearLayout.LayoutParams(MATCH, WRAP));
        else { mid.setPadding(0, dp(36), 0, 0); col.addView(mid, new LinearLayout.LayoutParams(MATCH, 0, 1)); }

        int boxW = land ? Math.min(dm.widthPixels / 2 - dp(32), dp(460)) : Math.min(dm.widthPixels - dp(24), dp(460));
        int bh = dp(land ? 46 : 54);
        int waveH = land ? Math.max(dp(40), Math.min(dp(110), H - dockH - dp(150))) : dp(100); // sóng cao hơn

        LinearLayout waveRow = new LinearLayout(this);
        waveRow.setOrientation(LinearLayout.HORIZONTAL);
        waveRow.setGravity(Gravity.CENTER_VERTICAL);
        volD = new Ico(this, Ico.VOLD, false);
        volU = new Ico(this, Ico.VOLU, false);
        wave = new Wave(this);
        waveRow.addView(volD, new LinearLayout.LayoutParams(dp(land ? 52 : 60), dp(land ? 40 : 48)));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, waveH, 1);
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
        dock = new DockView(this, cellW);
        dock.setBackgroundColor(0x44000000);
        dock.saver = keys -> sp.edit().putString("order", TextUtils.join("\n", keys)).apply();
        col.addView(dock, new LinearLayout.LayoutParams(MATCH, dockH));

        buildDrawer();
        root.setOnLongClickListener(v -> { showWallDialog(); return true; }); // giữ lâu chỗ trống: đổi hình nền
        applyWall();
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
        int icon = iconPx;
        int w = cellW;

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
        first.setOnLongClickListener(v -> { showScaleDialog(); return true; }); // giữ lâu: chỉnh cỡ dock/icon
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
        grid.setColumnWidth(dp(84 * scale / 100f));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(dp(6 * scale / 100f));
        grid.setSelector(new ColorDrawable(0));
        grid.setVerticalScrollBarEnabled(false);
        gridAd = new BaseAdapter() {
            @Override public int getCount() { return all.size(); }
            @Override public Object getItem(int p) { return all.get(p); }
            @Override public long getItemId(int p) { return p; }
            @Override public View getView(int p, View cv, ViewGroup parent) {
                View v = cell(all.get(p), cv, dp(52 * scale / 100f));
                v.setLayoutParams(new AbsListView.LayoutParams(MATCH, dp(92 * scale / 100f)));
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
        else {
            Toast.makeText(this, "Chưa cấp quyền nhạc: chỉ nghe đài được", Toast.LENGTH_LONG).show();
            showPicker();
        }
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

    /** Cây thư mục: bấm thư mục để mở/đóng (hiện thư mục con + bài hát), bấm tên bài để phát. */
    final class Tree extends BaseAdapter {
        final List<Object[]> rows = new ArrayList<>(); // {File, depth, hasKids, Track hoặc null}
        final Set<String> open = new HashSet<>();
        final List<File> roots;
        final Map<String, List<Media.Track>> mediaFiles = Media.byDir(LauncherActivity.this);
        final Map<String, Set<String>> mediaDirs = Media.dirTree(mediaFiles.keySet());
        final Map<String, Object[]> cache = new HashMap<>(); // path -> {File[] thư mục con, List<Track> bài hát}

        Tree(List<File> r) {
            roots = r;
            if (!r.isEmpty()) open.add(r.get(0).getPath());
            String last = sp.getString("folder", null); // tự mở tới thư mục của bài đang phát
            if (last != null) for (File x : r) {
                String rp = x.getPath();
                if (last.equals(rp) || last.startsWith(rp + "/")) {
                    for (File f = new File(last); f != null && f.getPath().length() >= rp.length(); f = f.getParentFile())
                        open.add(f.getPath());
                }
            }
            rebuild();
        }

        final Map<String, Boolean> hasMusic = new HashMap<>();
        final Map<String, Object[]> filtered = new HashMap<>();

        boolean has(File f, int depth) {
            Boolean b = hasMusic.get(f.getPath());
            if (b != null) return b;
            Object[] c = raw(f);
            boolean r = !((List<?>) c[1]).isEmpty();
            if (!r && depth < 10) for (File d : (File[]) c[0]) if (has(d, depth + 1)) { r = true; break; }
            hasMusic.put(f.getPath(), r);
            return r;
        }

        /** Như raw() nhưng bỏ các thư mục con không chứa nhạc (kể cả trong các thư mục con của nó). */
        Object[] content(File f) {
            Object[] c = filtered.get(f.getPath());
            if (c != null) return c;
            Object[] r = raw(f);
            List<File> keep = new ArrayList<>();
            for (File d : (File[]) r[0]) if (has(d, 1)) keep.add(d);
            c = new Object[]{keep.toArray(new File[0]), r[1]};
            filtered.put(f.getPath(), c);
            return c;
        }

        @SuppressWarnings("unchecked")
        Object[] raw(File f) {
            Object[] c = cache.get(f.getPath());
            if (c != null) return c;
            Set<String> dirs = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            Map<String, Media.Track> files = new HashMap<>();
            File[] a = f.listFiles();
            if (a != null) for (File x : a) {
                String n = x.getName();
                if (n.startsWith(".")) continue;
                if (x.isDirectory()) { if (!n.equals("Android")) dirs.add(x.getPath()); }
                else if (Media.isAudio(n)) files.put(x.getPath(), new Media.Track(x, -1));
            }
            Set<String> m = mediaDirs.get(f.getPath());
            if (m != null) for (String x : m) {
                String n = new File(x).getName();
                if (!n.startsWith(".") && !n.equals("Android")) dirs.add(x);
            }
            List<Media.Track> ml = mediaFiles.get(f.getPath());
            if (ml != null) for (Media.Track t : ml) files.put(t.file.getPath(), t); // ưu tiên bản có id MediaStore
            File[] d = new File[dirs.size()];
            int i = 0;
            for (String x : dirs) d[i++] = new File(x);
            List<Media.Track> fl = new ArrayList<>(files.values());
            Collections.sort(fl, (p, q) -> p.file.getName().compareToIgnoreCase(q.file.getName()));
            c = new Object[]{d, fl};
            cache.put(f.getPath(), c);
            return c;
        }

        void rebuild() { rows.clear(); for (File r : roots) add(r, 0); notifyDataSetChanged(); }

        @SuppressWarnings("unchecked")
        void add(File f, int dep) {
            Object[] c = content(f);
            File[] dirs = (File[]) c[0];
            List<Media.Track> fl = (List<Media.Track>) c[1];
            rows.add(new Object[]{f, dep, dirs.length > 0 || !fl.isEmpty(), null});
            if (open.contains(f.getPath())) {
                for (File x : dirs) add(x, dep + 1);
                for (Media.Track t : fl) rows.add(new Object[]{t.file, dep + 1, false, t});
            }
        }

        void toggle(File f) {
            if (!open.remove(f.getPath())) open.add(f.getPath());
            rebuild();
        }

        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int p) { return rows.get(p); }
        @Override public long getItemId(int p) { return p; }

        @SuppressWarnings("unchecked")
        @Override public View getView(int p, View cv, ViewGroup parent) {
            Object[] r = rows.get(p);
            final File f = (File) r[0];
            int dep = (Integer) r[1];
            boolean kids = (Boolean) r[2];
            Media.Track track = (Media.Track) r[3];
            LinearLayout l = new LinearLayout(LauncherActivity.this);
            l.setOrientation(LinearLayout.HORIZONTAL);
            l.setGravity(Gravity.CENTER_VERTICAL);
            l.setPadding(dp(4 + 14 * dep), 0, dp(4), 0);
            l.setBackground(Ico.pressBg(dp(8)));
            TextView t = new TextView(LauncherActivity.this);
            t.setTextColor(0xFF4FC3F7);
            t.setTextSize(20);
            t.setGravity(Gravity.CENTER);
            t.setText(track != null ? "♪" : !kids ? " " : (open.contains(f.getPath()) ? "−" : "+"));
            if (track == null && kids) t.setOnClickListener(v -> toggle(f));
            l.addView(t, new LinearLayout.LayoutParams(dp(36), dp(44)));
            TextView n = new TextView(LauncherActivity.this);
            n.setTextColor(track != null ? 0xFFE0E6EB : Color.WHITE);
            n.setTextSize(15);
            n.setSingleLine();
            n.setEllipsize(TextUtils.TruncateAt.END);
            if (track != null) {
                String nm = f.getName();
                int dd = nm.lastIndexOf('.');
                n.setText(dd > 0 ? nm.substring(0, dd) : nm);
            } else {
                int ri = roots.indexOf(f);
                String base = ri == 0 ? "Bộ nhớ trong" : ri > 0 ? "Thẻ nhớ " + ri : f.getName();
                int cnt = ((List<Media.Track>) content(f)[1]).size();
                n.setText(cnt > 0 ? base + "  (" + cnt + ")" : base);
                n.setTypeface(Typeface.DEFAULT_BOLD);
            }
            l.addView(n, new LinearLayout.LayoutParams(0, WRAP, 1));
            l.setLayoutParams(new AbsListView.LayoutParams(MATCH, dp(44)));
            return l;
        }
    }

    /** Khung hộp thoại bo góc dùng chung. */
    Dialog box(String title, View body, int wDp, int hDp) {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(14), dp(12), dp(10));
        box.setBackground(round(0xF01E252D, dp(18)));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(Color.WHITE);
        t.setTextSize(17);
        t.setPadding(dp(8), 0, 0, dp(8));
        box.addView(t, new LinearLayout.LayoutParams(MATCH, WRAP));
        box.addView(body, new LinearLayout.LayoutParams(MATCH, 0, 1));
        dlg.setContentView(box);
        dlg.show();
        DisplayMetrics dm = getResources().getDisplayMetrics();
        Window w = dlg.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setLayout(Math.min(dp(wDp), (int) (dm.widthPixels * 0.92f)), Math.min(dp(hDp), (int) (dm.heightPixels * 0.85f)));
        return dlg;
    }

    @SuppressWarnings("unchecked")
    void showPicker() {
        ListView lv = new ListView(this);
        lv.setDivider(null);
        final Tree tree = new Tree(storageRoots());
        lv.setAdapter(tree);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] dd = new Dialog[1];
        addWallRow(body, "Nghe đài VOV (trực tuyến)", 0xFFFFB74D, v -> { dd[0].dismiss(); showStations(); });
        body.addView(lv, new LinearLayout.LayoutParams(MATCH, 0, 1));
        final Dialog dlg = box("Chọn bài hát", body, 440, 540);
        dd[0] = dlg;
        lv.setOnItemClickListener((AdapterView<?> p, View v, int pos, long id) -> {
            Object[] r = tree.rows.get(pos);
            Media.Track t = (Media.Track) r[3];
            if (t == null) { tree.toggle((File) r[0]); return; }
            List<Media.Track> sib = (List<Media.Track>) tree.content(t.file.getParentFile())[1];
            Player.I.playList(sib, sib.indexOf(t)); // phát bài đã chọn, hàng đợi = các bài trong thư mục đó
            dlg.dismiss();
        });
        int sel = 0; // cuộn tới bài đang phát nếu có
        String cur = Player.I.currentPath();
        if (cur != null) for (int i = 0; i < tree.rows.size(); i++)
            if (((File) tree.rows.get(i)[0]).getPath().equals(cur)) { sel = i; break; }
        lv.setSelection(Math.max(0, sel - 2));
    }

    // ------------------------------------------------------------ hình nền
    File wallDir() {
        File d = getExternalFilesDir("wallpaper");
        if (d == null) d = new File(getFilesDir(), "wallpaper");
        d.mkdirs();
        return d;
    }

    static boolean isImage(String n) {
        n = n.toLowerCase(Locale.US);
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp") || n.endsWith(".bmp");
    }

    Bitmap decodeWall(File f) {
        try {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            int shortSide = Math.min(dm.widthPixels, dm.heightPixels);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), o);
            int ss = 1;
            while (Math.min(o.outWidth, o.outHeight) / (ss * 2) >= shortSide) ss *= 2;
            o.inJustDecodeBounds = false;
            o.inSampleSize = ss;
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(f.getPath(), o);
        } catch (Throwable e) {
            return null;
        }
    }

    void loadWall(final String name, final boolean save) {
        new Thread(() -> {
            final Bitmap b = decodeWall(new File(wallDir(), name));
            runOnUiThread(() -> {
                if (b == null) {
                    Toast.makeText(this, "Không đọc được ảnh", Toast.LENGTH_SHORT).show();
                    return;
                }
                wallBmp = b;
                if (save) sp.edit().putString("wall", name).apply();
                applyWall();
            });
        }).start();
    }

    void applyWall() {
        if (root == null) return;
        View old = root.findViewWithTag("wall");
        if (old != null) root.removeView(old);
        if (wallBmp == null) return; // dùng nền hệ thống (theme Wallpaper)
        ImageView iv = new ImageView(this);
        iv.setTag("wall");
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setImageBitmap(wallBmp);
        iv.setColorFilter(0x33000000); // phủ tối nhẹ cho chữ dễ đọc
        root.addView(iv, 0, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    void showWallDialog() {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] dl = new Dialog[1];
        ScrollView sv = new ScrollView(this);
        sv.addView(list, new FrameLayout.LayoutParams(MATCH, WRAP));
        String cur = sp.getString("wall", "");

        addWallRow(list, "Chọn ảnh từ máy… (tự sao chép vào thư mục app)", 0xFF4FC3F7, v -> {
            dl[0].dismiss();
            try {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(i, REQ_IMG);
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, "Máy không có ứng dụng chọn ảnh", Toast.LENGTH_LONG).show();
            }
        });
        File[] imgs = wallDir().listFiles(x -> x.isFile() && isImage(x.getName()));
        if (imgs != null) {
            java.util.Arrays.sort(imgs, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            for (final File f : imgs)
                addWallRow(list, (f.getName().equals(cur) ? "✓ " : "") + f.getName(), f.getName().equals(cur) ? 0xFF4FC3F7 : Color.WHITE, v -> {
                    dl[0].dismiss();
                    loadWall(f.getName(), true);
                });
        }
        addWallRow(list, "Dùng nền mặc định của hệ thống", 0xFFFFB74D, v -> {
            dl[0].dismiss();
            wallBmp = null;
            sp.edit().remove("wall").apply();
            applyWall();
        });
        TextView hint = new TextView(this);
        hint.setTextColor(0x99FFFFFF);
        hint.setTextSize(12);
        hint.setPadding(dp(8), dp(10), dp(8), dp(4));
        hint.setText("Hoặc tự chép ảnh (jpg/png/webp) vào thư mục:\n" + wallDir().getPath());
        list.addView(hint, new LinearLayout.LayoutParams(MATCH, WRAP));
        dl[0] = box("Hình nền", sv, 440, 480);
    }

    void addWallRow(LinearLayout list, String text, int color, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(color);
        t.setTextSize(15);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(8), 0, dp(8), 0);
        t.setBackground(Ico.pressBg(dp(8)));
        t.setOnClickListener(l);
        list.addView(t, new LinearLayout.LayoutParams(MATCH, dp(48)));
    }

    @Override protected void onActivityResult(int rc, int res, Intent data) {
        super.onActivityResult(rc, res, data);
        if (rc != REQ_IMG || res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        Toast.makeText(this, "Đang sao chép ảnh…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String type = getContentResolver().getType(uri);
            String ext = type != null && type.contains("png") ? ".png" : type != null && type.contains("webp") ? ".webp" : ".jpg";
            String name = "nen_" + System.currentTimeMillis() + ext;
            boolean ok = false;
            try (InputStream in = getContentResolver().openInputStream(uri);
                 OutputStream out = new FileOutputStream(new File(wallDir(), name))) {
                byte[] buf = new byte[32768];
                int n;
                while (in != null && (n = in.read(buf)) > 0) out.write(buf, 0, n);
                ok = in != null;
            } catch (Exception ignored) { }
            final boolean fine = ok;
            final String nm = name;
            runOnUiThread(() -> {
                if (fine) loadWall(nm, true);
                else Toast.makeText(this, "Không sao chép được ảnh", Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    // ------------------------------------------------------------ đài VOV
    void showStations() {
        final List<String[]> list = Radio.load(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(this);
        sv.addView(col, new FrameLayout.LayoutParams(MATCH, WRAP));
        final Dialog[] dl = new Dialog[1];
        for (int i = 0; i < list.size(); i++) {
            final int k = i;
            addWallRow(col, list.get(i)[0], Color.WHITE, v -> {
                dl[0].dismiss();
                Player.I.playStations(list, k);
            });
        }
        TextView hint = new TextView(this);
        hint.setTextColor(0x99FFFFFF);
        hint.setTextSize(12);
        hint.setPadding(dp(8), dp(10), dp(8), dp(4));
        File f = Radio.file(this);
        hint.setText(list.isEmpty() ? "Chưa có kênh nào. Thêm mỗi dòng \"Tên|link\" vào file:\n" + (f != null ? f.getPath() : Radio.FILE)
                : "Thêm/bớt kênh: sửa file (mỗi dòng \"Tên|link\")\n" + (f != null ? f.getPath() : Radio.FILE));
        col.addView(hint, new LinearLayout.LayoutParams(MATCH, WRAP));
        dl[0] = box("Đài VOV", sv, 440, 480);
    }

    // ------------------------------------------------------------ chỉnh cỡ dock + icon
    void showScaleDialog() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(8), dp(8), dp(8), 0);
        final TextView lbl = new TextView(this);
        lbl.setTextColor(Color.WHITE);
        lbl.setTextSize(16);
        lbl.setGravity(Gravity.CENTER);
        body.addView(lbl, new LinearLayout.LayoutParams(MATCH, WRAP));
        final SeekBar sb = new SeekBar(this);
        sb.setMax(140); // 60% .. 200%
        sb.setProgress(scale - 60);
        lbl.setText("Kích thước: " + scale + "%");
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(MATCH, WRAP);
        sl.topMargin = dp(16);
        sl.bottomMargin = dp(16);
        body.addView(sb, sl);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { lbl.setText("Kích thước: " + (p + 60) + "%"); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { applyScale(s.getProgress() + 60); }
        });
        addWallRow(body, "Về mặc định (100%)", 0xFFFFB74D, v -> {
            sb.setProgress(40);
            lbl.setText("Kích thước: 100%");
            applyScale(100);
        });
        TextView hint = new TextView(this);
        hint.setTextColor(0x99FFFFFF);
        hint.setTextSize(12);
        hint.setPadding(dp(8), dp(10), dp(8), 0);
        hint.setText("Áp dụng cho thanh dock và icon trong danh sách ứng dụng. Giữ lâu nút \"Ứng dụng\" để mở lại bảng này.");
        body.addView(hint, new LinearLayout.LayoutParams(MATCH, WRAP));
        box("Cỡ dock và icon", body, 380, 300);
    }

    void applyScale(int pct) {
        scale = Math.max(60, Math.min(200, pct));
        sp.edit().putInt("scale", scale).apply();
        build();
        tick();
        refresh();
    }
}
