package com.ai.kiss.videomz.generator.ads

import android.app.Activity
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import androidx.core.view.updateLayoutParams
import com.ads.module.admob.Admob
import com.ads.module.ads.ERainAd
import com.ads.module.ads.wrapper.ApNativeAd
import com.facebook.shimmer.ShimmerFrameLayout
import com.google.android.gms.ads.nativead.NativeAdView
import com.ai.kiss.videomz.generator.R


import android.view.ViewGroup
import android.widget.LinearLayout

/**
 * Top-level helper – fills the ad into its fixed layout.
 */
fun populateNativeAdView(
    activity: Activity,
    apNativeAd: ApNativeAd,
    adPlaceHolder: FrameLayout,
    containerShimmerLoading: ShimmerFrameLayout,
) {
    if (apNativeAd.admobNativeAd == null && apNativeAd.nativeView == null) {
        containerShimmerLoading.visibility = View.GONE
        return
    }

    val adView = LayoutInflater.from(activity)
        .inflate(apNativeAd.layoutCustomNative, null) as NativeAdView

    containerShimmerLoading.stopShimmer()
    containerShimmerLoading.visibility = View.GONE
    adPlaceHolder.visibility = View.VISIBLE

    // the layout of each ad is fixed in ads_layout_native_*; only the two colours come from the config (Native_Ad_Label_Color / Native_Ad_Button_Color)
    applyNativeColors(adView)
    Admob.getInstance().populateUnifiedNativeAdView(apNativeAd.admobNativeAd, adView)
    adPlaceHolder.removeAllViews()
    adPlaceHolder.addView(adView)
}

/**
 * ERainAd extension – explicit ctaHeightInDp, kept for backward-compat.
 */
fun ERainAd.populateNativeAdView(
    activity: Activity,
    apNativeAd: ApNativeAd,
    adPlaceHolder: FrameLayout,
    containerShimmerLoading: ShimmerFrameLayout,
    ctaHeightInDp: Int = 40,
) {
    if (apNativeAd.admobNativeAd == null && apNativeAd.nativeView == null) {
        containerShimmerLoading.visibility = View.GONE
        return
    }

    val adView: NativeAdView =
        LayoutInflater.from(activity).inflate(apNativeAd.layoutCustomNative, null) as NativeAdView

    containerShimmerLoading.stopShimmer()
    containerShimmerLoading.visibility = View.GONE
    adPlaceHolder.visibility = View.VISIBLE

    adView.findViewById<View>(R.id.ad_call_to_action)?.updateLayoutParams {
        height = ctaHeightInDp.dpToPx(adPlaceHolder.context).toInt()
    }

    Admob.getInstance().populateUnifiedNativeAdView(apNativeAd.admobNativeAd, adView)
    adPlaceHolder.removeAllViews()
    adPlaceHolder.addView(adView)
}

private fun Int.dpToPx(context: android.content.Context): Int =
    (this * context.resources.displayMetrics.density).toInt()

private fun parseHex(value: String): Int? =
    value.trim().removePrefix("#").takeIf { it.isNotEmpty() }
        ?.let { runCatching { android.graphics.Color.parseColor("#$it") }.getOrNull() }

/** The "Ad" badge and the CTA button take the colours of the config; a missing or wrong colour keeps the layout's own. */
private fun applyNativeColors(adView: View) {
    val config = runCatching { AdRemoteConfig.getInstance() }.getOrNull() ?: return
    parseHex(config.nativeAdLabelColor)?.let { color ->
        // the badge text is white: a light / washed-out configured colour makes the label unreadable, so keep the layout's green then
        if (androidx.core.graphics.ColorUtils.calculateContrast(android.graphics.Color.WHITE, android.graphics.Color.rgb(
                android.graphics.Color.red(color), android.graphics.Color.green(color), android.graphics.Color.blue(color))) < 3.0) return@let
        // a badge tagged "keepColor" has its own look (the outlined badge of the small native ad) and is not tinted
        adView.findViewById<View>(R.id.ad_icon)?.takeIf { it.tag != "keepColor" }?.backgroundTintList = android.content.res.ColorStateList.valueOf(color)
    }
    // the CTA button always has the look of the app buttons (intro_blue in light and dark theme): Native_Ad_Button_Color is no longer used
}
