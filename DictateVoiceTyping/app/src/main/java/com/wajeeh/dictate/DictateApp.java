package com.wajeeh.dictate;

import android.app.Activity;
import android.app.Application;
import android.os.Build;
import android.os.Bundle;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowInsets;

/** Android 15+ draws screens behind the system bars: keeps every screen of the app inside the safe area. */
public class DictateApp extends Application {
    private SharedPreferences.OnSharedPreferenceChangeListener watcher;    // kept here, or Android forgets it
    private final Handler later = new Handler(Looper.getMainLooper());
    private final Runnable backup = () -> {
        if (!Cfg.p(this).getBoolean("settings_saved", false) || !Cfg.autoBackup(this) || !Dict.usingMainFolder(this)) return;
        try { Backup.save(this); }
        catch (Exception e) { AiLog.event(this, "BACKUP", AiLog.FAIL, "خودکار بیک اپ ناکام: " + e.getMessage()); }
    };

    /** Every changed check box or choice goes to the log, and the backup file follows it. */
    private void watchSettings() {
        watcher = (prefs, key) -> {
            if (key == null || key.startsWith("gstat_") || key.startsWith("or_audio") || key.equals("rr")
                    || key.equals("settings_saved") || key.startsWith("backup_") || key.contains("recent")) return;
            Object v = prefs.getAll().get(key);
            String shown = v instanceof Boolean ? ((Boolean) v ? "آن" : "آف")
                    : v instanceof Integer || v instanceof Long ? String.valueOf(v) : "بدل دی گئی";
            if (!key.equals("log_on")) AiLog.event(this, "SETTINGS", AiLog.INFO, "سیٹنگ " + key + ": " + shown);
            later.removeCallbacks(backup);
            later.postDelayed(backup, 3000);
        };
        Cfg.p(this).registerOnSharedPreferenceChangeListener(watcher);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        watchSettings();
        if (Build.VERSION.SDK_INT < 35) return;
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityStarted(Activity a) {
                View root = a.findViewById(android.R.id.content);
                if (root == null || a instanceof ShotPickActivity) return;
                root.setOnApplyWindowInsetsListener((v, in) -> {
                    android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars()
                            | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                    v.setPadding(i.left, i.top, i.right, i.bottom);
                    return WindowInsets.CONSUMED;
                });
                root.requestApplyInsets();
            }
            @Override public void onActivityCreated(Activity a, Bundle b) { }
            @Override public void onActivityResumed(Activity a) { }
            @Override public void onActivityPaused(Activity a) { }
            @Override public void onActivityStopped(Activity a) { }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            @Override public void onActivityDestroyed(Activity a) { }
        });
    }
}
