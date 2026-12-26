package com.example.timeguard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Ring of 60 dots that fills up to the limit, with the session time inside. */
final class DialView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Theme theme;
    private final ValueAnimator spin = ValueAnimator.ofFloat(0, 1);
    private float phase, intro, progress, shown;
    private long seconds;

    DialView(Context c, Theme theme) {
        super(c);
        this.theme = theme;
        spin.setDuration(4000);
        spin.setRepeatCount(ValueAnimator.INFINITE);
        spin.setInterpolator(new LinearInterpolator());
        spin.addUpdateListener(a -> {
            phase = (float) a.getAnimatedValue();
            intro = Math.min(1, intro + .02f);
            shown += (progress - shown) * .08f;
            invalidate();
        });
    }

    void set(long seconds, int limitMinutes) {
        this.seconds = seconds;
        progress = Math.min(1, seconds / (limitMinutes * 60f));
        setContentDescription(seconds / 60 + " мин " + seconds % 60 + " сек");
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        spin.start();
    }

    @Override protected void onDetachedFromWindow() {
        spin.cancel();
        super.onDetachedFromWindow();
    }

    @Override protected void onMeasure(int w, int h) {
        int size = MeasureSpec.getSize(w);
        setMeasuredDimension(size, size);
    }

    @Override protected void onDraw(Canvas c) {
        float size = getWidth(), center = size / 2;
        float radius = size * .44f;
        boolean over = progress >= 1;
        float pulse = over ? (float) (.5 + .5 * Math.sin(phase * Math.PI * 8)) : 0;
        for (int i = 0; i < 60; i++) {
            float at = i / 60f;
            if (at > intro) break;
            double angle = at * Math.PI * 2 - Math.PI / 2;
            // A comet running around the ring keeps it alive while idle.
            float tail = (phase - at + 1) % 1;
            float glow = Math.max(0, 1 - tail * 8);
            boolean filled = at < shown;
            paint.setColor(filled ? theme.accent : glow > 0 ? theme.text : theme.line);
            float r = size * (.011f + .006f * glow + (filled ? .004f + .006f * pulse : 0));
            c.drawCircle(center + (float) Math.cos(angle) * radius,
                    center + (float) Math.sin(angle) * radius, r, paint);
        }
        String time = String.format("%02d:%02d", seconds / 60, seconds % 60);
        float cell = size * .6f / (time.length() * 6 - 1);
        paint.setColor(over ? theme.accent : theme.text);
        Dots.draw(c, paint, time, center - Dots.width(time, cell) / 2,
                center - 3.5f * cell, cell, intro);
    }
}
