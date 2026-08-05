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

import android.widget.LinearLayout;
import android.widget.Button;
import android.content.Intent;
import android.net.Uri;
import androidx.core.content.FileProvider;
import java.io.File;

public class ResourcesFragment extends Fragment {

    public static ResourcesFragment newInstance(String content, String localFiles) {
        ResourcesFragment fragment = new ResourcesFragment();
        Bundle args = new Bundle();
        args.putString("CONTENT", content);
        args.putString("LOCALS", localFiles);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_detail_tab, container, false);
        TextView textView = view.findViewById(R.id.text_tab_content);
        LinearLayout containerLayout = (LinearLayout) view;

        String content = getArguments() != null ? getArguments().getString("CONTENT") : "";
        String locals = getArguments() != null ? getArguments().getString("LOCALS") : "";
        
        textView.setText(content != null && !content.isEmpty() ? "Web Resources:\n" + content : "No web resources.");
        android.text.util.Linkify.addLinks(textView, android.text.util.Linkify.WEB_URLS);

        if (locals != null && !locals.isEmpty()) {
            TextView localHeader = new TextView(getContext());
            localHeader.setText("\nLocal Attachments:");
            localHeader.setTextSize(18);
            localHeader.setPadding(0, 16, 0, 8);
            containerLayout.addView(localHeader);

            String[] paths = locals.split("\\|");
            for (String path : paths) {
                if (path.isEmpty()) continue;
                File file = new File(path);
                Button fileBtn = new Button(getContext());
                fileBtn.setText(file.getName());
                fileBtn.setOnClickListener(v -> openFile(file));
                containerLayout.addView(fileBtn);
            }
        }

        return view;
    }

    private void openFile(File file) {
        try {
            Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".provider", file);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, getMimeType(file.getName()));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        } catch (Exception e) {
            android.widget.Toast.makeText(getContext(), "Cannot open file", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private String getMimeType(String fileName) {
        if (fileName.endsWith(".pdf")) return "application/pdf";
        if (fileName.endsWith(".png") || fileName.endsWith(".jpg") || fileName.endsWith(".jpeg")) return "image/*";
        return "*/*";
    }
}