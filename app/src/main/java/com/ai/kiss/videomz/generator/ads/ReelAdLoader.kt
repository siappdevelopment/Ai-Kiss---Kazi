package com.ai.kiss.videomz.generator.ads

import android.app.Activity
import android.view.LayoutInflater
import android.widget.FrameLayout
import com.ads.module.ads.ERainAd
import com.ads.module.ads.wrapper.ApNativeAd
import com.ads.module.funtion.AdCallback
import com.facebook.shimmer.ShimmerFrameLayout
import com.google.android.gms.ads.LoadAdError

/**
 * Native ads between the reels (Reels_Screen in the config: "isEnable", "every_count" = one ad after that many reels, "id" empty = common_native,
 * "ads_show" = "preload" (default) or "load").
 * preload: the ad of the next slot is requested before the user gets there, so it is ready when the page appears.
 * load: nothing is requested ahead; the ad is requested when its page appears (a shimmer shows until it is ready).
 */
class ReelAdLoader(private val activity: Activity, private val screenKey: String = "Reels_Screen", private val cardLook: Boolean = false) {

    private val loaded = HashMap<Int, ApNativeAd>()
    private val failed = HashSet<Int>()
    private val requested = HashSet<Int>()
    private val waiting = HashMap<Int, (ApNativeAd?) -> Unit>()

    private val config: com.ai.kiss.videomz.generator.ads.AdUnitConfig? = runCatching {
        val cfg = AdRemoteConfig.getInstance()
        // a config without Reels_Screen still shows the ads (every 2 reels, full-screen layout); ads_show / premium stay the master switches
        val own = cfg.ads[screenKey]
        val master = cfg.unit("bottom_default").isEnable
        val base = cfg.ads["bottom_default"]
        val id = own?.id.orEmpty().ifEmpty { base?.nativeId.orEmpty() }
        val unit = own ?: AdUnitConfig(id = id, isEnable = true, everyCount = 2)
        unit.copy(id = id, isEnable = unit.isEnable && id.isNotBlank() && master)
    }.getOrNull()

    private fun online(): Boolean {
        val cm = activity.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** True when the reels should have ad pages at all. */
    val enabled: Boolean
        get() = config?.isEnable == true && !com.ads.module.billing.AppPurchase.getInstance().isPurchased(activity) && online()

    /** One ad after every this many reels (default 2). */
    val every: Int get() = (config?.everyCount ?: 2).coerceAtLeast(1)

    // the reels always use the full-screen native layout (media on top, title, Ad badge, text, big button)
    // (cardLook = the simple photo-card look of the carousel)
    private val adLayout = if (cardLook) com.ai.kiss.videomz.generator.R.layout.ads_layout_native_card else com.ai.kiss.videomz.generator.R.layout.ads_layout_native_full
    private val shimmerLayout = if (cardLook) com.ai.kiss.videomz.generator.R.layout.ads_layout_shimmer_native_card else com.ai.kiss.videomz.generator.R.layout.ads_layout_shimmer_native_full

    /** "ads_show" of Reels_Screen: "load" = request an ad only when its page appears; anything else ("preload", missing) = request it ahead. */
    private val loadOnDemand: Boolean get() = config?.adsShow == "load"

    init {
        // anything but "load" / "preload" / missing is a typo in the config: say so, the ad then runs as "preload"
        val mode = config?.adsShow.orEmpty()
        if (mode.isNotEmpty() && mode != "load" && mode != "preload") {
            android.util.Log.w("KissReelAd", "$screenKey ads_show=\"$mode\" is not \"load\" or \"preload\": using \"preload\"")
        }
    }

    /** Asks for the ad of [slot] ahead of time; does nothing in "load" mode (the ad is then requested by [bind]). */
    fun preload(slot: Int) {
        if (loadOnDemand) return
        request(slot)
    }

    /** The user reached the ad page of [slot]: requests its ad now (a no-op if it was already requested). */
    fun load(slot: Int) = request(slot)

    private fun request(slot: Int) {
        val c = config
        if (c == null || !enabled || !requested.add(slot)) {
            android.util.Log.d("KissReelAd", "request($slot) skipped: config=${c != null} enabled=$enabled")
            return
        }
        android.util.Log.d("KissReelAd", "request($slot) id=${c.id} mode=${if (loadOnDemand) "load" else "preload"}")
        ERainAd.getInstance().loadNativeAdResultCallback(activity, c.id, adLayout, object : AdCallback() {
            override fun onNativeAdLoaded(nativeAd: ApNativeAd) {
                super.onNativeAdLoaded(nativeAd)
                android.util.Log.d("KissReelAd", "slot $slot loaded")
                loaded[slot] = nativeAd
                waiting.remove(slot)?.invoke(nativeAd)
            }

            override fun onAdFailedToLoad(adError: LoadAdError?) {
                super.onAdFailedToLoad(adError)
                android.util.Log.d("KissReelAd", "slot $slot failed: ${adError?.message}")
                failed.add(slot)
                waiting.remove(slot)?.invoke(null)
            }
        })
    }

    /** Fills [frame] with the ad of [slot] (a shimmer until it is ready). [onFail] runs when there is no ad for the slot. */
    fun bind(frame: FrameLayout, slot: Int, onFail: () -> Unit) {
        val shimmer = LayoutInflater.from(activity).inflate(shimmerLayout, frame, false) as ShimmerFrameLayout
        frame.removeAllViews()
        frame.addView(shimmer)
        shimmer.startShimmer()
        fun show(ad: ApNativeAd?) {
            frame.post {
                if (activity.isFinishing || activity.isDestroyed) return@post
                if (ad == null) onFail() else {
                    populateNativeAdView(activity, ad, frame, shimmer)
                    // the media fills the whole rounded card (pictures are cropped to it, not letterboxed)
                    val fill = { (frame.findViewById<android.view.View>(com.ai.kiss.videomz.generator.R.id.ad_media) as? com.google.android.gms.ads.nativead.MediaView)?.setImageScaleType(android.widget.ImageView.ScaleType.CENTER_CROP) }
                    fill(); frame.post { fill() }
                }
            }
        }
        when {
            loaded[slot] != null -> show(loaded[slot])
            slot in failed -> show(null)
            else -> {
                waiting[slot] = ::show
                // "load" mode: a page next to the current one is built early by the pager, but its ad is requested only when the page is reached ([load])
                if (!loadOnDemand) request(slot)
            }
        }
    }

    fun clear() {
        waiting.clear(); loaded.clear(); failed.clear(); requested.clear()
    }
}
