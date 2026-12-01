package com.lite.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import java.util.Random;

/** Hiệu ứng sóng nhạc: các thanh nhảy khi đang phát, lặng dần rồi biến mất khi tắt nhạc. */
final class Wave extends View {
    static final int N = 32;
    final float[] cur = new float[N], tgt = new float[N];
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF r = new RectF();
    final Random rnd = new Random();
    boolean active;
    long nextT;

    Wave(Context c) {
        super(c);
        p.setColor(0xFF4FC3F7);
    }

    void setActive(boolean a) {
        if (a == active) { if (a) postInvalidateOnAnimation(); return; }
        active = a;
        postInvalidateOnAnimation();
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), cy = h / 2f;
        long now = SystemClock.uptimeMillis();
        if (active && now >= nextT) {
            nextT = now + 90 + rnd.nextInt(60);
            for (int i = 0; i < N; i++) {
                float env = 0.45f + 0.55f * (float) Math.sin(Math.PI * (i + 0.5f) / N); // giữa cao, hai bên thấp
                tgt[i] = 0.12f + 0.88f * rnd.nextFloat() * env;
            }
        }
        float slot = w / N, bw = slot * 0.58f;
        boolean any = false;
        for (int i = 0; i < N; i++) {
            float t = active ? tgt[i] : 0f;
            cur[i] += (t - cur[i]) * (t > cur[i] ? 0.35f : 0.16f);
            if (cur[i] < 0.01f) { if (!active) cur[i] = 0f; continue; }
            any = true;
            float bh = Math.max(bw, cur[i] * h);
            float x = i * slot + (slot - bw) / 2f;
            r.set(x, cy - bh / 2f, x + bw, cy + bh / 2f);
            p.setAlpha(150 + (int) (105 * cur[i]));
            c.drawRoundRect(r, bw / 2f, bw / 2f, p);
        }
        if (active || any) postInvalidateOnAnimation(); // tắt nhạc: hết sóng thì ngừng vẽ hẳn
    }
}
