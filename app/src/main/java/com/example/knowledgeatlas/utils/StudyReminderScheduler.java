package com.example.knowledgeatlas.utils;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.work.WorkManager;

import com.example.knowledgeatlas.receivers.StudyReminderReceiver;

import java.util.Calendar;
import java.util.Locale;

/**
 * Schedules opt-in daily study reminders via AlarmManager so reminders fire on time
 * even under Doze/OEM battery optimizations, with graceful fallback when exact alarms
 * are not granted by the user.
 */
public final class StudyReminderScheduler {

    public static final String PREF_NAME = "study_reminder_prefs";
    public static final String KEY_ENABLED = "reminder_enabled";
    public static final String KEY_HOUR = "reminder_hour";
    public static final String KEY_MINUTE = "reminder_minute";
    public static final String KEY_SKIP_IF_STUDIED = "reminder_skip_if_studied";
    public static final int DEFAULT_HOUR = 20;
    public static final int DEFAULT_MINUTE = 0;

    private static final String UNIQUE_WORK_NAME = "knowledge_atlas_daily_reminder";
    private static final int ALARM_REQUEST_CODE = 3001;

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

    public static boolean shouldSkipIfStudiedToday(@NonNull Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_SKIP_IF_STUDIED, true);
    }

    public static void setSkipIfStudiedToday(@NonNull Context context, boolean skip) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_SKIP_IF_STUDIED, skip)
                .apply();
    }

    public static boolean shouldSkipReminder(boolean skipIfStudiedSetting, boolean studiedToday) {
        return skipIfStudiedSetting && studiedToday;
    }

    public static boolean canScheduleExactAlarms(@NonNull Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true;
        }
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }

    public static void savePreferences(@NonNull Context context, boolean enabled, int hour, int minute) {
        SharedPreferences.Editor editor = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit();
        editor.putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_HOUR, Math.max(0, Math.min(23, hour)))
                .putInt(KEY_MINUTE, Math.max(0, Math.min(59, minute)))
                .apply();
    }

    /**
     * Schedules the next daily reminder alarm and returns true if scheduled with exact timing.
     */
    public static boolean scheduleNext(@NonNull Context context, int targetHour, int targetMinute) {
        Context appContext = context.getApplicationContext();
        // Cancel any legacy WorkManager job from earlier releases so reminders never double-fire
        WorkManager.getInstance(appContext).cancelUniqueWork(UNIQUE_WORK_NAME);

        AlarmManager alarmManager = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return false;
        }

        long now = System.currentTimeMillis();
        long triggerAtMs = now + computeInitialDelayMs(now, targetHour, targetMinute);
        PendingIntent pendingIntent = buildAlarmPendingIntent(appContext);
        alarmManager.cancel(pendingIntent);

        boolean exact = false;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent);
                exact = true;
            } catch (SecurityException ignored) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent);
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent);
        }
        return exact;
    }

    public static void rescheduleIfEnabled(@NonNull Context context) {
        if (isEnabled(context)) {
            scheduleNext(context, getHour(context), getMinute(context));
        }
    }

    public static void cancel(@NonNull Context context) {
        Context appContext = context.getApplicationContext();
        WorkManager.getInstance(appContext).cancelUniqueWork(UNIQUE_WORK_NAME);
        AlarmManager alarmManager = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager != null) {
            alarmManager.cancel(buildAlarmPendingIntent(appContext));
        }
    }

    @NonNull
    private static PendingIntent buildAlarmPendingIntent(@NonNull Context context) {
        Intent intent = new Intent(context, StudyReminderReceiver.class);
        intent.setAction(StudyReminderReceiver.ACTION_TRIGGER_REMINDER);
        return PendingIntent.getBroadcast(
                context,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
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
