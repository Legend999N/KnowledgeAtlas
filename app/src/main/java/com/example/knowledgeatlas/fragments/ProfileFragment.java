package com.example.knowledgeatlas.fragments;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.example.knowledgeatlas.utils.AttachmentUtils;
import com.example.knowledgeatlas.utils.AuthHelper;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;

import java.util.List;

public class ProfileFragment extends Fragment {
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_profile, container, false);

        refreshProfileUI(view);

        view.findViewById(R.id.button_edit_profile).setOnClickListener(v -> showEditNameDialog());

        view.findViewById(R.id.button_logout).setOnClickListener(v -> {
            if (getActivity() != null) {
                AuthHelper.signOut(getActivity());
            }
        });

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
        ImageView profileImage = view.findViewById(R.id.image_profile);

        nameText.setText(user.getDisplayName() != null && !user.getDisplayName().isEmpty()
                ? user.getDisplayName()
                : "Knowledge Seeker");
        emailText.setText(user.getEmail());

        AttachmentUtils.bindProfilePhoto(
                context,
                profileImage,
                user.getUid(),
                user.getPhotoUrl(),
                R.drawable.logo
        );

        loadStats(user.getUid());
    }

    private void loadStats(String userId) {
        Context context = getContext();
        if (context == null) return;
        Context appContext = context.getApplicationContext();

        AppExecutors.getInstance().diskIO().execute(() -> {
            List<Topic> allTopics = AppDatabase.getInstance(appContext).topicDao().getAllTopics(userId);
            int completedCount = 0;
            for (Topic t : allTopics) {
                if (t.isCompleted) completedCount++;
            }

            int totalCount = allTopics.size();
            int finalCompletedCount = completedCount;
            AppExecutors.getInstance().mainThread().execute(() -> {
                View root = getView();
                if (!isAdded() || root == null) return;
                ((TextView) root.findViewById(R.id.stat_topics_created)).setText("Topics Created: " + totalCount);
                ((TextView) root.findViewById(R.id.stat_topics_completed)).setText("Topics Completed: " + finalCompletedCount);
            });
        });
    }

    private void showEditNameDialog() {
        Context context = getContext();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (context == null || user == null) return;

        EditText input = new EditText(context);
        input.setHint("Enter new username");
        input.setText(user.getDisplayName());

        new AlertDialog.Builder(context)
                .setTitle("Change Username")
                .setView(input)
                .setPositiveButton("Update", (dialog, which) -> {
                    String newName = input.getText().toString().trim();
                    if (!newName.isEmpty()) {
                        UserProfileChangeRequest profileUpdates = new UserProfileChangeRequest.Builder()
                                .setDisplayName(newName)
                                .build();

                        user.updateProfile(profileUpdates).addOnCompleteListener(task -> {
                            if (!isAdded() || getContext() == null) return;
                            if (task.isSuccessful()) {
                                Toast.makeText(getContext(), "Username updated", Toast.LENGTH_SHORT).show();
                                if (getView() != null) {
                                    ((TextView) getView().findViewById(R.id.text_user_name)).setText(newName);
                                }
                            } else {
                                Exception ex = task.getException();
                                String msg = ex != null && ex.getMessage() != null ? ex.getMessage() : "Please try again.";
                                Toast.makeText(getContext(), "Update failed: " + msg, Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}