package com.wajeeh.dictate;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Removes what is past its one hour: clipboard items (ClipStore) and the temporary picture files (ShotStore), even when the keyboard is
 * not on the screen. An ordinary inexact alarm (no special permission, no wake up of the phone): the next one is always set for the item
 * that ends first. If the phone was off, everything that ended is removed at the next start of the keyboard (and on every read).
 * Not exported: only this app can send it.
 */
public final class ClipExpiryReceiver extends BroadcastReceiver {

    static final String ACTION = "com.wajeeh.dictate.PURGE_EXPIRED";
    private static final int REQUEST = 4217;

    @Override
    public void onReceive(Context c, Intent i) {
        purgeAll(c);
    }

    /** Removes everything that has ended and sets the alarm for the next ending. */
    static void purgeAll(Context c) {
        try { ClipStore.purgeExpired(c); } catch (Throwable t) { }
        try { ShotStore.purgeExpired(c); } catch (Throwable t) { }
        schedule(c);
    }

    /** Sets (or cancels) the one alarm for the earliest ending of a clipboard item or a temporary picture. */
    static void schedule(Context c) {
        try {
            Context app = c.getApplicationContext();
            AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent in = new Intent(app, ClipExpiryReceiver.class).setAction(ACTION);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (android.os.Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getBroadcast(app, REQUEST, in, flags);
            long a = 0, b = 0;
            try { a = ClipStore.nextExpiry(app); } catch (Throwable t) { }
            try { b = ShotStore.nextCacheExpiry(app); } catch (Throwable t) { }
            long next = a == 0 ? b : (b == 0 ? a : Math.min(a, b));
            if (next == 0) {
                am.cancel(pi);
                return;
            }
            long at = Math.max(next + 1000, System.currentTimeMillis() + 1000);
            am.set(AlarmManager.RTC, at, pi);
        } catch (Throwable t) {
            // the alarm is only a helper: every read of the history removes the ended items anyway
        }
    }
}
