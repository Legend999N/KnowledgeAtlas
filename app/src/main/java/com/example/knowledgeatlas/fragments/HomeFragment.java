package com.example.knowledgeatlas.fragments;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.content.Intent;
import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.TopicDetailActivity;
import com.example.knowledgeatlas.adapters.CategoryAdapter;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Category;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayList;
import java.util.List;

public class HomeFragment extends Fragment {

    private RecyclerView recyclerView;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_home, container, false);
        recyclerView = view.findViewById(R.id.recycler_view_categories);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));

        loadCategories();

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        loadCategories();
    }

    private void loadCategories() {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;

        AppExecutors.getInstance().diskIO().execute(() -> {
            Context context = getContext();
            if (context == null) return;
            AppDatabase db = AppDatabase.getInstance(context);
            if (db == null) return;

            // Fetch all topics for this user
            List<Topic> allTopics = db.topicDao().getAllTopics(userId);
            
            List<Category> displayCategories = new ArrayList<>();
            
            // Map Root Topics (parentTopicId == null) to Category display objects
            for (Topic topic : allTopics) {
                if (topic.parentTopicId == null) {
                    // Count children
                    int childCount = 0;
                    for (Topic t : allTopics) {
                        if (t.parentTopicId != null && topic.id == t.parentTopicId) childCount++;
                    }
                    
                    Category cat = new Category(topic.title, "default_icon", childCount, topic.progress, userId);
                    cat.id = topic.id;
                    displayCategories.add(cat);
                }
            }

            AppExecutors.getInstance().mainThread().execute(() -> {
                if (isAdded() && getContext() != null) {
                    CategoryAdapter adapter = new CategoryAdapter(displayCategories, category -> {
                        Intent intent = new Intent(getActivity(), TopicDetailActivity.class);
                        intent.putExtra(TopicDetailActivity.EXTRA_TOPIC_ID, category.id);
                        startActivity(intent);
                    });
                    recyclerView.setAdapter(adapter);
                }
            });
        });
    }
}