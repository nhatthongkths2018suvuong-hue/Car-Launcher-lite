package com.lite.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.widget.Toast;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Bộ phát nhạc: 1 MediaPlayer duy nhất, danh sách = các file nhạc trong thư mục đã chọn. */
final class Player {
    static final Player I = new Player();
    interface Listener { void onChanged(); }

    Listener listener;
    boolean playing, repeat, bg = true, prepared;
    private Context app;
    private SharedPreferences sp;
    private MediaPlayer mp;
    private AudioManager am;
    private List<File> q = new ArrayList<>();
    private int idx = -1, errs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AudioManager.OnAudioFocusChangeListener focus = c -> {
        if (c == AudioManager.AUDIOFOCUS_LOSS || c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause();
    };

    void init(Context c, SharedPreferences prefs) {
        if (app != null) return;
        app = c.getApplicationContext();
        sp = prefs;
        am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        repeat = sp.getBoolean("repeat", false);
        bg = sp.getBoolean("bg", true);
    }

    boolean hasQueue() { return !q.isEmpty(); }

    String title() {
        if (idx < 0 || idx >= q.size()) return "Chưa chọn nhạc";
        String n = q.get(idx).getName();
        int d = n.lastIndexOf('.');
        return d > 0 ? n.substring(0, d) : n;
    }

    private void fire() { if (listener != null) listener.onChanged(); }

    // ---------- nạp thư mục
    void loadFolder(final File dir) {
        Toast.makeText(app, "Đang quét thư mục…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            final List<File> l = new ArrayList<>();
            scan(dir, l, 0);
            Collections.sort(l, (a, b) -> a.getPath().compareToIgnoreCase(b.getPath()));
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

    private static void scan(File d, List<File> out, int depth) {
        if (depth > 8) return;
        File[] fs = d.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            String n = f.getName();
            if (n.startsWith(".")) continue;
            if (f.isDirectory()) { if (!n.equals("Android")) scan(f, out, depth + 1); }
            else if (isAudio(n)) out.add(f);
        }
    }

    private static boolean isAudio(String n) {
        n = n.toLowerCase(Locale.US);
        return n.endsWith(".mp3") || n.endsWith(".m4a") || n.endsWith(".aac") || n.endsWith(".ogg")
                || n.endsWith(".wav") || n.endsWith(".flac") || n.endsWith(".opus");
    }

    // ---------- điều khiển
    void play(int i) {
        if (q.isEmpty()) return;
        idx = ((i % q.size()) + q.size()) % q.size();
        try {
            if (mp == null) {
                mp = new MediaPlayer();
                mp.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK);
                mp.setOnPreparedListener(m -> {
                    prepared = true; errs = 0;
                    m.start(); playing = true;
                    am.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
                    Keeper.start(app);
                    Keeper.update(app);
                    fire();
                });
                mp.setOnCompletionListener(m -> {
                    if (repeat) { m.seekTo(0); m.start(); } else play(idx + 1);
                });
                mp.setOnErrorListener((m, w, e) -> { onFail(); return true; });
            }
            prepared = false;
            mp.reset();
            mp.setDataSource(q.get(idx).getPath());
            mp.prepareAsync();
            fire();
        } catch (Exception e) {
            onFail();
        }
    }

    private void onFail() {
        prepared = false;
        if (++errs < q.size()) play(idx + 1);
        else { playing = false; errs = 0; Keeper.stop(app); fire(); }
    }

    void toggle() {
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

    void next() { if (!q.isEmpty()) play(idx + 1); }

    void prev() {
        if (q.isEmpty()) return;
        if (prepared && mp.getCurrentPosition() > 3000) mp.seekTo(0); else play(idx - 1);
    }

    void toggleRepeat() { repeat = !repeat; sp.edit().putBoolean("repeat", repeat).apply(); fire(); }
    void toggleBg() { bg = !bg; sp.edit().putBoolean("bg", bg).apply(); fire(); }
}
