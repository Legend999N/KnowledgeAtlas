package com.example.knowledgeatlas.widgets;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import androidx.annotation.NonNull;

import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.SplashActivity;
import com.example.knowledgeatlas.TopicDetailActivity;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.StudyTracker;
import com.google.firebase.auth.FirebaseAuth;

import java.util.List;

/**
 * Home-screen widget showing the user's next Continue Learning topic, progress bar,
 * and active streak with a 1-tap deep link straight into TopicDetailActivity.
 */
public class ContinueLearningWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        if (context == null || appWidgetIds == null || appWidgetIds.length == 0) {
            return;
        }
        final PendingResult pendingResult = goAsync();
        Context appContext = context.getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            try {
                WidgetData data = loadWidgetData(appContext);
                for (int widgetId : appWidgetIds) {
                    RemoteViews views = buildRemoteViews(appContext, data);
                    appWidgetManager.updateAppWidget(widgetId, views);
                }
            } finally {
                pendingResult.finish();
            }
        });
    }

    public static void refreshAllWidgets(@NonNull Context context) {
        Context appContext = context.getApplicationContext();
        AppWidgetManager manager = AppWidgetManager.getInstance(appContext);
        if (manager == null) return;
        int[] ids = manager.getAppWidgetIds(new ComponentName(appContext, ContinueLearningWidgetProvider.class));
        if (ids == null || ids.length == 0) return;

        AppExecutors.getInstance().diskIO().execute(() -> {
            WidgetData data = loadWidgetData(appContext);
            for (int id : ids) {
                manager.updateAppWidget(id, buildRemoteViews(appContext, data));
            }
        });
    }

    @NonNull
    private static WidgetData loadWidgetData(@NonNull Context context) {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) {
            return new WidgetData(-1, "Sign in to resume learning", 0, 0);
        }
        try {
            List<Topic> topics = AppDatabase.getInstance(context).topicDao().getAllTopics(userId);
            int lastId = StudyTracker.getLastVisitedTopicId(context, userId);
            Topic target = StudyTracker.findContinueLearningTopic(topics, lastId);
            StudyTracker.StreakStats streak = StudyTracker.getStreakStats(context, userId);
            if (target == null) {
                if (topics.isEmpty()) {
                    return new WidgetData(-1, "Create or import a roadmap", 0, streak.currentStreak);
                }
                return new WidgetData(-1, "All topics completed!", 100, streak.currentStreak);
            }
            int pct = target.isCompleted ? 100 : Math.max(0, Math.min(100, target.progress));
            String title = target.title != null && !target.title.trim().isEmpty()
                    ? target.title.trim()
                    : "Untitled topic";
            return new WidgetData(target.id, title, pct, streak.currentStreak);
        } catch (Exception ignored) {
            return new WidgetData(-1, "Open Knowledge Atlas", 0, 0);
        }
    }

    @NonNull
    private static RemoteViews buildRemoteViews(@NonNull Context context, @NonNull WidgetData data) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_continue_learning);
        views.setTextViewText(R.id.text_widget_topic_title, data.title);
        views.setTextViewText(R.id.text_widget_percent, data.progress + "%");
        views.setProgressBar(R.id.progress_widget, 100, data.progress, false);
        views.setTextViewText(
                R.id.text_widget_streak,
                data.streak == 1 ? "1d streak" : data.streak + "d streak"
        );

        Intent launchIntent;
        if (data.topicId != -1) {
            launchIntent = new Intent(context, TopicDetailActivity.class);
            launchIntent.putExtra(TopicDetailActivity.EXTRA_TOPIC_ID, data.topicId);
        } else {
            launchIntent = new Intent(context, SplashActivity.class);
        }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        int requestCode = data.topicId != -1 ? data.topicId : 0;
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                requestCode,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.widget_root, pendingIntent);
        return views;
    }

    private static final class WidgetData {
        final int topicId;
        final String title;
        final int progress;
        final int streak;

        WidgetData(int topicId, String title, int progress, int streak) {
            this.topicId = topicId;
            this.title = title;
            this.progress = progress;
            this.streak = streak;
        }
    }
}
