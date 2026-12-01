package com.lite.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class Apps {
    static final class App {
        String key, label;
        Drawable icon;
        ComponentName cn;
    }

    static List<App> load(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> l = pm.queryIntentActivities(i, 0);
        List<App> out = new ArrayList<>();
        for (ResolveInfo r : l) {
            ActivityInfo a = r.activityInfo;
            if (a.packageName.equals(c.getPackageName())) continue;
            App x = new App();
            x.cn = new ComponentName(a.packageName, a.name);
            x.key = x.cn.flattenToString();
            x.label = String.valueOf(r.loadLabel(pm));
            x.icon = r.loadIcon(pm);
            out.add(x);
        }
        Collections.sort(out, (p, q) -> p.label.compareToIgnoreCase(q.label));
        return out;
    }

    static void launch(Context c, ComponentName cn) {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(cn)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            c.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(c, "Không mở được ứng dụng", Toast.LENGTH_SHORT).show();
        }
    }
}
