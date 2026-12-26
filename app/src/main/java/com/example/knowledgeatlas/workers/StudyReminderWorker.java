package com.example.knowledgeatlas.workers;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.SplashActivity;
import com.example.knowledgeatlas.utils.StudyReminderScheduler;
import com.example.knowledgeatlas.utils.StudyTracker;
import com.google.firebase.auth.FirebaseAuth;

public class StudyReminderWorker extends Worker {

    public static final String CHANNEL_ID = "study_reminders";
    private static final int NOTIFICATION_ID = 3001;

    public StudyReminderWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        if (!StudyReminderScheduler.isEnabled(context)) {
            return Result.success();
        }

        // Schedule tomorrow's reminder right away
        StudyReminderScheduler.scheduleNext(
                context,
                StudyReminderScheduler.getHour(context),
                StudyReminderScheduler.getMinute(context)
        );

        String userId = FirebaseAuth.getInstance().getUid();
        if (userId != null) {
            StudyTracker.StreakStats stats = StudyTracker.getStreakStats(context, userId);
            if (stats.studiedToday) {
                return Result.success(); // Skip nagging if user already studied today
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return Result.success();
        }

        showNotification(context);
        return Result.success();
    }

    private void showNotification(@NonNull Context context) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Study Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            channel.setDescription("Optional daily reminder to continue your Knowledge Atlas.");
            manager.createNotificationChannel(channel);
        }

        Intent intent = new Intent(context, SplashActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_atlas)
                .setContentTitle("Keep your atlas growing")
                .setContentText("Take 5 minutes to review a topic or due flashcards today.")
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true);

        manager.notify(NOTIFICATION_ID, builder.build());
    }
}
