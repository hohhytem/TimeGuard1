package com.example.timeguard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

final class DotText extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float cell;
    private String text;
    private float reveal = 1;
    private ValueAnimator animator;

    DotText(Context c, String text, float cellDp, int color) {
        super(c);
        this.text = text;
        this.cell = cellDp * getResources().getDisplayMetrics().density;
        paint.setColor(color);
        setContentDescription(text);
    }

    void setText(String s) {
        if (s.equals(text)) return;
        text = s;
        setContentDescription(s);
        requestLayout();
        animateIn(250);
    }

    /** Updates without the dot wave, for values that change every second. */
    void setTextNow(String s, int color) {
        boolean resize = s.length() != text.length();
        text = s;
        paint.setColor(color);
        setContentDescription(s);
        if (resize) requestLayout();
        invalidate();
    }

    void animateIn(long ms) {
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(0, 1).setDuration(ms);
        animator.addUpdateListener(a -> {
            reveal = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension((int) Math.ceil(Dots.width(text, cell)), (int) Math.ceil(7 * cell));
    }

    @Override protected void onDraw(Canvas c) {
        Dots.draw(c, paint, text, 0, 0, cell, reveal);
    }
}
