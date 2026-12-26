package com.example.knowledgeatlas.utils;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import com.example.knowledgeatlas.workers.StudyReminderWorker;

import java.util.Calendar;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Schedules opt-in daily study reminders via WorkManager.
 * Uses chained one-time work so the reminder time does not drift after Doze/restarts.
 */
public final class StudyReminderScheduler {

    public static final String PREF_NAME = "study_reminder_prefs";
    public static final String KEY_ENABLED = "reminder_enabled";
    public static final String KEY_HOUR = "reminder_hour";
    public static final String KEY_MINUTE = "reminder_minute";
    public static final int DEFAULT_HOUR = 20;
    public static final int DEFAULT_MINUTE = 0;

    private static final String UNIQUE_WORK_NAME = "knowledge_atlas_daily_reminder";

    private StudyReminderScheduler() {}

    public static boolean isEnabled(@NonNull Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false);
    }

    public static int getHour(@NonNull Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_HOUR, DEFAULT_HOUR);
    }

    public static int getMinute(@NonNull Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_MINUTE, DEFAULT_MINUTE);
    }

    public static void savePreferences(@NonNull Context context, boolean enabled, int hour, int minute) {
        SharedPreferences.Editor editor = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit();
        editor.putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_HOUR, Math.max(0, Math.min(23, hour)))
                .putInt(KEY_MINUTE, Math.max(0, Math.min(59, minute)))
                .apply();
    }

    public static void scheduleNext(@NonNull Context context, int targetHour, int targetMinute) {
        long delayMs = computeInitialDelayMs(System.currentTimeMillis(), targetHour, targetMinute);
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(StudyReminderWorker.class)
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .build();
        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request);
    }

    public static void cancel(@NonNull Context context) {
        WorkManager.getInstance(context.getApplicationContext())
                .cancelUniqueWork(UNIQUE_WORK_NAME);
    }

    /**
     * Pure JVM-testable delay calculation until the next occurrence of targetHour:targetMinute.
     */
    public static long computeInitialDelayMs(long nowMillis, int targetHour, int targetMinute) {
        Calendar target = Calendar.getInstance();
        target.setTimeInMillis(nowMillis);
        target.set(Calendar.HOUR_OF_DAY, Math.max(0, Math.min(23, targetHour)));
        target.set(Calendar.MINUTE, Math.max(0, Math.min(59, targetMinute)));
        target.set(Calendar.SECOND, 0);
        target.set(Calendar.MILLISECOND, 0);

        if (target.getTimeInMillis() <= nowMillis + 1000L) {
            target.add(Calendar.DAY_OF_YEAR, 1);
        }
        return target.getTimeInMillis() - nowMillis;
    }

    @NonNull
    public static String formatTimeLabel(int hour24, int minute) {
        int clampedH = Math.max(0, Math.min(23, hour24));
        int clampedM = Math.max(0, Math.min(59, minute));
        String amPm = clampedH < 12 ? "AM" : "PM";
        int hour12 = clampedH % 12;
        if (hour12 == 0) hour12 = 12;
        return String.format(Locale.US, "%d:%02d %s", hour12, clampedM, amPm);
    }
}
