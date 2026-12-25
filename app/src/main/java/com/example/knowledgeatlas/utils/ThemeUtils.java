package com.example.knowledgeatlas.utils;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.knowledgeatlas.R;

public class ThemeUtils {
    private static final String PREF_NAME = "theme_prefs";
    private static final String KEY_THEME = "current_theme";
    private static final String KEY_NIGHT_MODE = "night_mode";

    public static final int THEME_NEON = 0;
    public static final int THEME_OCEAN = 1;
    public static final int THEME_FOREST = 2;
    public static final int THEME_SUNSET = 3;
    public static final int THEME_ROYAL = 4;

    public static void setTheme(Context context, int theme) {
        SharedPreferences.Editor editor = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit();
        editor.putInt(KEY_THEME, theme);
        editor.apply();
    }

    public static int getTheme(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getInt(KEY_THEME, THEME_NEON);
    }

    public static void setNightMode(Context context, int nightMode) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_NIGHT_MODE, nightMode)
                .apply();
        AppCompatDelegate.setDefaultNightMode(nightMode);
    }

    public static int getNightMode(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_NIGHT_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    public static void applyTheme(Activity activity) {
        int savedNightMode = getNightMode(activity);
        if (AppCompatDelegate.getDefaultNightMode() != savedNightMode) {
            AppCompatDelegate.setDefaultNightMode(savedNightMode);
        }
        int theme = getTheme(activity);
        switch (theme) {
            case THEME_OCEAN: activity.setTheme(R.style.Theme_KnowledgeAtlas_Ocean); break;
            case THEME_FOREST: activity.setTheme(R.style.Theme_KnowledgeAtlas_Forest); break;
            case THEME_SUNSET: activity.setTheme(R.style.Theme_KnowledgeAtlas_Sunset); break;
            case THEME_ROYAL: activity.setTheme(R.style.Theme_KnowledgeAtlas_Royal); break;
            default: activity.setTheme(R.style.Theme_KnowledgeAtlas); break;
        }
    }

    public static void applySystemBarInsets(Activity activity) {
        ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null || content.getChildCount() == 0) {
            return;
        }
        View root = content.getChildAt(0);
        int initialLeft = root.getPaddingLeft();
        int initialTop = root.getPaddingTop();
        int initialRight = root.getPaddingRight();
        int initialBottom = root.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars()
                            | WindowInsetsCompat.Type.displayCutout()
                            | WindowInsetsCompat.Type.ime()
            );
            v.setPadding(
                    initialLeft + insets.left,
                    initialTop + insets.top,
                    initialRight + insets.right,
                    initialBottom + insets.bottom
            );
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(root);
    }
}