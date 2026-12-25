package com.example.knowledgeatlas.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.knowledgeatlas.R;

public class OverviewFragment extends Fragment {
    
    public static OverviewFragment newInstance(String content) {
        OverviewFragment fragment = new OverviewFragment();
        Bundle args = new Bundle();
        args.putString("CONTENT", content);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_detail_tab, container, false);
        TextView textView = view.findViewById(R.id.text_tab_content);
        
        String content = getArguments() != null ? getArguments().getString("CONTENT") : null;
        if (content == null || content.trim().isEmpty()) {
            textView.setText("No overview available yet.");
            textView.setTextColor(textView.getHintTextColors());
        } else {
            textView.setText(content);
        }

        return view;
    }
}