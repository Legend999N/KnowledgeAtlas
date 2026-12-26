package com.example.knowledgeatlas.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import androidx.annotation.NonNull;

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
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        if (prefs.getInt(KEY_TOPIC_ID, -1) == topicId) {
            prefs.edit().clear().apply();
        }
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
