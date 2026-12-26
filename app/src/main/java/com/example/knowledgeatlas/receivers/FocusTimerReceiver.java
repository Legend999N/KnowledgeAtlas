package com.example.knowledgeatlas.receivers;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.TopicDetailActivity;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.FocusTimerHelper;
import com.example.knowledgeatlas.utils.StudyTracker;
import com.google.firebase.auth.FirebaseAuth;

import androidx.core.app.NotificationCompat;

/**
 * Fires when a Pomodoro focus or break session ends (including in background/screen-off),
 * logs completed focus minutes exactly once, and plays an alarm sound + vibration.
 */
public class FocusTimerReceiver extends BroadcastReceiver {

    public static final String ACTION_FOCUS_TIMER_DONE =
            "com.example.knowledgeatlas.action.FOCUS_TIMER_DONE";
    public static final String EXTRA_TOPIC_ID = "extra_topic_id";
    public static final String EXTRA_TOPIC_TITLE = "extra_topic_title";
    public static final String EXTRA_IS_BREAK = "extra_is_break";
    public static final String EXTRA_TOTAL_MS = "extra_total_ms";
    public static final String EXTRA_END_ELAPSED_MS = "extra_end_elapsed_ms";

    public static final String CHANNEL_ID = "focus_timer_alerts";
    private static final int NOTIFICATION_ID = 4001;
    private static final long[] VIBRATION_PATTERN = new long[]{0L, 280L, 140L, 280L, 140L, 380L};
    private static final long FOREGROUND_ALERT_STOP_MS = 4000L;

    private static Ringtone activeRingtone;
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static Runnable stopRingtoneTask;

    @Override
    public void onReceive(@NonNull Context context, @NonNull Intent intent) {
        if (!ACTION_FOCUS_TIMER_DONE.equals(intent.getAction())) {
            return;
        }
        Context appContext = context.getApplicationContext();
        int topicId = intent.getIntExtra(EXTRA_TOPIC_ID, -1);
        boolean isBreak = intent.getBooleanExtra(EXTRA_IS_BREAK, false);
        long totalMs = intent.getLongExtra(EXTRA_TOTAL_MS, FocusTimerHelper.FOCUS_DURATION_MS);
        long expectedEndElapsed = intent.getLongExtra(EXTRA_END_ELAPSED_MS, 0L);
        String topicTitle = intent.getStringExtra(EXTRA_TOPIC_TITLE);
        if (topicTitle == null || topicTitle.trim().isEmpty()) {
            topicTitle = "Focus session";
        }

        // Exactly-once guard in case the foreground dialog already finished this session
        if (!FocusTimerHelper.consumeRunningSession(appContext, topicId, expectedEndElapsed)) {
            return;
        }

        int minutesToLog = isBreak ? 0 : Math.max(1, FocusTimerHelper.elapsedWholeMinutes(totalMs, 0L));
        boolean postedNotification = showCompletionNotification(
                appContext,
                topicId,
                topicTitle,
                isBreak,
                minutesToLog
        );
        if (!postedNotification) {
            // If notifications are blocked, still play audible alarm + vibration directly
            playCompletionAlert(appContext, isBreak);
        }

        if (minutesToLog > 0) {
            PendingResult pending = goAsync();
            String userId = FirebaseAuth.getInstance().getUid();
            AppExecutors.getInstance().diskIO().execute(() -> {
                try {
                    if (userId != null) {
                        AppDatabase db = AppDatabase.getInstance(appContext);
                        Topic topic = db.topicDao().getTopicById(topicId, userId);
                        if (topic != null) {
                            topic.studyMinutes += minutesToLog;
                            db.topicDao().updateTopic(topic);
                            StudyTracker.recordStudyActivity(appContext, userId);
                        }
                    }
                } finally {
                    pending.finish();
                }
            });
        }
    }

