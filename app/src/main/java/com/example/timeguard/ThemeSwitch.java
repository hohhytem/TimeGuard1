package com.example.timeguard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import java.util.function.IntConsumer;

/** One-line four-position theme switch with a sliding thumb. */
final class ThemeSwitch extends View {
    private static final String[] LABELS = {"T DARK", "T LIGHT", "P LIGHT", "P DARK"};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Theme theme;
    private final IntConsumer onPick;
    private final float d;
    private int selected;
    private float pos;

    ThemeSwitch(Context c, Theme theme, int selected, IntConsumer onPick) {
        super(c);
        this.theme = theme;
        this.onPick = onPick;
        this.selected = selected;
        this.pos = selected;
        d = getResources().getDisplayMetrics().density;
        paint.setTypeface(Typeface.MONOSPACE);
        paint.setTextAlign(Paint.Align.CENTER);
        setContentDescription("Тема " + Theme.ALL[selected].name);
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), (int) (72 * d));
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), step = (w - 8 * d) / 4;
        paint.setColor(theme.bg);
        c.drawRoundRect(0, 0, w, h, 24 * d, 24 * d, paint);
        float x = 4 * d + pos * step;
        paint.setColor(theme.text);
        c.drawRoundRect(x, 4 * d, x + step, h - 4 * d, 20 * d, 20 * d, paint);
        for (int i = 0; i < 4; i++) {
            Theme t = Theme.ALL[i];
            float center = 4 * d + step * (i + .5f);
            boolean under = Math.abs(pos - i) < .5f;
            // Swatch: the theme's background with its accent dot inside.
            paint.setColor(under ? theme.bg : theme.muted);
            c.drawCircle(center, 27 * d, 13 * d, paint);
            paint.setColor(t.bg);
            c.drawCircle(center, 27 * d, 11.5f * d, paint);
            paint.setColor(t.accent);
            c.drawCircle(center, 27 * d, 4 * d, paint);
            paint.setColor(under ? theme.bg : theme.muted);
            paint.setTextSize(10 * d);
            c.drawText(LABELS[i], center, 57 * d, paint);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP) {
            int index = Math.max(0, Math.min(3, (int) (e.getX() * 4 / getWidth())));
            if (index != selected) pick(index);
            performClick();
        }
        return true;
    }

    @Override public boolean performClick() {
        return super.performClick();
    }

    private void pick(int index) {
        selected = index;
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        ValueAnimator a = ValueAnimator.ofFloat(pos, index).setDuration(280);
        a.setInterpolator(new OvershootInterpolator(1.2f));
        a.addUpdateListener(x -> {
            pos = (float) x.getAnimatedValue();
            invalidate();
        });
        a.start();
        // Let the thumb arrive before the whole screen changes colour.
        postDelayed(() -> onPick.accept(selected), 280);
    }
}
