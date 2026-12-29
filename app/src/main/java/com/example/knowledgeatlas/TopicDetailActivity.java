package com.example.knowledgeatlas;

import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ProgressBar;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.fragments.NotesFragment;
import com.example.knowledgeatlas.fragments.OverviewFragment;
import com.example.knowledgeatlas.fragments.ResourcesFragment;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.receivers.FocusTimerReceiver;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.AttachmentUtils;
import com.example.knowledgeatlas.utils.ExportUtils;
import com.example.knowledgeatlas.utils.FocusTimerHelper;
import com.example.knowledgeatlas.utils.StudyTracker;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;
import com.google.firebase.auth.FirebaseAuth;
import android.widget.TextView;

import android.view.Menu;
import android.view.MenuItem;
import android.content.Intent;
import androidx.appcompat.app.AlertDialog;
import android.widget.Toast;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class TopicDetailActivity extends AppCompatActivity implements NotesFragment.OnNotesChangedListener {

    public static final String EXTRA_TOPIC_ID = "TOPIC_ID";

    private int topicId = -1;
    private Topic currentTopic;
    private ViewPager2 viewPager;
    private TabLayout tabLayout;
    private TabLayoutMediator tabLayoutMediator;
    private ExtendedFloatingActionButton fabMarkLearned;
    private boolean hasLoadedOnce = false;
    @Nullable
    private String pendingExportContent;

    private final ActivityResultLauncher<String> saveJsonLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument(ExportUtils.MIME_JSON), this::writePendingExport);

    private final ActivityResultLauncher<String> saveMarkdownLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument(ExportUtils.MIME_MARKDOWN), this::writePendingExport);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        com.example.knowledgeatlas.utils.ThemeUtils.applyTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_topic_detail);
        com.example.knowledgeatlas.utils.ThemeUtils.applySystemBarInsets(this);

        Toolbar toolbar = findViewById(R.id.toolbar_detail);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowTitleEnabled(false);
        }

        viewPager = findViewById(R.id.view_pager);
        tabLayout = findViewById(R.id.tab_layout);
        fabMarkLearned = findViewById(R.id.fab_mark_learned);

        topicId = getIntent().getIntExtra(EXTRA_TOPIC_ID, -1);
        if (topicId == -1) {
            Toast.makeText(this, "Topic not found", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        loadTopicDetails(topicId);

        fabMarkLearned.setOnClickListener(v -> markAsLearned());
    }

    private void updateMarkLearnedButton() {
        if (fabMarkLearned == null || currentTopic == null) return;
        if (currentTopic.isCompleted) {
            fabMarkLearned.setText("Completed");
            fabMarkLearned.setEnabled(false);
        } else {
            fabMarkLearned.setText("Mark Learned");
            fabMarkLearned.setEnabled(true);
        }
    }

    private void markAsLearned() {
        if (currentTopic == null || currentTopic.isCompleted) return;
        String userId = FirebaseAuth.getInstance().getUid();

        AppExecutors.getInstance().diskIO().execute(() -> {
            currentTopic.isCompleted = true;
            currentTopic.progress = 100;
            AppDatabase.getInstance(this).topicDao().updateTopic(currentTopic);
            if (userId != null) {
                StudyTracker.recordStudyActivity(getApplicationContext(), userId);
            }
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    updateMarkLearnedButton();
                    if (fabMarkLearned != null) {
                        fabMarkLearned.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
                            fabMarkLearned.animate().scaleX(1.06f).scaleY(1.06f).setDuration(90L)
                                    .withEndAction(() -> fabMarkLearned.animate().scaleX(1f).scaleY(1f).setDuration(120L).start())
                                    .start();
                        }
                    }
                    Toast.makeText(this, "Topic Completed!", Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void loadTopicDetails(int id) {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) {
            finish();
            return;
        }

        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(this);
            Topic loadedTopic = db.topicDao().getTopicById(id, userId);
            if (loadedTopic != null) {
                StudyTracker.recordLastVisitedTopic(getApplicationContext(), userId, loadedTopic.id);
            }
            if (loadedTopic != null && loadedTopic.localFiles != null && !loadedTopic.localFiles.isEmpty()) {
                Set<String> sharedLegacyPaths = collectOtherTopicAttachmentPaths(db.topicDao().getAllTopics(userId), loadedTopic.id);
                AttachmentUtils.MigrationResult migration = AttachmentUtils.migrateLegacyAttachments(
                        getApplicationContext(),
                        loadedTopic.localFiles,
                        sharedLegacyPaths
                );
                if (migration.changed) {
                    loadedTopic.localFiles = AttachmentUtils.encodeLocalFiles(migration.paths);
                    db.topicDao().updateTopic(loadedTopic);
                }
            }

            AppExecutors.getInstance().mainThread().execute(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (loadedTopic == null) {
                    Toast.makeText(this, "Topic not found", Toast.LENGTH_SHORT).show();
                    finish();
                    return;
                }
                currentTopic = loadedTopic;
                hasLoadedOnce = true;
                TextView titleText = findViewById(R.id.text_detail_title);
                if (titleText != null) {
                    titleText.setText(currentTopic.title);
                }
                invalidateOptionsMenu();
                updateMarkLearnedButton();
                setupViewPager();
            });
        });
    }

    private Set<String> collectOtherTopicAttachmentPaths(List<Topic> topics, int excludedTopicId) {
        Set<String> paths = new HashSet<>();
        for (Topic topic : topics) {
            if (topic.id == excludedTopicId) continue;
            paths.addAll(AttachmentUtils.decodeLocalFiles(topic.localFiles));
        }
        return paths;
    }

    private void setupViewPager() {
        int previousTab = viewPager.getCurrentItem();
        if (tabLayoutMediator != null) {
            tabLayoutMediator.detach();
        }
        viewPager.setAdapter(new FragmentStateAdapter(this) {
            @NonNull
            @Override
            public Fragment createFragment(int position) {
                String desc = currentTopic != null ? currentTopic.description : "";
                String notes = currentTopic != null ? currentTopic.notes : "";
                String res = currentTopic != null ? currentTopic.resources : "";
                String locals = currentTopic != null ? currentTopic.localFiles : "";

                switch (position) {
                    case 0: return OverviewFragment.newInstance(desc);
                    case 1: return NotesFragment.newInstance(notes);
                    case 2: return ResourcesFragment.newInstance(res, locals);
                    default: return OverviewFragment.newInstance(desc);
                }
            }

            @Override
            public int getItemCount() {
                return 3;
            }
        });

        tabLayoutMediator = new TabLayoutMediator(tabLayout, viewPager, (tab, position) -> {
            switch (position) {
                case 0: tab.setText("Overview"); break;
                case 1: tab.setText("Notes"); break;
                case 2: tab.setText("Resources"); break;
            }
        });
        tabLayoutMediator.attach();
        viewPager.setPageTransformer((page, position) -> {
            if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
                page.setAlpha(1f);
                page.setScaleX(1f);
                page.setScaleY(1f);
                return;
            }
            float absPos = Math.abs(position);
            page.setAlpha(Math.max(0.45f, 1f - absPos * 0.45f));
            float scale = Math.max(0.96f, 1f - absPos * 0.04f);
            page.setScaleX(scale);
            page.setScaleY(scale);
        });
        if (previousTab > 0 && previousTab < 3) {
            viewPager.setCurrentItem(previousTab, false);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hasLoadedOnce && topicId != -1) {
            loadTopicDetails(topicId);
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_topic_detail, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_edit) {
            if (currentTopic != null) {
                Intent intent = new Intent(this, AddTopicActivity.class);
                intent.putExtra("EDIT_TOPIC_ID", currentTopic.id);
                startActivity(intent);
            }
            return true;
        } else if (id == R.id.action_favorite) {
            toggleFavorite(item);
            return true;
        } else if (id == R.id.action_focus_timer) {
            if (currentTopic != null) {
                showFocusTimerSheet();
            }
            return true;
        } else if (id == R.id.action_flashcards) {
            if (currentTopic != null) {
                Intent intent = new Intent(this, FlashcardsActivity.class);
                intent.putExtra(FlashcardsActivity.EXTRA_TOPIC_ID, currentTopic.id);
                intent.putExtra(FlashcardsActivity.EXTRA_TOPIC_TITLE, currentTopic.title);
                startActivity(intent);
            }
            return true;
        } else if (id == R.id.action_quiz) {
            if (currentTopic != null) {
                Intent intent = new Intent(this, QuizActivity.class);
                intent.putExtra(QuizActivity.EXTRA_TOPIC_ID, currentTopic.id);
                intent.putExtra(QuizActivity.EXTRA_TOPIC_TITLE, currentTopic.title);
                startActivity(intent);
            }
            return true;
        } else if (id == R.id.action_export_topic) {
            if (currentTopic != null) {
                showExportBranchDialog();
            }
            return true;
        } else if (id == R.id.action_delete) {
            if (currentTopic != null) {
                showDeleteConfirmation();
            }
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void toggleFavorite(MenuItem item) {
        if (currentTopic == null) return;
        currentTopic.isFavorite = !currentTopic.isFavorite;
        
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase.getInstance(this).topicDao().updateTopic(currentTopic);
            AppExecutors.getInstance().mainThread().execute(() -> {
                updateFavoriteIcon(item);
                Toast.makeText(this, currentTopic.isFavorite ? "Added to Favorites" : "Removed from Favorites", Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void updateFavoriteIcon(MenuItem item) {
        if (currentTopic != null && item != null) {
            item.setIcon(currentTopic.isFavorite ? android.R.drawable.btn_star_big_on : android.R.drawable.btn_star_big_off);
        }
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem favItem = menu.findItem(R.id.action_favorite);
        updateFavoriteIcon(favItem);
        return super.onPrepareOptionsMenu(menu);
    }

    private void showFocusTimerSheet() {
        if (currentTopic == null) return;
        Topic topic = currentTopic;
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View sheet = LayoutInflater.from(this).inflate(R.layout.dialog_focus_timer, null);
        dialog.setContentView(sheet);

        TextView textTopic = sheet.findViewById(R.id.text_timer_topic);
        TextView textTotal = sheet.findViewById(R.id.text_timer_studied_total);
        Chip chipFocus = sheet.findViewById(R.id.chip_mode_focus);
        Chip chipBreak = sheet.findViewById(R.id.chip_mode_break);
        TextView textCountdown = sheet.findViewById(R.id.text_timer_countdown);
        ProgressBar progressBar = sheet.findViewById(R.id.progress_focus_timer);
        MaterialButton btnToggle = sheet.findViewById(R.id.button_timer_toggle);
        MaterialButton btnReset = sheet.findViewById(R.id.button_timer_reset);
        MaterialButton btnLog = sheet.findViewById(R.id.button_timer_log);

        textTopic.setText(topic.title);
        textTotal.setText("Total focused on this topic: " + topic.studyMinutes + " min");

        int customFocusMin = FocusTimerHelper.getFocusMinutes(this);
        int customBreakMin = FocusTimerHelper.getBreakMinutes(this);
        long customFocusMs = FocusTimerHelper.getFocusDurationMs(this);
        long customBreakMs = FocusTimerHelper.getBreakDurationMs(this);
        chipFocus.setText("Focus " + customFocusMin + "m");
        chipBreak.setText("Break " + customBreakMin + "m");

        FocusTimerHelper.TimerState[] stateRef = new FocusTimerHelper.TimerState[]{
                FocusTimerHelper.loadState(this, topic.id)
        };
        if (stateRef[0].isBreak) {
            chipBreak.setChecked(true);
        } else {
            chipFocus.setChecked(true);
        }

        Handler handler = new Handler(Looper.getMainLooper());
        Runnable[] tickRef = new Runnable[1];

        Runnable updateUi = () -> {
            FocusTimerHelper.TimerState s = stateRef[0];
            long remaining = s.isRunning
                    ? Math.max(0L, s.endElapsedMs - SystemClock.elapsedRealtime())
                    : s.remainingMs;
            textCountdown.setText(FocusTimerHelper.formatTime(remaining));
            progressBar.setProgress(FocusTimerHelper.computeProgressPercent(s.totalMs, remaining));
            btnToggle.setText(s.isRunning ? "Pause" : (s.isBreak ? "Start Break" : "Start Focus"));
            int elapsedMins = FocusTimerHelper.elapsedWholeMinutes(s.totalMs, remaining);
            btnLog.setVisibility(!s.isBreak && elapsedMins >= 1 ? View.VISIBLE : View.GONE);
            btnLog.setText("Save & Log +" + elapsedMins + " min");
        };

        Runnable finishSession = () -> {
            FocusTimerHelper.TimerState s = stateRef[0];
            FocusTimerHelper.cancelAlarm(this);
            // Exactly-once guard: skip logging/alerting if the background alarm already handled it
            if (!FocusTimerHelper.consumeRunningSession(this, topic.id, s.endElapsedMs)) {
                stateRef[0] = new FocusTimerHelper.TimerState(
                        topic.id, s.isBreak, false, s.totalMs, s.totalMs, 0L
                );
                updateUi.run();
                return;
            }
            int minutesToLog = s.isBreak ? 0 : Math.max(1, FocusTimerHelper.elapsedWholeMinutes(s.totalMs, 0L));
            stateRef[0] = new FocusTimerHelper.TimerState(
                    topic.id, s.isBreak, false, s.totalMs, s.totalMs, 0L
            );
            sheet.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            FocusTimerReceiver.playCompletionAlert(this, s.isBreak);
            if (minutesToLog > 0) {
                logStudyMinutes(topic, minutesToLog, textTotal);
            } else {
                Toast.makeText(this, "Break complete — ready to focus!", Toast.LENGTH_SHORT).show();
            }
            updateUi.run();
        };

        tickRef[0] = new Runnable() {
            @Override
            public void run() {
                if (!dialog.isShowing()) return;
                FocusTimerHelper.TimerState s = stateRef[0];
                if (!s.isRunning) return;
                long remaining = s.endElapsedMs - SystemClock.elapsedRealtime();
                if (remaining <= 0L) {
                    finishSession.run();
                    return;
                }
                updateUi.run();
                handler.postDelayed(this, 500L);
            }
        };

        chipFocus.setOnClickListener(v -> {
            handler.removeCallbacks(tickRef[0]);
            FocusTimerHelper.cancelAlarm(this);
            stateRef[0] = new FocusTimerHelper.TimerState(topic.id, false, false, customFocusMs, customFocusMs, 0L);
            FocusTimerHelper.saveState(this, stateRef[0]);
            updateUi.run();
        });

        chipBreak.setOnClickListener(v -> {
            handler.removeCallbacks(tickRef[0]);
            FocusTimerHelper.cancelAlarm(this);
            stateRef[0] = new FocusTimerHelper.TimerState(topic.id, true, false, customBreakMs, customBreakMs, 0L);
            FocusTimerHelper.saveState(this, stateRef[0]);
            updateUi.run();
        });

        btnToggle.setOnClickListener(v -> {
            FocusTimerHelper.TimerState s = stateRef[0];
            if (s.isRunning) {
                long remaining = Math.max(0L, s.endElapsedMs - SystemClock.elapsedRealtime());
                stateRef[0] = new FocusTimerHelper.TimerState(topic.id, s.isBreak, false, s.totalMs, remaining, 0L);
                FocusTimerHelper.cancelAlarm(this);
                FocusTimerHelper.saveState(this, stateRef[0]);
                handler.removeCallbacks(tickRef[0]);
            } else {
                long remaining = s.remainingMs > 0L ? s.remainingMs : s.totalMs;
                long endElapsed = SystemClock.elapsedRealtime() + remaining;
                stateRef[0] = new FocusTimerHelper.TimerState(topic.id, s.isBreak, true, s.totalMs, remaining, endElapsed);
                FocusTimerHelper.saveState(this, stateRef[0]);
                FocusTimerHelper.scheduleAlarm(this, stateRef[0], topic.title != null ? topic.title : "Focus session");
                handler.post(tickRef[0]);
            }
            updateUi.run();
        });

        btnReset.setOnClickListener(v -> {
            handler.removeCallbacks(tickRef[0]);
            FocusTimerHelper.cancelAlarm(this);
            FocusTimerReceiver.stopActiveAlert();
            FocusTimerHelper.TimerState s = stateRef[0];
            stateRef[0] = new FocusTimerHelper.TimerState(topic.id, s.isBreak, false, s.totalMs, s.totalMs, 0L);
            FocusTimerHelper.clearState(this, topic.id);
            updateUi.run();
        });

        btnLog.setOnClickListener(v -> {
            FocusTimerHelper.TimerState s = stateRef[0];
            long remaining = s.isRunning
                    ? Math.max(0L, s.endElapsedMs - SystemClock.elapsedRealtime())
                    : s.remainingMs;
            int elapsedMins = FocusTimerHelper.elapsedWholeMinutes(s.totalMs, remaining);
            handler.removeCallbacks(tickRef[0]);
            FocusTimerHelper.cancelAlarm(this);
            FocusTimerHelper.clearState(this, topic.id);
            stateRef[0] = new FocusTimerHelper.TimerState(topic.id, false, false, customFocusMs, customFocusMs, 0L);
            if (elapsedMins >= 1) {
                logStudyMinutes(topic, elapsedMins, textTotal);
            }
            updateUi.run();
        });

        dialog.setOnDismissListener(d -> handler.removeCallbacks(tickRef[0]));
        updateUi.run();
        if (stateRef[0].isRunning) {
            if (stateRef[0].remainingMs <= 0L) {
                finishSession.run();
            } else {
                handler.post(tickRef[0]);
            }
        }
        dialog.show();
    }

    private void logStudyMinutes(@NonNull Topic topic, int minutes, @NonNull TextView textTotal) {
        if (minutes <= 0) return;
        topic.studyMinutes += minutes;
        String userId = FirebaseAuth.getInstance().getUid();
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase.getInstance(getApplicationContext()).topicDao().updateTopic(topic);
            if (userId != null) {
                StudyTracker.recordStudyActivity(getApplicationContext(), userId);
            }
        });
        textTotal.setText("Total focused on this topic: " + topic.studyMinutes + " min");
        Toast.makeText(this, "Logged +" + minutes + " focus min!", Toast.LENGTH_SHORT).show();
    }

    private void showExportBranchDialog() {
        if (currentTopic == null) return;
        String label = currentTopic.title != null ? currentTopic.title : "Branch";
        String[] options = new String[]{
                "Save .atlas.json (Shareable)",
                "Save Markdown (.md)",
                "Share .atlas.json",
                "Share Markdown (.md)"
        };
        new AlertDialog.Builder(this)
                .setTitle("Export \"" + label + "\"")
                .setItems(options, (d, which) -> runExportBranch(currentTopic.id, label, which))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void runExportBranch(int rootTopicId, @NonNull String label, int mode) {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;
        AppExecutors.getInstance().diskIO().execute(() -> {
            List<Topic> allTopics = AppDatabase.getInstance(getApplicationContext()).topicDao().getAllTopics(userId);
            boolean isJson = (mode == 0 || mode == 2);
            boolean isShare = (mode == 2 || mode == 3);
            String fileName = ExportUtils.sanitizeExportBaseName(label) + (isJson ? ".atlas.json" : ".md");
            String content = isJson
                    ? ExportUtils.buildAtlasJson(label, "Exported from Knowledge Atlas", allTopics, rootTopicId)
                    : ExportUtils.buildMarkdown(label, allTopics, rootTopicId);
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (isShare) {
                    ExportUtils.shareExport(
                            this,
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
        if (uri == null || content == null) return;
        AppExecutors.getInstance().diskIO().execute(() -> {
            try {
                ExportUtils.writeTextToUri(getApplicationContext(), uri, content);
                AppExecutors.getInstance().mainThread().execute(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, "Export saved!", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                AppExecutors.getInstance().mainThread().execute(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, "Export failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void showDeleteConfirmation() {
        new AlertDialog.Builder(this)
                .setTitle("Delete Topic")
                .setMessage("Are you sure you want to delete this topic?")
                .setPositiveButton("Delete", (dialog, which) -> deleteTopic())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteTopic() {
        if (currentTopic == null) return;
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;
        Topic topicToDelete = currentTopic;
        List<String> filesToCheck = AttachmentUtils.decodeLocalFiles(topicToDelete.localFiles);
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(this);
            List<String> otherFiles = db.topicDao().getOtherTopicLocalFiles(topicToDelete.id);
            db.topicDao().reparentChildren(topicToDelete.id, topicToDelete.parentTopicId, userId);
            db.flashcardDao().deleteFlashcardsForTopic(topicToDelete.id, userId);
            db.quizDao().deleteQuestionsForTopic(topicToDelete.id, userId);
            db.topicDao().deleteTopic(topicToDelete);
            AttachmentUtils.deleteUnreferencedAttachments(getApplicationContext(), filesToCheck, otherFiles);
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(this, "Topic deleted", Toast.LENGTH_SHORT).show();
                    finish();
                }
            });
        });
    }

    @Override
    public void onNotesChanged(@NonNull String updatedNotes) {
        if (currentTopic == null) return;
        currentTopic.notes = updatedNotes;
        Topic topicToSave = currentTopic;
        String userId = FirebaseAuth.getInstance().getUid();
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase.getInstance(getApplicationContext()).topicDao().updateTopic(topicToSave);
            if (userId != null) {
                StudyTracker.recordStudyActivity(getApplicationContext(), userId);
            }
        });
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }
}