package com.example.knowledgeatlas.utils;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.knowledgeatlas.models.Topic;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Calendar;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class StudyTracker {

    private static final String PREF_NAME = "study_tracker_prefs";
    private static final String KEY_LAST_DAY_PREFIX = "last_day_";
    private static final String KEY_STREAK_PREFIX = "streak_";
    private static final String KEY_BEST_STREAK_PREFIX = "best_streak_";
    private static final String KEY_LAST_TOPIC_PREFIX = "last_topic_";

    private StudyTracker() {}

    public static void recordStudyActivity(@NonNull Context context, @NonNull String userId) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String todayKey = formatDay(0);
        String yesterdayKey = formatDay(-1);

        String lastDay = prefs.getString(KEY_LAST_DAY_PREFIX + userId, null);
        int currentStreak = prefs.getInt(KEY_STREAK_PREFIX + userId, 0);
        int bestStreak = prefs.getInt(KEY_BEST_STREAK_PREFIX + userId, 0);

        if (todayKey.equals(lastDay)) {
            if (currentStreak < 1) {
                currentStreak = 1;
            }
        } else if (yesterdayKey.equals(lastDay)) {
            currentStreak += 1;
        } else {
            currentStreak = 1;
        }
        if (currentStreak > bestStreak) {
            bestStreak = currentStreak;
        }

        prefs.edit()
                .putString(KEY_LAST_DAY_PREFIX + userId, todayKey)
                .putInt(KEY_STREAK_PREFIX + userId, currentStreak)
                .putInt(KEY_BEST_STREAK_PREFIX + userId, bestStreak)
                .apply();
        com.example.knowledgeatlas.widgets.ContinueLearningWidgetProvider.refreshAllWidgets(context);
    }

    public static void recordLastVisitedTopic(@NonNull Context context, @NonNull String userId, int topicId) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_LAST_TOPIC_PREFIX + userId, topicId)
                .apply();
        com.example.knowledgeatlas.widgets.ContinueLearningWidgetProvider.refreshAllWidgets(context);
    }

    public static int getLastVisitedTopicId(@NonNull Context context, @NonNull String userId) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_LAST_TOPIC_PREFIX + userId, -1);
    }

    public static StreakStats getStreakStats(@NonNull Context context, @NonNull String userId) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String lastDay = prefs.getString(KEY_LAST_DAY_PREFIX + userId, null);
        int savedStreak = prefs.getInt(KEY_STREAK_PREFIX + userId, 0);
        int bestStreak = prefs.getInt(KEY_BEST_STREAK_PREFIX + userId, 0);

        String todayKey = formatDay(0);
        String yesterdayKey = formatDay(-1);
        boolean studiedToday = todayKey.equals(lastDay);
        int activeStreak = (studiedToday || yesterdayKey.equals(lastDay)) ? savedStreak : 0;

        return new StreakStats(activeStreak, bestStreak, studiedToday);
    }

    public static BranchRollup computeBranchRollup(@NonNull List<Topic> allTopics, @NonNull Topic root) {
        Map<Integer, List<Topic>> childrenMap = buildChildrenMap(allTopics);
        Set<Integer> visited = new HashSet<>();
        Deque<Topic> queue = new ArrayDeque<>();
        queue.add(root);
        visited.add(root.id);

        int descendantCount = 0;
        int totalProgress = 0;
        int count = 0;
        boolean allCompleted = true;

        while (!queue.isEmpty()) {
            Topic current = queue.removeFirst();
            int clamped = Math.max(0, Math.min(100, current.progress));
            if (current.isCompleted) {
                clamped = 100;
            } else {
                allCompleted = false;
            }
            totalProgress += clamped;
            count++;

            List<Topic> children = childrenMap.get(current.id);
            if (children != null) {
                for (Topic child : children) {
                    if (visited.add(child.id)) {
                        descendantCount++;
                        queue.addLast(child);
                    }
                }
            }
        }

        int avgProgress = count > 0 ? Math.round(totalProgress / (float) count) : 0;
        return new BranchRollup(descendantCount, avgProgress, allCompleted);
    }

    public static int countCompletedBranches(@NonNull List<Topic> allTopics) {
        int completedBranches = 0;
        for (Topic topic : allTopics) {
            if (topic.parentTopicId == null) {
                BranchRollup rollup = computeBranchRollup(allTopics, topic);
                if (rollup.descendantCount > 0 && rollup.allCompleted) {
                    completedBranches++;
                }
            }
        }
        return completedBranches;
    }

    @Nullable
    public static Topic findContinueLearningTopic(@NonNull List<Topic> allTopics, int lastVisitedTopicId) {
        if (lastVisitedTopicId != -1) {
            for (Topic t : allTopics) {
                if (t.id == lastVisitedTopicId && !t.isCompleted && t.progress < 100) {
                    return t;
                }
            }
        }
        Topic bestInProgress = null;
        Topic firstIncomplete = null;
        for (Topic t : allTopics) {
            if (t.isCompleted || t.progress >= 100) {
                continue;
            }
            if (firstIncomplete == null) {
                firstIncomplete = t;
            }
            if (t.progress > 0 && (bestInProgress == null || t.progress > bestInProgress.progress)) {
                bestInProgress = t;
            }
        }
        return bestInProgress != null ? bestInProgress : firstIncomplete;
    }

    private static Map<Integer, List<Topic>> buildChildrenMap(@NonNull List<Topic> allTopics) {
        Map<Integer, List<Topic>> map = new HashMap<>();
        for (Topic t : allTopics) {
            if (t.parentTopicId != null) {
                List<Topic> list = map.get(t.parentTopicId);
                if (list == null) {
                    list = new java.util.ArrayList<>();
                    map.put(t.parentTopicId, list);
                }
                list.add(t);
            }
        }
        return map;
    }

    private static String formatDay(int dayOffset) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, dayOffset);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime());
    }

    public static final class StreakStats {
        public final int currentStreak;
        public final int bestStreak;
        public final boolean studiedToday;

        StreakStats(int currentStreak, int bestStreak, boolean studiedToday) {
            this.currentStreak = currentStreak;
            this.bestStreak = bestStreak;
            this.studiedToday = studiedToday;
        }
    }

    public static final class BranchRollup {
        public final int descendantCount;
        public final int averageProgress;
        public final boolean allCompleted;

        BranchRollup(int descendantCount, int averageProgress, boolean allCompleted) {
            this.descendantCount = descendantCount;
            this.averageProgress = averageProgress;
            this.allCompleted = allCompleted;
        }
    }
}