    public static void playCompletionAlert(@NonNull Context context, boolean isBreak) {
        Context appContext = context.getApplicationContext();
        stopActiveAlert();
        vibrateDevice(appContext);

        try {
            Uri soundUri = getAlarmSoundUri(isBreak);
            if (soundUri != null) {
                Ringtone ringtone = RingtoneManager.getRingtone(appContext, soundUri);
                if (ringtone != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        ringtone.setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build());
                    } else {
                        //noinspection deprecation
                        ringtone.setStreamType(AudioManager.STREAM_ALARM);
                    }
                    activeRingtone = ringtone;
                    ringtone.play();
                    stopRingtoneTask = FocusTimerReceiver::stopActiveAlert;
                    mainHandler.postDelayed(stopRingtoneTask, FOREGROUND_ALERT_STOP_MS);
                    return;
                }
            }
        } catch (Exception ignored) {
            // Fall through to ToneGenerator beep fallback
        }

        try {
            ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_ALARM, 90);
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 900);
            mainHandler.postDelayed(tg::release, 1100L);
        } catch (Exception ignored) {
            // Device audio unavailable
        }
    }

    public static void stopActiveAlert() {
        if (stopRingtoneTask != null) {
            mainHandler.removeCallbacks(stopRingtoneTask);
            stopRingtoneTask = null;
        }
        if (activeRingtone != null) {
            try {
                if (activeRingtone.isPlaying()) {
                    activeRingtone.stop();
                }
            } catch (Exception ignored) {
            }
            activeRingtone = null;
        }
    }

    @Nullable
    public static Uri getAlarmSoundUri(boolean isBreak) {
        int preferredType = isBreak ? RingtoneManager.TYPE_NOTIFICATION : RingtoneManager.TYPE_ALARM;
        Uri uri = RingtoneManager.getDefaultUri(preferredType);
        if (uri == null) {
            uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        }
        if (uri == null) {
            uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
        }
        return uri;
    }

    private static void vibrateDevice(@NonNull Context context) {
        try {
            Vibrator vibrator;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager vm = (VibratorManager) context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                vibrator = vm != null ? vm.getDefaultVibrator() : null;
            } else {
                //noinspection deprecation
                vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            }
            if (vibrator == null || !vibrator.hasVibrator()) {
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(VIBRATION_PATTERN, -1));
            } else {
                //noinspection deprecation
                vibrator.vibrate(VIBRATION_PATTERN, -1);
            }
        } catch (Exception ignored) {
            // Ignore if vibration service unavailable
        }
    }

    private static void ensureChannel(@NonNull Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null || manager.getNotificationChannel(CHANNEL_ID) != null) {
            return;
        }
        Uri soundUri = getAlarmSoundUri(false);
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Focus Timer Alerts",
                NotificationManager.IMPORTANCE_HIGH
        );
        channel.setDescription("Plays an alarm sound when a Pomodoro focus or break session ends.");
        channel.setSound(soundUri, attrs);
        channel.enableVibration(true);
        channel.setVibrationPattern(VIBRATION_PATTERN);
        manager.createNotificationChannel(channel);
    }

    private static boolean showCompletionNotification(
            @NonNull Context context,
            int topicId,
            @NonNull String topicTitle,
            boolean isBreak,
            int minutesLogged
    ) {
        if (!StudyReminderReceiver.canPostNotifications(context)) {
            return false;
        }
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return false;
        }
        ensureChannel(context);

        Intent openIntent = new Intent(context, TopicDetailActivity.class);
        openIntent.putExtra(TopicDetailActivity.EXTRA_TOPIC_ID, topicId);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID + Math.max(0, topicId),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String title = isBreak ? "Break complete!" : "Focus session complete!";
        String body = isBreak
                ? "Ready to jump back into \"" + topicTitle + "\"."
                : "Logged +" + minutesLogged + " min on \"" + topicTitle + "\".";

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_atlas)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setSound(getAlarmSoundUri(isBreak))
                .setVibrate(VIBRATION_PATTERN)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true);

        manager.notify(NOTIFICATION_ID, builder.build());
        return true;
    }
}
