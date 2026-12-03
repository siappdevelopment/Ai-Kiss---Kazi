package com.ai.kiss.videomz.generator.repo

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/**
 * The app theme chosen in Settings. Until the user picks one the app follows the system theme.
 * [apply] must run at process start (see KissApp) so every screen opens in the saved theme.
 */
object ThemeRepo {

    private const val PREFS = "theme_prefs"
    private const val KEY_MODE = "night_mode"

    /** Applies the saved mode (or the system theme when nothing was saved). */
    fun apply(context: Context) {
        AppCompatDelegate.setDefaultNightMode(savedMode(context))
    }

    /** Saves and applies [dark]; AppCompat recreates the open screens in the new theme. */
    fun setDark(context: Context, dark: Boolean) {
        val mode = if (dark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_MODE, mode).apply()
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    private fun savedMode(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
}
