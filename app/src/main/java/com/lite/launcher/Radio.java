package com.lite.launcher;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Danh sách đài đọc từ file vov.txt, mỗi dòng "Tên|link" (hoặc ngăn cách bằng , ; tab, hoặc chỉ "link").
 * Lần đầu chạy, file mẫu trong app được chép ra Android/data/com.lite.launcher/files/vov.txt để bạn tự sửa
 * (không cần cấp quyền).
 */
final class Radio {
    static final String FILE = "vov.txt";

    private Radio() { }

    static File file(Context c) {
        File d = c.getExternalFilesDir(null);
        return d == null ? null : new File(d, FILE);
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[4096];
        int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        in.close();
        return o.toString("UTF-8");
    }

    /** Trả về danh sách {tên, link}. */
    static List<String[]> load(Context c) {
        String text = null;
        File f = file(c);
        try {
            if (f != null) {
                if (!f.exists()) { // chép file mẫu ra để người dùng sửa
                    f.getParentFile().mkdirs();
                    InputStream in = c.getAssets().open(FILE);
                    FileOutputStream out = new FileOutputStream(f);
                    byte[] b = new byte[4096];
                    int n;
                    while ((n = in.read(b)) > 0) out.write(b, 0, n);
                    out.close();
                    in.close();
                }
                if (f.isFile()) text = read(new java.io.FileInputStream(f));
            }
        } catch (Exception ignored) { }
        if (text == null) {
            try { text = read(c.getAssets().open(FILE)); } catch (Exception ignored) { }
        }
        return text == null ? new ArrayList<String[]>() : parse(text);
    }

    static List<String[]> parse(String text) {
        List<String[]> out = new ArrayList<>();
        for (String raw : text.split("\r?\n")) {
            String line = raw.replace("﻿", "").trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String low = line.toLowerCase();
            int i1 = low.indexOf("http://"), i2 = low.indexOf("https://");
            int idx = i1 < 0 ? i2 : (i2 < 0 ? i1 : Math.min(i1, i2));
            if (idx < 0) continue;
            String url = line.substring(idx).trim();
            String name = line.substring(0, idx).trim();
            while (!name.isEmpty() && "|,;= \t".indexOf(name.charAt(name.length() - 1)) >= 0)
                name = name.substring(0, name.length() - 1);
            name = name.trim();
            if (name.isEmpty()) name = "Kênh " + (out.size() + 1);
            out.add(new String[]{name, url});
        }
        return out;
    }
}
