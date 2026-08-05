package com.example.knowledgeatlas.utils;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

import com.example.knowledgeatlas.R;

public class ThemeUtils {
    private static final String PREF_NAME = "theme_prefs";
    private static final String KEY_THEME = "current_theme";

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

    public static void applyTheme(Activity activity) {
        int theme = getTheme(activity);
        switch (theme) {
            case THEME_OCEAN: activity.setTheme(R.style.Theme_KnowledgeAtlas_Ocean); break;
            case THEME_FOREST: activity.setTheme(R.style.Theme_KnowledgeAtlas_Forest); break;
            case THEME_SUNSET: activity.setTheme(R.style.Theme_KnowledgeAtlas_Sunset); break;
            case THEME_ROYAL: activity.setTheme(R.style.Theme_KnowledgeAtlas_Royal); break;
            default: activity.setTheme(R.style.Theme_KnowledgeAtlas); break;
        }
    }
}