package com.example.knowledgeatlas.fragments;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;

import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.utils.AttachmentUtils;

import java.io.File;
import java.util.List;
import java.util.Locale;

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

        List<String> paths = AttachmentUtils.decodeLocalFiles(locals);
        Context context = getContext();
        if (context != null && !paths.isEmpty()) {
            TextView localHeader = new TextView(context);
            localHeader.setText("\nLocal Attachments:");
            localHeader.setTextSize(18);
            localHeader.setPadding(0, 16, 0, 8);
            containerLayout.addView(localHeader);

            for (String path : paths) {
                File file = new File(path);
                Button fileBtn = new Button(context);
                fileBtn.setText(AttachmentUtils.getDisplayName(file));
                fileBtn.setOnClickListener(v -> openFile(path));
                containerLayout.addView(fileBtn);
            }
        }

        return view;
    }

    private void openFile(String path) {
        Context context = getContext();
        if (context == null) return;
        File shareable = AttachmentUtils.resolveShareableFile(context, path);
        if (shareable == null) {
            Toast.makeText(context, "Attachment not found or unavailable", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", shareable);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, getMimeType(shareable.getName()));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(context, "Cannot open file", Toast.LENGTH_SHORT).show();
        }
    }

    private String getMimeType(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) return "application/pdf";
        if (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/*";
        return "*/*";
    }
}