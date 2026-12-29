package com.example.knowledgeatlas.fragments;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.MotionUtils;
import com.example.knowledgeatlas.utils.StudyTracker;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.firebase.auth.FirebaseAuth;

import java.util.List;

public class ProgressFragment extends Fragment {

    private boolean hasAnimatedEntrance = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_progress, container, false);
        MotionUtils.animateFadeRiseIn(view.findViewById(R.id.card_overall), 0L);
        MotionUtils.animateFadeRiseIn(view.findViewById(R.id.row_progress_counts), 45L);
        MotionUtils.animateFadeRiseIn(view.findViewById(R.id.card_streak), 90L);
        MotionUtils.animateFadeRiseIn(view.findViewById(R.id.row_milestones_top), 135L);
        MotionUtils.animateFadeRiseIn(view.findViewById(R.id.row_milestones_bottom), 180L);
        loadProgress();
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        loadProgress();
    }

    private void loadProgress() {
        Context context = getContext();
        String userId = FirebaseAuth.getInstance().getUid();
        if (context == null || userId == null) return;

        Context appContext = context.getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            List<Topic> topics = AppDatabase.getInstance(appContext).topicDao().getAllTopics(userId);
            int total = topics.size();
            int completed = 0;
            int totalFocusMinutes = 0;
            float totalProgress = 0;

            for (Topic t : topics) {
                totalFocusMinutes += Math.max(0, t.studyMinutes);
                if (t.isCompleted) {
                    completed++;
                    totalProgress += 100;
                } else {
                    totalProgress += Math.max(0, Math.min(100, t.progress));
                }
            }

            int averagePercent = total > 0 ? Math.round(totalProgress / total) : 0;
            int completedBranches = StudyTracker.countCompletedBranches(topics);
            StudyTracker.StreakStats streak = StudyTracker.getStreakStats(appContext, userId);

            int finalCompleted = completed;
            int finalTotal = total;
            int finalFocusMinutes = totalFocusMinutes;
            AppExecutors.getInstance().mainThread().execute(() -> {
                View root = getView();
                if (!isAdded() || root == null) return;

                TextView percentText = root.findViewById(R.id.text_progress_percent);
                TextView doneText = root.findViewById(R.id.text_topics_done_count);
                TextView totalText = root.findViewById(R.id.text_total_topics_count);
                ProgressBar progressBar = root.findViewById(R.id.progress_overall);
                MotionUtils.animateProgress(progressBar, averagePercent);
                if (!hasAnimatedEntrance) {
                    MotionUtils.animateCountUp(percentText, averagePercent, "%");
                    MotionUtils.animateCountUp(doneText, finalCompleted, "");
                    MotionUtils.animateCountUp(totalText, finalTotal, "");
                    hasAnimatedEntrance = true;
                } else {
                    percentText.setText(averagePercent + "%");
                    doneText.setText(String.valueOf(finalCompleted));
                    totalText.setText(String.valueOf(finalTotal));
                }

                TextView streakValue = root.findViewById(R.id.text_streak_value);
                TextView streakCaption = root.findViewById(R.id.text_streak_caption);
                TextView bestStreak = root.findViewById(R.id.text_best_streak);
                streakValue.setText(streak.currentStreak == 1 ? "1 day" : streak.currentStreak + " days");
                String caption = streak.studiedToday
                        ? "You studied today — nice momentum."
                        : "Pick up a topic whenever you're ready.";
                if (finalFocusMinutes > 0) {
                    caption += " • " + finalFocusMinutes + " min focused";
                }
                streakCaption.setText(caption);
                bestStreak.setText("Best: " + streak.bestStreak + "d");

                bindMilestone(
                        root,
                        R.id.card_milestone_first_step,
                        R.id.text_milestone_first_step,
                        finalTotal >= 1,
                        Math.min(finalTotal, 1) + " / 1 topic"
                );
                bindMilestone(
                        root,
                        R.id.card_milestone_note_builder,
                        R.id.text_milestone_note_builder,
                        finalCompleted >= 1,
                        Math.min(finalCompleted, 1) + " / 1 done"
                );
                bindMilestone(
                        root,
                        R.id.card_milestone_momentum,
                        R.id.text_milestone_momentum,
                        finalCompleted >= 5,
                        Math.min(finalCompleted, 5) + " / 5 done"
                );
                bindMilestone(
                        root,
                        R.id.card_milestone_branch,
                        R.id.text_milestone_branch,
                        completedBranches >= 1,
                        Math.min(completedBranches, 1) + " / 1 branch"
                );
            });
        });
    }

    private void bindMilestone(@NonNull View root, int cardId, int textId, boolean unlocked, String lockedText) {
        MaterialCardView card = root.findViewById(cardId);
        TextView status = root.findViewById(textId);
        int primaryColor = MaterialColors.getColor(root, androidx.appcompat.R.attr.colorPrimary);
        int surfaceColor = MaterialColors.getColor(root, com.google.android.material.R.attr.colorSurface);
        int surfaceVar = MaterialColors.getColor(root, com.google.android.material.R.attr.colorSurfaceVariant);
        int secondaryText = MaterialColors.getColor(root, android.R.attr.textColorSecondary);

        if (unlocked) {
            card.setCardBackgroundColor(surfaceVar);
            card.setStrokeColor(primaryColor);
            card.setStrokeWidth(getResources().getDimensionPixelSize(R.dimen.stroke_subtle));
            status.setText("✓ Unlocked");
            status.setTextColor(primaryColor);
        } else {
            card.setCardBackgroundColor(surfaceColor);
            card.setStrokeColor(surfaceVar);
            card.setStrokeWidth(getResources().getDimensionPixelSize(R.dimen.stroke_subtle));
            status.setText(lockedText);
            status.setTextColor(secondaryText);
        }
    }
}
