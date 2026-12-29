package com.example.knowledgeatlas.fragments;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.MenuHost;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;

import com.example.knowledgeatlas.AddTopicActivity;
import com.example.knowledgeatlas.ImportRoadmapActivity;
import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.TopicDetailActivity;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.AttachmentUtils;
import com.example.knowledgeatlas.utils.ExportUtils;
import com.example.knowledgeatlas.utils.MotionUtils;
import com.example.knowledgeatlas.utils.StudyTracker;
import com.example.knowledgeatlas.views.KnowledgeMapView;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class AtlasFragment extends Fragment {

    public static final String PREF_ATLAS = "atlas_prefs";
    private static final String KEY_MAP_CLEARED_PREFIX = "map_cleared_";
    private static final String KEY_GESTURE_HINT_DISMISSED = "gesture_hint_dismissed";
    public static final String KEY_LAYOUT_MODE_PREFIX = "layout_mode_";
    public static final String KEY_COLLAPSED_PREFIX = "collapsed_ids_";
    public static final String KEY_SELECTED_ROOT_PREFIX = "selected_root_";
    private static final String KEY_SESSION_CAMERA_PREFIX = "session_cam_";
    public static final String KEY_AUTO_COLLAPSE = "auto_collapse_large_maps";
    public static final String KEY_SHOW_PRIORITY_BADGES = "show_priority_badges";
    public static final String KEY_WRAP_LABELS = "wrap_map_labels";
    private static final int AUTO_COLLAPSE_THRESHOLD = 20;
    private static final int ROOT_FILTER_ALL = -1;

    private KnowledgeMapView mapView;
    private View fabRecenter;
    private View cardHint;
    private View scrollSessions;
    private ChipGroup chipGroupSessions;
    private Chip chipLayoutToggle;
    private Chip chipToggleBranches;
    private TextView textPriorityLegend;
    private List<Topic> allLoadedTopics = new ArrayList<>();
    private List<Topic> availableRoots = new ArrayList<>();
    private int selectedRootId = ROOT_FILTER_ALL;
    private boolean suppressSessionListener = false;
    @Nullable
    private String pendingExportContent;

    private final ActivityResultLauncher<String> saveJsonLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument(ExportUtils.MIME_JSON), this::writePendingExport);

    private final ActivityResultLauncher<String> saveMarkdownLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument(ExportUtils.MIME_MARKDOWN), this::writePendingExport);

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_atlas, container, false);

        mapView = view.findViewById(R.id.knowledge_map_view);
        fabRecenter = view.findViewById(R.id.fab_recenter);
        cardHint = view.findViewById(R.id.card_atlas_hint);
        scrollSessions = view.findViewById(R.id.scroll_sessions);
        chipGroupSessions = view.findViewById(R.id.chip_group_sessions);
        chipLayoutToggle = view.findViewById(R.id.chip_layout_toggle);
        chipToggleBranches = view.findViewById(R.id.chip_toggle_branches);
        textPriorityLegend = view.findViewById(R.id.text_priority_legend);

        String userId = FirebaseAuth.getInstance().getUid();
        Context context = getContext();
        if (context != null && userId != null) {
            SharedPreferences prefs = context.getSharedPreferences(PREF_ATLAS, Context.MODE_PRIVATE);
            selectedRootId = prefs.getInt(KEY_SELECTED_ROOT_PREFIX + userId, ROOT_FILTER_ALL);
            int savedMode = getSessionLayoutMode(prefs, userId, selectedRootId);
            mapView.setLayoutMode(savedMode);
            mapView.setShowPriorityBadges(prefs.getBoolean(KEY_SHOW_PRIORITY_BADGES, true));
            mapView.setWrapLabelsEnabled(prefs.getBoolean(KEY_WRAP_LABELS, true));
        }
        updateLayoutToggleLabel();

        chipLayoutToggle.setOnClickListener(v -> {
            int curMode = mapView.getLayoutMode();
            int nextMode;
            if (curMode == KnowledgeMapView.LAYOUT_RADIAL) {
                nextMode = KnowledgeMapView.LAYOUT_VERTICAL_SPINE;
            } else if (curMode == KnowledgeMapView.LAYOUT_VERTICAL_SPINE) {
                nextMode = KnowledgeMapView.LAYOUT_GLOBE_3D;
            } else {
                nextMode = KnowledgeMapView.LAYOUT_RADIAL;
            }
            mapView.setLayoutMode(nextMode);
            updateLayoutToggleLabel();
            String uid = FirebaseAuth.getInstance().getUid();
            if (getContext() != null && uid != null) {
                SharedPreferences.Editor ed = getContext().getSharedPreferences(PREF_ATLAS, Context.MODE_PRIVATE).edit();
                if (selectedRootId != ROOT_FILTER_ALL) {
                    ed.putInt(KEY_LAYOUT_MODE_PREFIX + uid + "_" + selectedRootId, nextMode);
                } else {
                    ed.putInt(KEY_LAYOUT_MODE_PREFIX + uid, nextMode);
                }
                ed.apply();
            }
        });

        chipToggleBranches.setOnClickListener(v -> {
            if (mapView.hasCollapsedBranches()) {
                mapView.expandAll();
            } else {
                mapView.collapseSubBranches();
            }
            updateBranchChip();
        });

        mapView.setOnCollapseChangeListener(collapsedIds -> {
            persistCollapsedIds(collapsedIds);
            updateBranchChip();
        });

        mapView.setOnNodeClickListener(topic -> {
            if (getActivity() == null) return;
            Intent intent = new Intent(getActivity(), TopicDetailActivity.class);
            intent.putExtra(TopicDetailActivity.EXTRA_TOPIC_ID, topic.id);
            startActivity(intent);
        });
        mapView.setOnNodeLongClickListener(this::showNodeQuickActions);

        fabRecenter.setOnClickListener(v -> mapView.recenterView());

        View fabAdd = view.findViewById(R.id.fab_add_node);
        MotionUtils.attachPressFeedback(fabRecenter, fabAdd, chipLayoutToggle, chipToggleBranches);
        fabAdd.setOnClickListener(v -> {
            if (getActivity() == null) return;
            Intent intent = new Intent(getActivity(), AddTopicActivity.class);
            // Add inside the active root session by default so topics stay organized in that map
            if (selectedRootId != ROOT_FILTER_ALL) {
                intent.putExtra(AddTopicActivity.EXTRA_PARENT_TOPIC_ID, selectedRootId);
            }
            startActivity(intent);
        });

        setupGestureHint(view);
        loadTopics();

        MenuHost menuHost = requireActivity();
        menuHost.addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.menu_atlas, menu);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                int itemId = menuItem.getItemId();
                if (itemId == R.id.action_import_roadmap) {
                    if (getActivity() != null) {
                        startActivity(new Intent(getActivity(), ImportRoadmapActivity.class));
                    }
                    return true;
                }
                if (itemId == R.id.action_export_atlas) {
                    showExportDialog(null, "Knowledge Atlas");
                    return true;
                }
                if (itemId == R.id.action_delete_session) {
                    showDeleteCurrentSessionConfirmation();
                    return true;
                }
                if (itemId == R.id.action_delete_map) {
                    showDeleteMapConfirmation();
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        return view;
    }

    private void setupGestureHint(@NonNull View root) {
        Context context = getContext();
        if (context == null || cardHint == null) return;
        SharedPreferences prefs = context.getSharedPreferences(PREF_ATLAS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(KEY_GESTURE_HINT_DISMISSED, false)) {
            cardHint.setVisibility(View.VISIBLE);
            MotionUtils.animateFadeRiseIn(cardHint, 180L);
        }
        root.findViewById(R.id.button_dismiss_hint).setOnClickListener(v -> {
            prefs.edit().putBoolean(KEY_GESTURE_HINT_DISMISSED, true).apply();
            cardHint.animate()
                    .alpha(0f)
                    .translationY(16f)
                    .setDuration(180L)
                    .withEndAction(() -> {
                        if (cardHint != null) {
                            cardHint.setVisibility(View.GONE);
                            cardHint.setTranslationY(0f);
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
        String progressLabel = completed ? "Completed (100%)" : "Progress: " + topic.progress + "%";
        if (topic.priority != null && !Topic.PRIORITY_NONE.equals(topic.priority)) {
            String pretty = topic.priority.substring(0, 1).toUpperCase(java.util.Locale.ROOT)
                    + topic.priority.substring(1);
            progressLabel += " • " + pretty;
        }
        progressText.setText(progressLabel);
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

        sheetView.findViewById(R.id.action_export_branch).setOnClickListener(v -> {
            dialog.dismiss();
            showExportDialog(topic.id, topic.title != null ? topic.title : "Branch");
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
            if (markCompleted && topic.userId != null) {
                StudyTracker.recordStudyActivity(appContext, topic.userId);
            }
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

    private void showExportDialog(@Nullable Integer rootTopicId, @NonNull String label) {
        Context context = getContext();
        String userId = FirebaseAuth.getInstance().getUid();
        if (context == null || userId == null) return;

        String[] options = new String[]{
                "Save .atlas.json (Backup / Shareable)",
                "Save Markdown (.md)",
                "Share .atlas.json",
                "Share Markdown (.md)"
        };
        new AlertDialog.Builder(context)
                .setTitle(rootTopicId == null ? "Export Atlas" : "Export \"" + label + "\"")
                .setItems(options, (d, which) -> runExport(rootTopicId, label, which))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void runExport(@Nullable Integer rootTopicId, @NonNull String label, int mode) {
        Context context = getContext();
        String userId = FirebaseAuth.getInstance().getUid();
        if (context == null || userId == null) return;
        Context appContext = context.getApplicationContext();

        AppExecutors.getInstance().diskIO().execute(() -> {
            List<Topic> allTopics = AppDatabase.getInstance(appContext).topicDao().getAllTopics(userId);
            if (allTopics.isEmpty()) {
                AppExecutors.getInstance().mainThread().execute(() -> {
                    if (isAdded() && getContext() != null) {
                        Toast.makeText(getContext(), "No topics to export yet.", Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }
            boolean isJson = (mode == 0 || mode == 2);
            boolean isShare = (mode == 2 || mode == 3);
            String slug = ExportUtils.sanitizeExportBaseName(label);
            String fileName = slug + (isJson ? ".atlas.json" : ".md");
            String content = isJson
                    ? ExportUtils.buildAtlasJson(label, "Exported from Knowledge Atlas", allTopics, rootTopicId)
                    : ExportUtils.buildMarkdown(label, allTopics, rootTopicId);

            AppExecutors.getInstance().mainThread().execute(() -> {
                if (!isAdded() || getContext() == null) return;
                if (isShare) {
                    ExportUtils.shareExport(
                            getContext(),
                            "Share " + label,
                            fileName,
                            isJson ? ExportUtils.MIME_JSON : ExportUtils.MIME_MARKDOWN,
                            content
                    );
                } else {
                    pendingExportContent = content;
                    if (isJson) {
                        saveJsonLauncher.launch(fileName);
                    } else {
                        saveMarkdownLauncher.launch(fileName);
                    }
                }
            });
        });
    }

    private void writePendingExport(@Nullable Uri uri) {
        String content = pendingExportContent;
        pendingExportContent = null;
        Context context = getContext();
        if (uri == null || content == null || context == null) return;
        Context appContext = context.getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            try {
                ExportUtils.writeTextToUri(appContext, uri, content);
                AppExecutors.getInstance().mainThread().execute(() -> {
                    if (isAdded() && getContext() != null) {
                        Toast.makeText(getContext(), "Export saved!", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                AppExecutors.getInstance().mainThread().execute(() -> {
                    if (isAdded() && getContext() != null) {
                        Toast.makeText(getContext(), "Export failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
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
            db.flashcardDao().deleteFlashcardsForTopic(topic.id, userId);
            db.quizDao().deleteQuestionsForTopic(topic.id, userId);
            db.topicDao().deleteTopic(topic);
            AttachmentUtils.deleteUnreferencedAttachments(appContext, filesToCheck, otherFiles);
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (!isAdded() || getContext() == null) return;
                Toast.makeText(getContext(), "Topic deleted", Toast.LENGTH_SHORT).show();
                loadTopics();
            });
        });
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
            db.flashcardDao().deleteAllForUser(userId);
            db.quizDao().deleteAllForUser(userId);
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

    private void showDeleteCurrentSessionConfirmation() {
        Context context = getContext();
        String userId = FirebaseAuth.getInstance().getUid();
        if (context == null || userId == null || selectedRootId == ROOT_FILTER_ALL) {
            Toast.makeText(context, "No active map session to delete.", Toast.LENGTH_SHORT).show();
            return;
        }
        String sessionName = "this map";
        for (Topic r : availableRoots) {
            if (r.id == selectedRootId && r.title != null) {
                sessionName = "\"" + r.title + "\"";
                break;
            }
        }
        int rootToDelete = selectedRootId;
        List<Topic> subtree = filterByRoot(allLoadedTopics, rootToDelete);
        new AlertDialog.Builder(context)
                .setTitle("Delete Current Map")
                .setMessage("Delete " + sessionName + " and all " + subtree.size() + " topics inside this session?")
                .setPositiveButton("Delete Map", (dialog, which) -> deleteSessionSubtree(rootToDelete, subtree))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteSessionSubtree(int rootId, @NonNull List<Topic> subtree) {
        Context context = getContext();
        String userId = FirebaseAuth.getInstance().getUid();
        if (context == null || userId == null || subtree.isEmpty()) return;
        Context appContext = context.getApplicationContext();

        Set<Integer> deletingIds = new HashSet<>();
        List<String> filesToCheck = new ArrayList<>();
        for (Topic t : subtree) {
            deletingIds.add(t.id);
            filesToCheck.addAll(AttachmentUtils.decodeLocalFiles(t.localFiles));
        }

        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(appContext);
            List<String> remainingFiles = new ArrayList<>(db.topicDao().getOtherUsersLocalFiles(userId));
            for (Topic t : db.topicDao().getAllTopics(userId)) {
                if (!deletingIds.contains(t.id) && t.localFiles != null && !t.localFiles.isEmpty()) {
                    remainingFiles.add(t.localFiles);
                }
            }
            for (Topic t : subtree) {
                db.flashcardDao().deleteFlashcardsForTopic(t.id, userId);
                db.quizDao().deleteQuestionsForTopic(t.id, userId);
                db.topicDao().deleteTopic(t);
            }
            AttachmentUtils.deleteUnreferencedAttachments(appContext, filesToCheck, remainingFiles);
            SharedPreferences prefs = appContext.getSharedPreferences(PREF_ATLAS, Context.MODE_PRIVATE);
            SharedPreferences.Editor ed = prefs.edit();
            ed.remove(KEY_COLLAPSED_PREFIX + userId + "_" + rootId);
            ed.remove(KEY_LAYOUT_MODE_PREFIX + userId + "_" + rootId);
            ed.remove(KEY_SESSION_CAMERA_PREFIX + userId + "_" + rootId);
            if (db.topicDao().getAllTopics(userId).isEmpty()) {
                ed.putBoolean(KEY_MAP_CLEARED_PREFIX + userId, true);
                ed.remove(KEY_SELECTED_ROOT_PREFIX + userId);
            } else {
                ed.remove(KEY_SELECTED_ROOT_PREFIX + userId);
            }
            ed.apply();

            AppExecutors.getInstance().mainThread().execute(() -> {
                if (!isAdded() || getContext() == null) return;
                if (mapView != null) mapView.resetSessionLayout();
                Toast.makeText(getContext(), "Map session deleted", Toast.LENGTH_SHORT).show();
                loadTopics();
            });
        });
    }

    @Override
    public void onPause() {
        persistActiveCamera();
        super.onPause();
    }

    private void persistActiveCamera() {
        Context context = getContext();
        String userId = FirebaseAuth.getInstance().getUid();
        if (context == null || userId == null || mapView == null || selectedRootId == ROOT_FILTER_ALL) return;
        String encoded = mapView.getCameraOffsetX() + "," + mapView.getCameraOffsetY() + "," + mapView.getCameraScale();
        context.getSharedPreferences(PREF_ATLAS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SESSION_CAMERA_PREFIX + userId + "_" + selectedRootId, encoded)
                .apply();
    }

    private int getSessionLayoutMode(@NonNull SharedPreferences prefs, @NonNull String userId, int rootId) {
        int globalDefault = prefs.getInt(KEY_LAYOUT_MODE_PREFIX + userId, KnowledgeMapView.LAYOUT_RADIAL);
        if (rootId == ROOT_FILTER_ALL) return globalDefault;
        return prefs.getInt(KEY_LAYOUT_MODE_PREFIX + userId + "_" + rootId, globalDefault);
    }

    private void restoreSessionCamera(@NonNull SharedPreferences prefs, @NonNull String userId, int rootId) {
        if (mapView == null || rootId == ROOT_FILTER_ALL) return;
        String raw = prefs.getString(KEY_SESSION_CAMERA_PREFIX + userId + "_" + rootId, null);
        if (raw == null || raw.isEmpty()) return;
        String[] parts = raw.split(",");
        if (parts.length != 3) return;
        try {
            mapView.setPendingCamera(
                    Float.parseFloat(parts[0]),
                    Float.parseFloat(parts[1]),
                    Float.parseFloat(parts[2])
            );
        } catch (NumberFormatException ignored) {
            // Fall back to fresh fit
        }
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

            // Seed a first-time interactive example map unless the user explicitly cleared their map
            if (topics.isEmpty() && !mapCleared) {
                Topic root = new Topic(
                        "Welcome to Knowledge Atlas",
                        "Your personal map for connected ideas, notes, and learning progress.",
                        "Start exploring:\n"
                                + "• Tap any node to view its Overview, Notes, and Resources\n"
                                + "• Hold any node to add a child topic, mark learned, edit, or delete\n"
                                + "• Drag subtopics around to organize your map\n"
                                + "• Pinch to zoom, double-tap to focus, or tap Recenter",
                        "",
                        1,
                        null,
                        userId
                );
                root.progress = 25;
                int rootId = (int) db.topicDao().insertTopic(root);

                Topic openAndEdit = new Topic(
                        "Tap to Open & Edit",
                        "Each topic keeps an overview, notes, web links, and PDF/image attachments.",
                        "This sample topic is already marked complete so you can see the checkmark and full ring on the map.\n\n"
                                + "Tap the edit icon in the top bar to change its title, notes, progress slider, or attach files.",
                        "",
                        1,
                        rootId,
                        userId
                );
                openAndEdit.progress = 100;
                openAndEdit.isCompleted = true;
                db.topicDao().insertTopic(openAndEdit);

                Topic organize = new Topic(
                        "Organize Subtopics",
                        "Branch larger subjects into smaller, trackable topics.",
                        "Hold this node on the map and choose \"Add Child Topic\" to grow your tree.\n\n"
                                + "The Home tab automatically rolls up the average progress of every subtopic under a root branch.",
                        "",
                        1,
                        rootId,
                        userId
                );
                organize.progress = 50;
                int organizeId = (int) db.topicDao().insertTopic(organize);

                Topic quickActions = new Topic(
                        "Hold for Quick Actions",
                        "Grow or update nodes directly from the map.",
                        "Long-press any node to open Details, add a child, mark it learned, edit, or delete it.\n\n"
                                + "Once you're ready to build your own map, delete these examples or use the menu to clear the map.",
                        "",
                        1,
                        organizeId,
                        userId
                );
                quickActions.progress = 0;
                db.topicDao().insertTopic(quickActions);

                Topic track = new Topic(
                        "Track Progress & Notes",
                        "Star favorites, search notes, and review topics as cards.",
                        "• Search matches titles, descriptions, and notes — with quick filter chips\n"
                                + "• Progress shows your study rhythm and milestones\n"
                                + "• Dashboard (side menu) lets you swipe cards and tap +10% or Complete",
                        "",
                        1,
                        rootId,
                        userId
                );
                track.progress = 20;
                db.topicDao().insertTopic(track);

                topics = db.topicDao().getAllTopics(userId);
            }

            List<Topic> finalTopics = topics;
            SharedPreferences prefs = appContext.getSharedPreferences(PREF_ATLAS, Context.MODE_PRIVATE);
            boolean showBadges = prefs.getBoolean(KEY_SHOW_PRIORITY_BADGES, true);
            boolean wrapLabels = prefs.getBoolean(KEY_WRAP_LABELS, true);
            boolean autoCollapse = prefs.getBoolean(KEY_AUTO_COLLAPSE, true);
            int savedMode = prefs.getInt(KEY_LAYOUT_MODE_PREFIX + userId, KnowledgeMapView.LAYOUT_RADIAL);

            List<Topic> roots = new ArrayList<>();
            for (Topic t : finalTopics) {
                if (t.parentTopicId == null) {
                    roots.add(t);
                }
            }
            int activeRoot = prefs.getInt(KEY_SELECTED_ROOT_PREFIX + userId, ROOT_FILTER_ALL);
            boolean validRoot = false;
            for (Topic r : roots) {
                if (r.id == activeRoot) {
                    validRoot = true;
                    break;
                }
            }
            // Always keep each root node in its own isolated session so root nodes never overlap
            if (!validRoot && !roots.isEmpty()) {
                activeRoot = findLargestRootId(finalTopics, roots);
                prefs.edit().putInt(KEY_SELECTED_ROOT_PREFIX + userId, activeRoot).apply();
            } else if (roots.isEmpty()) {
                activeRoot = ROOT_FILTER_ALL;
            }
            int finalActiveRoot = activeRoot;
            int sessionMode = getSessionLayoutMode(prefs, userId, finalActiveRoot);
            List<Topic> scopedTopics = filterByRoot(finalTopics, finalActiveRoot);
            Set<Integer> restoredCollapsed = loadCollapsedIds(prefs, userId, finalActiveRoot, scopedTopics, autoCollapse);
            boolean hasPriority = false;
            for (Topic t : scopedTopics) {
                if (t.priority != null && !t.priority.isEmpty() && !Topic.PRIORITY_NONE.equals(t.priority)) {
                    hasPriority = true;
                    break;
                }
            }
            boolean finalHasPriority = hasPriority && showBadges;

            AppExecutors.getInstance().mainThread().execute(() -> {
                if (mapView != null && isAdded()) {
                    boolean sessionChanged = (selectedRootId != finalActiveRoot);
                    allLoadedTopics = finalTopics;
                    availableRoots = roots;
                    selectedRootId = finalActiveRoot;
                    if (sessionChanged) {
                        mapView.resetSessionLayout();
                        restoreSessionCamera(prefs, userId, finalActiveRoot);
                    }
                    mapView.setLayoutMode(sessionMode);
                    mapView.setShowPriorityBadges(showBadges);
                    mapView.setWrapLabelsEnabled(wrapLabels);
                    mapView.setTopics(scopedTopics, restoredCollapsed);
                    updateLayoutToggleLabel();
                    rebuildSessionStrip();
                    updateBranchChip();
                    if (textPriorityLegend != null) {
                        textPriorityLegend.setVisibility(finalHasPriority ? View.VISIBLE : View.GONE);
                        if (finalHasPriority) {
                            applyColoredPriorityLegend(textPriorityLegend);
                        }
                    }
                    if (fabRecenter != null) {
                        fabRecenter.setVisibility(scopedTopics.isEmpty() ? View.GONE : View.VISIBLE);
                    }
                    if (cardHint != null && scopedTopics.isEmpty()) {
                        cardHint.setVisibility(View.GONE);
                    }
                }
            });
        });
    }

    private void rebuildSessionStrip() {
        if (chipGroupSessions == null || scrollSessions == null || getContext() == null) return;
        if (availableRoots.isEmpty()) {
            scrollSessions.setVisibility(View.GONE);
            return;
        }
        scrollSessions.setVisibility(View.VISIBLE);
        suppressSessionListener = true;
        chipGroupSessions.removeAllViews();
        Context context = getContext();

        for (Topic root : availableRoots) {
            int count = filterByRoot(allLoadedTopics, root.id).size();
            String label = (root.title != null && !root.title.trim().isEmpty()) ? root.title.trim() : "Untitled";
            if (label.length() > 18) label = label.substring(0, 17) + "…";
            Chip chip = new Chip(context);
            com.google.android.material.chip.ChipDrawable drawable =
                    com.google.android.material.chip.ChipDrawable.createFromAttributes(
                            context, null, 0, com.google.android.material.R.style.Widget_Material3_Chip_Filter);
            chip.setChipDrawable(drawable);
            chip.setId(View.generateViewId());
            chip.setCheckable(true);
            chip.setCheckedIconVisible(false);
            chip.setText(label + " (" + count + ")");
            chip.setChecked(root.id == selectedRootId);
            final int targetRootId = root.id;
            chip.setOnClickListener(v -> {
                if (suppressSessionListener || targetRootId == selectedRootId) return;
                switchToSession(targetRootId);
            });
            chipGroupSessions.addView(chip);
        }

        // Quick action chip to start a brand-new isolated root map session
        Chip newMapChip = new Chip(context);
        com.google.android.material.chip.ChipDrawable addDrawable =
                com.google.android.material.chip.ChipDrawable.createFromAttributes(
                        context, null, 0, com.google.android.material.R.style.Widget_Material3_Chip_Assist);
        newMapChip.setChipDrawable(addDrawable);
        newMapChip.setId(View.generateViewId());
        newMapChip.setCheckable(false);
        newMapChip.setText("+ New Map");
        newMapChip.setOnClickListener(v -> {
            if (getActivity() == null) return;
            Intent intent = new Intent(getActivity(), AddTopicActivity.class);
            // No parent passed -> creates a brand-new root session
            startActivity(intent);
        });
        chipGroupSessions.addView(newMapChip);
        suppressSessionListener = false;
    }

    private void switchToSession(int targetRootId) {
        Context context = getContext();
        String userId = FirebaseAuth.getInstance().getUid();
        if (context == null || userId == null) return;
        persistActiveCamera();
        selectedRootId = targetRootId;
        SharedPreferences prefs = context.getSharedPreferences(PREF_ATLAS, Context.MODE_PRIVATE);
        prefs.edit().putInt(KEY_SELECTED_ROOT_PREFIX + userId, targetRootId).apply();
        if (mapView != null) {
            mapView.resetSessionLayout();
            restoreSessionCamera(prefs, userId, targetRootId);
        }
        loadTopics();
    }

    private void applyColoredPriorityLegend(@NonNull TextView view) {
        int primary = MaterialColors.getColor(view, androidx.appcompat.R.attr.colorPrimary);
        int secondary = MaterialColors.getColor(view, com.google.android.material.R.attr.colorSecondary);
        int outline = MaterialColors.getColor(view, android.R.attr.textColorSecondary);

        SpannableStringBuilder sb = new SpannableStringBuilder();
        int s1 = sb.length();
        sb.append("★");
        sb.setSpan(new ForegroundColorSpan(primary), s1, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append(" Recommended    ");
        int s2 = sb.length();
        sb.append("◆");
        sb.setSpan(new ForegroundColorSpan(secondary), s2, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append(" Alternative    ");
        int s3 = sb.length();
        sb.append("○");
        sb.setSpan(new ForegroundColorSpan(outline), s3, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append(" Optional");
        view.setText(sb);
    }

    private static int findLargestRootId(@NonNull List<Topic> allTopics, @NonNull List<Topic> roots) {
        int bestId = roots.get(0).id;
        int bestCount = -1;
        for (Topic r : roots) {
            int c = filterByRoot(allTopics, r.id).size();
            if (c > bestCount) {
                bestCount = c;
                bestId = r.id;
            }
        }
        return bestId;
    }

    @NonNull
    private static List<Topic> filterByRoot(@NonNull List<Topic> allTopics, int rootId) {
        if (rootId == ROOT_FILTER_ALL) {
            return allTopics;
        }
        Map<Integer, List<Topic>> childrenMap = new HashMap<>();
        Topic root = null;
        for (Topic t : allTopics) {
            if (t.id == rootId) root = t;
            if (t.parentTopicId != null) {
                List<Topic> list = childrenMap.get(t.parentTopicId);
                if (list == null) {
                    list = new ArrayList<>();
                    childrenMap.put(t.parentTopicId, list);
                }
                list.add(t);
            }
        }
        if (root == null) return allTopics;

        List<Topic> result = new ArrayList<>();
        Set<Integer> visited = new HashSet<>();
        Deque<Topic> queue = new ArrayDeque<>();
        queue.add(root);
        visited.add(root.id);
        while (!queue.isEmpty()) {
            Topic cur = queue.removeFirst();
            result.add(cur);
            List<Topic> kids = childrenMap.get(cur.id);
            if (kids != null) {
                for (Topic k : kids) {
                    if (visited.add(k.id)) {
                        queue.addLast(k);
                    }
                }
            }
        }
        return result;
    }

    private void updateLayoutToggleLabel() {
        if (chipLayoutToggle == null || mapView == null) return;
        int mode = mapView.getLayoutMode();
        if (mode == KnowledgeMapView.LAYOUT_VERTICAL_SPINE) {
            chipLayoutToggle.setText("Layout: Roadmap");
        } else if (mode == KnowledgeMapView.LAYOUT_GLOBE_3D) {
            chipLayoutToggle.setText("Layout: 3D Globe");
        } else {
            chipLayoutToggle.setText("Layout: Radial");
        }
    }

    private void updateBranchChip() {
        if (chipToggleBranches == null || mapView == null) return;
        if (!mapView.hasCollapsibleBranches()) {
            chipToggleBranches.setVisibility(View.GONE);
            return;
        }
        chipToggleBranches.setVisibility(View.VISIBLE);
        chipToggleBranches.setText(mapView.hasCollapsedBranches() ? "Expand All" : "Collapse");
    }

    private void persistCollapsedIds(@NonNull Set<Integer> ids) {
        Context context = getContext();
        String userId = FirebaseAuth.getInstance().getUid();
        if (context == null || userId == null) return;
        Set<String> encoded = new HashSet<>();
        for (Integer id : ids) {
            encoded.add(String.valueOf(id));
        }
        context.getSharedPreferences(PREF_ATLAS, Context.MODE_PRIVATE)
                .edit()
                .putStringSet(KEY_COLLAPSED_PREFIX + userId + "_" + selectedRootId, encoded)
                .apply();
    }

    @Nullable
    private Set<Integer> loadCollapsedIds(
            @NonNull SharedPreferences prefs,
            @NonNull String userId,
            int scopeRootId,
            @NonNull List<Topic> topics,
            boolean autoCollapseEnabled
    ) {
        String key = KEY_COLLAPSED_PREFIX + userId + "_" + scopeRootId;
        if (prefs.contains(key)) {
            Set<String> raw = prefs.getStringSet(key, null);
            Set<Integer> parsed = new HashSet<>();
            if (raw != null) {
                for (String s : raw) {
                    try {
                        parsed.add(Integer.parseInt(s));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            return parsed;
        }
        // Auto-collapse deeper branches on first view of any large map (20+ nodes)
        if (autoCollapseEnabled && topics.size() >= AUTO_COLLAPSE_THRESHOLD) {
            Set<Integer> parentIds = new HashSet<>();
            Set<Integer> rootIds = new HashSet<>();
            for (Topic t : topics) {
                if (t.parentTopicId == null || t.id == scopeRootId) {
                    rootIds.add(t.id);
                } else {
                    parentIds.add(t.parentTopicId);
                }
            }
            Set<Integer> autoCollapsed = new HashSet<>();
            for (Integer pid : parentIds) {
                if (!rootIds.contains(pid)) {
                    autoCollapsed.add(pid);
                }
            }
            return autoCollapsed;
        }
        return new HashSet<>();
    }
}
