package com.ai.kiss.videomz.generator.repo

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** "Watch an ad, collect coins": [COINS] per ad, at most [MAX_PER_DAY] ads a day (the count restarts every calendar day). */
object RewardRepo {
    const val MAX_PER_DAY = 6
    const val COINS = 10

    private const val PREFS = "reward"
    private const val KEY_DAY = "day"
    private const val KEY_COUNT = "count"

    private var prefs: android.content.SharedPreferences? = null
    private val _watched = MutableLiveData(0)

    /** Ads watched today (0..[MAX_PER_DAY]). */
    val watched: LiveData<Int> = _watched

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _watched.postValue(watchedToday())
    }

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    @Synchronized
    fun watchedToday(): Int {
        val p = prefs ?: return 0
        return if (p.getString(KEY_DAY, null) == today()) p.getInt(KEY_COUNT, 0) else 0
    }

    fun canWatch(): Boolean = watchedToday() < MAX_PER_DAY

    /** The ad was watched to the end: counts it and gives the coins. */
    @Synchronized
    fun claim(): Boolean {
        val p = prefs ?: return false
        val count = watchedToday()
        if (count >= MAX_PER_DAY) return false
        p.edit().putString(KEY_DAY, today()).putInt(KEY_COUNT, count + 1).apply()
        CreditsRepo.add(COINS)
        _watched.postValue(count + 1)
        return true
    }

    /** Re-reads the count (the day may have changed while the app was open). */
    fun refresh() = _watched.postValue(watchedToday())
}
