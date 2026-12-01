package com.lite.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/** Service foreground tối giản để nhạc không bị hệ thống ngắt khi launcher ở nền. */
public class Keeper extends Service {
    static final int ID = 7;
    static final String CH = "music";
    static volatile boolean running;

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onCreate() { running = true; }

    @Override public int onStartCommand(Intent i, int f, int s) {
        Notification n = build(this);
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(ID, n);
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() { running = false; stopForeground(true); }

    static Notification build(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel(CH, "Phát nhạc", NotificationManager.IMPORTANCE_LOW));
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
        PendingIntent pi = PendingIntent.getActivity(c, 0, new Intent(c, LauncherActivity.class),
                Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return b.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("Đang phát nhạc")
                .setContentText(Player.I.title())
                .setOngoing(true)
                .setContentIntent(pi)
                .build();
    }

    static void start(Context c) {
        if (running) return;
        try {
            Intent i = new Intent(c, Keeper.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception ignored) { }
    }

    static void stop(Context c) { c.stopService(new Intent(c, Keeper.class)); }

    static void update(Context c) {
        if (!running) return;
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(ID, build(c));
    }
}
