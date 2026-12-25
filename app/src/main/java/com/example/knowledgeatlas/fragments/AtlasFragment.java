package com.example.knowledgeatlas.fragments;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.example.knowledgeatlas.AddTopicActivity;
import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.TopicDetailActivity;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.AttachmentUtils;
import com.example.knowledgeatlas.views.KnowledgeMapView;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayList;
import java.util.List;

public class AtlasFragment extends Fragment {

    private static final String PREF_ATLAS = "atlas_prefs";
    private static final String KEY_MAP_CLEARED_PREFIX = "map_cleared_";
    private static final String KEY_GESTURE_HINT_DISMISSED = "gesture_hint_dismissed";

    private KnowledgeMapView mapView;
    private View fabRecenter;
    private View cardHint;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_atlas, container, false);

        mapView = view.findViewById(R.id.knowledge_map_view);
        fabRecenter = view.findViewById(R.id.fab_recenter);
        cardHint = view.findViewById(R.id.card_atlas_hint);

        mapView.setOnNodeClickListener(topic -> {
            if (getActivity() == null) return;
            Intent intent = new Intent(getActivity(), TopicDetailActivity.class);
            intent.putExtra(TopicDetailActivity.EXTRA_TOPIC_ID, topic.id);
            startActivity(intent);
        });
        mapView.setOnNodeLongClickListener(this::showNodeQuickActions);

        fabRecenter.setOnClickListener(v -> mapView.recenterView());

        view.findViewById(R.id.fab_add_node).setOnClickListener(v -> {
            if (getActivity() == null) return;
            Intent intent = new Intent(getActivity(), AddTopicActivity.class);
            startActivity(intent);
        });

        setupGestureHint(view);
        loadTopics();
        setHasOptionsMenu(true);

        return view;
    }

    private void setupGestureHint(@NonNull View root) {
        Context context = getContext();
        if (context == null || cardHint == null) return;
        SharedPreferences prefs = context.getSharedPreferences(PREF_ATLAS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(KEY_GESTURE_HINT_DISMISSED, false)) {
            cardHint.setVisibility(View.VISIBLE);
        }
        root.findViewById(R.id.button_dismiss_hint).setOnClickListener(v -> {
            prefs.edit().putBoolean(KEY_GESTURE_HINT_DISMISSED, true).apply();
            cardHint.animate()
                    .alpha(0f)
                    .setDuration(180L)
                    .withEndAction(() -> {
                        if (cardHint != null) {
                            cardHint.setVisibility(View.GONE);
                        }
                    })
                    .start();
        });
    }

    private void showNodeQuickActions(@NonNull Topic topic) {
        Context context = getContext();
        if (context == null || !isAdded()) return;

        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View sheetView = LayoutInflater.from(context).inflate(R.layout.bottom_sheet_node_actions, null);
        dialog.setContentView(sheetView);

        TextView titleText = sheetView.findViewById(R.id.text_sheet_topic_title);
        TextView progressText = sheetView.findViewById(R.id.text_sheet_topic_progress);
        MaterialButton btnToggleComplete = sheetView.findViewById(R.id.action_toggle_complete);

        titleText.setText(topic.title);
        boolean completed = topic.isCompleted || topic.progress >= 100;
        progressText.setText(completed ? "Completed (100%)" : "Progress: " + topic.progress + "%");
        btnToggleComplete.setText(completed ? "Mark In Progress" : "Mark Learned");

        sheetView.findViewById(R.id.action_open_details).setOnClickListener(v -> {
            dialog.dismiss();
            if (getActivity() == null) return;
            Intent intent = new Intent(getActivity(), TopicDetailActivity.class);
            intent.putExtra(TopicDetailActivity.EXTRA_TOPIC_ID, topic.id);
            startActivity(intent);
        });

        sheetView.findViewById(R.id.action_add_child).setOnClickListener(v -> {
            dialog.dismiss();
            if (getActivity() == null) return;
            Intent intent = new Intent(getActivity(), AddTopicActivity.class);
            intent.putExtra(AddTopicActivity.EXTRA_PARENT_TOPIC_ID, topic.id);
            startActivity(intent);
        });

        btnToggleComplete.setOnClickListener(v -> {
            dialog.dismiss();
            toggleTopicCompletion(topic, !completed);
        });

        sheetView.findViewById(R.id.action_edit_node).setOnClickListener(v -> {
            dialog.dismiss();
            if (getActivity() == null) return;
            Intent intent = new Intent(getActivity(), AddTopicActivity.class);
            intent.putExtra("EDIT_TOPIC_ID", topic.id);
            startActivity(intent);
        });

        sheetView.findViewById(R.id.action_delete_node).setOnClickListener(v -> {
            dialog.dismiss();
            confirmDeleteTopic(topic);
        });

        dialog.show();
    }

    private void toggleTopicCompletion(@NonNull Topic topic, boolean markCompleted) {
        Context context = getContext();
        if (context == null) return;
        Context appContext = context.getApplicationContext();

        AppExecutors.getInstance().diskIO().execute(() -> {
            topic.isCompleted = markCompleted;
            topic.progress = markCompleted ? 100 : 0;
            AppDatabase.getInstance(appContext).topicDao().updateTopic(topic);
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (!isAdded() || getContext() == null) return;
                Toast.makeText(
                        getContext(),
                        markCompleted ? "Topic completed!" : "Marked in progress",
                        Toast.LENGTH_SHORT
                ).show();
                loadTopics();
            });
        });
    }

    private void confirmDeleteTopic(@NonNull Topic topic) {
        Context context = getContext();
        if (context == null) return;
        new AlertDialog.Builder(context)
                .setTitle("Delete Topic")
                .setMessage("Delete \"" + topic.title + "\"? Its child topics will move up one level.")
                .setPositiveButton("Delete", (d, which) -> deleteTopic(topic))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteTopic(@NonNull Topic topic) {
        Context context = getContext();
        String userId = FirebaseAuth.getInstance().getUid();
        if (context == null || userId == null) return;
        Context appContext = context.getApplicationContext();
        List<String> filesToCheck = AttachmentUtils.decodeLocalFiles(topic.localFiles);

        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(appContext);
            List<String> otherFiles = db.topicDao().getOtherTopicLocalFiles(topic.id);
            db.topicDao().reparentChildren(topic.id, topic.parentTopicId, userId);
            db.topicDao().deleteTopic(topic);
            AttachmentUtils.deleteUnreferencedAttachments(appContext, filesToCheck, otherFiles);
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (!isAdded() || getContext() == null) return;
                Toast.makeText(getContext(), "Topic deleted", Toast.LENGTH_SHORT).show();
                loadTopics();
            });
        });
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
                    if (fabRecenter != null) {
                        fabRecenter.setVisibility(finalTopics.isEmpty() ? View.GONE : View.VISIBLE);
                    }
                    if (cardHint != null && finalTopics.isEmpty()) {
                        cardHint.setVisibility(View.GONE);
                    }
                }
            });
        });
    }
}
