package com.example.knowledgeatlas;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.viewpager2.widget.CompositePageTransformer;
import androidx.viewpager2.widget.MarginPageTransformer;
import androidx.viewpager2.widget.ViewPager2;

import com.example.knowledgeatlas.adapters.TopicAdapter;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.ThemeUtils;
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayList;
import java.util.List;

public class DashboardActivity extends AppCompatActivity {

    private ViewPager2 viewPager;
    private TextView textNoTopics;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeUtils.applyTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);

        viewPager = findViewById(R.id.pager_dashboard);
        textNoTopics = findViewById(R.id.text_no_topics);

        loadTopics();
    }

    private void loadTopics() {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;

        AppExecutors.getInstance().diskIO().execute(() -> {
            List<Topic> all = AppDatabase.getInstance(this).topicDao().getAllTopics(userId);
            List<Topic> nonRoots = new ArrayList<>();
            for (Topic t : all) {
                if (t.parentTopicId != null) nonRoots.add(t);
            }

            AppExecutors.getInstance().mainThread().execute(() -> {
                if (nonRoots.isEmpty()) {
                    textNoTopics.setVisibility(View.VISIBLE);
                    viewPager.setVisibility(View.GONE);
                } else {
                    textNoTopics.setVisibility(View.GONE);
                    viewPager.setVisibility(View.VISIBLE);
                    setupViewPager(nonRoots);
                }
            });
        });
    }

    private void setupViewPager(List<Topic> topics) {
        TopicAdapter adapter = new TopicAdapter(topics, topic -> {
            // Optional: Click to see detail
        });
        viewPager.setAdapter(adapter);

        // Flipper / Professional Page Transformer
        CompositePageTransformer transformer = new CompositePageTransformer();
        transformer.addTransformer(new MarginPageTransformer(40));
        transformer.addTransformer((page, position) -> {
            float r = 1 - Math.abs(position);
            page.setScaleY(0.85f + r * 0.15f);
            page.setAlpha(0.5f + r * 0.5f);
            page.setRotationY(position * -30);
        });

        viewPager.setPageTransformer(transformer);
    }
}