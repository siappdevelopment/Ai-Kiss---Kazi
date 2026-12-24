package com.ai.kiss.videomz.generator.repo

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData

/**
 * Coin balance and premium flag. The real balance lives on the server (per device id) and is
 * synced from it ([syncServer]); the server also takes the coins when a generation runs.
 *
 * Coins bought through Google Play are kept in [pending] until the backend has an endpoint that
 * verifies a purchase token and credits the account; until then they are shown but the server
 * does not know them.
 */
object CreditsRepo {
    private const val PREFS = "credits"
    private const val KEY_BALANCE = "balance"
    private const val KEY_PENDING = "pending"
    private const val KEY_PREMIUM = "premium"
    private const val KEY_LOCAL = "local_spent"

    private var prefs: android.content.SharedPreferences? = null
    private var server = 0
    private var pending = 0

    /** Coins taken for jobs the server does not charge (mytrend videos): kept here so a server sync does not give them back. */
    private var localSpent = 0

    /** Total shown in the app: server coins + purchases the server has not credited yet. */
    @Volatile
    var balance = 0
        private set

    private val _live = MutableLiveData(0)

    /** The balance as live data: every coin badge in the app watches this. */
    val live: LiveData<Int> = _live

    @Volatile
    var isPremium = false
        private set

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        server = p.getInt(KEY_BALANCE, 0)
        pending = p.getInt(KEY_PENDING, 0)
        localSpent = p.getInt(KEY_LOCAL, 0)
        balance = shown()
        _live.postValue(balance)
        isPremium = p.getBoolean(KEY_PREMIUM, false)
    }

    /** The balance the app shows: the server's coins + unverified purchases - coins taken locally. */
    private fun shown(): Int = (server + pending - localSpent).coerceAtLeast(0)

    /** True when the balance was never saved yet (first launch). */
    fun isFresh(): Boolean = prefs?.contains(KEY_BALANCE) != true

    /** A Google Play purchase: shown at once, credited on the server later (see class doc). */
    @Synchronized
    fun add(credits: Int) {
        pending += credits
        save()
    }

    /** The server's answer is the truth for its part of the balance. */
    @Synchronized
    fun syncServer(tokens: Int) {
        server = tokens
        save()
    }

    /** Takes [cost] coins in the app right away (the server takes its own when the job runs). */
    @Synchronized
    fun spend(cost: Int): Boolean {
        if (balance < cost) return false
        val fromServer = minOf(server, cost)
        server -= fromServer
        pending -= cost - fromServer
        save()
        return true
    }

    /** Takes [cost] coins for a job the server does not charge; stays taken after the next server sync. */
    @Synchronized
    fun spendLocal(cost: Int): Boolean {
        if (balance < cost) return false
        localSpent += cost
        save()
        return true
    }

    /** A job paid with [spendLocal] failed or was cancelled: the coins come back. */
    @Synchronized
    fun refundLocal(cost: Int) {
        localSpent = (localSpent - cost).coerceAtLeast(0)
        save()
    }

    @Synchronized
    fun setPremium(value: Boolean) {
        isPremium = value
        prefs?.edit()?.putBoolean(KEY_PREMIUM, value)?.apply()
    }

    private fun save() {
        balance = shown()
        _live.postValue(balance)
        prefs?.edit()?.putInt(KEY_BALANCE, server)?.putInt(KEY_PENDING, pending)?.putInt(KEY_LOCAL, localSpent)?.apply()
    }
}
