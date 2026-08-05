package com.example.knowledgeatlas.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import android.widget.TextView;
import com.example.knowledgeatlas.LoginActivity;
import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import android.widget.EditText;
import androidx.appcompat.app.AlertDialog;
import android.widget.ImageView;
import android.widget.Toast;

import java.util.List;

public class ProfileFragment extends Fragment {
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_profile, container, false);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            TextView nameText = view.findViewById(R.id.text_user_name);
            TextView emailText = view.findViewById(R.id.text_user_title);
            ImageView profileImage = view.findViewById(R.id.image_profile);
            
            profileImage.setImageResource(R.drawable.logo); // Set default logo
            
            nameText.setText(user.getDisplayName() != null && !user.getDisplayName().isEmpty() ? user.getDisplayName() : "Knowledge Seeker");
            emailText.setText(user.getEmail());
            
            if (user.getPhotoUrl() != null) {
                try {
                    profileImage.setImageURI(user.getPhotoUrl());
                } catch (Exception e) {
                    profileImage.setImageResource(R.drawable.logo);
                }
            } else {
                profileImage.setImageResource(R.drawable.logo);
            }
            
            loadStats(view, user.getUid());
        }

        view.findViewById(R.id.button_edit_profile).setOnClickListener(v -> showEditNameDialog());

        view.findViewById(R.id.button_logout).setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();
            Intent intent = new Intent(getActivity(), LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
        });

        return view;
    }

    private void loadStats(View view, String userId) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            List<Topic> allTopics = AppDatabase.getInstance(getContext()).topicDao().getAllTopics(userId);
            int completedCount = 0;
            for (Topic t : allTopics) {
                if (t.isCompleted) completedCount++;
            }

            int totalCount = allTopics.size();
            int finalCompletedCount = completedCount;
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (isAdded()) {
                    ((TextView) view.findViewById(R.id.stat_topics_created)).setText("Topics Created: " + totalCount);
                    ((TextView) view.findViewById(R.id.stat_topics_completed)).setText("Topics Completed: " + finalCompletedCount);
                }
            });
        });
    }

    private void showEditNameDialog() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        EditText input = new EditText(getContext());
        input.setHint("Enter new username");
        input.setText(user.getDisplayName());

        new AlertDialog.Builder(getContext())
                .setTitle("Change Username")
                .setView(input)
                .setPositiveButton("Update", (dialog, which) -> {
                    String newName = input.getText().toString().trim();
                    if (!newName.isEmpty()) {
                        UserProfileChangeRequest profileUpdates = new UserProfileChangeRequest.Builder()
                                .setDisplayName(newName)
                                .build();

                        user.updateProfile(profileUpdates).addOnCompleteListener(task -> {
                            if (task.isSuccessful()) {
                                Toast.makeText(getContext(), "Username updated", Toast.LENGTH_SHORT).show();
                                if (getView() != null) {
                                    ((TextView) getView().findViewById(R.id.text_user_name)).setText(newName);
                                }
                            }
                        });
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}