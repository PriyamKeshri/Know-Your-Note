package com.noteadjudicator.ui

import android.content.Context

/**
 * Which appearance the app uses. Kept as an explicit three-way choice rather than a light/dark
 * switch: following the phone is the right default for most people, and a two-way toggle quietly
 * takes that away the first time it is touched.
 */
enum class ThemeMode(val id: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    ;

    companion object {
        private const val PREFS = "note_adjudicator_settings"
        private const val KEY = "theme_mode"

        fun load(context: Context): ThemeMode {
            val stored = context
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, SYSTEM.id)
            return entries.firstOrNull { it.id == stored } ?: SYSTEM
        }

        fun save(context: Context, mode: ThemeMode) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY, mode.id)
                .apply()
        }
    }
}
