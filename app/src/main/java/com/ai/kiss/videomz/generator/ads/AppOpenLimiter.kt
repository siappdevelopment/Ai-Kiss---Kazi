package com.ai.kiss.videomz.generator.ads

import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.ads.module.admob.AppOpenManager
import com.google.android.gms.ads.FullScreenContentCallback

/**
 * Limits the App Open ad shown when the user comes back to the app (open_resume) to N times per 24 hours of the install
 * ("appopen_count_by_day": install day 1, 2, 3 ... and "default"), spread evenly: one at most every 24h / N (12 = every 2 hours).
 * The count and the time of the last ad are kept on the phone, so they survive closing the app.
 * The Splash App Open ad is not counted and not limited.
 */
object AppOpenLimiter {
    private const val PREFS = "appopen_limit"
    private lateinit var app: Context
    private var started = false

    /** True once the app is past the Splash screen (MainActivity): only then a shown App Open ad is a counted one. */
    @Volatile var active = false

    fun start(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        // every time the app goes to the background the on / off state for the next return is decided (also covers a new day)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) { apply() }
        })
        val manager = AppOpenManager.getInstance()
        manager.setEnableScreenContentCallback(true)
        manager.setFullScreenContentCallback(object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                if (!active) return
                record()
                apply()
            }
        })
    }

    private fun prefs() = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** How many App Open ads the install day [day] may show (null = no limit set). */
    private fun limit(day: Int): Int? {
        val m = AdRemoteConfig.getInstance().appOpenCountByDay
        return (m[day.toString()] ?: m["default"])?.coerceAtLeast(0)
    }

    private fun shownToday(day: Int): Int = if (prefs().getInt("day", 0) == day) prefs().getInt("count", 0) else 0

    private fun record() {
        val day = AdsManager.installDay(app)
        prefs().edit().putInt("day", day).putInt("count", shownToday(day) + 1).putLong("last", System.currentTimeMillis()).apply()
    }

    fun canShow(): Boolean {
        val day = AdsManager.installDay(app)
        val max = limit(day) ?: return true
        if (max == 0 || shownToday(day) >= max) return false
        // the ads are spread over the 24 hours: N per day = one every 24h / N (12 -> every 2 hours, 24 -> every hour)
        val gapMs = 24L * 60 * 60 * 1000 / max
        return System.currentTimeMillis() - prefs().getLong("last", 0L) >= gapMs
    }

    /** Switches the return-to-app App Open ad on (Remote Config on, limit not reached) or off. */
    fun apply() {
        if (!started) return
        val m = AppOpenManager.getInstance()
        if (ResumeAdsEntryRule.shouldEnableOpenResume() && canShow()) m.enableAppResume() else m.disableAppResume()
    }
}
