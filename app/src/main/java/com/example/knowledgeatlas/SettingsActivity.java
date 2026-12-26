package com.example.knowledgeatlas;

import android.Manifest;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;

import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.fragments.AtlasFragment;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.receivers.StudyReminderReceiver;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.AttachmentUtils;
import com.example.knowledgeatlas.utils.AuthHelper;
import com.example.knowledgeatlas.utils.ExportUtils;
import com.example.knowledgeatlas.utils.FocusTimerHelper;
import com.example.knowledgeatlas.utils.StudyReminderScheduler;
import com.example.knowledgeatlas.utils.ThemeUtils;
import com.example.knowledgeatlas.views.KnowledgeMapView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SettingsActivity extends AppCompatActivity {

    private TextInputEditText editName;
    private ShapeableImageView imageProfile;
    private TextView textInitials;
    private MaterialSwitch switchReminder;
    private MaterialSwitch switchSkipIfStudied;
    private MaterialButton buttonReminderTime;
    private TextView textStorageUsage;
    private int reminderHour = StudyReminderScheduler.DEFAULT_HOUR;
    private int reminderMinute = StudyReminderScheduler.DEFAULT_MINUTE;
    private boolean pendingTestNotification = false;

    private final ActivityResultLauncher<String> pickImageLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri != null) {
                    saveProfileImageLocally(uri);
                }
            }
    );

    private final ActivityResultLauncher<String> notificationPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            granted -> {
                if (pendingTestNotification) {
                    pendingTestNotification = false;
                    if (granted) {
                        sendTestReminderNotification();
                    } else {
                        Toast.makeText(this, "Notification permission is required for study reminders.", Toast.LENGTH_SHORT).show();
                    }
                    return;
                }
                if (granted) {
                    applyReminderState(true);
                } else {
                    if (switchReminder != null) {
                        switchReminder.setChecked(false);
                    }
                    applyReminderState(false);
                    Toast.makeText(this, "Notification permission is required for study reminders.", Toast.LENGTH_SHORT).show();
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeUtils.applyTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        ThemeUtils.applySystemBarInsets(this);

        androidx.appcompat.widget.Toolbar toolbar = findViewById(R.id.toolbar_settings);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowTitleEnabled(false);
        }

        editName = findViewById(R.id.edit_settings_name);
        imageProfile = findViewById(R.id.image_settings_profile);
        textInitials = findViewById(R.id.text_settings_initials);
        textStorageUsage = findViewById(R.id.text_storage_usage);

        setupProfileSection();
        setupAppearanceSection();
        setupMapPreferencesSection();
        setupStudyAndFocusSection();
        setupDataAndAccountSection();
        refreshStorageUsage();
    }

    private void setupProfileSection() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        TextView emailText = findViewById(R.id.text_settings_email);
        if (user != null) {
            editName.setText(user.getDisplayName());
            emailText.setText(user.getEmail() != null ? user.getEmail() : "");
            refreshAvatar(user);
        }

        View.OnClickListener pickPhoto = v -> pickImageLauncher.launch("image/*");
        findViewById(R.id.container_settings_avatar).setOnClickListener(pickPhoto);
        findViewById(R.id.button_change_photo).setOnClickListener(pickPhoto);

        findViewById(R.id.button_save_name).setOnClickListener(v -> saveDisplayName());
    }

    private void refreshAvatar(@NonNull FirebaseUser user) {
        textInitials.setText(AttachmentUtils.getUserInitials(user.getDisplayName(), user.getEmail()));
        File localPhoto = AttachmentUtils.getExistingUserProfilePhoto(this, user.getUid());
        if (localPhoto != null) {
            textInitials.setVisibility(View.GONE);
            imageProfile.setVisibility(View.VISIBLE);
            imageProfile.setImageURI(null);
            imageProfile.setImageURI(Uri.fromFile(localPhoto));
        } else {
            imageProfile.setVisibility(View.GONE);
            textInitials.setVisibility(View.VISIBLE);
        }
    }

    private void saveProfileImageLocally(@NonNull Uri uri) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "Not signed in", Toast.LENGTH_SHORT).show();
            return;
        }
        String uid = user.getUid();
        Context appContext = getApplicationContext();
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
                if (isFinishing() || isDestroyed()) return;
                if (finalSaved) {
                    refreshAvatar(user);
                    Toast.makeText(this, "Profile photo updated", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, "Failed to load image", Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void saveDisplayName() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        String newName = editName.getText() != null ? editName.getText().toString().trim() : "";
        if (newName.isEmpty()) {
            Toast.makeText(this, "Display name cannot be empty.", Toast.LENGTH_SHORT).show();
            return;
        }
        UserProfileChangeRequest request = new UserProfileChangeRequest.Builder()
                .setDisplayName(newName)
                .build();
        user.updateProfile(request).addOnCompleteListener(this, task -> {
            if (isFinishing() || isDestroyed()) return;
            if (task.isSuccessful()) {
                refreshAvatar(user);
                Toast.makeText(this, "Display name saved", Toast.LENGTH_SHORT).show();
            } else {
                Exception ex = task.getException();
                String msg = ex != null && ex.getMessage() != null ? ex.getMessage() : "Please try again.";
                Toast.makeText(this, "Failed to update name: " + msg, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void setupAppearanceSection() {
        ChipGroup modeGroup = findViewById(R.id.chip_group_night_mode);
        int currentNight = ThemeUtils.getNightMode(this);
        if (currentNight == AppCompatDelegate.MODE_NIGHT_NO) {
            modeGroup.check(R.id.chip_mode_light);
        } else if (currentNight == AppCompatDelegate.MODE_NIGHT_YES) {
            modeGroup.check(R.id.chip_mode_dark);
        } else {
            modeGroup.check(R.id.chip_mode_system);
        }
        modeGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            int target = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
            if (id == R.id.chip_mode_light) target = AppCompatDelegate.MODE_NIGHT_NO;
            else if (id == R.id.chip_mode_dark) target = AppCompatDelegate.MODE_NIGHT_YES;
            if (target != ThemeUtils.getNightMode(this)) {
                ThemeUtils.setNightMode(this, target);
            }
        });

        LinearLayout swatchesContainer = findViewById(R.id.container_theme_swatches);
        swatchesContainer.removeAllViews();
        int currentTheme = ThemeUtils.getTheme(this);
        int[] themes = {
                ThemeUtils.THEME_NEON,
                ThemeUtils.THEME_OCEAN,
                ThemeUtils.THEME_FOREST,
                ThemeUtils.THEME_SUNSET,
                ThemeUtils.THEME_ROYAL
        };
        String[] names = {
                "Neon Violet",
                "Ocean Blue",
                "Forest Green",
                "Sunset Orange",
                "Royal Purple"
        };
        String[] primaryHex = {"#7C3AED", "#0369A1", "#2E6A3E", "#C2410C", "#5B21B6"};
        String[] secondaryHex = {"#0E7490", "#0F766E", "#3F6212", "#A16207", "#0F766E"};

        float density = getResources().getDisplayMetrics().density;
        int primaryText = MaterialColors.getColor(swatchesContainer, android.R.attr.textColorPrimary);
        int selectedAccent = MaterialColors.getColor(swatchesContainer, androidx.appcompat.R.attr.colorPrimary);
        int surfaceVar = MaterialColors.getColor(swatchesContainer, com.google.android.material.R.attr.colorSurfaceVariant);

        for (int i = 0; i < themes.length; i++) {
            final int themeId = themes[i];
            boolean selected = (themeId == currentTheme);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int padH = Math.round(12 * density);
            int padV = Math.round(10 * density);
            row.setPadding(padH, padV, padH, padV);
            row.setMinimumHeight(getResources().getDimensionPixelSize(R.dimen.min_touch_target));
            row.setClickable(true);
            row.setFocusable(true);

            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setCornerRadius(12 * density);
            rowBg.setColor(selected ? surfaceVar : Color.TRANSPARENT);
            if (selected) {
                rowBg.setStroke(Math.round(1.5f * density), selectedAccent);
            }
            row.setBackground(rowBg);

            // Dual swatch dots (primary + secondary)
            View dot1 = makeSwatchDot(primaryHex[i], density);
            View dot2 = makeSwatchDot(secondaryHex[i], density);
            LinearLayout.LayoutParams dotLp1 = new LinearLayout.LayoutParams(
                    Math.round(22 * density), Math.round(22 * density));
            LinearLayout.LayoutParams dotLp2 = new LinearLayout.LayoutParams(
                    Math.round(18 * density), Math.round(18 * density));
            dotLp2.setMarginStart(Math.round(6 * density));
            row.addView(dot1, dotLp1);
            row.addView(dot2, dotLp2);

            TextView label = new TextView(this);
            label.setText(names[i]);
            label.setTextColor(primaryText);
            label.setTextSize(15f);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            labelLp.setMarginStart(Math.round(12 * density));
            row.addView(label, labelLp);

            TextView check = new TextView(this);
            check.setText(selected ? "✓ Active" : "");
            check.setTextColor(selectedAccent);
            check.setTextSize(12f);
            check.setTypeface(null, android.graphics.Typeface.BOLD);
            row.addView(check);

            row.setOnClickListener(v -> {
                if (ThemeUtils.getTheme(this) != themeId) {
                    ThemeUtils.setTheme(this, themeId);
                    recreate();
                }
            });
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = Math.round(6 * density);
            swatchesContainer.addView(row, rowLp);
        }
    }

    private View makeSwatchDot(@NonNull String hex, float density) {
        View dot = new View(this);
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(Color.parseColor(hex));
        gd.setStroke(Math.round(1 * density), Color.argb(40, 0, 0, 0));
        dot.setBackground(gd);
        return dot;
    }

    private void setupMapPreferencesSection() {
        String userId = FirebaseAuth.getInstance().getUid();
        SharedPreferences atlasPrefs = getSharedPreferences(AtlasFragment.PREF_ATLAS, Context.MODE_PRIVATE);
        String layoutKey = AtlasFragment.KEY_LAYOUT_MODE_PREFIX + (userId != null ? userId : "");

        ChipGroup layoutGroup = findViewById(R.id.chip_group_default_layout);
        int savedMode = atlasPrefs.getInt(layoutKey, KnowledgeMapView.LAYOUT_RADIAL);
        if (savedMode == KnowledgeMapView.LAYOUT_VERTICAL_SPINE) {
            layoutGroup.check(R.id.chip_layout_roadmap);
        } else if (savedMode == KnowledgeMapView.LAYOUT_GLOBE_3D) {
            layoutGroup.check(R.id.chip_layout_globe);
        } else {
            layoutGroup.check(R.id.chip_layout_radial);
        }
        layoutGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty() || userId == null) return;
            int id = checkedIds.get(0);
            int nextMode;
            if (id == R.id.chip_layout_roadmap) {
                nextMode = KnowledgeMapView.LAYOUT_VERTICAL_SPINE;
            } else if (id == R.id.chip_layout_globe) {
                nextMode = KnowledgeMapView.LAYOUT_GLOBE_3D;
            } else {
                nextMode = KnowledgeMapView.LAYOUT_RADIAL;
            }
            atlasPrefs.edit().putInt(layoutKey, nextMode).apply();
        });

        MaterialSwitch switchAutoCollapse = findViewById(R.id.switch_auto_collapse);
        switchAutoCollapse.setChecked(atlasPrefs.getBoolean(AtlasFragment.KEY_AUTO_COLLAPSE, true));
        switchAutoCollapse.setOnCheckedChangeListener((btn, checked) ->
                atlasPrefs.edit().putBoolean(AtlasFragment.KEY_AUTO_COLLAPSE, checked).apply());

        MaterialSwitch switchBadges = findViewById(R.id.switch_priority_badges);
        switchBadges.setChecked(atlasPrefs.getBoolean(AtlasFragment.KEY_SHOW_PRIORITY_BADGES, true));
        switchBadges.setOnCheckedChangeListener((btn, checked) ->
                atlasPrefs.edit().putBoolean(AtlasFragment.KEY_SHOW_PRIORITY_BADGES, checked).apply());

        MaterialSwitch switchWrap = findViewById(R.id.switch_wrap_labels);
        switchWrap.setChecked(atlasPrefs.getBoolean(AtlasFragment.KEY_WRAP_LABELS, true));
        switchWrap.setOnCheckedChangeListener((btn, checked) ->
                atlasPrefs.edit().putBoolean(AtlasFragment.KEY_WRAP_LABELS, checked).apply());
    }

    private void setupStudyAndFocusSection() {
        ChipGroup focusGroup = findViewById(R.id.chip_group_focus_preset);
        int curFocus = FocusTimerHelper.getFocusMinutes(this);
        if (curFocus <= 15) focusGroup.check(R.id.chip_focus_15);
        else if (curFocus <= 30) focusGroup.check(R.id.chip_focus_25);
        else if (curFocus <= 45) focusGroup.check(R.id.chip_focus_45);
        else focusGroup.check(R.id.chip_focus_50);

        focusGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chip_focus_15) FocusTimerHelper.setCustomDurations(this, 15, 3);
            else if (id == R.id.chip_focus_45) FocusTimerHelper.setCustomDurations(this, 45, 10);
            else if (id == R.id.chip_focus_50) FocusTimerHelper.setCustomDurations(this, 50, 10);
            else FocusTimerHelper.setCustomDurations(this, 25, 5);
        });

        switchReminder = findViewById(R.id.switch_study_reminder);
        switchSkipIfStudied = findViewById(R.id.switch_skip_if_studied);
        buttonReminderTime = findViewById(R.id.button_reminder_time);
        MaterialButton buttonTestReminder = findViewById(R.id.button_test_reminder);
        reminderHour = StudyReminderScheduler.getHour(this);
        reminderMinute = StudyReminderScheduler.getMinute(this);
        switchReminder.setChecked(StudyReminderScheduler.isEnabled(this));
        switchSkipIfStudied.setChecked(StudyReminderScheduler.shouldSkipIfStudiedToday(this));
        switchSkipIfStudied.setOnCheckedChangeListener((btn, checked) ->
                StudyReminderScheduler.setSkipIfStudiedToday(this, checked));
        updateReminderTimeButton();

        switchReminder.setOnCheckedChangeListener((btn, isChecked) -> {
            if (isChecked) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
                    pendingTestNotification = false;
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
                } else {
                    applyReminderState(true);
                }
            } else {
                applyReminderState(false);
            }
        });

        buttonReminderTime.setOnClickListener(v -> new TimePickerDialog(
                this,
                (view, hourOfDay, minute) -> {
                    reminderHour = hourOfDay;
                    reminderMinute = minute;
                    updateReminderTimeButton();
                    if (switchReminder.isChecked()) {
                        applyReminderState(true);
                    } else {
                        StudyReminderScheduler.savePreferences(this, false, reminderHour, reminderMinute);
                    }
                },
                reminderHour,
                reminderMinute,
                false
        ).show());

        buttonTestReminder.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                pendingTestNotification = true;
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            } else {
                sendTestReminderNotification();
            }
        });
    }

    private void setupDataAndAccountSection() {
        findViewById(R.id.button_settings_import).setOnClickListener(v ->
                startActivity(new Intent(this, ImportRoadmapActivity.class)));
        findViewById(R.id.button_settings_clear_exports).setOnClickListener(v -> clearExportCache());
        findViewById(R.id.button_settings_clear_map).setOnClickListener(v -> confirmClearMap());
        findViewById(R.id.button_settings_about).setOnClickListener(v -> showAboutDialog());
        findViewById(R.id.button_settings_logout).setOnClickListener(v -> confirmLogout());
        findViewById(R.id.button_settings_delete_account).setOnClickListener(v -> confirmDeleteAccount());
    }

    private void refreshStorageUsage() {
        Context appContext = getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            long attachBytes = folderSize(new File(appContext.getFilesDir(), AttachmentUtils.ATTACHMENTS_DIR_NAME));
            long exportBytes = folderSize(new File(appContext.getFilesDir(), ExportUtils.EXPORTS_DIR_NAME));
            String summary = String.format(
                    Locale.US,
                    "Local storage: %s attachments • %s export cache",
                    formatBytes(attachBytes),
                    formatBytes(exportBytes)
            );
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (!isFinishing() && !isDestroyed() && textStorageUsage != null) {
                    textStorageUsage.setText(summary);
                }
            });
        });
    }

    private void clearExportCache() {
        Context appContext = getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            File dir = new File(appContext.getFilesDir(), ExportUtils.EXPORTS_DIR_NAME);
            int deleted = 0;
            if (dir.exists() && dir.isDirectory()) {
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        if (f.isFile() && f.delete()) deleted++;
                    }
                }
            }
            int finalDeleted = deleted;
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(this, finalDeleted > 0 ? "Cleared " + finalDeleted + " cached export(s)." : "Export cache is already empty.", Toast.LENGTH_SHORT).show();
                refreshStorageUsage();
            });
        });
    }

    private void confirmClearMap() {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Delete All Topics")
                .setMessage("Remove all topics, flashcards, and quizzes on this device? This cannot be undone.")
                .setPositiveButton("Delete All", (d, which) -> {
                    Context appContext = getApplicationContext();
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
                        appContext.getSharedPreferences(AtlasFragment.PREF_ATLAS, Context.MODE_PRIVATE)
                                .edit()
                                .putBoolean("map_cleared_" + userId, true)
                                .remove(AtlasFragment.KEY_SELECTED_ROOT_PREFIX + userId)
                                .apply();
                        AppExecutors.getInstance().mainThread().execute(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            Toast.makeText(this, "Map cleared", Toast.LENGTH_SHORT).show();
                            refreshStorageUsage();
                        });
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAboutDialog() {
        String version = "2.0.0";
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (info.versionName != null) version = info.versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        new AlertDialog.Builder(this)
                .setTitle("About " + getString(R.string.app_name))
                .setMessage("Version " + version + " • Local DB v8\n\n"
                        + "Interactive knowledge maps, offline roadmap.sh PDF import, Markdown checklists, "
                        + "SM-2 flashcards, Pomodoro timer, self-check quizzes, and home-screen widget.\n\n"
                        + "Licensed under the MIT License.")
                .setPositiveButton("OK", null)
                .show();
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("Logout")
                .setMessage("Sign out of your Knowledge Atlas account? Local offline data remains on this device.")
                .setPositiveButton("Logout", (d, which) -> AuthHelper.signOut(this))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDeleteAccount() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Delete Account")
                .setMessage("Permanently delete your Firebase sign-in account and local topics for this user?")
                .setPositiveButton("Delete Account", (d, which) -> {
                    String uid = user.getUid();
                    user.delete().addOnCompleteListener(this, task -> {
                        if (isFinishing() || isDestroyed()) return;
                        if (task.isSuccessful()) {
                            Context appContext = getApplicationContext();
                            AppExecutors.getInstance().diskIO().execute(() -> {
                                AppDatabase db = AppDatabase.getInstance(appContext);
                                for (Topic t : db.topicDao().getAllTopics(uid)) {
                                    db.topicDao().deleteTopic(t);
                                }
                                db.flashcardDao().deleteAllForUser(uid);
                                db.quizDao().deleteAllForUser(uid);
                                File photo = AttachmentUtils.getExistingUserProfilePhoto(appContext, uid);
                                if (photo != null) {
                                    //noinspection ResultOfMethodCallIgnored
                                    photo.delete();
                                }
                            });
                            Toast.makeText(this, "Account deleted.", Toast.LENGTH_SHORT).show();
                            AuthHelper.signOut(this);
                        } else {
                            Exception ex = task.getException();
                            String msg = ex != null && ex.getMessage() != null ? ex.getMessage() : "Please sign out, sign back in, and retry.";
                            Toast.makeText(this, "Could not delete account: " + msg, Toast.LENGTH_LONG).show();
                        }
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateReminderTimeButton() {
        if (buttonReminderTime != null) {
            buttonReminderTime.setText("Time: " + StudyReminderScheduler.formatTimeLabel(reminderHour, reminderMinute));
        }
    }

    private void applyReminderState(boolean enabled) {
        StudyReminderScheduler.savePreferences(this, enabled, reminderHour, reminderMinute);
        if (enabled) {
            if (!StudyReminderReceiver.canPostNotifications(this)) {
                Toast.makeText(this, "Notifications are turned off for Knowledge Atlas in system settings.", Toast.LENGTH_LONG).show();
            }
            boolean exact = StudyReminderScheduler.scheduleNext(this, reminderHour, reminderMinute);
            String label = StudyReminderScheduler.formatTimeLabel(reminderHour, reminderMinute);
            String msg = exact
                    ? "Daily reminder set for " + label
                    : "Reminder set for " + label + " (allow Alarms & reminders for exact timing)";
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        } else {
            StudyReminderScheduler.cancel(this);
        }
    }

    private void sendTestReminderNotification() {
        if (!StudyReminderReceiver.canPostNotifications(this)) {
            Toast.makeText(this, "Enable notifications for Knowledge Atlas in system Settings first.", Toast.LENGTH_LONG).show();
            return;
        }
        StudyReminderReceiver.handleReminderTrigger(getApplicationContext(), true);
        Toast.makeText(this, "Test notification sent!", Toast.LENGTH_SHORT).show();
    }

    private static long folderSize(@NonNull File dir) {
        if (!dir.exists() || !dir.isDirectory()) return 0L;
        long total = 0L;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                total += f.isFile() ? f.length() : folderSize(f);
            }
        }
        return total;
    }

    @NonNull
    private static String formatBytes(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }
}
