package com.example.knowledgeatlas.fragments;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.knowledgeatlas.AddTopicActivity;
import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.TopicDetailActivity;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.views.KnowledgeMapView;
import com.google.firebase.auth.FirebaseAuth;

import java.util.List;

public class AtlasFragment extends Fragment {

    private KnowledgeMapView mapView;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_atlas, container, false);
        
        mapView = view.findViewById(R.id.knowledge_map_view);
        mapView.setOnNodeClickListener(topic -> {
            Intent intent = new Intent(getActivity(), TopicDetailActivity.class);
            intent.putExtra("TOPIC_TITLE", topic.title);
            startActivity(intent);
        });

        view.findViewById(R.id.fab_add_node).setOnClickListener(v -> {
            Intent intent = new Intent(getActivity(), AddTopicActivity.class);
            startActivity(intent);
        });

        loadTopics();

        setHasOptionsMenu(true);

        return view;
    }

    @Override
    public void onCreateOptionsMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        inflater.inflate(R.menu.menu_atlas, menu);
        super.onCreateOptionsMenu(menu, inflater);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_delete_map) {
            showDeleteMapConfirmation();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void showDeleteMapConfirmation() {
        new AlertDialog.Builder(getContext())
                .setTitle("Delete Map")
                .setMessage("Are you sure you want to delete ALL nodes and reset your atlas?")
                .setPositiveButton("Delete All", (dialog, which) -> clearMap())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void clearMap() {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;

        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(getContext());
            List<Topic> all = db.topicDao().getAllTopics(userId);
            for (Topic t : all) {
                db.topicDao().deleteTopic(t);
            }
            AppExecutors.getInstance().mainThread().execute(() -> {
                Toast.makeText(getContext(), "Map cleared", Toast.LENGTH_SHORT).show();
                loadTopics();
            });
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        loadTopics();
    }

    private void loadTopics() {
        Context context = getContext();
        if (context == null) return;

        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(context);
            if (db == null) return;
            
            String userId = FirebaseAuth.getInstance().getUid();
            if (userId == null) return;
            
            List<Topic> topics = db.topicDao().getAllTopics(userId);
            
            // Seed sample data if empty
            if (topics.isEmpty()) {
                Topic root = new Topic("MindVerse Atlas", "Your knowledge universe.", "Welcome to MindVerse. Create topics to expand your atlas.", "https://mindverse.io", 1, null, userId);
                db.topicDao().insertTopic(root);
                
                // Re-fetch to get the root with its generated ID
                List<Topic> updatedTopics = db.topicDao().getAllTopics(userId);
                if (!updatedTopics.isEmpty()) {
                    int rootId = updatedTopics.get(0).id;
                    db.topicDao().insertTopic(new Topic("Android Core", "Activities, Fragments...", "Core components of Android.", "developer.android.com", 1, rootId, userId));
                    db.topicDao().insertTopic(new Topic("UI/UX", "Material 3, Animations...", "Designing great user experiences.", "material.io", 1, rootId, userId));
                    topics = db.topicDao().getAllTopics(userId);
                }
            }

            List<Topic> finalTopics = topics;
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (mapView != null && isAdded()) {
                    mapView.setTopics(finalTopics);
                }
            });
        });
    }
}