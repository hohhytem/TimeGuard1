package com.example.timeguard;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;

import java.util.HashSet;
import java.util.Set;

final class Config {
    static final String[] TIKTOK = {"com.zhiliaoapp.musically", "com.ss.android.ugc.trill"};

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("config", Context.MODE_PRIVATE);
    }

    /** Selected apps. Until the user picks, installed TikTok versions. */
    static Set<String> apps(Context c) {
        Set<String> saved = prefs(c).getStringSet("apps", null);
        if (saved != null) return new HashSet<>(saved);
        Set<String> result = new HashSet<>();
        for (String pkg : TIKTOK) {
            try {
                c.getPackageManager().getPackageInfo(pkg, 0);
                result.add(pkg);
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        return result;
    }

    static int limit(Context c)  { return prefs(c).getInt("limit", 20); }
    static int repeat(Context c) { return prefs(c).getInt("repeat", 5); }
    static int daily(Context c)  { return prefs(c).getInt("daily", 60); }
    static int pause(Context c)  { return prefs(c).getInt("pause", 5); }
    static boolean hard(Context c)    { return prefs(c).getBoolean("hard", false); }
    static boolean counter(Context c) { return prefs(c).getBoolean("counter", false); }
    static boolean night(Context c)   { return prefs(c).getBoolean("night", false); }
    static int nightLimit(Context c)  { return prefs(c).getInt("nightLimit", 5); }

    static boolean nightNow(Context c) {
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return night(c) && (hour >= 23 || hour < 7);
    }

    /** The per-visit limit that applies right now. */
    static int sessionLimit(Context c) { return nightNow(c) ? nightLimit(c) : limit(c); }

    /** Minutes from midnight. Equal values mean around the clock. */
    static int from(Context c)   { return prefs(c).getInt("from", 0); }
    static int to(Context c)     { return prefs(c).getInt("to", 0); }
}
