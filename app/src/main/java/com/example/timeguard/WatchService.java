package com.example.timeguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import java.util.Calendar;
import java.util.Objects;

public class WatchService extends Service {
    private static final String CH_SERVICE = "service";
    private static final String CH_ALERT = "alert";
    private static final int ID_SERVICE = 1;
    private static final int ID_ALERT = 2;
    private static final int ID_DAILY = 3;
    private static final long TICK = 1000;
    private long todayCheckedAt;
    private Overlay overlay;
    private boolean inTarget;
    private boolean blockPending;
    private String blockMessage;

    /** Shown on the main screen. */
    static volatile long sessionMs = 0;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private String currentPkg;
    private String currentClass;
    private long queriedUntil;
    private long lastTick;
    private long lastSeen;
    private long lastAlertAt = -1;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            check();
            checkDay();
            refreshWidget();
            handler.postDelayed(this, TICK);
        }
    };

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        overlay = new Overlay(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        createChannels(this);
        Notification n = new Notification.Builder(this, CH_SERVICE)
                .setSmallIcon(android.R.drawable.ic_menu_recent_history)
                .setContentTitle("TimeGuard следит за временем")
                .setContentIntent(openApp(this))
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID_SERVICE, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(ID_SERVICE, n);
        }
        handler.removeCallbacks(tick);
        lastTick = SystemClock.elapsedRealtime();
        handler.post(tick);
        return START_STICKY;
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(tick);
        sessionMs = 0;
        overlay.clear();
        Widget.update(this);
        super.onDestroy();
    }

    /** One alert at the daily limit, then one more for every extra 30 minutes. */
    private void checkDay() {
        long now = SystemClock.elapsedRealtime();
        if (todayCheckedAt != 0 && now - todayCheckedAt < 15_000L) return;
        todayCheckedAt = now;

        long minutes = Today.refresh(this) / 60_000L;
        int limit = Config.daily(this);
        if (minutes < limit) return;
        long level = (minutes - limit) / 30;
        // The key includes the day and the limit, so changing either re-arms the alert.
        String key = Calendar.getInstance().get(Calendar.DAY_OF_YEAR) + ":" + limit + ":" + level;
        if (key.equals(Config.prefs(this).getString("dailyAlert", null))) return;
        Config.prefs(this).edit().putString("dailyAlert", key).apply();
        String text = "За сегодня уже " + Today.clock(minutes * 60_000L) + ". На сегодня хватит.";
        show(this, ID_DAILY, "📊 ЛИМИТ НА ДЕНЬ", text);
        if (inTarget && Config.hard(this)) triggerBlock(text);
    }

    private String widgetState;

    /** Redraws the widget only when something on it has changed. */
    private void refreshWidget() {
        String state = sessionMs / 5000 + " " + Config.sessionLimit(this) + " " + Theme.index(this)
                + " " + Today.ms / 60_000L;
        if (state.equals(widgetState)) return;
        widgetState = state;
        Widget.update(this);
    }

    private void check() {
        long now = SystemClock.elapsedRealtime();
        long delta = Math.min(now - lastTick, TICK * 3);
        lastTick = now;

        readForeground();

        PowerManager power = (PowerManager) getSystemService(Context.POWER_SERVICE);
        inTarget = power.isInteractive()
                && currentPkg != null
                && Config.apps(this).contains(currentPkg);

        // A long enough break ends the session.
        boolean rested = now - lastSeen > Config.pause(this) * 60_000L;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (!inTarget) {
            // The block stays: a cancelled "Recents" gesture reports leaving but no return.
            overlay.hideCounter();
            if (rested) reset();
            else nm.cancel(ID_ALERT);
            return;
        }
        if (rested) reset();
        lastSeen = now;
        // The session keeps counting while an unfinished block is brought back.
        sessionMs += delta;
        if (blockPending && Config.hard(this)) {
            if (!overlay.blocking() && !overlay.justLeft()) triggerBlock(blockMessage);
            return;
        }

        int limit = Config.sessionLimit(this);
        if (Config.counter(this)) overlay.showCounter(sessionMs, sessionMs >= limit * 60_000L);
        else overlay.hideCounter();

        // Active hours only gate the alerts; night mode alerts regardless of them.
        boolean night = Config.nightNow(this);
        if (!activeNow() && !night) return;

        boolean first = lastAlertAt < 0 && sessionMs >= limit * 60_000L;
        boolean again = lastAlertAt >= 0 && sessionMs - lastAlertAt >= Config.repeat(this) * 60_000L;
        if (first || again) {
            lastAlertAt = sessionMs;
            alert(this, sessionMs / 60_000L);
            if (Config.hard(this)) {
                triggerBlock(night ? "Ночь на дворе. Иди спать."
                        : "Ты здесь уже " + sessionMs / 60_000L + " мин.");
            }
        }
    }

    /** The block stays pending until the user waits it out or takes a full break. */
    private void triggerBlock(String message) {
        blockPending = true;
        blockMessage = message;
        overlay.showBlock(message, () -> {
            blockPending = false;
            blockMessage = null;
            lastAlertAt = sessionMs;
        });
    }

    private void reset() {
        sessionMs = 0;
        lastAlertAt = -1;
        blockPending = false;
        blockMessage = null;
        overlay.hideBlock();
        getSystemService(NotificationManager.class).cancel(ID_ALERT);
    }

    private void readForeground() {
        UsageStatsManager usm = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
        long end = System.currentTimeMillis();
        // Overlap the previous window: events can be written with a small delay.
        long begin = queriedUntil == 0 ? end - 3_600_000L : queriedUntil - 10_000L;
        UsageEvents events = usm.queryEvents(begin, end);
        if (events == null) return;
        UsageEvents.Event e = new UsageEvents.Event();
        while (events.hasNextEvent()) {
            events.getNextEvent(e);
            int type = e.getEventType();
            if (type == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                currentPkg = e.getPackageName();
                currentClass = e.getClassName();
            } else if (type == UsageEvents.Event.MOVE_TO_BACKGROUND
                    && e.getPackageName().equals(currentPkg)
                    && Objects.equals(e.getClassName(), currentClass)) {
                currentPkg = null;
            }
        }
        queriedUntil = end;
    }

    private boolean activeNow() {
        int from = Config.from(this);
        int to = Config.to(this);
        if (from == to) return true;
        Calendar c = Calendar.getInstance();
        int t = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        // from > to means the range crosses midnight, e.g. 23:00 - 07:00.
        return from < to ? t >= from && t < to : t >= from || t < to;
    }

    static void createChannels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                CH_SERVICE, "Работа в фоне", NotificationManager.IMPORTANCE_LOW));

        NotificationChannel alert = new NotificationChannel(
                CH_ALERT, "Пора выходить", NotificationManager.IMPORTANCE_HIGH);
        alert.enableVibration(true);
        alert.setVibrationPattern(new long[]{0, 800, 300, 800, 300, 1200});
        alert.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
        alert.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(alert);
    }

    private static PendingIntent openApp(Context c) {
        return PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
    }

    static void alert(Context c, long minutes) {
        show(c, ID_ALERT, "⛔ ХВАТИТ ЗАЛИПАТЬ",
                "Ты здесь уже " + minutes + " мин. Закрывай прямо сейчас.");
    }

    private static void show(Context c, int id, String title, String text) {
        createChannels(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        // Cancel first so that a repeat pops up and sounds again.
        nm.cancel(id);
        nm.notify(id, new Notification.Builder(c, CH_ALERT)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setColor(Theme.get(c).accent)
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(openApp(c))
                .setAutoCancel(true)
                .build());
    }
}
