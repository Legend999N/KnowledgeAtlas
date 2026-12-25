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
import com.example.knowledgeatlas.utils.AttachmentUtils;
import com.example.knowledgeatlas.views.KnowledgeMapView;
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayList;
import java.util.List;

public class AtlasFragment extends Fragment {

    private static final String PREF_ATLAS = "atlas_prefs";
    private static final String KEY_MAP_CLEARED_PREFIX = "map_cleared_";

    private KnowledgeMapView mapView;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_atlas, container, false);
        
        mapView = view.findViewById(R.id.knowledge_map_view);
        mapView.setOnNodeClickListener(topic -> {
            Intent intent = new Intent(getActivity(), TopicDetailActivity.class);
            intent.putExtra(TopicDetailActivity.EXTRA_TOPIC_ID, topic.id);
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
        Context context = getContext();
        if (context == null) return;
        new AlertDialog.Builder(context)
                .setTitle("Delete Map")
                .setMessage("Are you sure you want to delete ALL nodes and reset your atlas?")
                .setPositiveButton("Delete All", (dialog, which) -> clearMap())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void clearMap() {
        Context context = getContext();
        String userId = FirebaseAuth.getInstance().getUid();
        if (context == null || userId == null) return;

        Context appContext = context.getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(appContext);
            List<Topic> all = db.topicDao().getAllTopics(userId);
            List<String> filesToCheck = new ArrayList<>();
            for (Topic t : all) {
                filesToCheck.addAll(AttachmentUtils.decodeLocalFiles(t.localFiles));
            }
            List<String> otherUsersFiles = db.topicDao().getOtherUsersLocalFiles(userId);
            for (Topic t : all) {
                db.topicDao().deleteTopic(t);
            }
            AttachmentUtils.deleteUnreferencedAttachments(appContext, filesToCheck, otherUsersFiles);
            appContext.getSharedPreferences(PREF_ATLAS, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_MAP_CLEARED_PREFIX + userId, true)
                    .apply();

            AppExecutors.getInstance().mainThread().execute(() -> {
                if (!isAdded() || getContext() == null) return;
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

        Context appContext = context.getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(appContext);
            if (db == null) return;

            String userId = FirebaseAuth.getInstance().getUid();
            if (userId == null) return;

            List<Topic> topics = db.topicDao().getAllTopics(userId);
            boolean mapCleared = appContext.getSharedPreferences(PREF_ATLAS, Context.MODE_PRIVATE)
                    .getBoolean(KEY_MAP_CLEARED_PREFIX + userId, false);

            // Seed sample data once unless the user explicitly cleared their map
            if (topics.isEmpty() && !mapCleared) {
                Topic root = new Topic("Knowledge Atlas", "Your knowledge universe.", "Welcome to Knowledge Atlas. Create topics to expand your atlas.", "", 1, null, userId);
                db.topicDao().insertTopic(root);

                // Re-fetch to get the root with its generated ID
                List<Topic> updatedTopics = db.topicDao().getAllTopics(userId);
                if (!updatedTopics.isEmpty()) {
                    int rootId = updatedTopics.get(0).id;
                    db.topicDao().insertTopic(new Topic("Android Core", "Activities, Fragments...", "Core components of Android.", "", 1, rootId, userId));
                    db.topicDao().insertTopic(new Topic("UI/UX", "Material 3, Animations...", "Designing great user experiences.", "", 1, rootId, userId));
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