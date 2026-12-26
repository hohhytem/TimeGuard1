package com.example.timeguard;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;

import java.util.Calendar;
import java.util.Objects;
import java.util.Set;

/** Total time in the selected apps since midnight, rebuilt from the system event log. */
final class Today {
    static volatile long ms = 0;

    // Numeric values of SCREEN_NON_INTERACTIVE and DEVICE_SHUTDOWN (API 28/29).
    private static final int SCREEN_OFF = 16;
    private static final int SHUTDOWN = 26;

    static long refresh(Context c) {
        Calendar day = Calendar.getInstance();
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        day.set(Calendar.MILLISECOND, 0);
        long midnight = day.getTimeInMillis();
        long now = System.currentTimeMillis();

        UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
        // Start earlier to catch a visit that began before midnight.
        UsageEvents events = usm.queryEvents(midnight - 3 * 3_600_000L, now);
        if (events == null) return ms;

        Set<String> apps = Config.apps(c);
        UsageEvents.Event e = new UsageEvents.Event();
        String openClass = null;
        String openPkg = null;
        long since = 0;
        long total = 0;
        while (events.hasNextEvent()) {
            events.getNextEvent(e);
            int type = e.getEventType();
            boolean opened = type == UsageEvents.Event.MOVE_TO_FOREGROUND;
            boolean closed = type == SCREEN_OFF || type == SHUTDOWN
                    || (type == UsageEvents.Event.MOVE_TO_BACKGROUND
                    && e.getPackageName().equals(openPkg)
                    && Objects.equals(e.getClassName(), openClass));
            if (!opened && !closed) continue;
            if (openPkg != null && apps.contains(openPkg)) {
                total += Math.max(0, e.getTimeStamp() - Math.max(since, midnight));
            }
            openPkg = opened ? e.getPackageName() : null;
            openClass = opened ? e.getClassName() : null;
            since = e.getTimeStamp();
        }
        if (openPkg != null && apps.contains(openPkg)) {
            total += Math.max(0, now - Math.max(since, midnight));
        }
        ms = total;
        return total;
    }

    static String clock(long millis) {
        long minutes = millis / 60_000L;
        return String.format("%d:%02d", minutes / 60, minutes % 60);
    }
}
