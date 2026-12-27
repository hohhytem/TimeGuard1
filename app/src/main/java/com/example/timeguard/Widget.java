package com.example.timeguard;

import android.app.AppOpsManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Process;
import android.view.View;
import android.widget.RemoteViews;

public class Widget extends AppWidgetProvider {
    private static final String TOGGLE = "com.example.timeguard.TOGGLE";
    private static final String MINUS = "com.example.timeguard.MINUS";
    private static final String PLUS = "com.example.timeguard.PLUS";
    private static final String THEME = "com.example.timeguard.THEME";

    private static final int[] BG = {R.drawable.widget_bg0, R.drawable.widget_bg1,
            R.drawable.widget_bg2, R.drawable.widget_bg3};
    private static final int[] BUTTON = {R.drawable.widget_btn0, R.drawable.widget_btn1,
            R.drawable.widget_btn2, R.drawable.widget_btn3};

    @Override public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        boolean changed = true;
        if (TOGGLE.equals(action)) {
            boolean on = !Config.prefs(c).getBoolean("enabled", false);
            Config.prefs(c).edit().putBoolean("enabled", on).apply();
            Intent service = new Intent(c, WatchService.class);
            if (on) c.startForegroundService(service);
            else c.stopService(service);
        } else if (MINUS.equals(action) || PLUS.equals(action)) {
            int limit = Config.limit(c) + (PLUS.equals(action) ? 1 : -1);
            Config.prefs(c).edit().putInt("limit", Math.max(1, Math.min(240, limit))).apply();
        } else if (THEME.equals(action)) {
            Config.prefs(c).edit().putInt("theme", (Theme.index(c) + 1) % Theme.ALL.length).apply();
        } else {
            changed = false;
        }
        if (changed) update(c);
        else super.onReceive(c, intent);
    }

    @Override public void onUpdate(Context c, AppWidgetManager manager, int[] ids) {
        update(c);
    }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager manager,
                                                    int id, Bundle options) {
        update(c);
    }

    static void update(Context c) {
        AppWidgetManager manager = AppWidgetManager.getInstance(c);
        int[] ids = manager.getAppWidgetIds(new ComponentName(c, Widget.class));
        if (ids.length == 0) return;

        int index = Theme.index(c);
        Theme theme = Theme.ALL[index];
        boolean access = hasAccess(c);
        boolean on = access && Config.prefs(c).getBoolean("enabled", false);
        Bitmap dial = draw(theme, WatchService.sessionMs / 1000, Config.sessionLimit(c), access, on);
        PendingIntent open = PendingIntent.getActivity(c, 10,
                new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);

        for (int id : ids) {
            Bundle options = manager.getAppWidgetOptions(id);
            int width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 200);
            int height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 200);

            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
            v.setInt(R.id.root, "setBackgroundResource", BG[index]);
            v.setImageViewBitmap(R.id.dial, dial);
            v.setOnClickPendingIntent(R.id.root, open);
            // Small sizes show only the dial.
            boolean buttons = width >= 170 && height >= 150;
            v.setViewVisibility(R.id.buttons, buttons ? View.VISIBLE : View.GONE);
            for (int button : new int[]{R.id.power, R.id.minus, R.id.plus, R.id.themeButton}) {
                v.setInt(button, "setBackgroundResource", BUTTON[index]);
                v.setTextColor(button, theme.text);
            }
            if (on) v.setTextColor(R.id.power, theme.accent);
            // Without usage access the power button leads into the app.
            v.setOnClickPendingIntent(R.id.power, access ? send(c, TOGGLE) : open);
            v.setOnClickPendingIntent(R.id.minus, send(c, MINUS));
            v.setOnClickPendingIntent(R.id.plus, send(c, PLUS));
            v.setOnClickPendingIntent(R.id.themeButton, send(c, THEME));
            manager.updateAppWidget(id, v);
        }
    }

    private static PendingIntent send(Context c, String action) {
        return PendingIntent.getBroadcast(c, 0, new Intent(c, Widget.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE);
    }

    private static Bitmap draw(Theme theme, long seconds, int limit, boolean access, boolean on) {
        int size = 480;
        float center = size / 2f;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float progress = Math.min(1, seconds / (limit * 60f));
        for (int i = 0; i < 48; i++) {
            double angle = i / 48.0 * Math.PI * 2 - Math.PI / 2;
            boolean filled = i / 48f < progress;
            paint.setColor(filled ? theme.accent : theme.line);
            c.drawCircle(center + (float) Math.cos(angle) * size * .46f,
                    center + (float) Math.sin(angle) * size * .46f, filled ? 12 : 9, paint);
        }
        String time = String.format("%02d:%02d", seconds / 60, seconds % 60);
        float cell = size * .68f / (time.length() * 6 - 1);
        paint.setColor(progress >= 1 ? theme.accent : theme.text);
        Dots.draw(c, paint, time, center - Dots.width(time, cell) / 2, center - 5 * cell, cell, 1);

        paint.setColor(theme.muted);
        paint.setTypeface(Typeface.MONOSPACE);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(36);
        String state = !access ? "НЕТ ДОСТУПА" : on ? "СЛЕЖУ" : "ВЫКЛ";
        c.drawText(state, center, center + 75, paint);
        c.drawText("за день " + Today.clock(Today.ms), center, center + 120, paint);
        return bitmap;
    }

    @SuppressWarnings("deprecation")
    static boolean hasAccess(Context c) {
        AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }
}
