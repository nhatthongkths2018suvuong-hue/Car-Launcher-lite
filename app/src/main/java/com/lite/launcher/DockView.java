package com.lite.launcher;

import android.animation.LayoutTransition;
import android.content.ClipData;
import android.content.Context;
import android.os.Build;
import android.view.DragEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;

/** Hàng dock 1 dòng, lướt ngang mượt; giữ lâu 1 ô để kéo thả đổi thứ tự (tự cuộn khi kéo sát mép). */
final class DockView extends HorizontalScrollView {
    interface Saver { void save(List<String> keys); }

    final LinearLayout row;
    final int cell;
    Saver saver;
    View dragging;
    float lastX;
    int dir;
    boolean scrolling;

    final Runnable scroller = new Runnable() {
        @Override public void run() {
            if (dragging == null || dir == 0) { scrolling = false; return; }
            scrollBy(dir * Math.max(4, cell / 8), 0);
            update();
            postDelayed(this, 16);
        }
    };

    DockView(Context c, int cellPx) {
        super(c);
        cell = cellPx;
        setHorizontalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
        row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        addView(row, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setOnDragListener((v, e) -> {
            switch (e.getAction()) {
                case DragEvent.ACTION_DRAG_STARTED: return e.getLocalState() == dragging;
                case DragEvent.ACTION_DRAG_LOCATION: lastX = e.getX(); update(); return true;
                case DragEvent.ACTION_DRAG_ENDED: endDrag(); return true;
                default: return true;
            }
        });
    }

    void beginDrag(View v) {
        dragging = v;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        LayoutTransition lt = new LayoutTransition();
        lt.disableTransitionType(LayoutTransition.APPEARING);
        lt.disableTransitionType(LayoutTransition.DISAPPEARING);
        lt.setDuration(160);
        row.setLayoutTransition(lt);
        ClipData clip = ClipData.newPlainText("app", "x");
        View.DragShadowBuilder sb = new View.DragShadowBuilder(v);
        if (Build.VERSION.SDK_INT >= 24) v.startDragAndDrop(clip, sb, v, 0);
        else v.startDrag(clip, sb, v, 0);
        v.setVisibility(INVISIBLE);
    }

    void update() {
        if (dragging == null) return;
        float zone = cell * 0.6f;
        dir = lastX < zone ? -1 : (lastX > getWidth() - zone ? 1 : 0);
        if (dir != 0 && !scrolling) { scrolling = true; post(scroller); }
        int idx = (int) ((lastX + getScrollX()) / cell);
        idx = Math.max(1, Math.min(row.getChildCount() - 1, idx)); // ô 0 = nút App drawer, cố định
        int cur = row.indexOfChild(dragging);
        if (idx != cur) { row.removeView(dragging); row.addView(dragging, idx); }
    }

    void endDrag() {
        if (dragging == null) return;
        dragging.setVisibility(VISIBLE);
        dragging = null;
        dir = 0;
        row.setLayoutTransition(null);
        if (saver != null) {
            List<String> keys = new ArrayList<>();
            for (int i = 0; i < row.getChildCount(); i++) {
                Object t = row.getChildAt(i).getTag();
                if (t instanceof String) keys.add((String) t);
            }
            saver.save(keys);
        }
    }
}
