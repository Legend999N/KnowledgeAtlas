package com.example.knowledgeatlas.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.widget.CompositePageTransformer;
import androidx.viewpager2.widget.MarginPageTransformer;
import androidx.viewpager2.widget.ViewPager2;

import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.TopicDetailActivity;
import com.example.knowledgeatlas.adapters.DashboardAdapter;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayList;
import java.util.List;

public class DashboardFragment extends Fragment {

    private ViewPager2 viewPager;
    private TextView textNoTopics;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.activity_dashboard, container, false);

        // Hide toolbar if it exists in the layout (reusing activity_dashboard)
        View toolbar = view.findViewById(R.id.toolbar_dashboard);
        if (toolbar != null) toolbar.setVisibility(View.GONE);

        viewPager = view.findViewById(R.id.pager_dashboard);
        textNoTopics = view.findViewById(R.id.text_no_topics);

        loadTopics();
        return view;
    }

    private void loadTopics() {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;

        AppExecutors.getInstance().diskIO().execute(() -> {
            if (getContext() == null) return;
            List<Topic> all = AppDatabase.getInstance(getContext()).topicDao().getAllTopics(userId);
            List<Topic> nonRoots = new ArrayList<>();
            for (Topic t : all) {
                if (t.parentTopicId != null) nonRoots.add(t);
            }

            AppExecutors.getInstance().mainThread().execute(() -> {
                if (isAdded()) {
                    if (nonRoots.isEmpty()) {
                        textNoTopics.setVisibility(View.VISIBLE);
                        viewPager.setVisibility(View.GONE);
                    } else {
                        textNoTopics.setVisibility(View.GONE);
                        viewPager.setVisibility(View.VISIBLE);
                        setupViewPager(nonRoots);
                    }
                }
            });
        });
    }

    private void setupViewPager(List<Topic> topics) {
        DashboardAdapter adapter = new DashboardAdapter(topics, new DashboardAdapter.OnTopicActionListener() {
            @Override
            public void onTopicClick(Topic topic) {
                Intent intent = new Intent(getActivity(), TopicDetailActivity.class);
                intent.putExtra(TopicDetailActivity.EXTRA_TOPIC_ID, topic.id);
                startActivity(intent);
            }

            @Override
            public void onProgressIncrement(Topic topic, int position) {
                // Unused legacy fragment kept compiling cleanly
            }

            @Override
            public void onMarkComplete(Topic topic, int position) {
                // Unused legacy fragment kept compiling cleanly
            }
        });
        viewPager.setAdapter(adapter);

        CompositePageTransformer transformer = new CompositePageTransformer();
        transformer.addTransformer(new MarginPageTransformer(40));
        transformer.addTransformer((page, position) -> {
            float r = 1 - Math.abs(position);
            page.setScaleY(0.85f + r * 0.15f);
            page.setAlpha(0.3f + r * 0.7f);
            page.setRotationY(position * -30);
            page.setTranslationZ(r * 10);
        });

        viewPager.setPageTransformer(transformer);
        viewPager.setOffscreenPageLimit(3);
    }
}