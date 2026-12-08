package com.ai.kiss.videomz.generator.repo

import android.content.Context

/**
 * Credit balance and premium flag, saved on the device. Credits are added by [BillingRepo] after a
 * Google Play purchase and spent when a generation is confirmed.
 *
 * NOTE: this is local only (the user can clear app data). For a real launch keep the balance on a
 * server and verify purchase tokens there.
 */
object CreditsRepo {
    private const val PREFS = "credits"
    private const val KEY_BALANCE = "balance"
    private const val KEY_PREMIUM = "premium"

    private var prefs: android.content.SharedPreferences? = null

    @Volatile
    var balance = 0
        private set

    @Volatile
    var isPremium = false
        private set

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        balance = p.getInt(KEY_BALANCE, 0)
        isPremium = p.getBoolean(KEY_PREMIUM, false)
    }

    /** True when the balance was never saved yet (first launch). */
    fun isFresh(): Boolean = prefs?.contains(KEY_BALANCE) != true

    @Synchronized
    fun add(credits: Int) = save(balance + credits)

    /** Takes [cost] credits. Returns false (and changes nothing) when the balance is too low. */
    @Synchronized
    fun spend(cost: Int): Boolean {
        if (balance < cost) return false
        save(balance - cost)
        return true
    }

    @Synchronized
    fun setPremium(value: Boolean) {
        isPremium = value
        prefs?.edit()?.putBoolean(KEY_PREMIUM, value)?.apply()
    }

    /** Debug builds only: starts with a demo balance so the flow can be tried. */
    @Synchronized
    fun setDemo(credits: Int) = save(credits)

    private fun save(value: Int) {
        balance = value
        prefs?.edit()?.putInt(KEY_BALANCE, value)?.apply()
    }
}
