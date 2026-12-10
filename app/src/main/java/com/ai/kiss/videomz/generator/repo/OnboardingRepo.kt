package com.ai.kiss.videomz.generator.repo

import android.content.Context

/** Remembers whether the intro (onboarding) screens were already completed. */
object OnboardingRepo {

    private const val PREFS = "onboarding_prefs"
    private const val KEY_DONE = "intro_done"

    fun isDone(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DONE, false)

    private const val KEY_AGE_CONFIRMED = "age_18_confirmed"

    fun isAgeConfirmed(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AGE_CONFIRMED, false)

    fun markAgeConfirmed(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_AGE_CONFIRMED, true).apply()
    }

    fun markDone(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DONE, true).apply()
    }
}
