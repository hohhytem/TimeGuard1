package com.example.timeguard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

/** Seven columns of dots, one per day. Columns over the limit use the accent colour. */
final class WeekView extends View {
    private static final String[] NAMES = {"вс", "пн", "вт", "ср", "чт", "пт", "сб"};
    private static final int ROWS = 10;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Theme theme;
    private final float d;
    private Today.Day[] week;
    private float grow = 1;

    WeekView(Context c, Theme theme) {
        super(c);
        this.theme = theme;
        d = getResources().getDisplayMetrics().density;
        week = Today.week(c);
        paint.setTypeface(Typeface.MONOSPACE);
        paint.setTextAlign(Paint.Align.CENTER);
    }

    void set(Today.Day[] days) {
        week = days;
        invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ValueAnimator a = ValueAnimator.ofFloat(0, 1).setDuration(1200);
        a.addUpdateListener(x -> {
            grow = (float) x.getAnimatedValue();
            invalidate();
        });
        a.start();
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), (int) (190 * d));
    }

    @Override protected void onDraw(Canvas c) {
        long max = 1;
        for (Today.Day day : week) max = Math.max(max, day.ms);
        float column = getWidth() / 7f;
        for (int i = 0; i < 7; i++) {
            Today.Day day = week[i];
            float x = column * i + column / 2;
            int lit = day.ms == 0 ? 0 : (int) Math.max(1, Math.round(day.ms * (double) ROWS / max));
            boolean over = day.known && day.ms > day.limit * 60_000L;
            for (int row = 0; row < ROWS; row++) {
                boolean on = row < lit * grow;
                paint.setColor(on ? over ? theme.accent : theme.text : theme.line);
                c.drawCircle(x, (150 - row * 14) * d, (on ? 5 : 3) * d, paint);
            }
            paint.setTextSize(11 * d);
            paint.setColor(i == 6 ? theme.text : theme.muted);
            c.drawText(NAMES[day.weekday - 1], x, 170 * d, paint);
            c.drawText(day.known ? Today.clock(day.ms) : "-", x, 185 * d, paint);
        }
    }
}
