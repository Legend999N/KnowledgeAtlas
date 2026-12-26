package com.example.knowledgeatlas;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.Toast;
import android.widget.TextView;
import android.net.Uri;
import android.database.Cursor;
import android.provider.OpenableColumns;
import java.io.File;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.widget.Toolbar;
import androidx.appcompat.app.AppCompatActivity;

import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.AttachmentUtils;
import com.example.knowledgeatlas.utils.StudyTracker;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.slider.Slider;
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AddTopicActivity extends AppCompatActivity {

    public static final String EXTRA_PARENT_TOPIC_ID = "PARENT_TOPIC_ID";

    private TextInputEditText editTitle, editDesc, editNotes, editResources;
    private Spinner spinnerParent;
    private Slider sliderProgress;
    private TextView textProgressLabel, textAttachmentsEmpty, textHeaderTitle;
    private ChipGroup chipGroupAttachments;
    private ChipGroup chipGroupPriority;
    private List<Topic> allTopics = new ArrayList<>();
    private List<Topic> parentCandidates = new ArrayList<>();
    private Set<Integer> excludedParentIds = new HashSet<>();
    private int editTopicId = -1;
    private int preselectedParentTopicId = -1;
    private Topic editTopic;
    private List<String> attachedFiles = new ArrayList<>();
    private final Set<String> newlyAddedPaths = new HashSet<>();
    private final Set<String> removedPaths = new HashSet<>();
    private boolean savedSuccessfully = false;
    private int pendingAttachmentCopies = 0;

    private final ActivityResultLauncher<String[]> filePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            uri -> {
                if (uri != null) {
                    saveFileLocally(uri);
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        com.example.knowledgeatlas.utils.ThemeUtils.applyTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_topic);
        com.example.knowledgeatlas.utils.ThemeUtils.applySystemBarInsets(this);

        Toolbar toolbar = findViewById(R.id.toolbar_add);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowTitleEnabled(false);
        }

        textHeaderTitle = findViewById(R.id.text_add_topic_title);
        editTitle = findViewById(R.id.edit_topic_title);
        editDesc = findViewById(R.id.edit_topic_desc);
        editNotes = findViewById(R.id.edit_topic_notes);
        editResources = findViewById(R.id.edit_topic_resources);
        spinnerParent = findViewById(R.id.spinner_parent);
        sliderProgress = findViewById(R.id.slider_progress);
        textProgressLabel = findViewById(R.id.text_progress_label);
        textAttachmentsEmpty = findViewById(R.id.text_attachments_empty);
        chipGroupAttachments = findViewById(R.id.chip_group_attachments);
        chipGroupPriority = findViewById(R.id.chip_group_priority);
        MaterialButton saveButton = findViewById(R.id.button_save);
        MaterialButton attachButton = findViewById(R.id.button_add_attachment);

        sliderProgress.addOnChangeListener((slider, value, fromUser) -> {
            textProgressLabel.setText("Progress: " + (int)value + "%");
        });

        attachButton.setOnClickListener(v -> filePickerLauncher.launch(new String[]{"image/*", "application/pdf"}));

        editTopicId = getIntent().getIntExtra("EDIT_TOPIC_ID", -1);
        preselectedParentTopicId = getIntent().getIntExtra(EXTRA_PARENT_TOPIC_ID, -1);
        
        loadTopics();

        saveButton.setOnClickListener(v -> saveTopic());
    }

    private void loadTopics() {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;

        AppExecutors.getInstance().diskIO().execute(() -> {
            List<Topic> loaded = AppDatabase.getInstance(this).topicDao().getAllTopics(userId);
            Set<Integer> excluded = computeExcludedParentIds(loaded, editTopicId);
            List<Topic> candidates = new ArrayList<>();
            List<String> titles = new ArrayList<>();
            titles.add("None (Root Topic)");
            for (Topic t : loaded) {
                if (!excluded.contains(t.id)) {
                    candidates.add(t);
                    titles.add(t.title);
                }
            }

            AppExecutors.getInstance().mainThread().execute(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                allTopics = loaded;
                excludedParentIds = excluded;
                parentCandidates = candidates;
                ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, titles);
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                spinnerParent.setAdapter(adapter);

                if (editTopicId != -1) {
                    loadEditData();
                } else if (preselectedParentTopicId != -1) {
                    for (int i = 0; i < parentCandidates.size(); i++) {
                        if (parentCandidates.get(i).id == preselectedParentTopicId) {
                            spinnerParent.setSelection(i + 1);
                            break;
                        }
                    }
                }
            });
        });
    }

    private Set<Integer> computeExcludedParentIds(List<Topic> topics, int targetTopicId) {
        Set<Integer> excluded = new HashSet<>();
        if (targetTopicId == -1) {
            return excluded;
        }
        excluded.add(targetTopicId);
        boolean added;
        do {
            added = false;
            for (Topic t : topics) {
                if (t.parentTopicId != null
                        && excluded.contains(t.parentTopicId)
                        && excluded.add(t.id)) {
                    added = true;
                }
            }
        } while (added);
        return excluded;
    }

    private void loadEditData() {
        AppExecutors.getInstance().diskIO().execute(() -> {
            for (Topic t : allTopics) {
                if (t.id == editTopicId) {
                    editTopic = t;
                    break;
                }
            }
            if (editTopic != null) {
                Set<String> otherPaths = new HashSet<>();
                for (Topic t : allTopics) {
                    if (t.id == editTopic.id) continue;
                    otherPaths.addAll(AttachmentUtils.decodeLocalFiles(t.localFiles));
                }
                AttachmentUtils.MigrationResult migration = AttachmentUtils.migrateLegacyAttachments(
                        getApplicationContext(),
                        editTopic.localFiles,
                        otherPaths
                );
                if (migration.changed) {
                    editTopic.localFiles = AttachmentUtils.encodeLocalFiles(migration.paths);
                    AppDatabase.getInstance(this).topicDao().updateTopic(editTopic);
                }
                List<String> loadedFiles = migration.paths;
                AppExecutors.getInstance().mainThread().execute(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    editTitle.setText(editTopic.title);
                    editDesc.setText(editTopic.description);
                    editNotes.setText(editTopic.notes);
                    editResources.setText(editTopic.resources);
                    sliderProgress.setValue(editTopic.progress);
                    textProgressLabel.setText("Progress: " + editTopic.progress + "%");
                    
                    if (editTopic.parentTopicId != null) {
                        for (int i = 0; i < parentCandidates.size(); i++) {
                            if (parentCandidates.get(i).id == editTopic.parentTopicId) {
                                spinnerParent.setSelection(i + 1);
                                break;
                            }
                        }
                    }
                    ((MaterialButton)findViewById(R.id.button_save)).setText("UPDATE TOPIC");
                    if (textHeaderTitle != null) {
                        textHeaderTitle.setText("Edit Topic");
                    }
                    
                    attachedFiles.clear();
                    attachedFiles.addAll(loadedFiles);
                    updateAttachmentsUI();
                    selectPriorityChip(editTopic.priority);
                });
            }
        });
    }

    private void saveFileLocally(Uri uri) {
        pendingAttachmentCopies++;
        String rawName = getFileName(uri);
        AppExecutors.getInstance().diskIO().execute(() -> {
            String savedPath = null;
            try {
                File file = AttachmentUtils.createUniqueAttachmentFile(getApplicationContext(), rawName);
                AttachmentUtils.copyUriToFile(getContentResolver(), uri, file);
                savedPath = file.getCanonicalPath();
            } catch (Exception ignored) {
                savedPath = null;
            }
            String finalSavedPath = savedPath;
            AppExecutors.getInstance().mainThread().execute(() -> {
                pendingAttachmentCopies = Math.max(0, pendingAttachmentCopies - 1);
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (finalSavedPath != null) {
                    attachedFiles.add(finalSavedPath);
                    newlyAddedPaths.add(finalSavedPath);
                    updateAttachmentsUI();
                } else {
                    Toast.makeText(this, "Failed to attach file", Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private String getFileName(Uri uri) {
        String result = null;
        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx != -1) result = cursor.getString(idx);
                }
            } catch (Exception ignored) {
                result = null;
            }
        }
        if (result == null) {
            result = uri.getPath();
            if (result != null) {
                int cut = result.lastIndexOf('/');
                if (cut != -1) result = result.substring(cut + 1);
            }
        }
        return AttachmentUtils.sanitizeFileName(result);
    }

    private void updateAttachmentsUI() {
        chipGroupAttachments.removeAllViews();
        if (attachedFiles.isEmpty()) {
            textAttachmentsEmpty.setVisibility(View.VISIBLE);
            chipGroupAttachments.setVisibility(View.GONE);
            return;
        }
        textAttachmentsEmpty.setVisibility(View.GONE);
        chipGroupAttachments.setVisibility(View.VISIBLE);
        for (String path : new ArrayList<>(attachedFiles)) {
            Chip chip = new Chip(this);
            chip.setText(AttachmentUtils.getDisplayName(new File(path)));
            chip.setCloseIconVisible(true);
            chip.setCheckable(false);
            chip.setEnsureMinTouchTargetSize(true);
            chip.setOnCloseIconClickListener(v -> {
                attachedFiles.remove(path);
                removedPaths.add(path);
                updateAttachmentsUI();
            });
            chipGroupAttachments.addView(chip);
        }
    }

    private void saveTopic() {
        if (pendingAttachmentCopies > 0) {
            Toast.makeText(this, "Please wait for attachment to finish loading", Toast.LENGTH_SHORT).show();
            return;
        }
        String title = editTitle.getText() != null ? editTitle.getText().toString().trim() : "";
        String desc = editDesc.getText() != null ? editDesc.getText().toString().trim() : "";
        String notes = editNotes.getText() != null ? editNotes.getText().toString().trim() : "";
        String resources = editResources.getText() != null ? editResources.getText().toString().trim() : "";

        if (title.isEmpty()) {
            editTitle.setError("Title required");
            return;
        }

        int parentIdx = spinnerParent.getSelectedItemPosition();
        Integer selectedParentId = null;
        if (parentIdx > 0 && parentIdx - 1 < parentCandidates.size()) {
            int candidateId = parentCandidates.get(parentIdx - 1).id;
            if (!excludedParentIds.contains(candidateId)) {
                selectedParentId = candidateId;
            }
        }

        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;

        int progressValue = (int) sliderProgress.getValue();
        String encodedLocalFiles = AttachmentUtils.encodeLocalFiles(attachedFiles);
        String selectedPriority = getSelectedPriority();
        List<String> retainedSnapshot = new ArrayList<>(attachedFiles);
        List<String> removedSnapshot = new ArrayList<>(removedPaths);

        Integer finalSelectedParentId = selectedParentId;
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(this);
            if (editTopicId != -1 && editTopic != null) {
                editTopic.title = title;
                editTopic.description = desc;
                editTopic.notes = notes;
                editTopic.resources = resources;
                editTopic.parentTopicId = finalSelectedParentId;
                editTopic.progress = progressValue;
                editTopic.isCompleted = (progressValue == 100);
                editTopic.localFiles = encodedLocalFiles;
                editTopic.priority = selectedPriority;
                db.topicDao().updateTopic(editTopic);
            } else {
                Topic newTopic = new Topic(title, desc, notes, resources, 1, finalSelectedParentId, userId);
                newTopic.progress = progressValue;
                newTopic.isCompleted = (progressValue == 100);
                newTopic.localFiles = encodedLocalFiles;
                newTopic.priority = selectedPriority;
                long newId = db.topicDao().insertTopic(newTopic);
                // If user created a brand-new root topic, switch Atlas into that new map session
                if (finalSelectedParentId == null && newId > 0) {
                    getApplicationContext().getSharedPreferences(
                                    com.example.knowledgeatlas.fragments.AtlasFragment.PREF_ATLAS,
                                    MODE_PRIVATE
                            )
                            .edit()
                            .putInt(com.example.knowledgeatlas.fragments.AtlasFragment.KEY_SELECTED_ROOT_PREFIX + userId, (int) newId)
                            .apply();
                }
            }
            if (!removedSnapshot.isEmpty()) {
                List<String> stillNeeded = new ArrayList<>();
                if (editTopicId != -1) {
                    stillNeeded.addAll(db.topicDao().getOtherTopicLocalFiles(editTopicId));
                } else {
                    stillNeeded.addAll(db.topicDao().getOtherTopicLocalFiles(-1));
                }
                if (!retainedSnapshot.isEmpty()) {
                    stillNeeded.add(AttachmentUtils.encodeLocalFiles(retainedSnapshot));
                }
                AttachmentUtils.deleteUnreferencedAttachments(getApplicationContext(), removedSnapshot, stillNeeded);
            }
            StudyTracker.recordStudyActivity(getApplicationContext(), userId);
            AppExecutors.getInstance().mainThread().execute(() -> {
                savedSuccessfully = true;
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(this, editTopicId != -1 ? "Topic Updated" : "Topic Saved", Toast.LENGTH_SHORT).show();
                    finish();
                }
            });
        });
    }

    private void selectPriorityChip(String priority) {
        if (chipGroupPriority == null) return;
        if (Topic.PRIORITY_RECOMMENDED.equals(priority)) {
            chipGroupPriority.check(R.id.chip_priority_recommended);
        } else if (Topic.PRIORITY_ALTERNATIVE.equals(priority)) {
            chipGroupPriority.check(R.id.chip_priority_alternative);
        } else if (Topic.PRIORITY_OPTIONAL.equals(priority)) {
            chipGroupPriority.check(R.id.chip_priority_optional);
        } else {
            chipGroupPriority.check(R.id.chip_priority_none);
        }
    }

    private String getSelectedPriority() {
        if (chipGroupPriority == null) return Topic.PRIORITY_NONE;
        int checkedId = chipGroupPriority.getCheckedChipId();
        if (checkedId == R.id.chip_priority_recommended) return Topic.PRIORITY_RECOMMENDED;
        if (checkedId == R.id.chip_priority_alternative) return Topic.PRIORITY_ALTERNATIVE;
        if (checkedId == R.id.chip_priority_optional) return Topic.PRIORITY_OPTIONAL;
        return Topic.PRIORITY_NONE;
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }

    @Override
    protected void onDestroy() {
        if (isFinishing() && !savedSuccessfully && !newlyAddedPaths.isEmpty()) {
            List<String> unsaved = new ArrayList<>(newlyAddedPaths);
            android.content.Context appContext = getApplicationContext();
            AppExecutors.getInstance().diskIO().execute(() -> {
                List<String> referenced = AppDatabase.getInstance(appContext).topicDao().getOtherTopicLocalFiles(-1);
                AttachmentUtils.deleteUnreferencedAttachments(appContext, unsaved, referenced);
            });
        }
        super.onDestroy();
    }
}