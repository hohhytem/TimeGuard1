package com.example.timeguard;

import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Windows drawn over other apps: the live counter and the hard-mode block screen. */
final class Overlay {
    private final Context c;
    private final WindowManager windows;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float d;

    private LinearLayout counter;
    private DotText counterTime;
    private TextView counterDay;
    private View block;
    private AudioFocusRequest focus;
    private long leftAt;

    Overlay(Context context) {
        c = context.getApplicationContext();
        windows = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        d = c.getResources().getDisplayMetrics().density;
    }

    void showCounter(long sessionMs, boolean over) {
        if (!Settings.canDrawOverlays(c)) return;
        Theme theme = Theme.get(c);
        long s = sessionMs / 1000;
        String time = String.format("%02d:%02d", s / 60, s % 60);
        if (counter == null) {
            counter = new LinearLayout(c);
            counter.setOrientation(LinearLayout.VERTICAL);
            counter.setGravity(Gravity.CENTER_HORIZONTAL);
            counter.setPadding(px(14), px(8), px(14), px(6));
            counter.setBackground(shape(theme.card, theme.line));
            counterTime = new DotText(c, time, 2.5f, theme.text);
            counter.addView(counterTime, new LinearLayout.LayoutParams(-2, -2));
            counterDay = label("", 10, theme.muted);
            counter.addView(counterDay);

            WindowManager.LayoutParams lp = params(-2, -2);
            lp.gravity = Gravity.TOP | Gravity.LEFT;
            lp.x = Config.prefs(c).getInt("counterX", px(12));
            lp.y = Config.prefs(c).getInt("counterY", px(80));
            drag(counter, lp);
            windows.addView(counter, lp);
        }
        counterTime.setTextNow(time, over ? theme.accent : theme.text);
        counterDay.setText("день " + Today.clock(Today.ms));
    }

    void hideCounter() {
        if (counter != null) windows.removeView(counter);
        counter = null;
    }

    boolean blocking() { return block != null; }

    /** The app behind still counts as open for a moment after "leave" is pressed. */
    boolean justLeft() { return leftAt > 0 && SystemClock.elapsedRealtime() - leftAt < 2500; }

    /** Full-screen pause: 30 seconds before the "stay" button becomes available. */
    void showBlock(String message) {
        showBlock(message, null);
    }

    /** onStay runs only if the user waits out the countdown and chooses to stay. */
    void showBlock(String message, Runnable onStay) {
        if (block != null || !Settings.canDrawOverlays(c)) return;
        Theme theme = Theme.get(c);
        LinearLayout screen = new LinearLayout(c);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setGravity(Gravity.CENTER);
        screen.setPadding(px(28), px(28), px(28), px(28));
        screen.setBackgroundColor(theme.bg);

        screen.addView(label("СТОП", 28, theme.accent));
        screen.addView(label(message, 16, theme.text));
        DotText count = new DotText(c, "30", 14, theme.text);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(0, px(32), 0, px(32));
        screen.addView(count, lp);

        TextView leave = button("Выйти", theme.accent, 0xFFFFFFFF);
        leave.setOnClickListener(v -> {
            hideBlock();
            leftAt = SystemClock.elapsedRealtime();
            c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        });
        screen.addView(leave, new LinearLayout.LayoutParams(-1, -2));
        TextView stay = button("Подожди...", theme.card, theme.muted);
        stay.setEnabled(false);
        stay.setOnClickListener(v -> {
            hideBlock();
            if (onStay != null) onStay.run();
        });
        LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(-1, -2);
        under.topMargin = px(12);
        screen.addView(stay, under);

        block = screen;
        windows.addView(screen, params(-1, -1));
        screen.setAlpha(0);
        screen.animate().alpha(1).setDuration(350).start();
        pauseSound();

        handler.post(new Runnable() {
            private int left = 30;
            @Override public void run() {
                if (block != screen) return;
                count.setText(String.valueOf(left));
                if (left-- > 0) {
                    handler.postDelayed(this, 1000);
                } else {
                    stay.setEnabled(true);
                    stay.setText("Остаться всё равно");
                    stay.setTextColor(theme.text);
                }
            }
        });
    }

    void hideBlock() {
        if (block == null) return;
        windows.removeView(block);
        block = null;
        if (focus != null) c.getSystemService(AudioManager.class).abandonAudioFocusRequest(focus);
        focus = null;
    }

    void clear() {
        hideCounter();
        hideBlock();
    }

    // Taking audio focus makes most video apps pause.
    private void pauseSound() {
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM).build())
                .build();
        c.getSystemService(AudioManager.class).requestAudioFocus(focus);
    }

    private WindowManager.LayoutParams params(int width, int height) {
        return new WindowManager.LayoutParams(width, height,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
    }

    private void drag(View v, WindowManager.LayoutParams lp) {
        float[] start = new float[4];
        v.setOnTouchListener((view, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                start[0] = e.getRawX();
                start[1] = e.getRawY();
                start[2] = lp.x;
                start[3] = lp.y;
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                lp.x = (int) (start[2] + e.getRawX() - start[0]);
                lp.y = (int) (start[3] + e.getRawY() - start[1]);
                windows.updateViewLayout(view, lp);
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                Config.prefs(c).edit().putInt("counterX", lp.x).putInt("counterY", lp.y).apply();
            }
            return true;
        });
    }

    private int px(float dp) { return (int) (dp * d); }

    private GradientDrawable shape(int fill, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setStroke(px(1), stroke);
        g.setCornerRadius(px(40));
        return g;
    }

    private TextView label(String text, float size, int color) {
        TextView v = new TextView(c);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setTypeface(Typeface.MONOSPACE);
        v.setGravity(Gravity.CENTER);
        return v;
    }

    private TextView button(String text, int fill, int color) {
        TextView v = label(text, 16, color);
        v.setPadding(px(16), px(14), px(16), px(14));
        v.setBackground(shape(fill, fill));
        return v;
    }
}
