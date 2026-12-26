package com.example.knowledgeatlas.workers;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.example.knowledgeatlas.receivers.StudyReminderReceiver;

/**
 * Legacy WorkManager entry point kept so any pre-upgrade queued job delegates cleanly
 * to the AlarmManager-based {@link StudyReminderReceiver}.
 */
public class StudyReminderWorker extends Worker {

    public static final String CHANNEL_ID = StudyReminderReceiver.CHANNEL_ID;

    public StudyReminderWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        StudyReminderReceiver.handleReminderTrigger(getApplicationContext(), false);
        return Result.success();
    }
}
