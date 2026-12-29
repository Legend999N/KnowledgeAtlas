package com.example.knowledgeatlas.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.TopicDetailActivity;
import com.example.knowledgeatlas.adapters.TopicAdapter;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.MotionUtils;
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayList;
import java.util.List;

public class FavoritesFragment extends Fragment {

    private RecyclerView recyclerView;
    private View emptyState;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_favorites, container, false);

        recyclerView = view.findViewById(R.id.recycler_favorites);
        emptyState = view.findViewById(R.id.layout_favorites_empty);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));

        loadFavorites();

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        loadFavorites();
    }

    private void loadFavorites() {
        android.content.Context context = getContext();
        String userId = FirebaseAuth.getInstance().getUid();
        if (context == null || userId == null || recyclerView == null) return;

        android.content.Context appContext = context.getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            List<Topic> favorites = AppDatabase.getInstance(appContext).topicDao().getFavoriteTopics(userId);

            AppExecutors.getInstance().mainThread().execute(() -> {
                if (!isAdded() || recyclerView == null) return;
                if (favorites.isEmpty()) {
                    recyclerView.setVisibility(View.GONE);
                    if (emptyState != null) emptyState.setVisibility(View.VISIBLE);
                } else {
                    if (emptyState != null) emptyState.setVisibility(View.GONE);
                    recyclerView.setVisibility(View.VISIBLE);
                    TopicAdapter adapter = new TopicAdapter(favorites, topic -> {
                        if (getActivity() == null) return;
                        Intent intent = new Intent(getActivity(), TopicDetailActivity.class);
                        intent.putExtra(TopicDetailActivity.EXTRA_TOPIC_ID, topic.id);
                        startActivity(intent);
                    });
                    recyclerView.setAdapter(adapter);
                    MotionUtils.scheduleListStagger(recyclerView);
                }
            });
        });
    }
}