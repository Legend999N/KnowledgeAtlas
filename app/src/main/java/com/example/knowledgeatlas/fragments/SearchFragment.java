package com.example.knowledgeatlas.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.TopicDetailActivity;
import com.example.knowledgeatlas.adapters.TopicAdapter;
import com.example.knowledgeatlas.database.AppDatabase;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.AppExecutors;
import com.google.android.material.search.SearchView;
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayList;
import java.util.List;

public class SearchFragment extends Fragment {

    private RecyclerView recyclerView;
    private TopicAdapter adapter;
    private List<Topic> allTopics = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_search, container, false);

        recyclerView = view.findViewById(R.id.recycler_search_results);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));

        loadAllTopics();

        SearchView searchView = view.findViewById(R.id.search_view);
        searchView.getEditText().addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filterTopics(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        return view;
    }

    private void loadAllTopics() {
        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) return;

        AppExecutors.getInstance().diskIO().execute(() -> {
            allTopics = AppDatabase.getInstance(getContext()).topicDao().getAllTopics(userId);
            AppExecutors.getInstance().mainThread().execute(() -> {
                updateAdapter(allTopics);
            });
        });
    }

    private void filterTopics(String query) {
        if (query.isEmpty()) {
            updateAdapter(allTopics);
            return;
        }
        
        List<Topic> filtered = new ArrayList<>();
        for (Topic t : allTopics) {
            if (t.title.toLowerCase().contains(query.toLowerCase())) {
                filtered.add(t);
            }
        }
        updateAdapter(filtered);
    }

    private void updateAdapter(List<Topic> displayList) {
        adapter = new TopicAdapter(displayList, topic -> {
            Intent intent = new Intent(getActivity(), TopicDetailActivity.class);
            intent.putExtra("TOPIC_TITLE", topic.title);
            startActivity(intent);
        });
        recyclerView.setAdapter(adapter);
    }
}