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
import com.google.firebase.auth.FirebaseAuth;

import java.util.List;

public class ProgressFragment extends Fragment {
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_progress, container, false);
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
            float totalProgress = 0;

            for (Topic t : topics) {
                if (t.isCompleted) completed++;
                totalProgress += t.progress;
            }

            int averagePercent = total > 0 ? (int)(totalProgress / total) : 0;

            int finalCompleted = completed;
            int finalTotal = total;
            AppExecutors.getInstance().mainThread().execute(() -> {
                View root = getView();
                if (!isAdded() || root == null) return;
                ((TextView) root.findViewById(R.id.text_progress_percent)).setText(averagePercent + "%");
                ((ProgressBar) root.findViewById(R.id.progress_overall)).setProgress(averagePercent);
                ((TextView) root.findViewById(R.id.text_topics_done_count)).setText(String.valueOf(finalCompleted));
                ((TextView) root.findViewById(R.id.text_total_topics_count)).setText(String.valueOf(finalTotal));
            });
        });
    }
}