package com.example.knowledgeatlas.utils;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;

import androidx.annotation.NonNull;

import com.example.knowledgeatlas.receivers.FocusTimerReceiver;

import java.util.Locale;

/**
 * Persists topic-linked Pomodoro focus timer state using elapsedRealtime so sessions
 * stay accurate across screen rotation, closing the sheet, or backgrounding the app.
 */
public final class FocusTimerHelper {

    public static final long FOCUS_DURATION_MS = 25L * 60L * 1000L;
    public static final long BREAK_DURATION_MS = 5L * 60L * 1000L;

    private static final String PREF_NAME = "focus_timer_prefs";
    private static final String KEY_TOPIC_ID = "topic_id";
    private static final String KEY_IS_BREAK = "is_break";
    private static final String KEY_IS_RUNNING = "is_running";
    private static final String KEY_END_ELAPSED = "end_elapsed_ms";
    private static final String KEY_REMAINING_MS = "remaining_ms";
    private static final String KEY_TOTAL_MS = "total_ms";
    private static final String KEY_FOCUS_MINUTES = "custom_focus_minutes";
    private static final String KEY_BREAK_MINUTES = "custom_break_minutes";
    private static final int ALARM_REQUEST_CODE = 4001;
    public static final int DEFAULT_FOCUS_MINUTES = 25;
    public static final int DEFAULT_BREAK_MINUTES = 5;

    private FocusTimerHelper() {}

