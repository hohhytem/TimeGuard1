package com.example.timeguard;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/** Daily statistics for the selected apps, rebuilt from the system event log and kept in prefs. */
final class Today {
    static volatile long ms = 0;
    static volatile int opens = 0;

    // Numeric values of SCREEN_NON_INTERACTIVE and DEVICE_SHUTDOWN (API 28/29).
    private static final int SCREEN_OFF = 16;
    private static final int SHUTDOWN = 26;

    static final class Day {
        long ms;
        int opens;
        int limit;
        boolean known;
        int weekday;
    }

    static long refresh(Context c) {
        SharedPreferences history = history(c);
        String key = key(0);
        Day today = compute(c, midnight(0), System.currentTimeMillis());
        if (today.known) {
            ms = today.ms;
            opens = today.opens;
            save(history, key, today, Config.daily(c));
        }
        // Once a day, finalise the previous six days while the system still has their events.
        if (!key.equals(history.getString("backfill", null))) {
            for (int back = 1; back <= 6; back++) {
                Day day = compute(c, midnight(back), midnight(back - 1));
                if (!day.known) continue;
                Day old = load(history, key(back));
                save(history, key(back), day, old.known ? old.limit : Config.daily(c));
            }
            history.edit().putString("backfill", key).apply();
        }
        return ms;
    }

    /** Oldest first, today last. */
    static Day[] week(Context c) {
        Day[] week = new Day[7];
        for (int i = 0; i < 7; i++) {
            Calendar day = Calendar.getInstance();
            day.add(Calendar.DAY_OF_YEAR, i - 6);
            week[i] = load(history(c), key(6 - i));
            week[i].weekday = day.get(Calendar.DAY_OF_WEEK);
        }
        return week;
    }

    /** Finished days in a row that stayed within their daily limit. */
    static int streak(Context c) {
        SharedPreferences history = history(c);
        int count = 0;
        while (count < 3650) {
            Day day = load(history, key(count + 1));
            if (!day.known || day.ms > day.limit * 60_000L) break;
            count++;
        }
        return count;
    }

    static void forgetBackfill(Context c) {
        history(c).edit().remove("backfill").apply();
    }

    private static Day compute(Context c, long start, long end) {
        Day result = new Day();
        UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
        // Start earlier to catch a visit that began before the day did.
        UsageEvents events = usm.queryEvents(start - 3 * 3_600_000L, end);
        if (events == null) return result;

        Set<String> apps = Config.apps(c);
        UsageEvents.Event e = new UsageEvents.Event();
        String openPkg = null;
        String openClass = null;
        long since = 0;
        long leftAt = 0;
        while (events.hasNextEvent()) {
            events.getNextEvent(e);
            long at = e.getTimeStamp();
            if (at >= start) result.known = true;
            int type = e.getEventType();
            boolean opened = type == UsageEvents.Event.MOVE_TO_FOREGROUND;
            boolean closed = type == SCREEN_OFF || type == SHUTDOWN
                    || (type == UsageEvents.Event.MOVE_TO_BACKGROUND
                    && e.getPackageName().equals(openPkg)
                    && Objects.equals(e.getClassName(), openClass));
            if (!opened && !closed) continue;
            if (openPkg != null && apps.contains(openPkg)) {
                result.ms += Math.max(0, at - Math.max(since, start));
                leftAt = at;
            }
            openPkg = opened ? e.getPackageName() : null;
            openClass = opened ? e.getClassName() : null;
            since = at;
            // Coming back within 30 seconds is the same visit, not a new one.
            if (opened && apps.contains(openPkg) && at >= start && at - leftAt > 30_000L) {
                result.opens++;
            }
        }
        if (openPkg != null && apps.contains(openPkg)) {
            result.ms += Math.max(0, end - Math.max(since, start));
        }
        return result;
    }

    private static SharedPreferences history(Context c) {
        return c.getSharedPreferences("history", Context.MODE_PRIVATE);
    }

    private static long midnight(int daysBack) {
        Calendar day = Calendar.getInstance();
        day.add(Calendar.DAY_OF_YEAR, -daysBack);
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        day.set(Calendar.MILLISECOND, 0);
        return day.getTimeInMillis();
    }

    private static String key(int daysBack) {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(midnight(daysBack));
    }

    private static void save(SharedPreferences p, String key, Day day, int limit) {
        p.edit().putString(key, day.ms + "," + day.opens + "," + limit).apply();
    }

    private static Day load(SharedPreferences p, String key) {
        Day day = new Day();
        String saved = p.getString(key, null);
        if (saved == null) return day;
        String[] parts = saved.split(",");
        day.ms = Long.parseLong(parts[0]);
        day.opens = Integer.parseInt(parts[1]);
        day.limit = Integer.parseInt(parts[2]);
        day.known = true;
        return day;
    }

    static String clock(long millis) {
        long minutes = millis / 60_000L;
        return String.format("%d:%02d", minutes / 60, minutes % 60);
    }
}
