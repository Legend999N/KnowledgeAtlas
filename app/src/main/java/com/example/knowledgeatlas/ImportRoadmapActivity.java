package com.example.knowledgeatlas;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.knowledgeatlas.adapters.RoadmapPreviewAdapter;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.RoadmapNode;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.RoadmapJsonUtils;
import com.example.knowledgeatlas.utils.RoadmapPdfParser;
import com.example.knowledgeatlas.utils.ThemeUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ImportRoadmapActivity extends AppCompatActivity {

    private static final String PREF_ATLAS = "atlas_prefs";
    private static final String KEY_MAP_CLEARED_PREFIX = "map_cleared_";
    private static final String[] TEMPLATE_FILES = new String[]{
            "roadmaps/backend.json",
            "roadmaps/frontend.json",
            "roadmaps/android.json",
            "roadmaps/dsa.json"
    };
    private static final int MAX_IMPORT_JSON_BYTES = 2 * 1024 * 1024; // 2 MB JSON cap
    private static final int MAX_IMPORT_PDF_BYTES = 12 * 1024 * 1024; // 12 MB PDF cap

    private View scrollPicker;
    private LinearLayout containerTemplates;
    private View layoutPreview;
    private TextView textPreviewTitle;
    private TextView textPreviewSummary;
    private TextView textPreviewDuplicates;
    private Chip chipSkipDuplicates;
    private MaterialButton buttonImportConfirm;
    private RoadmapPreviewAdapter adapter;

    @Nullable
    private RoadmapNode.RoadmapDocument activeDocument;
    private boolean isImporting = false;

    private final ActivityResultLauncher<String[]> openDocumentLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    loadDocumentFromUri(uri);
                }
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        ThemeUtils.applyTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_import_roadmap);
        ThemeUtils.applySystemBarInsets(this);

        Toolbar toolbar = findViewById(R.id.toolbar_import);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        scrollPicker = findViewById(R.id.scroll_import_picker);
        containerTemplates = findViewById(R.id.container_templates);
        layoutPreview = findViewById(R.id.layout_import_preview);
        textPreviewTitle = findViewById(R.id.text_preview_title);
        textPreviewSummary = findViewById(R.id.text_preview_summary);
        textPreviewDuplicates = findViewById(R.id.text_preview_duplicates);
        chipSkipDuplicates = findViewById(R.id.chip_skip_duplicates);
        buttonImportConfirm = findViewById(R.id.button_import_confirm);

        RecyclerView recyclerPreview = findViewById(R.id.recycler_preview_nodes);
        recyclerPreview.setLayoutManager(new LinearLayoutManager(this));
        adapter = new RoadmapPreviewAdapter(new RoadmapPreviewAdapter.OnNodeInteractionListener() {
            @Override
            public void onToggleExpand(@NonNull RoadmapNode node) {
                node.expanded = !node.expanded;
                refreshPreviewList();
            }

            @Override
            public void onToggleSelect(@NonNull RoadmapNode node, boolean selected) {
                RoadmapJsonUtils.setSubtreeSelected(node, selected);
                refreshPreviewList();
            }

            @Override
            public void onEditNode(@NonNull RoadmapNode node) {
                showEditNodeDialog(node);
            }
        });
        recyclerPreview.setAdapter(adapter);

        findViewById(R.id.button_pick_roadmap_file).setOnClickListener(v ->
                openDocumentLauncher.launch(new String[]{"application/pdf", "application/json", "text/plain", "*/*"}));

        findViewById(R.id.chip_preview_expand_all).setOnClickListener(v -> {
            if (activeDocument == null) return;
            RoadmapJsonUtils.setAllExpanded(activeDocument.roots, true);
            refreshPreviewList();
        });

        findViewById(R.id.chip_preview_collapse_all).setOnClickListener(v -> {
            if (activeDocument == null) return;
            for (RoadmapNode root : activeDocument.roots) {
                root.expanded = true;
                for (RoadmapNode child : root.children) {
                    child.expanded = false;
                }
            }
            refreshPreviewList();
        });

        findViewById(R.id.chip_preview_select_all).setOnClickListener(v -> {
            if (activeDocument == null) return;
            for (RoadmapNode root : activeDocument.roots) {
                RoadmapJsonUtils.setSubtreeSelected(root, true);
            }
            refreshPreviewList();
        });

        findViewById(R.id.button_preview_back).setOnClickListener(v -> showPickerMode());
        chipSkipDuplicates.setOnCheckedChangeListener((btn, checked) -> updatePreviewHeader());
        buttonImportConfirm.setOnClickListener(v -> performImport());

        populateStarterTemplates();
    }

    private void populateStarterTemplates() {
        containerTemplates.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);

        AppExecutors.getInstance().diskIO().execute(() -> {
            for (String assetPath : TEMPLATE_FILES) {
                try {
                    String json = readAssetText(assetPath);
                    RoadmapNode.RoadmapDocument doc = RoadmapJsonUtils.parseRoadmap(json);
                    int count = doc.countTotalNodes();
                    AppExecutors.getInstance().mainThread().execute(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        View card = inflater.inflate(R.layout.item_roadmap_template, containerTemplates, false);
                        TextView name = card.findViewById(R.id.text_template_name);
                        TextView desc = card.findViewById(R.id.text_template_desc);
                        TextView badge = card.findViewById(R.id.text_template_count);
                        name.setText(doc.name);
                        desc.setText(doc.description);
                        badge.setText(count + " topics");
                        card.setOnClickListener(v -> loadTemplateAsset(assetPath));
                        containerTemplates.addView(card);
                    });
                } catch (IOException | RoadmapJsonUtils.RoadmapFormatException ignored) {
                    // Skip broken asset if any
                }
            }
        });
    }

    private void loadTemplateAsset(@NonNull String assetPath) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            try {
                String json = readAssetText(assetPath);
                RoadmapNode.RoadmapDocument doc = RoadmapJsonUtils.parseRoadmap(json);
                preparePreview(doc);
            } catch (IOException | RoadmapJsonUtils.RoadmapFormatException e) {
                showError("Could not load template: " + e.getMessage());
            }
        });
    }

    private void loadDocumentFromUri(@NonNull Uri uri) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            try {
                byte[] bytes = readUriBytes(uri, MAX_IMPORT_PDF_BYTES);
                String mime = getContentResolver().getType(uri);
                String displayName = queryDisplayName(uri);
                boolean isPdf = RoadmapPdfParser.isPdfBytes(bytes)
                        || "application/pdf".equalsIgnoreCase(mime)
                        || (displayName != null && displayName.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf"));

                RoadmapNode.RoadmapDocument doc;
                if (isPdf) {
                    doc = RoadmapPdfParser.parsePdf(bytes, displayName);
                } else {
                    if (bytes.length > MAX_IMPORT_JSON_BYTES) {
                        throw new IOException("JSON file is too large (max 2 MB).");
                    }
                    String json = new String(bytes, StandardCharsets.UTF_8);
                    doc = RoadmapJsonUtils.parseRoadmap(json);
                }
                preparePreview(doc);
            } catch (IOException | RoadmapJsonUtils.RoadmapFormatException e) {
                showError(e.getMessage() != null ? e.getMessage() : "Could not read roadmap file.");
            }
        });
    }

    private void preparePreview(@NonNull RoadmapNode.RoadmapDocument doc) {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId != null) {
            List<Topic> existing = AppDatabase.getInstance(getApplicationContext())
                    .topicDao().getAllTopics(userId);
            RoadmapJsonUtils.markDuplicates(doc, existing);
        }
        AppExecutors.getInstance().mainThread().execute(() -> {
            if (isFinishing() || isDestroyed()) return;
            activeDocument = doc;
            scrollPicker.setVisibility(View.GONE);
            layoutPreview.setVisibility(View.VISIBLE);
            int dupCount = doc.countDuplicateNodes();
            chipSkipDuplicates.setVisibility(dupCount > 0 ? View.VISIBLE : View.GONE);
            chipSkipDuplicates.setChecked(dupCount > 0);
            refreshPreviewList();
        });
    }

    private void showPickerMode() {
        activeDocument = null;
        layoutPreview.setVisibility(View.GONE);
        scrollPicker.setVisibility(View.VISIBLE);
    }

    private void refreshPreviewList() {
        if (activeDocument == null) return;
        List<RoadmapNode> flat = RoadmapJsonUtils.flattenVisible(activeDocument.roots);
        adapter.submitVisibleNodes(flat);
        updatePreviewHeader();
    }

    private void updatePreviewHeader() {
        if (activeDocument == null) return;
        int total = activeDocument.countTotalNodes();
        int selected = activeDocument.countSelectedNodes();
        int duplicates = activeDocument.countDuplicateNodes();

        textPreviewTitle.setText(activeDocument.name);
        textPreviewSummary.setText(selected + " of " + total + " topics selected");
        if (duplicates > 0) {
            String msg = duplicates + (duplicates == 1 ? " topic already exists" : " topics already exist")
                    + (chipSkipDuplicates.isChecked() ? " — will merge under existing nodes" : " — will import duplicates");
            textPreviewDuplicates.setText(msg);
            textPreviewDuplicates.setVisibility(View.VISIBLE);
        } else {
            textPreviewDuplicates.setVisibility(View.GONE);
        }
        buttonImportConfirm.setEnabled(selected > 0 && !isImporting);
        buttonImportConfirm.setText(selected > 0 ? "Import " + selected + " Topics" : "Select Topics to Import");
    }

    private void showEditNodeDialog(@NonNull RoadmapNode node) {
        int pad = getResources().getDimensionPixelSize(R.dimen.space_md);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);

        TextInputLayout inputLayout = new TextInputLayout(this);
        inputLayout.setHint("Topic title");
        TextInputEditText editTitle = new TextInputEditText(this);
        editTitle.setText(node.title);
        editTitle.setSingleLine(true);
        inputLayout.addView(editTitle);
        container.addView(inputLayout);

        TextView label = new TextView(this);
        label.setText("Priority");
        label.setPadding(0, pad, 0, pad / 2);
        container.addView(label);

        ChipGroup chipGroup = new ChipGroup(this);
        chipGroup.setSingleSelection(true);
        chipGroup.setSelectionRequired(true);

        String[] priorities = {
                Topic.PRIORITY_NONE,
                Topic.PRIORITY_RECOMMENDED,
                Topic.PRIORITY_ALTERNATIVE,
                Topic.PRIORITY_OPTIONAL
        };
        String[] labels = {"None", "Recommended", "Alternative", "Optional"};
        int[] ids = new int[priorities.length];
        for (int i = 0; i < priorities.length; i++) {
            Chip chip = new Chip(this);
            chip.setId(View.generateViewId());
            ids[i] = chip.getId();
            chip.setText(labels[i]);
            chip.setCheckable(true);
            chip.setChecked(priorities[i].equals(node.priority));
            chipGroup.addView(chip);
        }
        container.addView(chipGroup);

        new AlertDialog.Builder(this)
                .setTitle("Edit Topic")
                .setView(container)
                .setPositiveButton("Save", (d, which) -> {
                    String newTitle = editTitle.getText() != null ? editTitle.getText().toString().trim() : "";
                    if (!newTitle.isEmpty()) {
                        node.title = newTitle;
                    }
                    int checkedId = chipGroup.getCheckedChipId();
                    for (int i = 0; i < ids.length; i++) {
                        if (ids[i] == checkedId) {
                            node.priority = priorities[i];
                            break;
                        }
                    }
                    refreshPreviewList();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void performImport() {
        if (activeDocument == null || isImporting) return;
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) {
            Toast.makeText(this, "Please sign in first.", Toast.LENGTH_SHORT).show();
            return;
        }
        isImporting = true;
        boolean mergeDuplicates = chipSkipDuplicates.isChecked();
        buttonImportConfirm.setEnabled(false);
        buttonImportConfirm.setText("Importing...");

        RoadmapNode.RoadmapDocument doc = activeDocument;
        Context appContext = getApplicationContext();

        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(appContext);
            Map<String, Integer> existingByTitle = new HashMap<>();
            for (Topic t : db.topicDao().getAllTopics(userId)) {
                String key = RoadmapJsonUtils.normalizeTitleKey(t.title);
                if (!key.isEmpty() && !existingByTitle.containsKey(key)) {
                    existingByTitle.put(key, t.id);
                }
            }

            int[] insertedCount = new int[]{0};
            Integer firstRootId = null;
            for (int i = 0; i < doc.roots.size(); i++) {
                Integer rootId = insertSubtree(db, userId, doc.roots.get(i), null, i, mergeDuplicates, existingByTitle, insertedCount);
                if (firstRootId == null && rootId != null) {
                    firstRootId = rootId;
                }
            }

            android.content.SharedPreferences.Editor editor = appContext.getSharedPreferences(PREF_ATLAS, Context.MODE_PRIVATE).edit();
            editor.putBoolean(KEY_MAP_CLEARED_PREFIX + userId, false);
            if (firstRootId != null) {
                // Switch straight to the freshly imported roadmap and let large maps auto-collapse cleanly
                editor.putInt(com.example.knowledgeatlas.fragments.AtlasFragment.KEY_SELECTED_ROOT_PREFIX + userId, firstRootId);
                editor.remove(com.example.knowledgeatlas.fragments.AtlasFragment.KEY_COLLAPSED_PREFIX + userId + "_" + firstRootId);
            }
            editor.apply();

            AppExecutors.getInstance().mainThread().execute(() -> {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(
                        this,
                        insertedCount[0] > 0
                                ? "Imported " + insertedCount[0] + " topics!"
                                : "All selected topics already existed in your map.",
                        Toast.LENGTH_SHORT
                ).show();
                setResult(RESULT_OK, new Intent());
                finish();
            });
        });
    }

    @Nullable
    private Integer insertSubtree(
            @NonNull AppDatabase db,
            @NonNull String userId,
            @NonNull RoadmapNode node,
            @Nullable Integer parentId,
            int orderIndex,
            boolean mergeDuplicates,
            @NonNull Map<String, Integer> existingByTitle,
            @NonNull int[] insertedCount
    ) {
        Integer nextParentId = parentId;
        if (node.selected) {
            String key = RoadmapJsonUtils.normalizeTitleKey(node.title);
            if (mergeDuplicates && existingByTitle.containsKey(key)) {
                nextParentId = existingByTitle.get(key);
            } else {
                Topic topic = new Topic(
                        node.title,
                        node.description,
                        node.notes,
                        node.resources,
                        1,
                        parentId,
                        userId
                );
                topic.priority = node.priority;
                topic.orderIndex = orderIndex;
                int newId = (int) db.topicDao().insertTopic(topic);
                nextParentId = newId;
                existingByTitle.put(key, newId);
                insertedCount[0]++;
            }
        }
        for (int i = 0; i < node.children.size(); i++) {
            insertSubtree(db, userId, node.children.get(i), nextParentId, i, mergeDuplicates, existingByTitle, insertedCount);
        }
        return nextParentId;
    }

    private String readAssetText(@NonNull String path) throws IOException {
        try (InputStream is = getAssets().open(path)) {
            return new String(readStreamBytes(is, MAX_IMPORT_JSON_BYTES), StandardCharsets.UTF_8);
        }
    }

    private byte[] readUriBytes(@NonNull Uri uri, int maxBytes) throws IOException {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) {
                throw new IOException("Unable to open selected file.");
            }
            return readStreamBytes(is, maxBytes);
        }
    }

    private static byte[] readStreamBytes(@NonNull InputStream is, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int total = 0;
        int read;
        while ((read = is.read(buf)) != -1) {
            total += read;
            if (total > maxBytes) {
                throw new IOException("File is too large (max " + (maxBytes / (1024 * 1024)) + " MB).");
            }
            out.write(buf, 0, read);
        }
        return out.toByteArray();
    }

    @Nullable
    private String queryDisplayName(@NonNull Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    return cursor.getString(idx);
                }
            }
        } catch (Exception ignored) {
            // Fall through to null
        }
        return uri.getLastPathSegment();
    }

    private void showError(@NonNull String message) {
        AppExecutors.getInstance().mainThread().execute(() -> {
            if (isFinishing() || isDestroyed()) return;
            new AlertDialog.Builder(this)
                    .setTitle("Import Failed")
                    .setMessage(message)
                    .setPositiveButton("OK", null)
                    .show();
        });
    }

    @Override
    public boolean onSupportNavigateUp() {
        if (layoutPreview.getVisibility() == View.VISIBLE && !isImporting) {
            showPickerMode();
            return true;
        }
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }
}
