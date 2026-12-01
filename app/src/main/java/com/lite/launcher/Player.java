package com.lite.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.widget.Toast;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;

/** Bộ phát nhạc: 1 MediaPlayer duy nhất, danh sách = các file nhạc trong thư mục đã chọn. */
final class Player {
    static final Player I = new Player();
    interface Listener { void onChanged(); }

    Listener listener;
    static final int REP_OFF = 0, REP_ONE = 1, REP_ALL = 2; // không lặp / lặp 1 bài / lặp cả thư mục
    boolean playing, bg = true, prepared;
    int repeat = REP_OFF;
    private Context app;
    private SharedPreferences sp;
    private MediaPlayer mp;
    private AudioManager am;
    private List<Media.Track> q = new ArrayList<>();
    private int idx = -1, errs;
    // chế độ nghe đài (phát trực tuyến): danh sách kênh [tên, link]
    private boolean stream;
    private List<String[]> st = new ArrayList<>();
    private int sidx, retry;
    private final Runnable retryRun = this::startStation;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AudioManager.OnAudioFocusChangeListener focus = c -> {
        if (c == AudioManager.AUDIOFOCUS_LOSS || c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause();
    };

    void init(Context c, SharedPreferences prefs) {
        if (app != null) return;
        app = c.getApplicationContext();
        sp = prefs;
        am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        repeat = sp.getInt("repmode", sp.getBoolean("repeat", false) ? REP_ONE : REP_OFF);
        bg = sp.getBoolean("bg", true);
    }

    String currentPath() { return stream ? null : idx >= 0 && idx < q.size() ? q.get(idx).file.getPath() : null; }

    boolean hasQueue() { return !q.isEmpty() || (stream && !st.isEmpty()); }

    String title() {
        if (stream && sidx >= 0 && sidx < st.size()) return st.get(sidx)[0];
        if (idx < 0 || idx >= q.size()) return "Chưa chọn nhạc";
        String n = q.get(idx).file.getName();
        int d = n.lastIndexOf('.');
        return d > 0 ? n.substring(0, d) : n;
    }

    private void fire() { if (listener != null) listener.onChanged(); }

    // ---------- nạp thư mục
    void loadFolder(final File dir) {
        Toast.makeText(app, "Đang quét thư mục…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            final List<Media.Track> l = new ArrayList<>(Media.query(app, dir)); // MediaStore: đọc được trên Android 10+
            Set<String> seen = new HashSet<>();
            for (Media.Track t : l) seen.add(t.file.getPath());
            List<File> files = new ArrayList<>();
            scan(dir, files, 0); // quét file trực tiếp: bổ sung file mà MediaStore chưa cập nhật
            for (File f : files) if (seen.add(f.getPath())) l.add(new Media.Track(f, -1));
            Collections.sort(l, (a, b) -> a.file.getPath().compareToIgnoreCase(b.file.getPath()));
            main.post(() -> {
                if (l.isEmpty()) {
                    Toast.makeText(app, "Thư mục không có file nhạc", Toast.LENGTH_LONG).show();
                    return;
                }
                q = l;
                sp.edit().putString("folder", dir.getPath()).apply();
                play(0);
            });
        }).start();
    }

    /** Phát danh sách (các bài trong cùng 1 thư mục) bắt đầu từ bài index. */
    void playList(List<Media.Track> list, int index) {
        if (list.isEmpty()) return;
        q = new ArrayList<>(list);
        errs = 0;
        File par = q.get(Math.max(0, Math.min(index, q.size() - 1))).file.getParentFile();
        if (par != null) sp.edit().putString("folder", par.getPath()).apply();
        play(Math.max(0, index));
    }