    public static int getFocusMinutes(@NonNull Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_FOCUS_MINUTES, DEFAULT_FOCUS_MINUTES);
    }

    public static int getBreakMinutes(@NonNull Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_BREAK_MINUTES, DEFAULT_BREAK_MINUTES);
    }

    public static void setCustomDurations(@NonNull Context context, int focusMinutes, int breakMinutes) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_FOCUS_MINUTES, Math.max(5, Math.min(120, focusMinutes)))
                .putInt(KEY_BREAK_MINUTES, Math.max(1, Math.min(30, breakMinutes)))
                .apply();
    }

    public static long getFocusDurationMs(@NonNull Context context) {
        return getFocusMinutes(context) * 60L * 1000L;
    }

    public static long getBreakDurationMs(@NonNull Context context) {
        return getBreakMinutes(context) * 60L * 1000L;
    }

    public static long durationForMode(boolean isBreak) {
        return isBreak ? BREAK_DURATION_MS : FOCUS_DURATION_MS;
    }

    @NonNull
    public static String formatTime(long remainingMs) {
        long clamped = Math.max(0L, remainingMs);
        long totalSeconds = (clamped + 999L) / 1000L;
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        return String.format(Locale.US, "%02d:%02d", minutes, seconds);
    }

    public static int elapsedWholeMinutes(long totalMs, long remainingMs) {
        long elapsed = Math.max(0L, totalMs - Math.max(0L, remainingMs));
        return (int) (elapsed / 60_000L);
    }

    public static int computeProgressPercent(long totalMs, long remainingMs) {
        if (totalMs <= 0L) return 0;
        long elapsed = Math.max(0L, Math.min(totalMs, totalMs - Math.max(0L, remainingMs)));
        return (int) Math.round((elapsed * 100.0) / totalMs);
    }

    @NonNull
    public static TimerState loadState(@NonNull Context context, int topicId) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        int savedTopicId = prefs.getInt(KEY_TOPIC_ID, -1);
        long defaultFocus = getFocusDurationMs(context);
        if (savedTopicId != topicId) {
            return new TimerState(topicId, false, false, defaultFocus, defaultFocus, 0L);
        }
        boolean isBreak = prefs.getBoolean(KEY_IS_BREAK, false);
        long fallbackTotal = isBreak ? getBreakDurationMs(context) : defaultFocus;
        long totalMs = prefs.getLong(KEY_TOTAL_MS, fallbackTotal);
        boolean isRunning = prefs.getBoolean(KEY_IS_RUNNING, false);
        long endElapsed = prefs.getLong(KEY_END_ELAPSED, 0L);
        long savedRemaining = prefs.getLong(KEY_REMAINING_MS, totalMs);

        if (isRunning) {
            long now = SystemClock.elapsedRealtime();
            long remaining = endElapsed - now;
            // Guard against reboot resetting elapsedRealtime below expected range
            if (remaining > totalMs + 1000L) {
                remaining = savedRemaining;
                isRunning = false;
            } else if (remaining < 0L) {
                remaining = 0L;
            }
            return new TimerState(topicId, isBreak, isRunning, totalMs, remaining, endElapsed);
        }
        return new TimerState(topicId, isBreak, false, totalMs, Math.max(0L, Math.min(totalMs, savedRemaining)), 0L);
    }

    public static void saveState(@NonNull Context context, @NonNull TimerState state) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_TOPIC_ID, state.topicId)
                .putBoolean(KEY_IS_BREAK, state.isBreak)
                .putBoolean(KEY_IS_RUNNING, state.isRunning)
                .putLong(KEY_TOTAL_MS, state.totalMs)
                .putLong(KEY_REMAINING_MS, state.remainingMs)
                .putLong(KEY_END_ELAPSED, state.endElapsedMs)
                .apply();
    }

    public static void clearState(@NonNull Context context, int topicId) {
        synchronized (FocusTimerHelper.class) {
            SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            if (prefs.getInt(KEY_TOPIC_ID, -1) == topicId) {
                // Remove only session keys so custom focus/break durations stay preserved
                prefs.edit()
                        .remove(KEY_TOPIC_ID)
                        .remove(KEY_IS_BREAK)
                        .remove(KEY_IS_RUNNING)
                        .remove(KEY_TOTAL_MS)
                        .remove(KEY_REMAINING_MS)
                        .remove(KEY_END_ELAPSED)
                        .apply();
            }
        }
    }

    /**
     * Atomically verifies and clears a running session so foreground UI and background alarm
     * never double-log or double-alert the same finished timer.
     */
    public static boolean consumeRunningSession(@NonNull Context context, int topicId, long expectedEndElapsedMs) {
        synchronized (FocusTimerHelper.class) {
            SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            int savedTopic = prefs.getInt(KEY_TOPIC_ID, -1);
            boolean isRunning = prefs.getBoolean(KEY_IS_RUNNING, false);
            long savedEnd = prefs.getLong(KEY_END_ELAPSED, 0L);
            if (!isRunning || savedTopic != topicId || (expectedEndElapsedMs > 0L && savedEnd != expectedEndElapsedMs)) {
                return false;
            }
            prefs.edit()
                    .remove(KEY_TOPIC_ID)
                    .remove(KEY_IS_BREAK)
                    .remove(KEY_IS_RUNNING)
                    .remove(KEY_TOTAL_MS)
                    .remove(KEY_REMAINING_MS)
                    .remove(KEY_END_ELAPSED)
                    .apply();
            return true;
        }
    }

    public static void scheduleAlarm(@NonNull Context context, @NonNull TimerState state, @NonNull String topicTitle) {
        Context appContext = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        PendingIntent pi = buildAlarmPendingIntent(appContext, state, topicTitle);
        am.cancel(pi);

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, state.endElapsedMs, pi);
                return;
            } catch (SecurityException ignored) {
                // Fall back to inexact Doze-aware alarm below
            }
        }
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, state.endElapsedMs, pi);
    }

    public static void cancelAlarm(@NonNull Context context) {
        Context appContext = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(appContext, FocusTimerReceiver.class);
        intent.setAction(FocusTimerReceiver.ACTION_FOCUS_TIMER_DONE);
        PendingIntent pi = PendingIntent.getBroadcast(
                appContext,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        am.cancel(pi);
    }

    @NonNull
    private static PendingIntent buildAlarmPendingIntent(
            @NonNull Context context,
            @NonNull TimerState state,
            @NonNull String topicTitle
    ) {
        Intent intent = new Intent(context, FocusTimerReceiver.class);
        intent.setAction(FocusTimerReceiver.ACTION_FOCUS_TIMER_DONE);
        intent.putExtra(FocusTimerReceiver.EXTRA_TOPIC_ID, state.topicId);
        intent.putExtra(FocusTimerReceiver.EXTRA_TOPIC_TITLE, topicTitle);
        intent.putExtra(FocusTimerReceiver.EXTRA_IS_BREAK, state.isBreak);
        intent.putExtra(FocusTimerReceiver.EXTRA_TOTAL_MS, state.totalMs);
        intent.putExtra(FocusTimerReceiver.EXTRA_END_ELAPSED_MS, state.endElapsedMs);
        return PendingIntent.getBroadcast(
                context,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    public static final class TimerState {
        public final int topicId;
        public final boolean isBreak;
        public final boolean isRunning;
        public final long totalMs;
        public final long remainingMs;
        public final long endElapsedMs;

        public TimerState(int topicId, boolean isBreak, boolean isRunning, long totalMs, long remainingMs, long endElapsedMs) {
            this.topicId = topicId;
            this.isBreak = isBreak;
            this.isRunning = isRunning;
            this.totalMs = totalMs;
            this.remainingMs = remainingMs;
            this.endElapsedMs = endElapsedMs;
        }
    }
}
