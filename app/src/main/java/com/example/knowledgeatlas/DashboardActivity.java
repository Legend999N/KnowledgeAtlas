package com.example.knowledgeatlas;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.viewpager2.widget.CompositePageTransformer;
import androidx.viewpager2.widget.MarginPageTransformer;
import androidx.viewpager2.widget.ViewPager2;

import com.example.knowledgeatlas.adapters.DashboardAdapter;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.StudyTracker;
import com.example.knowledgeatlas.utils.ThemeUtils;
import com.google.firebase.auth.FirebaseAuth;

import java.util.List;

public class DashboardActivity extends AppCompatActivity {

    private ViewPager2 viewPager;
    private View emptyState;
    private DashboardAdapter adapter;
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
        emptyState = findViewById(R.id.layout_dashboard_empty);

        findViewById(R.id.button_dashboard_add_topic).setOnClickListener(v ->
                startActivity(new Intent(this, AddTopicActivity.class)));

        CompositePageTransformer transformer = new CompositePageTransformer();
        transformer.addTransformer(new MarginPageTransformer(40));
        transformer.addTransformer((page, position) -> {
            float r = 1 - Math.abs(position);
            page.setScaleY(0.88f + r * 0.12f);
            page.setAlpha(0.4f + r * 0.6f);
            page.setRotationY(position * -22);
            page.setTranslationZ(r * 10);
        });
        viewPager.setPageTransformer(transformer);
        viewPager.setOffscreenPageLimit(3);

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
            List<Topic> topics = AppDatabase.getInstance(this).topicDao().getAllTopics(userId);
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                hasLoadedOnce = true;
                if (topics.isEmpty()) {
                    emptyState.setVisibility(View.VISIBLE);
                    viewPager.setVisibility(View.GONE);
                } else {
                    emptyState.setVisibility(View.GONE);
                    viewPager.setVisibility(View.VISIBLE);
                    setupViewPager(topics);
                }
            });
        });
    }

    private void setupViewPager(List<Topic> topics) {
        int currentItem = viewPager.getCurrentItem();
        adapter = new DashboardAdapter(topics, new DashboardAdapter.OnTopicActionListener() {
            @Override
            public void onTopicClick(Topic topic) {
                Intent intent = new Intent(DashboardActivity.this, TopicDetailActivity.class);
                intent.putExtra(TopicDetailActivity.EXTRA_TOPIC_ID, topic.id);
                startActivity(intent);
            }

            @Override
            public void onProgressIncrement(Topic topic, int position) {
                updateTopicProgress(topic, Math.min(100, topic.progress + 10), position);
            }

            @Override
            public void onMarkComplete(Topic topic, int position) {
                updateTopicProgress(topic, 100, position);
            }
        });
        viewPager.setAdapter(adapter);
        if (currentItem >= 0 && currentItem < topics.size()) {
            viewPager.setCurrentItem(currentItem, false);
        }
    }

    private void updateTopicProgress(Topic topic, int newProgress, int position) {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;

        topic.progress = newProgress;
        topic.isCompleted = (newProgress >= 100);
        if (adapter != null) {
            adapter.notifyItemChanged(position);
        }

        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase.getInstance(this).topicDao().updateTopic(topic);
            StudyTracker.recordStudyActivity(getApplicationContext(), userId);
        });
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }
}
