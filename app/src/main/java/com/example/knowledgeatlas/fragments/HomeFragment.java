package com.example.knowledgeatlas.fragments;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.knowledgeatlas.AddTopicActivity;
import com.example.knowledgeatlas.ImportRoadmapActivity;
import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.TopicDetailActivity;
import com.example.knowledgeatlas.adapters.CategoryAdapter;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Category;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.MotionUtils;
import com.example.knowledgeatlas.utils.StudyTracker;
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayList;
import java.util.List;

public class HomeFragment extends Fragment {

    private RecyclerView recyclerView;
    private View emptyState;
    private View continueCard;
    private TextView continueTitle;
    private TextView continuePercent;
    private ProgressBar continueProgress;
    private boolean hasAnimatedEntrance = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_home, container, false);
        recyclerView = view.findViewById(R.id.recycler_view_categories);
        emptyState = view.findViewById(R.id.layout_home_empty);
        continueCard = view.findViewById(R.id.card_continue_learning);
        continueTitle = view.findViewById(R.id.text_continue_title);
        continuePercent = view.findViewById(R.id.text_continue_percent);
        continueProgress = view.findViewById(R.id.progress_continue);

        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        View btnCreate = view.findViewById(R.id.button_home_create_first);
        View btnImport = view.findViewById(R.id.button_home_import_roadmap);
        MotionUtils.attachPressFeedback(continueCard, btnCreate, btnImport);
        btnCreate.setOnClickListener(v -> {
            if (getActivity() == null) return;
            startActivity(new Intent(getActivity(), AddTopicActivity.class));
        });
        btnImport.setOnClickListener(v -> {
            if (getActivity() == null) return;
            startActivity(new Intent(getActivity(), ImportRoadmapActivity.class));
        });

        loadCategories();

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        loadCategories();
    }

    private void loadCategories() {
        Context context = getContext();
        String userId = FirebaseAuth.getInstance().getUid();
        if (context == null || userId == null) return;

        Context appContext = context.getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(appContext);
            if (db == null) return;

            List<Topic> allTopics = db.topicDao().getAllTopics(userId);
            List<Category> displayCategories = new ArrayList<>();

            for (Topic topic : allTopics) {
                if (topic.parentTopicId == null) {
                    StudyTracker.BranchRollup rollup = StudyTracker.computeBranchRollup(allTopics, topic);
                    Category cat = new Category(topic.title, "default_icon", rollup.descendantCount, rollup.averageProgress, userId);
                    cat.id = topic.id;
                    displayCategories.add(cat);
                }
            }

            int lastVisitedId = StudyTracker.getLastVisitedTopicId(appContext, userId);
            Topic continueTopic = StudyTracker.findContinueLearningTopic(allTopics, lastVisitedId);

            AppExecutors.getInstance().mainThread().execute(() -> {
                if (!isAdded() || recyclerView == null) return;

                if (continueTopic != null) {
                    int pct = continueTopic.isCompleted ? 100 : Math.max(0, Math.min(100, continueTopic.progress));
                    continueTitle.setText(continueTopic.title);
                    continuePercent.setText(pct + "%");
                    if (continueCard.getVisibility() != View.VISIBLE) {
                        continueCard.setVisibility(View.VISIBLE);
                        MotionUtils.animateFadeRiseIn(continueCard, 40L);
                    }
                    MotionUtils.animateProgress(continueProgress, pct);
                    continueCard.setOnClickListener(v -> {
                        if (getActivity() == null) return;
                        Intent intent = new Intent(getActivity(), TopicDetailActivity.class);
                        intent.putExtra(TopicDetailActivity.EXTRA_TOPIC_ID, continueTopic.id);
                        startActivity(intent);
                    });
                } else {
                    continueCard.setVisibility(View.GONE);
                }

                if (displayCategories.isEmpty()) {
                    recyclerView.setVisibility(View.GONE);
                    emptyState.setVisibility(View.VISIBLE);
                    if (!hasAnimatedEntrance) {
                        MotionUtils.animateFadeRiseIn(emptyState, 60L);
                        hasAnimatedEntrance = true;
                    }
                } else {
                    emptyState.setVisibility(View.GONE);
                    recyclerView.setVisibility(View.VISIBLE);
                    CategoryAdapter adapter = new CategoryAdapter(displayCategories, category -> {
                        if (getActivity() == null) return;
                        Intent intent = new Intent(getActivity(), TopicDetailActivity.class);
                        intent.putExtra(TopicDetailActivity.EXTRA_TOPIC_ID, category.id);
                        startActivity(intent);
                    });
                    recyclerView.setAdapter(adapter);
                    if (!hasAnimatedEntrance) {
                        MotionUtils.scheduleListStagger(recyclerView);
                        hasAnimatedEntrance = true;
                    }
                }
            });
        });
    }
}
