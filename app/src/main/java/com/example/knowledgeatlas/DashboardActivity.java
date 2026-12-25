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
    private boolean hasLoadedOnce = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeUtils.applyTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);
        ThemeUtils.applySystemBarInsets(this);

        androidx.appcompat.widget.Toolbar toolbar = findViewById(R.id.toolbar_dashboard);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowTitleEnabled(false);
        }

        viewPager = findViewById(R.id.pager_dashboard);
        textNoTopics = findViewById(R.id.text_no_topics);

        loadTopics();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hasLoadedOnce) {
            loadTopics();
        }
    }

    private void loadTopics() {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;

        AppExecutors.getInstance().diskIO().execute(() -> {
            List<Topic> all = AppDatabase.getInstance(this).topicDao().getAllTopics(userId);
            List<Topic> nonRoots = new ArrayList<>();
            for (Topic t : all) {
                if (t.parentTopicId != null) {
                    nonRoots.add(t);
                }
            }

            AppExecutors.getInstance().mainThread().execute(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                hasLoadedOnce = true;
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
        com.example.knowledgeatlas.adapters.DashboardAdapter adapter = new com.example.knowledgeatlas.adapters.DashboardAdapter(topics, topic -> {
            android.content.Intent intent = new android.content.Intent(this, TopicDetailActivity.class);
            intent.putExtra(TopicDetailActivity.EXTRA_TOPIC_ID, topic.id);
            startActivity(intent);
        });
        viewPager.setAdapter(adapter);

        // Professional Page Transformer
        CompositePageTransformer transformer = new CompositePageTransformer();
        transformer.addTransformer(new MarginPageTransformer(40));
        transformer.addTransformer((page, position) -> {
            float r = 1 - Math.abs(position);
            page.setScaleY(0.85f + r * 0.15f);
            page.setAlpha(0.3f + r * 0.7f);
            page.setRotationY(position * -30);
            
            // Flipper depth effect
            page.setTranslationZ(r * 10);
        });

        viewPager.setPageTransformer(transformer);
        viewPager.setOffscreenPageLimit(3);
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }
}