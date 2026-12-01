package com.lite.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;

/** Nút icon tự vẽ bằng Canvas: không cần file ảnh, không phụ thuộc font emoji. */
final class Ico extends View {
    static final int PREV = 0, NEXT = 1, PLAY = 2, PAUSE = 3, REPEAT = 4, LIST = 5, GRID = 6, BG = 7, VOLD = 8, VOLU = 9;
    int type, mode; // mode: chế độ lặp (0 tắt, 1 một bài, 2 cả thư mục)
    boolean on = true, ring;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path = new Path();
    final RectF r = new RectF();

    Ico(Context c, int t, boolean ring) {
        super(c);
        type = t;
        this.ring = ring;
        setClickable(true);
        setBackground(pressBg(-1));
    }

    void set(int t, boolean on) {
        if (t != type || on != this.on) {
            type = t;
            this.on = on;
            invalidate();
        }
    }

    void setRepeat(int m) {
        boolean o = m > 0;
        if (m != mode || o != on) { mode = m; on = o; invalidate(); }
    }

    static Drawable pressBg(float radius) {
        StateListDrawable s = new StateListDrawable();
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x33FFFFFF);
        if (radius < 0) g.setShape(GradientDrawable.OVAL); else g.setCornerRadius(radius);
        s.addState(new int[]{android.R.attr.state_pressed}, g);
        s.addState(new int[]{}, new ColorDrawable(0));
        return s;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), cx = w / 2, cy = h / 2;
        float s = Math.min(w, h) * (ring ? 0.2f : 0.22f);
        if (type == VOLD || type == VOLU) s *= 1.25f;
        p.setStyle(Paint.Style.FILL);
        if (ring) {
            p.setColor(0x33FFFFFF);
            c.drawCircle(cx, cy, Math.min(w, h) / 2f - 2, p);
        }
        p.setColor(on ? 0xFFFFFFFF : 0x80FFFFFF);
        if ((type == REPEAT || type == BG) && on) p.setColor(0xFF4FC3F7);
        switch (type) {
            case PLAY:
                path.reset();
                path.moveTo(cx - s * 0.7f, cy - s);
                path.lineTo(cx + s, cy);
                path.lineTo(cx - s * 0.7f, cy + s);
                path.close();
                c.drawPath(path, p);
                break;
            case PAUSE:
                c.drawRect(cx - s * 0.8f, cy - s, cx - s * 0.2f, cy + s, p);
                c.drawRect(cx + s * 0.2f, cy - s, cx + s * 0.8f, cy + s, p);
                break;
            case PREV:
                c.drawRect(cx - s, cy - s, cx - s * 0.6f, cy + s, p);
                path.reset();
                path.moveTo(cx + s, cy - s);
                path.lineTo(cx - s * 0.5f, cy);
                path.lineTo(cx + s, cy + s);
                path.close();
                c.drawPath(path, p);
                break;
            case NEXT:
                c.drawRect(cx + s * 0.6f, cy - s, cx + s, cy + s, p);
                path.reset();
                path.moveTo(cx - s, cy - s);
                path.lineTo(cx + s * 0.5f, cy);
                path.lineTo(cx - s, cy + s);
                path.close();
                c.drawPath(path, p);
                break;
            case LIST:
                for (int i = -1; i <= 1; i++) {
                    float y = cy + i * s * 0.9f;
                    c.drawRect(cx - s, y - s * 0.14f, cx + s, y + s * 0.14f, p);
                }
                break;
            case GRID:
                for (int i = -1; i <= 1; i++)
                    for (int j = -1; j <= 1; j++) {
                        float x = cx + i * s * 0.9f, y = cy + j * s * 0.9f;
                        c.drawRect(x - s * 0.28f, y - s * 0.28f, x + s * 0.28f, y + s * 0.28f, p);
                    }
                break;
            case REPEAT: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.28f);
                r.set(cx - s, cy - s, cx + s, cy + s);
                c.drawArc(r, -50, 280, false, p);
                p.setStyle(Paint.Style.FILL);
                double a = Math.toRadians(230);
                float ex = cx + (float) (s * Math.cos(a)), ey = cy + (float) (s * Math.sin(a));
                float tx = (float) -Math.sin(a), ty = (float) Math.cos(a), nx = -ty, ny = tx;
                path.reset();
                path.moveTo(ex + tx * s * 0.8f, ey + ty * s * 0.8f);
                path.lineTo(ex + nx * s * 0.6f, ey + ny * s * 0.6f);
                path.lineTo(ex - nx * s * 0.6f, ey - ny * s * 0.6f);
                path.close();
                c.drawPath(path, p);
                if (mode == 1) { // lặp 1 bài: có số 1 ở giữa
                    p.setTextAlign(Paint.Align.CENTER);
                    p.setTextSize(s * 1.1f);
                    c.drawText("1", cx, cy + s * 0.38f, p);
                }
                if (mode == 0) slash(c, cx, cy, s);
                break;
            }
            case BG: { // phát nền: khung cửa sổ + nút phát ở góc
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.24f);
                r.set(cx - s, cy - s * 0.9f, cx + s * 0.25f, cy + s * 0.35f);
                c.drawRoundRect(r, s * 0.2f, s * 0.2f, p);
                p.setStyle(Paint.Style.FILL);
                float tx = cx + s * 0.5f, ty = cy + s * 0.4f, k = s * 0.6f;
                path.reset();
                path.moveTo(tx - k * 0.6f, ty - k);
                path.lineTo(tx + k, ty);
                path.lineTo(tx - k * 0.6f, ty + k);
                path.close();
                c.drawPath(path, p);
                if (!on) slash(c, cx, cy, s);
                break;
            }
            case VOLD:
            case VOLU: { // loa + dấu − / +
                c.drawRect(cx - s * 1.1f, cy - s * 0.35f, cx - s * 0.55f, cy + s * 0.35f, p);
                path.reset();
                path.moveTo(cx - s * 0.55f, cy - s * 0.35f);
                path.lineTo(cx, cy - s * 0.85f);
                path.lineTo(cx, cy + s * 0.85f);
                path.lineTo(cx - s * 0.55f, cy + s * 0.35f);
                path.close();
                c.drawPath(path, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.22f);
                float sx = cx + s * 0.75f;
                c.drawLine(sx - s * 0.35f, cy, sx + s * 0.35f, cy, p);
                if (type == VOLU) c.drawLine(sx, cy - s * 0.35f, sx, cy + s * 0.35f, p);
                break;
            }
        }
    }

    private void slash(Canvas c, float cx, float cy, float s) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s * 0.22f);
        c.drawLine(cx - s * 1.1f, cy - s * 1.1f, cx + s * 1.1f, cy + s * 1.1f, p);
        p.setStyle(Paint.Style.FILL);
    }
}
