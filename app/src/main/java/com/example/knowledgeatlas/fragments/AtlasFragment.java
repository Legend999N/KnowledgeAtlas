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
import com.example.knowledgeatlas.utils.StudyTracker;
import com.example.knowledgeatlas.views.KnowledgeMapView;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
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
    public static final String KEY_AUTO_COLLAPSE = "auto_collapse_large_maps";
    public static final String KEY_SHOW_PRIORITY_BADGES = "show_priority_badges";
    public static final String KEY_WRAP_LABELS = "wrap_map_labels";
    private static final int AUTO_COLLAPSE_THRESHOLD = 20;
    private static final int ROOT_FILTER_ALL = -1;

    private KnowledgeMapView mapView;
    private View fabRecenter;
    private View cardHint;
    private Chip chipMapFilter;
    private Chip chipLayoutToggle;
    private Chip chipToggleBranches;
    private TextView textPriorityLegend;
    private List<Topic> allLoadedTopics = new ArrayList<>();
    private List<Topic> availableRoots = new ArrayList<>();
    private int selectedRootId = ROOT_FILTER_ALL;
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
        chipMapFilter = view.findViewById(R.id.chip_map_filter);
        chipLayoutToggle = view.findViewById(R.id.chip_layout_toggle);
        chipToggleBranches = view.findViewById(R.id.chip_toggle_branches);
        textPriorityLegend = view.findViewById(R.id.text_priority_legend);

        String userId = FirebaseAuth.getInstance().getUid();
        Context context = getContext();
        if (context != null && userId != null) {
            SharedPreferences prefs = context.getSharedPreferences(PREF_ATLAS, Context.MODE_PRIVATE);
            int savedMode = prefs.getInt(KEY_LAYOUT_MODE_PREFIX + userId, KnowledgeMapView.LAYOUT_RADIAL);
            mapView.setLayoutMode(savedMode);
            mapView.setShowPriorityBadges(prefs.getBoolean(KEY_SHOW_PRIORITY_BADGES, true));
            mapView.setWrapLabelsEnabled(prefs.getBoolean(KEY_WRAP_LABELS, true));
            selectedRootId = prefs.getInt(KEY_SELECTED_ROOT_PREFIX + userId, ROOT_FILTER_ALL);
        }
        updateLayoutToggleLabel();
        chipMapFilter.setOnClickListener(v -> showMapSwitcherDialog());

        chipLayoutToggle.setOnClickListener(v -> {
            int nextMode = mapView.getLayoutMode() == KnowledgeMapView.LAYOUT_RADIAL
                    ? KnowledgeMapView.LAYOUT_VERTICAL_SPINE
                    : KnowledgeMapView.LAYOUT_RADIAL;
            mapView.setLayoutMode(nextMode);
            updateLayoutToggleLabel();
            String uid = FirebaseAuth.getInstance().getUid();
            if (getContext() != null && uid != null) {
                getContext().getSharedPreferences(PREF_ATLAS, Context.MODE_PRIVATE)
                        .edit()
                        .putInt(KEY_LAYOUT_MODE_PREFIX + uid, nextMode)
                        .apply();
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

        view.findViewById(R.id.fab_add_node).setOnClickListener(v -> {
            if (getActivity() == null) return;
            Intent intent = new Intent(getActivity(), AddTopicActivity.class);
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
            // If multiple roadmaps exist and no valid selection was stored, focus the largest roadmap
            // instead of tangling all maps on top of each other.
            if (!validRoot && roots.size() > 1 && activeRoot != ROOT_FILTER_ALL) {
                activeRoot = findLargestRootId(finalTopics, roots);
            } else if (!validRoot && activeRoot == ROOT_FILTER_ALL && roots.size() > 1
                    && !prefs.contains(KEY_SELECTED_ROOT_PREFIX + userId)) {
                activeRoot = findLargestRootId(finalTopics, roots);
            } else if (!validRoot) {
                activeRoot = ROOT_FILTER_ALL;
            }
            int finalActiveRoot = activeRoot;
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
                    allLoadedTopics = finalTopics;
                    availableRoots = roots;
                    selectedRootId = finalActiveRoot;
                    mapView.setLayoutMode(savedMode);
                    mapView.setShowPriorityBadges(showBadges);
                    mapView.setWrapLabelsEnabled(wrapLabels);
                    mapView.setTopics(scopedTopics, restoredCollapsed);
                    updateLayoutToggleLabel();
                    updateMapSwitcherChip();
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

    private void showMapSwitcherDialog() {
        Context context = getContext();
        String userId = FirebaseAuth.getInstance().getUid();
        if (context == null || userId == null || availableRoots.size() <= 1) return;

        String[] labels = new String[availableRoots.size() + 1];
        labels[0] = "All Maps (" + allLoadedTopics.size() + " topics)";
        int checked = selectedRootId == ROOT_FILTER_ALL ? 0 : -1;
        for (int i = 0; i < availableRoots.size(); i++) {
            Topic root = availableRoots.get(i);
            int count = filterByRoot(allLoadedTopics, root.id).size();
            labels[i + 1] = root.title + " (" + count + ")";
            if (root.id == selectedRootId) {
                checked = i + 1;
            }
        }

        new AlertDialog.Builder(context)
                .setTitle("Switch Map / Roadmap")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    int nextRoot = which == 0 ? ROOT_FILTER_ALL : availableRoots.get(which - 1).id;
                    selectedRootId = nextRoot;
                    context.getSharedPreferences(PREF_ATLAS, Context.MODE_PRIVATE)
                            .edit()
                            .putInt(KEY_SELECTED_ROOT_PREFIX + userId, nextRoot)
                            .apply();
                    loadTopics();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateMapSwitcherChip() {
        if (chipMapFilter == null) return;
        if (availableRoots.size() <= 1) {
            chipMapFilter.setVisibility(View.GONE);
            return;
        }
        chipMapFilter.setVisibility(View.VISIBLE);
        if (selectedRootId == ROOT_FILTER_ALL) {
            chipMapFilter.setText("Map: All ▾");
            return;
        }
        for (Topic r : availableRoots) {
            if (r.id == selectedRootId) {
                String label = r.title != null ? r.title : "Roadmap";
                if (label.length() > 16) label = label.substring(0, 15) + "…";
                chipMapFilter.setText("Map: " + label + " ▾");
                return;
            }
        }
        chipMapFilter.setText("Map: All ▾");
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
        boolean spine = mapView.getLayoutMode() == KnowledgeMapView.LAYOUT_VERTICAL_SPINE;
        chipLayoutToggle.setText(spine ? "Layout: Roadmap" : "Layout: Radial");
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
