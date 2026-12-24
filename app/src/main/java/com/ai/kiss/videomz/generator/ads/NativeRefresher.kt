package com.ai.kiss.videomz.generator.ads

import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.ai.kiss.videomz.generator.R

/**
 * Refresh of a tab's native bottom ad: every "reloadIntervalSeconds" of its config ("reloadEnable": false or no interval = never),
 * while the screen is on top. The ad is only replaced when one is showing now and the phone is online; a collapsible native the
 * user folded is left alone (the fold is for good).
 */
class NativeRefresher(private val activity: AppCompatActivity, private val frame: FrameLayout) : DefaultLifecycleObserver {

    private val handler = Handler(Looper.getMainLooper())
    private var config: AdUnitConfig? = null
    private var reload: (() -> Unit)? = null

    private val tick = object : Runnable {
        override fun run() {
            if (activity.isDestroyed || activity.isFinishing) return
            val c = config ?: return
            val canRefresh = frame.visibility == View.VISIBLE && frame.childCount > 0 && AdsManager.hasNetwork(activity) &&
                (c.type != "native_coll" || frame.findViewById<View>(R.id.ad_collapse) != null)
            if (canRefresh) reload?.invoke()
            schedule()
        }
    }

    init { activity.lifecycle.addObserver(this) }

    /** Starts (or restarts) the refresh of [cfg]; [loadAgain] asks for the ad again. A config without an interval stops it. */
    fun start(cfg: AdUnitConfig?, loadAgain: () -> Unit) {
        config = cfg
        reload = loadAgain
        schedule()
    }

    fun stop() {
        config = null
        handler.removeCallbacksAndMessages(null)
    }

    private fun schedule() {
        handler.removeCallbacksAndMessages(null)
        val seconds = config?.reloadIntervalSeconds ?: 0
        if (seconds > 0 && activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) handler.postDelayed(tick, seconds * 1000L)
    }

    override fun onResume(owner: LifecycleOwner) = schedule()
    override fun onPause(owner: LifecycleOwner) = handler.removeCallbacksAndMessages(null)
    override fun onDestroy(owner: LifecycleOwner) = stop()
}
