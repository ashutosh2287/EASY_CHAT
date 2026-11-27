package com.chatterbox.easychat;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

/** Central access to persisted appearance preferences (theme mode + accent color). */
public final class ThemeManager {

    public static final String PREFS_NAME = "easychat_prefs";
    public static final String KEY_ACCENT = "accent_mode";
    public static final String KEY_THEME_MODE = "theme_mode";

    public static final String THEME_SYSTEM = "system";
    public static final String THEME_LIGHT = "light";
    public static final String THEME_DARK = "dark";

    private static final String[] ACCENTS = {"indigo", "violet", "azure", "teal", "rose", "forest"};
    private static final int[] THEME_STYLES = {
            R.style.Theme_EasyChat_Indigo,
            R.style.Theme_EasyChat_Violet,
            R.style.Theme_EasyChat_Azure,
            R.style.Theme_EasyChat_Teal,
            R.style.Theme_EasyChat_Rose,
            R.style.Theme_EasyChat_Forest
    };
    private static final int[] SWATCH_COLORS = {
            R.color.indigo_primary,
            R.color.violet_primary,
            R.color.azure_primary,
            R.color.teal_primary,
            R.color.rose_primary,
            R.color.forest_primary
    };
    private static final int[] LABELS = {
            R.string.accent_indigo,
            R.string.accent_violet,
            R.string.accent_azure,
            R.string.accent_teal,
            R.string.accent_rose,
            R.string.accent_forest
    };

    private ThemeManager() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** Applies the persisted theme mode before the first view is drawn. */
    public static void applyNightMode(Context context) {
        String mode = prefs(context).getString(KEY_THEME_MODE, THEME_SYSTEM);
        switch (mode == null ? THEME_SYSTEM : mode) {
            case THEME_LIGHT:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                break;
            case THEME_DARK:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                break;
            default:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
                break;
        }
    }

    /** Applies the persisted accent theme to an Activity before super.onCreate(). */
    public static void apply(Activity activity) {
        activity.setTheme(themeStyle(activity));
    }

    public static String getAccent(Context context) {
        String accent = prefs(context).getString(KEY_ACCENT, ACCENTS[0]);
        return indexOf(accent) >= 0 ? accent : ACCENTS[0];
    }

    public static void setAccent(Context context, String accent) {
        if (indexOf(accent) < 0) {
            throw new IllegalArgumentException("Unknown accent: " + accent);
        }
        prefs(context).edit().putString(KEY_ACCENT, accent).apply();
    }

    public static String getThemeMode(Context context) {
        String mode = prefs(context).getString(KEY_THEME_MODE, THEME_SYSTEM);
        return mode == null ? THEME_SYSTEM : mode;
    }

    public static void setThemeMode(Context context, String mode) {
        prefs(context).edit().putString(KEY_THEME_MODE, mode).apply();
        applyNightMode(context);
    }

    public static int themeStyle(Context context) {
        return THEME_STYLES[indexOf(getAccent(context))];
    }

    public static String[] accents() {
        return ACCENTS.clone();
    }

    public static int[] swatchColors() {
        return SWATCH_COLORS.clone();
    }

    public static int labelFor(int index) {
        return LABELS[index];
    }

    public static int indexOf(String accent) {
        for (int i = 0; i < ACCENTS.length; i++) {
            if (ACCENTS[i].equals(accent)) {
                return i;
            }
        }
        return -1;
    }
}
