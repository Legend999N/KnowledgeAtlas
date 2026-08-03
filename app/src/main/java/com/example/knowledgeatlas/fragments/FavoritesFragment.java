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
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayList;
import java.util.List;

public class FavoritesFragment extends Fragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_favorites, container, false);

        RecyclerView recyclerView = view.findViewById(R.id.recycler_favorites);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));

        loadFavorites(recyclerView);

        return view;
    }

    private void loadFavorites(RecyclerView recyclerView) {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;

        AppExecutors.getInstance().diskIO().execute(() -> {
            List<Topic> favorites = AppDatabase.getInstance(getContext()).topicDao().getFavoriteTopics(userId);
            
            AppExecutors.getInstance().mainThread().execute(() -> {
                TopicAdapter adapter = new TopicAdapter(favorites, topic -> {
                    Intent intent = new Intent(getActivity(), TopicDetailActivity.class);
                    intent.putExtra("TOPIC_TITLE", topic.title);
                    startActivity(intent);
                });
                recyclerView.setAdapter(adapter);
            });
        });
    }
}