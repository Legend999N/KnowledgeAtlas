package com.example.knowledgeatlas.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure Java encoding and scoring helpers for topic self-check MCQ quizzes.
 */
public final class QuizScoringUtils {

    public static final int MASTERY_THRESHOLD_PERCENT = 80;

    private QuizScoringUtils() {}

    @NonNull
    public static String encodeOptions(@NonNull List<String> options) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < options.size(); i++) {
            if (i > 0) sb.append('\n');
            String opt = options.get(i) != null ? options.get(i) : "";
            sb.append(opt.replace("\\", "\\\\").replace("\r", "").replace("\n", "\\n"));
        }
        return sb.toString();
    }

    @NonNull
    public static List<String> decodeOptions(@Nullable String encoded) {
        List<String> list = new ArrayList<>();
        if (encoded == null || encoded.isEmpty()) {
            return list;
        }
        String[] lines = encoded.split("\n", -1);
        for (String line : lines) {
            StringBuilder out = new StringBuilder(line.length());
            boolean escaped = false;
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (escaped) {
                    if (c == 'n') out.append('\n');
                    else out.append(c);
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else {
                    out.append(c);
                }
            }
            if (escaped) out.append('\\');
            list.add(out.toString());
        }
        return list;
    }

    public static int scorePercent(int correct, int total) {
        if (total <= 0) return 0;
        int clamped = Math.max(0, Math.min(total, correct));
        return (int) Math.round((clamped * 100.0) / total);
    }

    public static boolean shouldOfferMastery(int correct, int total) {
        return total > 0 && scorePercent(correct, total) >= MASTERY_THRESHOLD_PERCENT;
    }
}
