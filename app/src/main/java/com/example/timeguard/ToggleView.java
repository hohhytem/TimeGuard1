package com.example.timeguard;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.OvershootInterpolator;

final class ToggleView extends View {
    interface Listener { boolean onToggle(boolean on); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Theme theme;
    private final float d;
    private boolean on;
    private float pos;

    ToggleView(Context c, Theme theme, boolean on, Listener listener) {
        super(c);
        this.theme = theme;
        this.on = on;
        this.pos = on ? 1 : 0;
        d = getResources().getDisplayMetrics().density;
        setContentDescription("Слежение");
        setOnClickListener(v -> {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            boolean wanted = !this.on;
            if (!listener.onToggle(wanted)) return;
            this.on = wanted;
            ValueAnimator a = ValueAnimator.ofFloat(pos, wanted ? 1 : 0).setDuration(350);
            a.setInterpolator(new OvershootInterpolator());
            a.addUpdateListener(x -> {
                pos = (float) x.getAnimatedValue();
                invalidate();
            });
            a.start();
        });
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension((int) (72 * d), (int) (40 * d));
    }

    @Override protected void onDraw(Canvas c) {
        float h = getHeight(), w = getWidth();
        float k = Math.max(0, Math.min(1, pos));
        paint.setColor((int) new ArgbEvaluator().evaluate(k, theme.line, theme.accent));
        c.drawRoundRect(0, 0, w, h, h / 2, h / 2, paint);
        paint.setColor(0xFFFFFFFF);
        c.drawCircle(h / 2 + (w - h) * pos, h / 2, h / 2 - 4 * d, paint);
    }
}
