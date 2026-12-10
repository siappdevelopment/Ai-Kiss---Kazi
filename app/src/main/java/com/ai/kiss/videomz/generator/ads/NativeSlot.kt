package com.ai.kiss.videomz.generator.ads

import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.MutableLiveData
import com.ads.module.ads.wrapper.ApNativeAd
import com.facebook.shimmer.ShimmerFrameLayout

/**
 * Shows a preloaded native ad (a LiveData of AdsManager) inside [frame]: a shimmer of the same size holds the place
 * until the ad arrives; a failed ad, or none after [timeoutMs], makes the frame go away.
 * Returns the shimmer view, so a later ad (for example the one after a tap) can replace the first one in the same frame.
 */
fun bindNativeSlot(
    activity: AppCompatActivity,
    frame: FrameLayout,
    live: MutableLiveData<ApNativeAd?>,
    type: String,
    timeoutMs: Long = 12_000L,
): ShimmerFrameLayout {
    val shimmer = LayoutInflater.from(activity).inflate(AdsManager.nativeShimmerLayout(type), frame, false) as ShimmerFrameLayout
    frame.removeAllViews()
    frame.addView(shimmer)
    frame.visibility = View.VISIBLE
    shimmer.startShimmer()
    var shown = false
    val giveUp = Runnable { if (!shown && !activity.isFinishing) frame.visibility = View.GONE }
    frame.postDelayed(giveUp, timeoutMs)
    live.observe(activity) { ad ->
        if (ad == null) {
            if (!shown) frame.visibility = View.GONE
        } else if (!activity.isFinishing && !activity.isDestroyed) {
            shown = true
            frame.removeCallbacks(giveUp)
            populateNativeAdView(activity, ad, frame, shimmer)
        }
    }
    return shimmer
}
