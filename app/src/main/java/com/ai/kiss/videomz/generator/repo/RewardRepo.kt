package com.ai.kiss.videomz.generator.repo

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.ai.kiss.videomz.generator.api.ApiException
import com.ai.kiss.videomz.generator.api.KissApi
import kotlin.concurrent.thread

/**
 * "Watch an ad, collect coins". Everything comes from the server (GET /api/rewards/status, POST /api/rewards/claim):
 * the daily limit, the coins per ad, how many were watched and when the day restarts. Nothing is counted in the app.
 */
object RewardRepo {
    /** One snapshot of the server's answer. [resetAt] is on the [SystemClock.elapsedRealtime] clock, so a wrong phone date does not matter. */
    class State(val loaded: Boolean, val limit: Int, val watched: Int, val coins: Int, private val resetAt: Long) {
        val remaining: Int get() = (limit - watched).coerceAtLeast(0)

        /** Seconds until the daily count restarts (0 = already restarted). */
        fun resetsInSeconds(): Long = ((resetAt - SystemClock.elapsedRealtime()) / 1000).coerceAtLeast(0)
    }

    private var app: Context? = null
    private val main = Handler(Looper.getMainLooper())
    private val _state = MutableLiveData(State(false, 5, 0, 10, 0))

    val state: LiveData<State> = _state

    /** Coins one ad gives (the server's `reward_tokens`). */
    val coins: Int get() = _state.value?.coins ?: 10

    fun init(context: Context) {
        app = context.applicationContext
        refresh()
    }

    private fun apply(info: KissApi.RewardInfo) {
        _state.postValue(State(true, info.limit, info.watched, info.rewardTokens, SystemClock.elapsedRealtime() + info.resetsIn * 1000))
    }

    /** True when an ad may be offered: the server has not said the limit is reached, or the day has restarted since. */
    fun canWatch(): Boolean {
        val s = _state.value ?: return true
        return !s.loaded || s.remaining > 0 || s.resetsInSeconds() == 0L
    }

    /** Asks the server for the current state; [onDone] (main thread) gets the new state, or null when there was no answer. */
    fun refresh(onDone: ((State?) -> Unit)? = null) {
        val ctx = app ?: return onDone?.invoke(null) ?: Unit
        thread(name = "reward-status") {
            val ok = runCatching { KissApi.rewardStatus(ctx, coins) }.getOrNull()
            ok?.let { apply(it) }
            if (onDone != null) main.post { onDone(if (ok != null) _state.value else null) }
        }
    }

    /**
     * The ad was watched to the end: asks the server for the coins. [onDone] (main thread) gets the info of the claim,
     * or a failure; an [ApiException] with code "LIMIT" means today's limit is used up (HTTP 429).
     */
    fun claim(onDone: (Result<KissApi.RewardInfo>) -> Unit) {
        val ctx = app ?: return onDone(Result.failure(ApiException("Not ready")))
        thread(name = "reward-claim") {
            val result = runCatching { KissApi.rewardClaim(ctx, coins) }
            result.getOrNull()?.let { apply(it) }
            // a 429 reply still tells the real count: refresh so the screens show it
            if (result.exceptionOrNull()?.let { (it as? ApiException)?.code == "LIMIT" } == true) {
                runCatching { KissApi.rewardStatus(ctx, coins) }.getOrNull()?.let { apply(it) }
            }
            main.post { onDone(result) }
        }
    }

    /** "5h 12m" / "12m" / "<1m": how long until the next reward ads. */
    fun formatWait(seconds: Long): String {
        val m = (seconds + 59) / 60
        val h = m / 60
        return when {
            seconds <= 0 -> "0m"
            h > 0 -> "${h}h ${m % 60}m"
            else -> "${m}m"
        }
    }
}
