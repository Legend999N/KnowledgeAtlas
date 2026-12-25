package com.example.knowledgeatlas.fragments;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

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
import com.google.android.material.search.SearchBar;
import com.google.android.material.search.SearchView;
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SearchFragment extends Fragment {

    private TopicAdapter resultsAdapter;
    private TopicAdapter overlayAdapter;
    private SearchBar searchBar;
    private SearchView searchView;
    private List<Topic> allTopics = new ArrayList<>();
    private String currentQuery = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_search, container, false);

        searchBar = view.findViewById(R.id.search_bar);
        searchView = view.findViewById(R.id.search_view);

        RecyclerView recyclerView = view.findViewById(R.id.recycler_search_results);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        resultsAdapter = createTopicAdapter();
        recyclerView.setAdapter(resultsAdapter);

        RecyclerView overlayRecyclerView = view.findViewById(R.id.recycler_search_view_results);
        overlayRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        overlayAdapter = createTopicAdapter();
        overlayRecyclerView.setAdapter(overlayAdapter);

        EditText searchEditText = searchView.getEditText();
        searchEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s != null ? s.toString() : "";
                filterTopics(currentQuery);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        searchEditText.setOnEditorActionListener((v, actionId, event) -> {
            CharSequence text = searchView.getText();
            currentQuery = text != null ? text.toString() : "";
            searchBar.setText(currentQuery);
            filterTopics(currentQuery);
            searchView.hide();
            return true;
        });

        loadAllTopics();

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        loadAllTopics();
    }

    private TopicAdapter createTopicAdapter() {
        return new TopicAdapter(new ArrayList<>(), topic -> {
            Intent intent = new Intent(getActivity(), TopicDetailActivity.class);
            intent.putExtra(TopicDetailActivity.EXTRA_TOPIC_ID, topic.id);
            startActivity(intent);
        });
    }

    private void loadAllTopics() {
        Context context = getContext();
        String userId = FirebaseAuth.getInstance().getUid();
        if (context == null || userId == null) return;

        Context appContext = context.getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            List<Topic> loaded = AppDatabase.getInstance(appContext).topicDao().getAllTopics(userId);
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (!isAdded()) return;
                allTopics = loaded;
                filterTopics(currentQuery);
            });
        });
    }

    private void filterTopics(String query) {
        String normalized = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            updateAdapters(allTopics);
            return;
        }

        List<Topic> filtered = new ArrayList<>();
        for (Topic t : allTopics) {
            if (t.title != null && t.title.toLowerCase(Locale.ROOT).contains(normalized)) {
                filtered.add(t);
            }
        }
        updateAdapters(filtered);
    }

    private void updateAdapters(List<Topic> displayList) {
        if (resultsAdapter != null) {
            resultsAdapter.updateTopics(displayList);
        }
        if (overlayAdapter != null) {
            overlayAdapter.updateTopics(displayList);
        }
    }
}