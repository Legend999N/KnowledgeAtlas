package com.example.knowledgeatlas.fragments;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;

import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.utils.AttachmentUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;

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
        LinearLayout containerLayout = view.findViewById(R.id.detail_tab_container);

        String content = getArguments() != null ? getArguments().getString("CONTENT") : "";
        String locals = getArguments() != null ? getArguments().getString("LOCALS") : "";

        if (content != null && !content.trim().isEmpty()) {
            textView.setText("Web Resources:\n" + content);
            android.text.util.Linkify.addLinks(textView, android.text.util.Linkify.WEB_URLS);
        } else {
            textView.setText("No web resources added yet.");
            textView.setTextColor(textView.getHintTextColors());
        }

        List<String> paths = AttachmentUtils.decodeLocalFiles(locals);
        Context context = getContext();
        if (context != null && !paths.isEmpty()) {
            int spaceSm = getResources().getDimensionPixelSize(R.dimen.space_sm);
            int spaceLg = getResources().getDimensionPixelSize(R.dimen.space_lg);
            int minHeight = getResources().getDimensionPixelSize(R.dimen.min_touch_target);
            int strokeWidth = getResources().getDimensionPixelSize(R.dimen.stroke_subtle);
            int primaryColor = MaterialColors.getColor(view, androidx.appcompat.R.attr.colorPrimary);
            int outlineColor = MaterialColors.getColor(view, com.google.android.material.R.attr.colorOutline);
            int surfaceColor = MaterialColors.getColor(view, com.google.android.material.R.attr.colorSurface);
            int textPrimary = MaterialColors.getColor(view, android.R.attr.textColorPrimary);

            TextView localHeader = new TextView(context);
            localHeader.setText("Local Attachments");
            localHeader.setTextAppearance(R.style.TextAppearance_KnowledgeAtlas_SectionLabel);
            LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            headerParams.topMargin = spaceLg;
            headerParams.bottomMargin = spaceSm;
            containerLayout.addView(localHeader, headerParams);

            for (String path : paths) {
                File file = new File(path);
                String displayName = AttachmentUtils.getDisplayName(file);
                MaterialButton fileBtn = new MaterialButton(
                        context,
                        null,
                        com.google.android.material.R.attr.materialButtonOutlinedStyle
                );
                fileBtn.setText(displayName);
                fileBtn.setAllCaps(false);
                fileBtn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                fileBtn.setSingleLine(true);
                fileBtn.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                fileBtn.setMinHeight(minHeight);
                fileBtn.setTextColor(textPrimary);
                fileBtn.setBackgroundTintList(ColorStateList.valueOf(surfaceColor));
                fileBtn.setStrokeColor(ColorStateList.valueOf(outlineColor));
                fileBtn.setStrokeWidth(strokeWidth);
                fileBtn.setCornerRadius(getResources().getDimensionPixelSize(R.dimen.radius_md));
                fileBtn.setIconResource(getAttachmentIcon(displayName));
                fileBtn.setIconTint(ColorStateList.valueOf(primaryColor));
                fileBtn.setIconPadding(spaceSm);
                fileBtn.setOnClickListener(v -> openFile(path));

                LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                btnParams.bottomMargin = spaceSm;
                containerLayout.addView(fileBtn, btnParams);
            }
        }

        return view;
    }

    private int getAttachmentIcon(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp")) {
            return android.R.drawable.ic_menu_gallery;
        }
        if (lower.endsWith(".pdf")) {
            return android.R.drawable.ic_menu_agenda;
        }
        return android.R.drawable.ic_menu_view;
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