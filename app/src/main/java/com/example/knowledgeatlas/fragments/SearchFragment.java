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
import android.widget.TextView;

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
import com.example.knowledgeatlas.utils.MotionUtils;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.search.SearchBar;
import com.google.android.material.search.SearchView;
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SearchFragment extends Fragment {

    private static final int FILTER_ALL = 0;
    private static final int FILTER_FAVORITES = 1;
    private static final int FILTER_IN_PROGRESS = 2;
    private static final int FILTER_COMPLETED = 3;

    private TopicAdapter resultsAdapter;
    private TopicAdapter overlayAdapter;
    private RecyclerView resultsRecyclerView;
    private RecyclerView overlayRecyclerView;
    private TextView emptyText;
    private TextView overlayEmptyText;
    private SearchBar searchBar;
    private SearchView searchView;
    private List<Topic> allTopics = new ArrayList<>();
    private String currentQuery = "";
    private int currentFilter = FILTER_ALL;
    private boolean hasStaggeredList = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_search, container, false);

        searchBar = view.findViewById(R.id.search_bar);
        searchView = view.findViewById(R.id.search_view);
        emptyText = view.findViewById(R.id.text_search_empty);
        overlayEmptyText = view.findViewById(R.id.text_search_view_empty);

        resultsRecyclerView = view.findViewById(R.id.recycler_search_results);
        resultsRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        resultsAdapter = createTopicAdapter();
        resultsRecyclerView.setAdapter(resultsAdapter);

        overlayRecyclerView = view.findViewById(R.id.recycler_search_view_results);
        overlayRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        overlayAdapter = createTopicAdapter();
        overlayRecyclerView.setAdapter(overlayAdapter);

        ChipGroup filterChips = view.findViewById(R.id.chip_group_search_filters);
        filterChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                currentFilter = FILTER_ALL;
            } else {
                int id = checkedIds.get(0);
                if (id == R.id.chip_filter_favorites) currentFilter = FILTER_FAVORITES;
                else if (id == R.id.chip_filter_in_progress) currentFilter = FILTER_IN_PROGRESS;
                else if (id == R.id.chip_filter_completed) currentFilter = FILTER_COMPLETED;
                else currentFilter = FILTER_ALL;
            }
            filterTopics(currentQuery);
        });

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
            if (getActivity() == null) return;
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
        List<Topic> filtered = new ArrayList<>();
        for (Topic t : allTopics) {
            if (!matchesFilter(t)) {
                continue;
            }
            if (normalized.isEmpty() || matchesQuery(t, normalized)) {
                filtered.add(t);
            }
        }
        updateAdapters(filtered);
    }

    private boolean matchesFilter(@NonNull Topic t) {
        boolean completed = t.isCompleted || t.progress >= 100;
        switch (currentFilter) {
            case FILTER_FAVORITES: return t.isFavorite;
            case FILTER_IN_PROGRESS: return !completed;
            case FILTER_COMPLETED: return completed;
            default: return true;
        }
    }

    private boolean matchesQuery(@NonNull Topic t, @NonNull String query) {
        return containsIgnoreCase(t.title, query)
                || containsIgnoreCase(t.description, query)
                || containsIgnoreCase(t.notes, query);
    }

    private boolean containsIgnoreCase(@Nullable String value, @NonNull String queryLower) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(queryLower);
    }

    private void updateAdapters(List<Topic> displayList) {
        if (resultsAdapter != null) {
            resultsAdapter.updateTopics(displayList);
        }
        if (overlayAdapter != null) {
            overlayAdapter.updateTopics(displayList);
        }
        boolean isEmpty = displayList.isEmpty();
        String message = allTopics.isEmpty()
                ? "No topics yet — add one from the Atlas tab."
                : "No topics match your search or filter.";
        if (resultsRecyclerView != null) {
            resultsRecyclerView.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
            if (!isEmpty && !hasStaggeredList) {
                MotionUtils.scheduleListStagger(resultsRecyclerView);
                hasStaggeredList = true;
            }
        }
        if (emptyText != null) {
            emptyText.setText(message);
            emptyText.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        }
        if (overlayRecyclerView != null) {
            overlayRecyclerView.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        }
        if (overlayEmptyText != null) {
            overlayEmptyText.setText(message);
            overlayEmptyText.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        }
    }
}
