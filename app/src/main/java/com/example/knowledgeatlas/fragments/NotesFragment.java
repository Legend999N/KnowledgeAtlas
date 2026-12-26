package com.example.knowledgeatlas.fragments;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.util.Linkify;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.utils.NotesMarkdownUtils;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class NotesFragment extends Fragment {

    public interface OnNotesChangedListener {
        void onNotesChanged(@NonNull String updatedNotes);
    }

    private static final Pattern INLINE_TOKEN_PATTERN = Pattern.compile("(\\*\\*[^*]+\\*\\*|`[^`]+`)");

    private String currentNotes = "";

    public static NotesFragment newInstance(String content) {
        NotesFragment fragment = new NotesFragment();
        Bundle args = new Bundle();
        args.putString("CONTENT", content);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_detail_tab, container, false);
        TextView defaultText = view.findViewById(R.id.text_tab_content);
        LinearLayout containerLayout = view.findViewById(R.id.detail_tab_container);

        currentNotes = getArguments() != null ? getArguments().getString("CONTENT", "") : "";
        if (currentNotes == null || currentNotes.trim().isEmpty()) {
            defaultText.setText("No notes added yet. Tap edit to add notes or \"- [ ]\" checklists.");
            defaultText.setTextColor(defaultText.getHintTextColors());
            return view;
        }

        Context context = getContext();
        if (context == null) {
            defaultText.setText(currentNotes);
            return view;
        }

        defaultText.setVisibility(View.GONE);
        int textPrimary = MaterialColors.getColor(view, android.R.attr.textColorPrimary);
        int textSecondary = MaterialColors.getColor(view, android.R.attr.textColorSecondary);
        int surfaceVariant = MaterialColors.getColor(view, com.google.android.material.R.attr.colorSurfaceVariant);
        int outlineColor = MaterialColors.getColor(view, com.google.android.material.R.attr.colorOutline);
        int spaceXs = getResources().getDimensionPixelSize(R.dimen.space_xs);
        int spaceSm = getResources().getDimensionPixelSize(R.dimen.space_sm);
        int spaceMd = getResources().getDimensionPixelSize(R.dimen.space_md);
        int radiusMd = getResources().getDimensionPixelSize(R.dimen.radius_md);
        int strokeSubtle = getResources().getDimensionPixelSize(R.dimen.stroke_subtle);

        List<NotesMarkdownUtils.NoteBlock> blocks = NotesMarkdownUtils.parseNotes(currentNotes);
        for (NotesMarkdownUtils.NoteBlock block : blocks) {
            switch (block.type) {
                case BLANK: {
                    View spacer = new View(context);
                    containerLayout.addView(spacer, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, spaceSm));
                    break;
                }
                case HEADING: {
                    TextView heading = new TextView(context);
                    heading.setText(formatInline(block.text, surfaceVariant));
                    heading.setTextColor(textPrimary);
                    heading.setTypeface(null, Typeface.BOLD);
                    heading.setTextSize(block.level == 1 ? 20f : (block.level == 2 ? 17f : 15f));
                    heading.setTextIsSelectable(true);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.topMargin = spaceSm;
                    lp.bottomMargin = spaceXs;
                    containerLayout.addView(heading, lp);
                    break;
                }
                case CHECKLIST: {
                    MaterialCheckBox checkBox = new MaterialCheckBox(context);
                    checkBox.setText(formatInline(block.text, surfaceVariant));
                    checkBox.setTextSize(15f);
                    checkBox.setMinHeight(getResources().getDimensionPixelSize(R.dimen.min_touch_target));
                    checkBox.setChecked(block.checked);
                    applyChecklistStyle(checkBox, block.checked, textPrimary, textSecondary);

                    final int lineIndex = block.lineIndex;
                    checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
                        applyChecklistStyle(checkBox, isChecked, textPrimary, textSecondary);
                        currentNotes = NotesMarkdownUtils.toggleChecklistItem(currentNotes, lineIndex, isChecked);
                        if (getActivity() instanceof OnNotesChangedListener) {
                            ((OnNotesChangedListener) getActivity()).onNotesChanged(currentNotes);
                        }
                    });
                    containerLayout.addView(checkBox, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    break;
                }
                case BULLET: {
                    TextView bullet = new TextView(context);
                    SpannableStringBuilder sb = new SpannableStringBuilder("•  ");
                    sb.append(formatInline(block.text, surfaceVariant));
                    bullet.setText(sb);
                    bullet.setTextColor(textPrimary);
                    bullet.setTextSize(15f);
                    bullet.setLineSpacing(0f, 1.35f);
                    bullet.setTextIsSelectable(true);
                    Linkify.addLinks(bullet, Linkify.WEB_URLS);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.bottomMargin = spaceXs;
                    bullet.setPadding(spaceSm, 0, 0, 0);
                    containerLayout.addView(bullet, lp);
                    break;
                }
                case CODE_BLOCK: {
                    HorizontalScrollView scroll = new HorizontalScrollView(context);
                    scroll.setHorizontalScrollBarEnabled(false);
                    GradientDrawable bg = new GradientDrawable();
                    bg.setColor(surfaceVariant);
                    bg.setCornerRadius(radiusMd);
                    bg.setStroke(strokeSubtle, outlineColor);
                    scroll.setBackground(bg);

                    TextView code = new TextView(context);
                    code.setText(block.text);
                    code.setTypeface(Typeface.MONOSPACE);
                    code.setTextSize(13f);
                    code.setTextColor(textPrimary);
                    code.setPadding(spaceMd, spaceSm, spaceMd, spaceSm);
                    code.setTextIsSelectable(true);
                    scroll.addView(code);

                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.topMargin = spaceXs;
                    lp.bottomMargin = spaceSm;
                    containerLayout.addView(scroll, lp);
                    break;
                }
                case PARAGRAPH:
                default: {
                    TextView paragraph = new TextView(context);
                    paragraph.setText(formatInline(block.text, surfaceVariant));
                    paragraph.setTextColor(textPrimary);
                    paragraph.setTextSize(15.5f);
                    paragraph.setLineSpacing(0f, 1.4f);
                    paragraph.setTextIsSelectable(true);
                    Linkify.addLinks(paragraph, Linkify.WEB_URLS);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.bottomMargin = spaceXs;
                    containerLayout.addView(paragraph, lp);
                    break;
                }
            }
        }

        return view;
    }

    private static void applyChecklistStyle(
            @NonNull MaterialCheckBox checkBox,
            boolean checked,
            int primaryColor,
            int secondaryColor
    ) {
        if (checked) {
            checkBox.setPaintFlags(checkBox.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            checkBox.setTextColor(secondaryColor);
        } else {
            checkBox.setPaintFlags(checkBox.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
            checkBox.setTextColor(primaryColor);
        }
    }

    @NonNull
    private static CharSequence formatInline(@NonNull String text, int codeBgColor) {
        Matcher matcher = INLINE_TOKEN_PATTERN.matcher(text);
        SpannableStringBuilder sb = new SpannableStringBuilder();
        int lastEnd = 0;
        while (matcher.find()) {
            sb.append(text, lastEnd, matcher.start());
            String token = matcher.group(1);
            int start = sb.length();
            if (token.startsWith("**") && token.endsWith("**") && token.length() > 4) {
                sb.append(token.substring(2, token.length() - 2));
                sb.setSpan(new StyleSpan(Typeface.BOLD), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (token.startsWith("`") && token.endsWith("`") && token.length() > 2) {
                sb.append(' ').append(token.substring(1, token.length() - 1)).append(' ');
                sb.setSpan(new TypefaceSpan("monospace"), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new BackgroundColorSpan(codeBgColor), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else {
                sb.append(token);
            }
            lastEnd = matcher.end();
        }
        sb.append(text, lastEnd, text.length());
        return sb;
    }
}
