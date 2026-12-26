package com.example.knowledgeatlas;

import android.Manifest;
import android.app.TimePickerDialog;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.AttachmentUtils;
import com.example.knowledgeatlas.utils.StudyReminderScheduler;
import com.example.knowledgeatlas.utils.ThemeUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import java.io.File;

public class SettingsActivity extends AppCompatActivity {

    private TextInputEditText editName;
    private ShapeableImageView imageProfile;
    private RadioGroup radioGroupThemes;
    private MaterialSwitch switchReminder;
    private MaterialButton buttonReminderTime;
    private int reminderHour = StudyReminderScheduler.DEFAULT_HOUR;
    private int reminderMinute = StudyReminderScheduler.DEFAULT_MINUTE;
    private boolean photoCopyInProgress = false;
    private boolean photoUpdated = false;

    private final ActivityResultLauncher<String> notificationPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            granted -> {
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

    private final ActivityResultLauncher<String> pickImageLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri != null) {
                    saveProfileImageLocally(uri);
                }
            }
    );

    private void saveProfileImageLocally(Uri uri) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "Not signed in", Toast.LENGTH_SHORT).show();
            return;
        }
        photoCopyInProgress = true;
        String uid = user.getUid();
        AppExecutors.getInstance().diskIO().execute(() -> {
            Uri savedUri = null;
            try {
                File file = AttachmentUtils.getUserProfilePhotoFile(getApplicationContext(), uid);
                AttachmentUtils.copyUriToFile(getContentResolver(), uri, file);
                savedUri = Uri.fromFile(file);
            } catch (Exception ignored) {
                savedUri = null;
            }
            Uri finalSavedUri = savedUri;
            AppExecutors.getInstance().mainThread().execute(() -> {
                photoCopyInProgress = false;
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (finalSavedUri != null) {
                    photoUpdated = true;
                    imageProfile.setImageURI(null);
                    imageProfile.setImageURI(finalSavedUri);
                } else {
                    Toast.makeText(this, "Failed to load image", Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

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
        radioGroupThemes = findViewById(R.id.radio_group_themes);
        MaterialButton buttonSave = findViewById(R.id.button_settings_save);
        MaterialButton buttonChangePhoto = findViewById(R.id.button_change_photo);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            editName.setText(user.getDisplayName());
            AttachmentUtils.bindProfilePhoto(
                    this,
                    imageProfile,
                    user.getUid(),
                    user.getPhotoUrl(),
                    R.drawable.logo
            );
        }

        // Set current theme in radio group
        int currentTheme = ThemeUtils.getTheme(this);
        switch (currentTheme) {
            case ThemeUtils.THEME_OCEAN: radioGroupThemes.check(R.id.radio_ocean); break;
            case ThemeUtils.THEME_FOREST: radioGroupThemes.check(R.id.radio_forest); break;
            case ThemeUtils.THEME_SUNSET: radioGroupThemes.check(R.id.radio_sunset); break;
            case ThemeUtils.THEME_ROYAL: radioGroupThemes.check(R.id.radio_royal); break;
            default: radioGroupThemes.check(R.id.radio_neon); break;
        }

        buttonChangePhoto.setOnClickListener(v -> pickImageLauncher.launch("image/*"));

        switchReminder = findViewById(R.id.switch_study_reminder);
        buttonReminderTime = findViewById(R.id.button_reminder_time);
        reminderHour = StudyReminderScheduler.getHour(this);
        reminderMinute = StudyReminderScheduler.getMinute(this);
        boolean reminderEnabled = StudyReminderScheduler.isEnabled(this);
        switchReminder.setChecked(reminderEnabled);
        updateReminderTimeButton();

        switchReminder.setOnCheckedChangeListener((btn, isChecked) -> {
            if (isChecked) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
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

        buttonSave.setOnClickListener(v -> saveSettings());
    }

    private void updateReminderTimeButton() {
        if (buttonReminderTime != null) {
            buttonReminderTime.setText("Reminder time: " + StudyReminderScheduler.formatTimeLabel(reminderHour, reminderMinute));
        }
    }

    private void applyReminderState(boolean enabled) {
        StudyReminderScheduler.savePreferences(this, enabled, reminderHour, reminderMinute);
        if (enabled) {
            StudyReminderScheduler.scheduleNext(this, reminderHour, reminderMinute);
        } else {
            StudyReminderScheduler.cancel(this);
        }
    }

    private void saveSettings() {
        if (photoCopyInProgress) {
            Toast.makeText(this, "Please wait for profile photo to finish loading", Toast.LENGTH_SHORT).show();
            return;
        }

        String newName = editName.getText() != null ? editName.getText().toString().trim() : "";
        int selectedTheme = ThemeUtils.THEME_NEON;
        int checkedId = radioGroupThemes.getCheckedRadioButtonId();

        if (checkedId == R.id.radio_ocean) selectedTheme = ThemeUtils.THEME_OCEAN;
        else if (checkedId == R.id.radio_forest) selectedTheme = ThemeUtils.THEME_FOREST;
        else if (checkedId == R.id.radio_sunset) selectedTheme = ThemeUtils.THEME_SUNSET;
        else if (checkedId == R.id.radio_royal) selectedTheme = ThemeUtils.THEME_ROYAL;

        ThemeUtils.setTheme(this, selectedTheme);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        String existingName = user != null && user.getDisplayName() != null ? user.getDisplayName().trim() : "";
        boolean nameChanged = !newName.isEmpty() && !newName.equals(existingName);

        if (user != null && nameChanged) {
            UserProfileChangeRequest request = new UserProfileChangeRequest.Builder()
                    .setDisplayName(newName)
                    .build();
            user.updateProfile(request).addOnCompleteListener(this, task -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (task.isSuccessful()) {
                    Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show();
                    finish();
                } else {
                    Exception ex = task.getException();
                    String msg = ex != null && ex.getMessage() != null ? ex.getMessage() : "Please try again.";
                    Toast.makeText(this, "Failed to update profile: " + msg, Toast.LENGTH_LONG).show();
                }
            });
        } else {
            String message = photoUpdated ? "Profile photo and theme saved" : "Settings saved";
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }
}