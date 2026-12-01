package com.lite.launcher;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Đọc danh sách nhạc từ MediaStore. Từ Android 10/11, File.listFiles() thường trả về rỗng
 * (scoped storage) dù đã cấp quyền; MediaStore thì luôn đọc được khi có quyền đọc nhạc.
 */
final class Media {
    static final class Track {
        final File file;
        final long id; // id MediaStore, -1 nếu chỉ có đường dẫn file
        Track(File f, long id) { file = f; this.id = id; }
        Uri uri() { return id >= 0 ? ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id) : null; }
    }

    private Media() { }

    static boolean isAudio(String n) {
        n = n.toLowerCase(Locale.US);
        return n.endsWith(".mp3") || n.endsWith(".m4a") || n.endsWith(".aac") || n.endsWith(".ogg")
                || n.endsWith(".wav") || n.endsWith(".flac") || n.endsWith(".opus") || n.endsWith(".wma")
                || n.endsWith(".amr") || n.endsWith(".mka");
    }

    private static boolean skipPath(String p) { return p.contains("/Android/") || p.contains("/."); }

    /** Tất cả file nhạc mà MediaStore biết, nằm trong thư mục dir (kể cả thư mục con). */
    static List<Track> query(Context c, File dir) {
        List<Track> out = new ArrayList<>();
        String prefix = dir.getPath();
        if (!prefix.endsWith("/")) prefix += "/";
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATA}, null, null, null);
            if (cur != null) while (cur.moveToNext()) {
                String p = cur.getString(1);
                if (p == null || !p.startsWith(prefix) || skipPath(p.substring(prefix.length() - 1))) continue;
                if (!isAudio(p)) continue;
                out.add(new Track(new File(p), cur.getLong(0)));
            }
        } catch (Exception ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return out;
    }

    /** Thư mục -> các file nhạc nằm trực tiếp trong đó (theo MediaStore). */
    static Map<String, List<Track>> byDir(Context c) {
        Map<String, List<Track>> m = new HashMap<>();
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATA}, null, null, null);
            if (cur != null) while (cur.moveToNext()) {
                String p = cur.getString(1);
                if (p == null || skipPath(p) || !isAudio(p)) continue;
                File f = new File(p);
                String d = f.getParent();
                if (d == null) continue;
                List<Track> l = m.get(d);
                if (l == null) { l = new ArrayList<>(); m.put(d, l); }
                l.add(new Track(f, cur.getLong(0)));
            }
        } catch (Exception ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return m;
    }

    /** Bản đồ thư mục cha -> các thư mục con có chứa nhạc, dựng từ danh sách thư mục có nhạc. */
    static Map<String, Set<String>> dirTree(Iterable<String> dirs) {
        Map<String, Set<String>> m = new HashMap<>();
        for (String d : dirs) {
            while (d != null) {
                String par = new File(d).getParent();
                if (par == null) break;
                Set<String> s = m.get(par);
                if (s == null) { s = new HashSet<>(); m.put(par, s); }
                if (!s.add(d)) break; // đã có -> các cấp trên cũng đã có
                d = par;
            }
        }
        return m;
    }
}
