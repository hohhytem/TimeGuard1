package com.example.timeguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        boolean ours = Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action);
        if (ours) SoundService.sync(c);
        if (ours && Config.prefs(c).getBoolean("enabled", false)) {
            c.startForegroundService(new Intent(c, WatchService.class));
        }
    }
}
