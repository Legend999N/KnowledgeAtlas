package com.example.knowledgeatlas.fragments;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.example.knowledgeatlas.FlashcardsActivity;
import com.example.knowledgeatlas.ImportRoadmapActivity;
import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.SettingsActivity;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Flashcard;
import com.example.knowledgeatlas.models.QuizQuestion;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.AttachmentUtils;
import com.example.knowledgeatlas.utils.AuthHelper;
import com.example.knowledgeatlas.utils.ExportUtils;
import com.example.knowledgeatlas.utils.MotionUtils;
import com.example.knowledgeatlas.utils.StudyTracker;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;

import java.io.File;
import java.util.List;

public class ProfileFragment extends Fragment {

    @Nullable
    private String pendingExportContent;

    private final ActivityResultLauncher<String> pickImageLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri != null) {
                    saveProfileImageLocally(uri);
                }
            }
    );

    private final ActivityResultLauncher<String> saveJsonLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument(ExportUtils.MIME_JSON), this::writePendingExport);

    private final ActivityResultLauncher<String> saveMarkdownLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument(ExportUtils.MIME_MARKDOWN), this::writePendingExport);

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_profile, container, false);

        refreshProfileUI(view);
        MotionUtils.animateFadeRiseIn(view.findViewById(R.id.card_profile_hero), 0L);
        MotionUtils.animateFadeRiseIn(view.findViewById(R.id.card_profile_snapshot), 50L);
        MotionUtils.animateFadeRiseIn(view.findViewById(R.id.card_profile_actions), 100L);
        MotionUtils.animateFadeRiseIn(view.findViewById(R.id.card_stats), 150L);

        View btnEdit = view.findViewById(R.id.button_edit_profile);
        View btnSettings = view.findViewById(R.id.button_open_settings);
        MotionUtils.attachPressFeedback(view.findViewById(R.id.container_avatar), btnEdit, btnSettings);
        view.findViewById(R.id.container_avatar).setOnClickListener(v -> pickImageLauncher.launch("image/*"));
        btnEdit.setOnClickListener(v -> showEditNameDialog());
        btnSettings.setOnClickListener(v -> {
            if (getActivity() != null) startActivity(new Intent(getActivity(), SettingsActivity.class));
        });
        view.findViewById(R.id.card_stat_flashcards).setOnClickListener(v -> {
            if (getActivity() != null) startActivity(new Intent(getActivity(), FlashcardsActivity.class));
        });
        view.findViewById(R.id.action_profile_flashcards).setOnClickListener(v -> {
            if (getActivity() != null) startActivity(new Intent(getActivity(), FlashcardsActivity.class));
        });
        view.findViewById(R.id.action_profile_import).setOnClickListener(v -> {
            if (getActivity() != null) startActivity(new Intent(getActivity(), ImportRoadmapActivity.class));
        });
        view.findViewById(R.id.action_profile_export).setOnClickListener(v -> showExportDialog());
        view.findViewById(R.id.button_reset_password).setOnClickListener(v -> sendPasswordReset());
        view.findViewById(R.id.button_logout).setOnClickListener(v -> confirmLogout());

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getView() != null) {
            refreshProfileUI(getView());
        }
    }

    private void refreshProfileUI(@NonNull View view) {
        Context context = getContext();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (context == null || user == null) {
            return;
        }
        TextView nameText = view.findViewById(R.id.text_user_name);
        TextView emailText = view.findViewById(R.id.text_user_title);
        TextView verifyBadge = view.findViewById(R.id.text_email_verification);
        TextView initialsText = view.findViewById(R.id.text_profile_initials);
        ImageView profileImage = view.findViewById(R.id.image_profile);

        String displayName = user.getDisplayName() != null && !user.getDisplayName().trim().isEmpty()
                ? user.getDisplayName().trim()
                : "Knowledge Seeker";
        nameText.setText(displayName);
        emailText.setText(user.getEmail() != null ? user.getEmail() : "");
        initialsText.setText(AttachmentUtils.getUserInitials(user.getDisplayName(), user.getEmail()));

        File localPhoto = AttachmentUtils.getExistingUserProfilePhoto(context, user.getUid());
        if (localPhoto != null) {
            initialsText.setVisibility(View.GONE);
            profileImage.setVisibility(View.VISIBLE);
            profileImage.setImageURI(null);
            profileImage.setImageURI(Uri.fromFile(localPhoto));
        } else {
            profileImage.setVisibility(View.GONE);
            initialsText.setVisibility(View.VISIBLE);
        }

        if (user.getEmail() != null && !user.getEmail().isEmpty()) {
            verifyBadge.setVisibility(View.VISIBLE);
            if (user.isEmailVerified()) {
                verifyBadge.setText("✓ Email verified");
                verifyBadge.setTextColor(MaterialColors.getColor(view, com.google.android.material.R.attr.colorSecondary));
                verifyBadge.setOnClickListener(null);
            } else {
                verifyBadge.setText("Unverified • Tap to send link");
                verifyBadge.setTextColor(MaterialColors.getColor(view, com.google.android.material.R.attr.colorTertiary));
                verifyBadge.setOnClickListener(v -> user.sendEmailVerification().addOnCompleteListener(task -> {
                    if (!isAdded() || getContext() == null) return;
                    Toast.makeText(
                            getContext(),
                            task.isSuccessful()
                                    ? "Verification email sent!"
                                    : "Could not send verification email right now.",
                            Toast.LENGTH_SHORT
                    ).show();
                }));
            }
        } else {
            verifyBadge.setVisibility(View.GONE);
        }

        loadStats(user.getUid());
    }

    private void saveProfileImageLocally(@NonNull Uri uri) {
        Context context = getContext();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (context == null || user == null) return;
        String uid = user.getUid();
        Context appContext = context.getApplicationContext();

        AppExecutors.getInstance().diskIO().execute(() -> {
            boolean saved = false;
            try {
                File file = AttachmentUtils.getUserProfilePhotoFile(appContext, uid);
                AttachmentUtils.copyUriToFile(appContext.getContentResolver(), uri, file);
                saved = true;
            } catch (Exception ignored) {
                saved = false;
            }
            boolean finalSaved = saved;
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (!isAdded() || getView() == null || getContext() == null) return;
                if (finalSaved) {
                    refreshProfileUI(getView());
                    Toast.makeText(getContext(), "Profile photo updated", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(getContext(), "Failed to save image", Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void loadStats(@NonNull String userId) {
        Context context = getContext();
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        long now = System.currentTimeMillis();

        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(appContext);
            List<Topic> allTopics = db.topicDao().getAllTopics(userId);
            List<Flashcard> allCards = db.flashcardDao().getAllFlashcards(userId);
            List<Flashcard> dueCards = db.flashcardDao().getAllDueFlashcards(userId, now);
            List<QuizQuestion> allQuestions = db.quizDao().getAllQuestions(userId);
            StudyTracker.StreakStats streak = StudyTracker.getStreakStats(appContext, userId);

            int totalTopics = allTopics.size();
            int completedCount = 0;
            int totalMinutes = 0;
            int sumProgress = 0;
            for (Topic t : allTopics) {
                totalMinutes += Math.max(0, t.studyMinutes);
                if (t.isCompleted) {
                    completedCount++;
                    sumProgress += 100;
                } else {
                    sumProgress += Math.max(0, Math.min(100, t.progress));
                }
            }
            int avgMastery = totalTopics > 0 ? Math.round(sumProgress / (float) totalTopics) : 0;
            String focusLabel = totalMinutes >= 60
                    ? (totalMinutes / 60) + "h " + (totalMinutes % 60) + "m"
                    : totalMinutes + "m";

            int finalCompleted = completedCount;
            int finalDue = dueCards.size();
            int finalTotalCards = allCards.size();
            int finalQuestions = allQuestions.size();

            AppExecutors.getInstance().mainThread().execute(() -> {
                View root = getView();
                if (!isAdded() || root == null) return;
                ((TextView) root.findViewById(R.id.stat_topics_created)).setText(String.valueOf(totalTopics));
                ((TextView) root.findViewById(R.id.stat_topics_completed)).setText(String.valueOf(finalCompleted));
                ((TextView) root.findViewById(R.id.stat_mastery_caption)).setText("Completed • " + avgMastery + "%");
                ((TextView) root.findViewById(R.id.stat_streak)).setText(streak.currentStreak + "d");
                ((TextView) root.findViewById(R.id.stat_best_streak)).setText("Streak • Best " + streak.bestStreak + "d");
                ((TextView) root.findViewById(R.id.stat_focus_time)).setText(focusLabel);
                ((TextView) root.findViewById(R.id.stat_flashcards_due)).setText(String.valueOf(finalDue));
                ((TextView) root.findViewById(R.id.stat_flashcards_caption)).setText("Cards Due (" + finalTotalCards + " total)");
                ((TextView) root.findViewById(R.id.stat_quiz_questions)).setText(String.valueOf(finalQuestions));
            });
        });
    }

    private void showEditNameDialog() {
        Context context = getContext();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (context == null || user == null) return;

        int pad = getResources().getDimensionPixelSize(R.dimen.space_md);
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);

        TextInputLayout inputLayout = new TextInputLayout(context);
        inputLayout.setHint("Display Name");
        TextInputEditText input = new TextInputEditText(context);
        input.setSingleLine(true);
        input.setText(user.getDisplayName());
        inputLayout.addView(input);
        container.addView(inputLayout);

        new AlertDialog.Builder(context)
                .setTitle("Edit Display Name")
                .setView(container)
                .setPositiveButton("Update", (dialog, which) -> {
                    String newName = input.getText() != null ? input.getText().toString().trim() : "";
                    if (newName.isEmpty()) {
                        Toast.makeText(context, "Name cannot be empty.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    UserProfileChangeRequest profileUpdates = new UserProfileChangeRequest.Builder()
                            .setDisplayName(newName)
                            .build();
                    user.updateProfile(profileUpdates).addOnCompleteListener(task -> {
                        if (!isAdded() || getContext() == null) return;
                        if (task.isSuccessful()) {
                            Toast.makeText(getContext(), "Display name updated", Toast.LENGTH_SHORT).show();
                            if (getView() != null) {
                                refreshProfileUI(getView());
                            }
                        } else {
                            Exception ex = task.getException();
                            String msg = ex != null && ex.getMessage() != null ? ex.getMessage() : "Please try again.";
                            Toast.makeText(getContext(), "Update failed: " + msg, Toast.LENGTH_LONG).show();
                        }
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showExportDialog() {
        Context context = getContext();
        String userId = FirebaseAuth.getInstance().getUid();
        if (context == null || userId == null) return;

        String[] options = new String[]{
                "Save .atlas.json Backup",
                "Save Markdown (.md)",
                "Share .atlas.json",
                "Share Markdown (.md)"
        };
        new AlertDialog.Builder(context)
                .setTitle("Export Atlas")
                .setItems(options, (d, which) -> {
                    Context appContext = context.getApplicationContext();
                    AppExecutors.getInstance().diskIO().execute(() -> {
                        List<Topic> all = AppDatabase.getInstance(appContext).topicDao().getAllTopics(userId);
                        if (all.isEmpty()) {
                            AppExecutors.getInstance().mainThread().execute(() -> {
                                if (isAdded() && getContext() != null) {
                                    Toast.makeText(getContext(), "No topics to export yet.", Toast.LENGTH_SHORT).show();
                                }
                            });
                            return;
                        }
                        boolean isJson = (which == 0 || which == 2);
                        boolean isShare = (which == 2 || which == 3);
                        String fileName = "knowledge_atlas" + (isJson ? ".atlas.json" : ".md");
                        String content = isJson
                                ? ExportUtils.buildAtlasJson("Knowledge Atlas", "Exported backup", all, null)
                                : ExportUtils.buildMarkdown("Knowledge Atlas", all, null);
                        AppExecutors.getInstance().mainThread().execute(() -> {
                            if (!isAdded() || getContext() == null) return;
                            if (isShare) {
                                ExportUtils.shareExport(
                                        getContext(),
                                        "Share Knowledge Atlas",
                                        fileName,
                                        isJson ? ExportUtils.MIME_JSON : ExportUtils.MIME_MARKDOWN,
                                        content
                                );
                            } else {
                                pendingExportContent = content;
                                if (isJson) saveJsonLauncher.launch(fileName);
                                else saveMarkdownLauncher.launch(fileName);
                            }
                        });
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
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
                        Toast.makeText(getContext(), "Backup saved!", Toast.LENGTH_SHORT).show();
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

    private void sendPasswordReset() {
        Context context = getContext();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (context == null || user == null || user.getEmail() == null) return;
        String email = user.getEmail();
        new AlertDialog.Builder(context)
                .setTitle("Reset Password")
                .setMessage("Send a password reset link to " + email + "?")
                .setPositiveButton("Send", (d, which) ->
                        FirebaseAuth.getInstance().sendPasswordResetEmail(email).addOnCompleteListener(task -> {
                            if (!isAdded() || getContext() == null) return;
                            Toast.makeText(
                                    getContext(),
                                    task.isSuccessful()
                                            ? "Password reset email sent!"
                                            : "Could not send reset email.",
                                    Toast.LENGTH_SHORT
                            ).show();
                        }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmLogout() {
        Context context = getContext();
        if (context == null) return;
        new AlertDialog.Builder(context)
                .setTitle("Logout")
                .setMessage("Sign out of your Knowledge Atlas account? Your local offline maps stay saved on this device.")
                .setPositiveButton("Logout", (d, which) -> {
                    if (getActivity() != null) {
                        AuthHelper.signOut(getActivity());
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
