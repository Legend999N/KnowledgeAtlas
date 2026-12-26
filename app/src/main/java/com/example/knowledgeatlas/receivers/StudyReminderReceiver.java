package com.example.knowledgeatlas.receivers;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.knowledgeatlas.MainActivity;
import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.SplashActivity;
import com.example.knowledgeatlas.utils.StudyReminderScheduler;
import com.example.knowledgeatlas.utils.StudyTracker;
import com.google.firebase.auth.FirebaseAuth;

/**
 * Receives AlarmManager triggers and system clock/boot events for daily study reminders.
 */
public class StudyReminderReceiver extends BroadcastReceiver {

    public static final String ACTION_TRIGGER_REMINDER =
            "com.example.knowledgeatlas.action.TRIGGER_STUDY_REMINDER";

    public static final String CHANNEL_ID = "study_reminders_v2";
    private static final String LEGACY_CHANNEL_ID = "study_reminders";
    public static final int NOTIFICATION_ID = 3001;
    public static final int TEST_NOTIFICATION_ID = 3002;
    private static final long[] VIBRATION_PATTERN = new long[]{0L, 200L, 120L, 200L};

    @Override
    public void onReceive(@NonNull Context context, @NonNull Intent intent) {
        String action = intent.getAction();
        Context appContext = context.getApplicationContext();

        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            StudyReminderScheduler.rescheduleIfEnabled(appContext);
            return;
        }

        if (ACTION_TRIGGER_REMINDER.equals(action)) {
            handleReminderTrigger(appContext, false);
        }
    }

    public static void handleReminderTrigger(@NonNull Context context, boolean forceShow) {
        if (!forceShow) {
            if (!StudyReminderScheduler.isEnabled(context)) {
                return;
            }
            // Schedule tomorrow's alarm immediately so the daily cadence never drifts
            StudyReminderScheduler.scheduleNext(
                    context,
                    StudyReminderScheduler.getHour(context),
                    StudyReminderScheduler.getMinute(context)
            );

            boolean skipIfStudied = StudyReminderScheduler.shouldSkipIfStudiedToday(context);
            String userId = FirebaseAuth.getInstance().getUid();
            boolean studiedToday = false;
            if (userId != null) {
                StudyTracker.StreakStats stats = StudyTracker.getStreakStats(context, userId);
                studiedToday = stats.studiedToday;
            }
            if (StudyReminderScheduler.shouldSkipReminder(skipIfStudied, studiedToday)) {
                return;
            }
        }

        if (!canPostNotifications(context)) {
            return;
        }

        if (forceShow) {
            showNotification(
                    context,
                    TEST_NOTIFICATION_ID,
                    "Study reminder test",
                    "Notifications and sound are working for Knowledge Atlas."
            );
        } else {
            showNotification(
                    context,
                    NOTIFICATION_ID,
                    "Keep your atlas growing",
                    "Take 5 minutes to review a topic or due flashcards today."
            );
        }
    }

    public static boolean canPostNotifications(@NonNull Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled();
    }

    public static void ensureChannel(@NonNull Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        // Clean up the older default-importance channel if it exists
        if (manager.getNotificationChannel(LEGACY_CHANNEL_ID) != null) {
            manager.deleteNotificationChannel(LEGACY_CHANNEL_ID);
        }
        if (manager.getNotificationChannel(CHANNEL_ID) != null) {
            return;
        }

        Uri soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Study Reminders",
                NotificationManager.IMPORTANCE_HIGH
        );
        channel.setDescription("Daily reminder to continue your Knowledge Atlas.");
        channel.setSound(soundUri, attrs);
        channel.enableVibration(true);
        channel.setVibrationPattern(VIBRATION_PATTERN);
        manager.createNotificationChannel(channel);
    }

    private static void showNotification(
            @NonNull Context context,
            int notificationId,
            @NonNull String title,
            @NonNull String body
    ) {
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        ensureChannel(context);

        Class<?> targetActivity = FirebaseAuth.getInstance().getCurrentUser() != null
                ? MainActivity.class
                : SplashActivity.class;
        Intent openIntent = new Intent(context, targetActivity);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Uri soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_atlas)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setSound(soundUri)
                .setVibrate(VIBRATION_PATTERN)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true);

        manager.notify(notificationId, builder.build());
    }
}
