package com.ai.kiss.videomz.generator.ads

import androidx.annotation.Keep

@Keep
data class AdUnitConfig(
    val id: String,
    val isEnable: Boolean,
    val enableUaCheck: Boolean = false,
    /** inter_count only: the interstitial shows on every this-many taps / new screens. */
    val everyCount: Int = 5,
    val reloadIntervalSeconds: Int? = null,
    /** Bottom ad of a screen: "banner", "banner_100", "banner_250", "banner_adp", "banner_coll", "native", "native_50" / "_100" / "_200" / "_300" or "none" ("" = decided by the key prefix). */
    val type: String = "",
    val bannerId: String = "",
    val nativeId: String = "",
    /** Reels_Screen / Carousel_Screen: "preload" (default) = the ad is requested before the user reaches it; "load" = only when its page appears. */
    val adsShow: String = "",
)
