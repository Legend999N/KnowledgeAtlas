package com.example.knowledgeatlas;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.slider.Slider;
import com.google.firebase.auth.FirebaseAuth;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class AddTopicActivity extends AppCompatActivity {

    private TextInputEditText editTitle, editDesc, editNotes, editResources;
    private Spinner spinnerParent;
    private Slider sliderProgress;
    private TextView textProgressLabel;
    private List<Topic> allTopics = new ArrayList<>();
    private int editTopicId = -1;
    private Topic editTopic;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_topic);

        editTitle = findViewById(R.id.edit_topic_title);
        editDesc = findViewById(R.id.edit_topic_desc);
        editNotes = findViewById(R.id.edit_topic_notes);
        editResources = findViewById(R.id.edit_topic_resources);
        spinnerParent = findViewById(R.id.spinner_parent);
        sliderProgress = findViewById(R.id.slider_progress);
        textProgressLabel = findViewById(R.id.text_progress_label);
        MaterialButton saveButton = findViewById(R.id.button_save);

        sliderProgress.addOnChangeListener((slider, value, fromUser) -> {
            textProgressLabel.setText("Progress: " + (int)value + "%");
        });

        editTopicId = getIntent().getIntExtra("EDIT_TOPIC_ID", -1);
        
        loadTopics();

        saveButton.setOnClickListener(v -> saveTopic());
    }

    private void loadTopics() {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;

        AppExecutors.getInstance().diskIO().execute(() -> {
            allTopics = AppDatabase.getInstance(this).topicDao().getAllTopics(userId);
            List<String> titles = new ArrayList<>();
            titles.add("None (Root Topic)");
            for (Topic t : allTopics) titles.add(t.title);

            AppExecutors.getInstance().mainThread().execute(() -> {
                ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, titles);
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                spinnerParent.setAdapter(adapter);
                
                if (editTopicId != -1) {
                    loadEditData();
                }
            });
        });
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
                AppExecutors.getInstance().mainThread().execute(() -> {
                    editTitle.setText(editTopic.title);
                    editDesc.setText(editTopic.description);
                    editNotes.setText(editTopic.notes);
                    editResources.setText(editTopic.resources);
                    sliderProgress.setValue(editTopic.progress);
                    textProgressLabel.setText("Progress: " + editTopic.progress + "%");
                    
                    if (editTopic.parentTopicId != null) {
                        for (int i = 0; i < allTopics.size(); i++) {
                            if (allTopics.get(i).id == editTopic.parentTopicId) {
                                spinnerParent.setSelection(i + 1);
                                break;
                            }
                        }
                    }
                    ((MaterialButton)findViewById(R.id.button_save)).setText("UPDATE TOPIC");
                    ((TextView)findViewById(R.id.toolbar_add)).setText("Edit Topic");
                });
            }
        });
    }

    private void saveTopic() {
        String title = editTitle.getText().toString().trim();
        String desc = editDesc.getText().toString().trim();
        String notes = editNotes.getText().toString().trim();
        String resources = editResources.getText().toString().trim();

        if (title.isEmpty()) {
            editTitle.setError("Title required");
            return;
        }

        int parentIdx = spinnerParent.getSelectedItemPosition();
        Integer selectedParentId = null;
        if (parentIdx > 0) {
            selectedParentId = allTopics.get(parentIdx - 1).id;
        }

        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;

        int progressValue = (int) sliderProgress.getValue();

        Integer finalSelectedParentId = selectedParentId;
        AppExecutors.getInstance().diskIO().execute(() -> {
            if (editTopicId != -1 && editTopic != null) {
                editTopic.title = title;
                editTopic.description = desc;
                editTopic.notes = notes;
                editTopic.resources = resources;
                editTopic.parentTopicId = finalSelectedParentId;
                editTopic.progress = progressValue;
                editTopic.isCompleted = (progressValue == 100);
                AppDatabase.getInstance(this).topicDao().updateTopic(editTopic);
            } else {
                Topic newTopic = new Topic(title, desc, notes, resources, 1, finalSelectedParentId, userId);
                newTopic.progress = progressValue;
                newTopic.isCompleted = (progressValue == 100);
                AppDatabase.getInstance(this).topicDao().insertTopic(newTopic);
            }
            AppExecutors.getInstance().mainThread().execute(() -> {
                Toast.makeText(this, editTopicId != -1 ? "Topic Updated" : "Topic Saved", Toast.LENGTH_SHORT).show();
                finish();
            });
        });
    }
}