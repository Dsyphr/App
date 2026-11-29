package io.github.dsyphr.data

import android.content.Context

/**
 * First-run state. Kept locally so a returning user goes straight to sign-in,
 * while a fresh install sees the welcome and 18+ gate.
 */
object OnboardingPreferences {
    private const val PREFS = "dsyphr_onboarding"
    private const val KEY_VERSION = "version"
    private const val KEY_AGE_CONFIRMED = "age_confirmed"
    private const val KEY_AGE_CONFIRMED_AT = "age_confirmed_at"
    private const val KEY_TERMS_ACCEPTED = "terms_accepted"
    private const val KEY_COMPLETED_AT = "completed_at"
    private const val KEY_TERMS_VERSION = "terms_version"
    const val CURRENT_VERSION = 1
    const val CURRENT_TERMS_VERSION = 1

    fun isComplete(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_VERSION, 0) >= CURRENT_VERSION &&
            prefs.getInt(KEY_TERMS_VERSION, 0) >= CURRENT_TERMS_VERSION &&
            prefs.getBoolean(KEY_TERMS_ACCEPTED, false) &&
            prefs.getBoolean(KEY_AGE_CONFIRMED, false)
    }

    fun complete(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_VERSION, CURRENT_VERSION)
            .putBoolean(KEY_AGE_CONFIRMED, true)
            .putBoolean(KEY_TERMS_ACCEPTED, true)
            .putLong(KEY_AGE_CONFIRMED_AT, System.currentTimeMillis())
            .putInt(KEY_TERMS_VERSION, CURRENT_TERMS_VERSION)
            .putLong(KEY_COMPLETED_AT, System.currentTimeMillis())
            .apply()
    }
}
