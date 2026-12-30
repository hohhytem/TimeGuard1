package com.example.timeguard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.OvershootInterpolator;

/** Round floating badge with a dot-matrix icon of the current sound state. */
final class SoundBubble extends View {
    static final int ON = 0, VIBRATE = 1, SILENT = 2, MEDIA_OFF = 3;

    private static final String[][] ICONS = {
        {"....#...#..", "...##....#.", "#####..#..#", "#####...#.#", "#####...#.#",
         "#####...#.#", "#####..#..#", "...##....#.", "....#...#.."},
        {"...#####...", "...#...#...", ".#.#...#.#.", "#..#...#..#", ".#.#...#.#.",
         "#..#...#..#", ".#.#...#.#.", "...#...#...", "...#####..."},
        {"....#......", "...##......", "#####.#...#", "#####..#.#.", "#####...#..",
         "#####..#.#.", "#####.#...#", "...##......", "....#......"},
    };
    private static final String[] LABELS = {"ЗВУК", "ВИБРО", "ТИХО", "МЕДИА 0"};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private int state = -1;
    private int theme = -1;
    private float wave = 1;

    SoundBubble(Context c) {
        super(c);
        d = getResources().getDisplayMetrics().density;
        paint.setTypeface(Typeface.MONOSPACE);
        paint.setTextAlign(Paint.Align.CENTER);
    }

    void set(int newState, int newTheme) {
        if (newState == state && newTheme == theme) return;
        boolean changed = newState != state;
        state = newState;
        theme = newTheme;
        setContentDescription(LABELS[state]);
        invalidate();
        if (!changed) return;
        // The dots light up again and the badge bounces, so a change is hard to miss.
        ValueAnimator a = ValueAnimator.ofFloat(0, 1).setDuration(600);
        a.addUpdateListener(x -> {
            wave = (float) x.getAnimatedValue();
            invalidate();
        });
        a.start();
        setScaleX(.6f);
        setScaleY(.6f);
        animate().scaleX(1).scaleY(1).setDuration(500)
                .setInterpolator(new OvershootInterpolator(3)).start();
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension((int) (68 * d), (int) (68 * d));
    }

    @Override protected void onDraw(Canvas c) {
        if (state < 0) return;
        Theme t = Theme.ALL[theme];
        float center = getWidth() / 2f;
        boolean off = state != ON;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(off ? t.accent : t.card);
        c.drawCircle(center, center, center - d, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d);
        paint.setColor(off ? t.accent : t.line);
        c.drawCircle(center, center, center - d, paint);
        paint.setStyle(Paint.Style.FILL);

        String[] icon = ICONS[state == MEDIA_OFF ? SILENT : state];
        float cell = 3.1f * d;
        float left = center - 5.5f * cell;
        float top = 11 * d;
        paint.setColor(off ? 0xFFFFFFFF : t.text);
        for (int row = 0; row < icon.length; row++) {
            for (int col = 0; col < icon[row].length(); col++) {
                if (icon[row].charAt(col) != '#') continue;
                float k = Math.max(0, Math.min(1, (wave - (row + col) / 28f) * 4));
                c.drawCircle(left + (col + .5f) * cell, top + (row + .5f) * cell,
                        cell * .43f * k, paint);
            }
        }
        paint.setTextSize(9 * d);
        c.drawText(LABELS[state], center, 54 * d, paint);
    }
}