    private static void scan(File d, List<File> out, int depth) {
        if (depth > 8) return;
        File[] fs = d.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            String n = f.getName();
            if (n.startsWith(".")) continue;
            if (f.isDirectory()) { if (!n.equals("Android")) scan(f, out, depth + 1); }
            else if (Media.isAudio(n)) out.add(f);
        }
    }

    // ---------- điều khiển
    void play(int i) {
        if (q.isEmpty()) return;
        stream = false;
        main.removeCallbacks(retryRun);
        idx = ((i % q.size()) + q.size()) % q.size();
        try {
            ensureMp();
            prepared = false;
            mp.reset();
            Media.Track t = q.get(idx);
            if (t.id >= 0) mp.setDataSource(app, t.uri()); else mp.setDataSource(t.file.getPath());
            mp.prepareAsync();
            fire();
        } catch (Exception e) {
            onFail();
        }
    }

    private void ensureMp() {
        if (mp != null) return;
        mp = new MediaPlayer();
        mp.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK);
        mp.setOnPreparedListener(m -> {
            prepared = true; errs = 0; retry = 0;
            m.start(); playing = true;
            am.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
            Keeper.start(app);
            Keeper.update(app);
            fire();
        });
        mp.setOnCompletionListener(m -> {
            if (stream) { streamFail(); return; }
            if (repeat == REP_ONE) { m.seekTo(0); m.start(); }
            else if (repeat == REP_ALL || idx + 1 < q.size()) play(idx + 1);
            else { // không lặp: hết bài cuối thì dừng
                playing = false;
                am.abandonAudioFocus(focus);
                Keeper.stop(app);
                fire();
            }
        });
        mp.setOnErrorListener((m, w, e) -> { if (stream) streamFail(); else onFail(); return true; });
    }

    // ---------- nghe đài VOV (phát trực tuyến qua link m3u8/mp3/aac)
    void playStations(List<String[]> list, int i) {
        if (list.isEmpty()) return;
        st = new ArrayList<>(list);
        stream = true;
        sidx = ((i % st.size()) + st.size()) % st.size();
        retry = 0;
        startStation();
    }

    private void startStation() {
        if (!stream || st.isEmpty()) return;
        main.removeCallbacks(retryRun);
        try {
            ensureMp();
            prepared = false;
            mp.reset();
            Map<String, String> h = new HashMap<>();
            h.put("Referer", "https://vovmedia.vn/");
            mp.setDataSource(app, Uri.parse(st.get(sidx)[1]), h);
            mp.prepareAsync();
            fire();
        } catch (Exception e) {
            streamFail();
        }
    }

    private void streamFail() {
        prepared = false;
        playing = false;
        if (++retry <= 5) {
            main.removeCallbacks(retryRun);
            main.postDelayed(retryRun, 3000); // mất kết nối: tự nối lại
        } else {
            retry = 0;
            Keeper.stop(app);
            Toast.makeText(app, "Không kết nối được kênh này", Toast.LENGTH_LONG).show();
        }
        fire();
    }

    private void onFail() {
        prepared = false;
        if (++errs < q.size()) play(idx + 1);
        else { playing = false; errs = 0; Keeper.stop(app); fire(); }
    }

    void toggle() {
        if (stream) { // đài trực tiếp: bấm phát lại thì nối lại từ đầu cho đúng thời điểm
            if (playing) pause(); else { retry = 0; startStation(); }
            return;
        }
        if (mp == null || !prepared) { if (!q.isEmpty()) play(Math.max(idx, 0)); return; }
        if (playing) pause(); else resume();
    }

    void pause() {
        if (mp != null && playing && prepared) {
            mp.pause(); playing = false;
            am.abandonAudioFocus(focus);
            Keeper.stop(app);
            fire();
        }
    }

    private void resume() {
        mp.start(); playing = true;
        am.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        Keeper.start(app);
        fire();
    }

    void next() {
        if (stream) { playStations(st, sidx + 1); return; }
        if (!q.isEmpty()) play(idx + 1);
    }

    void prev() {
        if (stream) { playStations(st, sidx - 1); return; }
        if (q.isEmpty()) return;
        if (prepared && mp.getCurrentPosition() > 3000) mp.seekTo(0); else play(idx - 1);
    }

    /** Quay vòng: không lặp → lặp 1 bài → lặp cả thư mục → không lặp. */
    void toggleRepeat() {
        repeat = (repeat + 1) % 3;
        sp.edit().putInt("repmode", repeat).apply();
        String[] msg = {"Không lặp", "Lặp 1 bài", "Lặp cả thư mục"};
        Toast.makeText(app, msg[repeat], Toast.LENGTH_SHORT).show();
        fire();
    }
    void toggleBg() {
        bg = !bg;
        sp.edit().putBoolean("bg", bg).apply();
        Toast.makeText(app, bg ? "Phát nền: BẬT" : "Phát nền: TẮT", Toast.LENGTH_SHORT).show();
        fire();
    }
}
