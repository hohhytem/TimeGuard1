package com.example.timeguard;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.WindowManager;

/** Keeps the floating sound badge on screen, independently of time tracking. */
public class SoundService extends Service {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager windows;
    private AudioManager audio;
    private SoundBubble bubble;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            update();
            handler.postDelayed(this, 500);
        }
    };

    static void sync(Context c) {
        Intent service = new Intent(c, SoundService.class);
        if (Config.prefs(c).getBoolean("sound", false) && Settings.canDrawOverlays(c)) {
            c.startForegroundService(service);
        } else {
            c.stopService(service);
        }
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        WatchService.createChannels(this);
        Notification n = new Notification.Builder(this, "service")
                .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
                .setContentTitle("TimeGuard показывает состояние звука")
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(4, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(4, n);
        }
        windows = (WindowManager) getSystemService(WINDOW_SERVICE);
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        handler.removeCallbacks(tick);
        handler.post(tick);
        return START_STICKY;
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(tick);
        remove();
        super.onDestroy();
    }

    private void update() {
        if (!Settings.canDrawOverlays(this)) {
            remove();
            return;
        }
        if (bubble == null) add();
        int mode = audio.getRingerMode();
        int state = mode == AudioManager.RINGER_MODE_SILENT ? SoundBubble.SILENT
                : mode == AudioManager.RINGER_MODE_VIBRATE ? SoundBubble.VIBRATE
                : audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 ? SoundBubble.MEDIA_OFF
                : SoundBubble.ON;
        bubble.set(state, Theme.index(this));
    }

    private void remove() {
        if (bubble != null) windows.removeView(bubble);
        bubble = null;
    }

    private void add() {
        bubble = new SoundBubble(this);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-2, -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.x = Config.prefs(this).getInt("soundX", 24);
        lp.y = Config.prefs(this).getInt("soundY", 400);
        int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        float[] start = new float[4];
        boolean[] moved = {false};
        bubble.setOnTouchListener((v, e) -> {
            float dx = e.getRawX() - start[0], dy = e.getRawY() - start[1];
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                start[0] = e.getRawX();
                start[1] = e.getRawY();
                start[2] = lp.x;
                start[3] = lp.y;
                moved[0] = false;
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                if (Math.hypot(dx, dy) > slop) moved[0] = true;
                if (moved[0]) {
                    lp.x = (int) (start[2] + dx);
                    lp.y = (int) (start[3] + dy);
                    windows.updateViewLayout(v, lp);
                }
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                if (moved[0]) {
                    Config.prefs(this).edit().putInt("soundX", lp.x).putInt("soundY", lp.y).apply();
                } else {
                    // A tap opens the system volume panel.
                    audio.adjustVolume(AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI);
                }
            }
            return true;
        });
        windows.addView(bubble, lp);
    }
}
