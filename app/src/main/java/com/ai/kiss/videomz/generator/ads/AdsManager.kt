package com.ai.kiss.videomz.generator.ads

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.MutableLiveData
import com.ads.module.ads.ERainAd
import com.ads.module.ads.wrapper.ApInterstitialAd
import com.ads.module.ads.wrapper.ApNativeAd
import com.ads.module.ads.wrapper.ApRewardAd
import com.ads.module.billing.AppPurchase
import com.ads.module.funtion.AdCallback
import com.ads.module.funtion.AdType
import com.ads.module.funtion.RewardCallback
import com.ads.module.util.AppConstant
import com.ai.kiss.videomz.generator.analytics.Track
import com.google.android.gms.ads.AdValue
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardItem
import com.google.android.gms.ads.rewarded.RewardedAd

@SuppressLint("StaticFieldLeak")
object AdsManager {

    val nativeLanguageAdLive = MutableLiveData<ApNativeAd?>()
    val nativeLanguageClickAdLive = MutableLiveData<ApNativeAd?>()
    val nativeOnboarding1AdLive = MutableLiveData<ApNativeAd?>()
    val nativeOnboarding2AdLive = MutableLiveData<ApNativeAd?>()
    val nativeOnboarding3AdLive = MutableLiveData<ApNativeAd?>()
    val nativeOnboarding4AdLive = MutableLiveData<ApNativeAd?>()
    val nativeAdOnBoardingFullLive = MutableLiveData<ApNativeAd?>()

    /** Which onboarding pages (1-4) and whether the Language native were already requested, so no screen asks twice. */
    val requestedOnboardingPages = mutableSetOf<Int>()
    @Volatile var languageRequested = false

    private fun loadNativeInternal(
        activity: Activity,
        config: AdUnitConfig,
        layoutRes: Int,
        liveData: MutableLiveData<ApNativeAd?>,
        shouldDisplay: Boolean = true,
        fallbackId: String? = null, // tried once when the ad of config.id fails (a wrong id): the shared id of the same kind of ad
    ) {
        if (!config.isEnable
            || AppPurchase.getInstance().isPurchased(activity)
            || !activity.isNetworkAvailable()
            || !shouldDisplay
        ) {
            liveData.postValue(null)
            return
        }
        ERainAd.getInstance()
            .loadNativeAdResultCallback(activity, config.id, layoutRes, object : AdCallback() {
                override fun onNativeAdLoaded(nativeAd: ApNativeAd) {
                    super.onNativeAdLoaded(nativeAd)
                    liveData.postValue(nativeAd)
                }

                override fun onAdFailedToLoad(adError: LoadAdError?) {
                    super.onAdFailedToLoad(adError)
                    if (!fallbackId.isNullOrBlank() && fallbackId != config.id) {
                        loadNativeInternal(activity, config.copy(id = fallbackId), layoutRes, liveData, shouldDisplay)
                    } else liveData.postValue(null)
                }
            })
    }

    /** The native ad layout of a "native_50" / "native_100" / "native_200" / "native_300" type; anything else is [fallback] (200dp, the bottom ad default). */
    fun nativeAdLayout(type: String, fallback: String = "native_200"): Int = when (if (type in NATIVE_TYPES) type else fallback) {
        "native_50" -> com.ai.kiss.videomz.generator.R.layout.ads_layout_native_50
        "native_100" -> com.ai.kiss.videomz.generator.R.layout.ads_layout_native_100
        "native_300" -> com.ai.kiss.videomz.generator.R.layout.ads_layout_native_300
        else -> com.ai.kiss.videomz.generator.R.layout.ads_layout_native_200
    }

    /** The shimmer that holds the place of [nativeAdLayout] for the same type. */
    fun nativeShimmerLayout(type: String, fallback: String = "native_200"): Int = when (if (type in NATIVE_TYPES) type else fallback) {
        "native_50" -> com.ai.kiss.videomz.generator.R.layout.ads_layout_shimmer_native_50
        "native_100" -> com.ai.kiss.videomz.generator.R.layout.ads_layout_shimmer_native_100
        "native_300" -> com.ai.kiss.videomz.generator.R.layout.ads_layout_shimmer_native_300
        else -> com.ai.kiss.videomz.generator.R.layout.ads_layout_shimmer_native_200
    }

    private val NATIVE_TYPES = setOf("native_50", "native_100", "native_200", "native_300")

    val BANNER_TYPES = setOf("banner", "banner_100", "banner_250", "banner_adp", "banner_coll")

    /** Language_Selection_Screen "type": any native type or any banner type; the first-run Language screen shows that ad. Default native_300. */
    fun languageNativeType(): String = AdRemoteConfig.getInstance().unit("language_type").type.takeIf { it in NATIVE_TYPES || it in BANNER_TYPES } ?: "native_300"

    /** Onboarding_Screen: the native type of the ad of [page] (1-4): its "Page<N>_Type", else native_300. */
    fun onboardingNativeType(page: Int): String = AdRemoteConfig.getInstance().unit("onboarding_type_$page").type.takeIf { it in NATIVE_TYPES } ?: "native_300"

    /** Native ad in the bottom frame of a screen by [type]: "native" and "native_200" the 200dp ad, "native_100" the 100dp card, "native_300" the 300dp ad with a big media, "native_50" the 50dp one. The frame shows a shimmer until the ad is ready. */
    /** The native bottom ad config of screen [key] when an ad can really be asked for now (switched on, not a paid user, online); else null. */
    fun nativeBottomConfig(activity: Activity, key: String): AdUnitConfig? {
        val cfg = AdScreenActivity.bottomConfig(key) ?: return null
        if (!cfg.type.startsWith("native") || AppPurchase.getInstance().isPurchased(activity) || !activity.isNetworkAvailable()) return null
        return cfg
    }

    fun loadNativeBottom(activity: Activity, frame: FrameLayout, config: AdUnitConfig, type: String = "native") {
        if (!config.isEnable || AppPurchase.getInstance().isPurchased(activity) || !activity.isNetworkAvailable()) return
        val shimmerRes = nativeShimmerLayout(type)
        val adRes = nativeAdLayout(type)
        val shimmerView = LayoutInflater.from(activity).inflate(shimmerRes, frame, false)
        val shimmer = shimmerView as com.facebook.shimmer.ShimmerFrameLayout
        frame.removeAllViews()
        frame.addView(shimmerView)
        // the shimmer holds the place until the ad is ready (or fails, then the frame goes away)
        frame.visibility = android.view.View.VISIBLE
        shimmer.startShimmer()
        ERainAd.getInstance().loadNativeAdResultCallback(
            activity, config.id,
            adRes,
            object : AdCallback() {
                override fun onNativeAdLoaded(nativeAd: ApNativeAd) {
                    super.onNativeAdLoaded(nativeAd)
                    // main-thread handler (not frame.post): the frame may not be attached yet, e.g. a preloaded ad
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        if (activity.isDestroyed || activity.isFinishing) return@post
                        frame.visibility = android.view.View.VISIBLE
                        populateNativeAdView(activity, nativeAd, frame, shimmer)
                    }
                }

                override fun onAdFailedToLoad(adError: LoadAdError?) {
                    super.onAdFailedToLoad(adError)
                    android.os.Handler(android.os.Looper.getMainLooper()).post { frame.removeAllViews(); frame.visibility = android.view.View.GONE }
                }
            })
    }

    /**
     * Collapsible native ad: opens expanded (the 300dp look); the arrow on it folds it to the 50dp native look for good.
     * [onFailed] runs (main thread) when no ad can be shown, so the screen can use its banner instead.
     */
    fun loadNativeCollapsible(activity: Activity, frame: FrameLayout, config: AdUnitConfig, onFailed: () -> Unit) {
        if (!config.isEnable || config.id.isBlank() || AppPurchase.getInstance().isPurchased(activity) || !activity.isNetworkAvailable()) {
            onFailed()
            return
        }
        val shimmerView = LayoutInflater.from(activity).inflate(nativeShimmerLayout("native_100"), frame, false)
        val shimmer = shimmerView as com.facebook.shimmer.ShimmerFrameLayout
        frame.removeAllViews()
        frame.addView(shimmerView)
        frame.visibility = android.view.View.VISIBLE
        shimmer.startShimmer()
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        ERainAd.getInstance().loadNativeAdResultCallback(
            activity, config.id, com.ai.kiss.videomz.generator.R.layout.ads_layout_native_coll,
            object : AdCallback() {
                override fun onNativeAdLoaded(nativeAd: ApNativeAd) {
                    super.onNativeAdLoaded(nativeAd)
                    main.post {
                        if (activity.isDestroyed || activity.isFinishing) return@post
                        populateNativeAdView(activity, nativeAd, frame, shimmer)
                        val expanded = frame.getChildAt(0)
                        // folded = the 50dp native look (the same ad bound to a second view); once folded it stays folded
                        val folded = android.widget.LinearLayout(activity).apply {
                            orientation = android.widget.LinearLayout.HORIZONTAL
                            gravity = android.view.Gravity.CENTER_VERTICAL
                            setBackgroundResource(com.ai.kiss.videomz.generator.R.color.app_bg)
                        }
                        val small = LayoutInflater.from(activity).inflate(com.ai.kiss.videomz.generator.R.layout.ads_layout_native_50, folded, false)
                        com.ads.module.admob.Admob.getInstance().populateUnifiedNativeAdView(nativeAd.admobNativeAd, small as com.google.android.gms.ads.nativead.NativeAdView)
                        folded.addView(small, android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT))
                        // opens expanded, like a collapsible banner
                        fun show(v: android.view.View) {
                            (v.parent as? android.view.ViewGroup)?.removeView(v)
                            frame.removeAllViews()
                            frame.addView(v)
                        }
                        expanded.findViewById<android.view.View>(com.ai.kiss.videomz.generator.R.id.ad_collapse)?.setOnClickListener { show(folded) }
                    }
                }

                override fun onAdFailedToLoad(adError: LoadAdError?) {
                    super.onAdFailedToLoad(adError)
                    main.post { frame.removeAllViews(); frame.visibility = android.view.View.GONE; onFailed() }
                }
            })
    }

    fun loadNativeLanguage(activity: Activity, isFirst: Boolean, layoutRes: Int) {
        languageRequested = true
        val config =
            if (isFirst) AdRemoteConfig.native_language_1 else AdRemoteConfig.native_language_2
        // a failed ad is not replaced by another one: the slot stays hidden
        loadNativeInternal(activity, config, layoutRes, nativeLanguageAdLive)
    }

    fun loadNativeLanguageClick(activity: Activity, isFirst: Boolean, layoutRes: Int) {
        val config =
            if (isFirst) AdRemoteConfig.native_language_1_click else AdRemoteConfig.native_language_2_click
        loadNativeInternal(
            activity,
            config,
            layoutRes,
            nativeLanguageClickAdLive
        )
    }

    fun loadNativeOnboarding1(activity: Activity, isFirst: Boolean, layoutRes: Int) {
        requestedOnboardingPages.add(1)
        val config =
            if (isFirst) AdRemoteConfig.native_onboarding_1_1 else AdRemoteConfig.native_onboarding_2_1
        loadNativeInternal(
            activity,
            config,
            layoutRes,
            nativeOnboarding1AdLive
        )
    }

    fun loadNativeOnboarding2(activity: Activity, isFirst: Boolean, layoutRes: Int) {
        requestedOnboardingPages.add(2)
        val config =
            if (isFirst) AdRemoteConfig.native_onboarding_1_2 else AdRemoteConfig.native_onboarding_2_2
        loadNativeInternal(activity, config, layoutRes, nativeOnboarding2AdLive)
    }

    fun loadNativeOnboarding3(activity: Activity, isFirst: Boolean, layoutRes: Int) {
        requestedOnboardingPages.add(3)
        val config =
            if (isFirst) AdRemoteConfig.native_onboarding_1_3 else AdRemoteConfig.native_onboarding_2_3
        loadNativeInternal(activity, config, layoutRes, nativeOnboarding3AdLive)
    }

    fun loadNativeOnboarding4(activity: Activity, isFirst: Boolean, layoutRes: Int) {
        requestedOnboardingPages.add(4)
        val config =
            if (isFirst) AdRemoteConfig.native_onboarding_1_4 else AdRemoteConfig.native_onboarding_2_4
        loadNativeInternal(
            activity,
            config,
            layoutRes,
            nativeOnboarding4AdLive,
            ERainAd.getInstance().getShouldDisplayNativeOnboardingNormal2(config.enableUaCheck)
        )
    }

    fun loadNativeOnboardingFull(activity: Activity, isFirst: Boolean, layoutRes: Int) {
        val config =
            if (isFirst) AdRemoteConfig.native_onboarding_fullscreen_1_3 else AdRemoteConfig.native_onboarding_fullscreen_2_3
        loadNativeInternal(
            activity,
            config,
            layoutRes,
            nativeAdOnBoardingFullLive,
            ERainAd.getInstance().getShouldDisplayNativeOnboardingFull1(config.enableUaCheck)
        )
    }

    // ---- interstitial after the last "Get Started" of the onboarding (Onboarding_Screen.Get_Started_Interstitial) ----
    private var interOnboarding: ApInterstitialAd? = null

    fun loadInterOnboarding(context: Context) {
        val config = AdRemoteConfig.inter_onboarding
        if (!config.isEnable || config.id.isBlank() || AppPurchase.getInstance().isPurchased(context)) { interOnboarding = null; return }
        interOnboarding = ERainAd.getInstance().getInterstitialAds(context, config.id, object : AdCallback() {
            override fun onApInterstitialLoad(apInterstitialAd: ApInterstitialAd?) {
                super.onApInterstitialLoad(apInterstitialAd)
                if (apInterstitialAd != null) interOnboarding = apInterstitialAd
            }

            override fun onAdFailedToLoad(adError: LoadAdError?) {
                super.onAdFailedToLoad(adError)
                interOnboarding = null
            }
        })
    }

    /** Shows it when it is on and ready, then [onAction]; otherwise [onAction] at once, so the user never waits for an ad. */
    fun showInterOnboarding(context: Context, onAction: () -> Unit) {
        val ad = interOnboarding
        if (ad != null && ad.isReady && AdRemoteConfig.inter_onboarding.isEnable && !AppPurchase.getInstance().isPurchased(context)) {
            interOnboarding = null
            ERainAd.getInstance().forceShowInterstitial(context, ad, object : AdCallback() {
                override fun onNextAction() {
                    super.onNextAction()
                    onAction()
                }
            }, true)
        } else onAction()
    }

    // ---- gap between interstitials (inter_interval_by_day): after a counted-screen ad shows, the next one waits ----
    // kept in memory only: every new start of the app begins with no gap. Splash and Onboarding ads ignore the gap and do not start it.
    private var lastInterShownAt = 0L

    /** Whole days since the install, 1 on the day of the install. */
    fun installDay(context: Context): Int = try {
        val first = context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        ((System.currentTimeMillis() - first) / 86_400_000L).toInt() + 1
    } catch (e: Exception) { 1 }

    private fun interGapPassed(context: Context): Boolean {
        if (lastInterShownAt == 0L) return true
        val gapMs = AdRemoteConfig.getInstance().interGapSeconds(installDay(context)) * 1000L
        val ok = android.os.SystemClock.elapsedRealtime() - lastInterShownAt >= gapMs
        return ok
    }

    // ---- app-wide interstitial: counts opens and backs of the listed screens (BaseActivity.interScreen); shows it on each open or each back, as "interads" says, at most once per inter_interval_by_day gap ----
    private var interCount: ApInterstitialAd? = null
    private var counting = false

    /** MainActivity calls this: the count starts here (once per process) and the interstitial is preloaded. */
    fun startInterCounting(context: Context) {
        if (counting) return
        counting = true
        loadInterCount(context)
    }

    private fun loadInterCount(context: Context) {
        val config = AdRemoteConfig.inter_count
        if (!config.isEnable || config.id.isBlank() || AppPurchase.getInstance().isPurchased(context)) {
            interCount = null
            return
        }
        // the library hands the ready ad over in the callback; the returned object alone may still be an empty shell
        interCount = ERainAd.getInstance().getInterstitialAds(context, config.id, object : AdCallback() {
            override fun onApInterstitialLoad(apInterstitialAd: ApInterstitialAd?) {
                super.onApInterstitialLoad(apInterstitialAd)
                if (apInterstitialAd != null) interCount = apInterstitialAd
            }

            override fun onAdFailedToLoad(adError: LoadAdError?) {
                super.onAdFailedToLoad(adError)
                interCount = null
            }
        })
    }

    // ---- Language_Button_Interstitial: its own ad (its own _Id), separate from inter_count; not counted, no day gap ----
    private var interLanguageButton: ApInterstitialAd? = null

    /** First-run Language screen: loads the interstitial of its Continue button (its own id; the count starts only in MainActivity). */
    fun preloadLanguageInter(context: Context) {
        val config = runCatching { AdRemoteConfig.getInstance().unit("inter_language_button") }.getOrNull() ?: return
        if (!config.isEnable || config.id.isBlank() || interLanguageButton != null || AppPurchase.getInstance().isPurchased(context)) return
        interLanguageButton = ERainAd.getInstance().getInterstitialAds(context, config.id, object : AdCallback() {
            override fun onApInterstitialLoad(apInterstitialAd: ApInterstitialAd?) {
                super.onApInterstitialLoad(apInterstitialAd)
                if (apInterstitialAd != null) interLanguageButton = apInterstitialAd
            }

            override fun onAdFailedToLoad(adError: LoadAdError?) {
                super.onAdFailedToLoad(adError)
                interLanguageButton = null
            }
        })
    }

    /**
     * First-run Language screen Continue: the interstitial shows first when it is on and ready. [proceed] (open the next screen) runs
     * behind the ad, so that screen is already drawn when the ad is closed (no black screen); [close] runs when the ad is gone.
     * With no ad both run at once.
     */
    fun onLanguageContinue(activity: Activity, proceed: () -> Unit, close: () -> Unit) {
        val on = runCatching { AdRemoteConfig.getInstance().unit("inter_language_button").isEnable }.getOrDefault(false)
        val ad = interLanguageButton
        if (!on || activity.isFinishing || ad == null || !ad.isReady) {
            proceed()
            close()
            return
        }
        interLanguageButton = null
        val admob = com.ads.module.admob.Admob.getInstance()
        admob.setOpenActivityAfterShowInterAds(true) // for this ad only, see AdsInit
        var opened = false
        fun end() {
            admob.setOpenActivityAfterShowInterAds(false)
            // not before: the library's loading popup still belongs to this screen
            if (opened) close()
        }
        ERainAd.getInstance().forceShowInterstitial(activity, ad, object : AdCallback() {
            override fun onNextAction() {
                super.onNextAction()
                if (opened) return
                opened = true
                proceed()
            }

            override fun onAdClosed() {
                super.onAdClosed()
                end()
            }

            override fun onAdFailedToShow(adError: com.google.android.gms.ads.AdError?) {
                super.onAdFailedToShow(adError)
                end()
            }
        }, false)
    }

    /**
     * A counted screen (BaseActivity.interScreen) opened: the interstitial shows (when "interads" is "open" and the gap of
     * inter_interval_by_day is over). Recreating a screen (language change, rotation) is not an open, and going back to a screen never counts.
     */
    fun onScreenOpened(activity: Activity) {
        if (!counting || activity.isFinishing || AdRemoteConfig.getInstance().interAds == "back") return
        showInter(activity, {}, null)
    }

    /**
     * Save Account of the Verify screen counts as the opening of the Codes screen: when "interads" is "open" and the gap is over,
     * the interstitial shows first and [proceed] runs when it is closed; otherwise [proceed] runs at once.
     */
    fun onSaveOpen(activity: Activity, proceed: () -> Unit) {
        val shown = counting && !activity.isFinishing && AdRemoteConfig.getInstance().interAds != "back" && showInter(activity, {}, proceed)
        if (!shown) proceed()
    }

    /**
     * A counted screen is being closed (back / up): when "interads" is "back" and the gap is over, the interstitial shows first and
     * [proceed] (the real close) runs when it is closed. Returns true when the ad took over, false when the screen can close at once.
     */
    fun onScreenBack(activity: Activity, proceed: () -> Unit): Boolean {
        if (!counting || AdRemoteConfig.getInstance().interAds == "open") return false
        return showInter(activity, {}, proceed)
    }

    /** Actions that open another screen (an ad only when "interads" is "open") and that leave one (only when "back"). */
    private val OPEN_ACTIONS = setOf("inter_setting_mywork", "inter_setting_language", "inter_home_seeall", "inter_home_earn")

    /**
     * A row / button that opens another screen with its own interstitial switch ([unit] in the ad config, e.g. "inter_setting_mywork"):
     * the interstitial shows first and [proceed] (open the screen) runs when it is closed; off, not ready or too soon = [proceed] at once.
     */
    fun onAction(activity: Activity, unit: String, proceed: () -> Unit) {
        // "interads" decides which kind of screen change may show an ad: "open" = only a screen opening, "back" = only a screen being left
        val mode = runCatching { AdRemoteConfig.getInstance().interAds }.getOrDefault("open")
        if (unit in OPEN_ACTIONS && mode == "back") {
            proceed()
            return
        }
        val on = runCatching { AdRemoteConfig.getInstance().unit(unit).isEnable }.getOrDefault(false)
        val shown = on && counting && !activity.isFinishing && showInter(activity, {}, proceed, ignoreGap = unit == "inter_result_back")
        if (!shown) proceed()
    }

    /**
     * A generation reached 100%: the interstitial shows (when one is ready and the inter_interval_by_day gap is over) and [proceed]
     * (show the result) runs when it is closed; with no ad to show, [proceed] runs at once.
     */
    fun onGenerationDone(activity: Activity, proceed: () -> Unit) {
        val on = runCatching { AdRemoteConfig.getInstance().generationDoneInter }.getOrDefault(true)
        val shown = on && counting && !activity.isFinishing && showInter(activity, {}, proceed)
        if (!shown) proceed()
    }

    /** Shows the preloaded interstitial if it is ready (then [onShown] resets the counter and [afterClose] runs when it closes). */
    private fun showInter(activity: Activity, onShown: () -> Unit, afterClose: (() -> Unit)?, ignoreGap: Boolean = false): Boolean {
        val ad = interCount
        if (!ignoreGap && !interGapPassed(activity)) return false // too soon after the last interstitial
        if (ad == null || !ad.isReady) {
            if (ad == null) loadInterCount(activity) // nothing loaded yet: try again, the next count shows it
            return false
        }
        onShown()
        lastInterShownAt = android.os.SystemClock.elapsedRealtime()
        interCount = null
        ERainAd.getInstance().forceShowInterstitial(activity, ad, object : AdCallback() {
            override fun onNextAction() {
                super.onNextAction()
                loadInterCount(activity.applicationContext)
                afterClose?.invoke()
            }
        }, false)
        return true
    }

    /**
     * Bottom banner by the unit's type: "banner" a standard 320x50 banner, "banner_100" a large 320x100 banner, "banner_250" a 300x250 medium
     * rectangle, "banner_coll" a collapsible banner, anything else ("banner_adp", or no type: splash) an adaptive banner.
     * [isCollapse] = true forces the collapsible one.
     */
    fun loadBanner(
        activity: AppCompatActivity,
        adUnitConfig: AdUnitConfig,
        frAds: FrameLayout,
        isCollapse: Boolean,
    ) {
        val collapse = isCollapse || adUnitConfig.type == "banner_coll"
        if (adUnitConfig.isEnable && !collapse && adUnitConfig.type in FIXED_BANNER_SIZES) {
            loadStandardBanner(activity, adUnitConfig, frAds)
            return
        }
        if (adUnitConfig.isEnable) {
            removeBannerView(activity, frAds)
            if (collapse) ERainAd.getInstance().loadCollapsibleBanner(
                activity,
                adUnitConfig.id,
                AppConstant.CollapsibleGravity.BOTTOM,
                object : AdCallback() {
                    override fun onAdFailedToLoad(i: LoadAdError?) {
                        super.onAdFailedToLoad(i)
                        frAds.visibility = android.view.View.GONE
                    }
                })
            else ERainAd.getInstance()
                .loadBanner(activity, adUnitConfig.id, object : AdCallback() {
                    override fun onAdFailedToLoad(i: LoadAdError?) {
                        super.onAdFailedToLoad(i)
                        frAds.visibility = android.view.View.GONE
                    }
                })
        } else {
            frAds.removeAllViews()
            frAds.visibility = android.view.View.GONE
        }
    }

    private const val BANNER_SHIMMER_TAG = "banner_shimmer"
    private val FIXED_BANNER_SIZES = mapOf("banner" to AdSize.BANNER, "banner_100" to AdSize.LARGE_BANNER, "banner_250" to AdSize.MEDIUM_RECTANGLE)

    /** A fixed size banner (type "banner" 320x50, "banner_100" 320x100, "banner_250" 300x250): the frame keeps that height from the start, so nothing moves when the ad arrives. */
    private fun loadStandardBanner(activity: Activity, config: AdUnitConfig, frAds: FrameLayout) {
        for (i in frAds.childCount - 1 downTo 0) (frAds.getChildAt(i) as? AdView)?.destroy()
        frAds.removeAllViews()
        if (config.id.isBlank()) { frAds.visibility = android.view.View.GONE; return }
        val adView = AdView(activity).apply {
            // banner_100 (up to 100 dp high) and banner_250 (up to 250 dp high) are full-width ads, not the 320 x 100 / 300 x 250 boxes
            // that leave gaps at the sides
            setAdSize(
                if (config.type == "banner_250" || config.type == "banner_100") {
                    val widthDp = (activity.resources.displayMetrics.widthPixels / activity.resources.displayMetrics.density).toInt()
                    AdSize.getInlineAdaptiveBannerAdSize(widthDp, if (config.type == "banner_100") 100 else 250)
                } else FIXED_BANNER_SIZES[config.type] ?: AdSize.BANNER
            )
            adUnitId = config.id
            setOnPaidEventListener { value -> Track.adImpression("banner", config.type, value, responseInfo?.loadedAdapterResponseInfo?.adSourceName) }
            adListener = object : AdListener() {
                override fun onAdLoaded() {
                    frAds.findViewWithTag<android.view.View>(BANNER_SHIMMER_TAG)?.let { (it as? com.facebook.shimmer.ShimmerFrameLayout)?.stopShimmer(); frAds.removeView(it) }
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    frAds.visibility = android.view.View.GONE
                }
            }
        }
        frAds.addView(adView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, android.view.Gravity.CENTER_HORIZONTAL))
        // the shimmer of the same size sits over the empty banner until the ad arrives
        val (shimmerRes, heightDp) = when (config.type) {
            "banner_100" -> com.ai.kiss.videomz.generator.R.layout.ads_layout_shimmer_native_100 to 100
            "banner_250" -> com.ai.kiss.videomz.generator.R.layout.ads_layout_shimmer_native_200 to 250
            else -> com.ai.kiss.videomz.generator.R.layout.ads_layout_shimmer_native_50 to 50
        }
        val shimmer = LayoutInflater.from(activity).inflate(shimmerRes, frAds, false) as com.facebook.shimmer.ShimmerFrameLayout
        shimmer.tag = BANNER_SHIMMER_TAG
        shimmer.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, (heightDp * activity.resources.displayMetrics.density).toInt())
        frAds.addView(shimmer)
        shimmer.startShimmer()
        frAds.visibility = android.view.View.VISIBLE
        adView.loadAd(AdRequest.Builder().build())
    }

    @SuppressLint("InflateParams")
    private fun removeBannerView(activity: Activity, frAds: FrameLayout) {
        try {
            val container = frAds.findViewById<FrameLayout>(com.ads.module.R.id.banner_container)
            if (container != null) {
                for (i in 0 until container.childCount) {
                    val view = container.getChildAt(i)
                    if (view is AdView) {
                        view.destroy()
                        container.removeView(view)
                    }
                }
            }
            val shimmerFrameLayout = LayoutInflater.from(activity)
                .inflate(com.ads.module.R.layout.layout_banner_control, null)
            frAds.removeAllViews()
            frAds.addView(shimmerFrameLayout)
        } catch (_: Exception) {
        }
    }

    /** Google's test rewarded unit: used only while Remote Config has no "reward_ad_id". */
    private const val TEST_REWARD_AD_ID = "ca-app-pub-3940256099942544/5224354917"

    /** AdMob rewarded unit for "watch an ad, collect coins": "reward_ad_id" from Firebase Remote Config (the ad config JSON). */
    private fun rewardAdId(): String =
        runCatching { AdRemoteConfig.getInstance().rewardAdId }.getOrDefault("").ifBlank { TEST_REWARD_AD_ID }

    /**
     * Loads and shows one rewarded ad. [onResult] gets true only when the user earned the reward (watched it to the end),
     * false when the ad could not be loaded or shown, or was closed early.
     */
    /** true when the last rewarded ad could not be shown at all (no network, no fill, failed to show), false when it was shown (watched or closed early). */
    @Volatile
    var rewardedUnavailable = false
        private set

    fun showRewarded(activity: Activity, onLoading: (Boolean) -> Unit, onResult: (Boolean) -> Unit) {
        rewardedUnavailable = false
        if (!activity.isNetworkAvailable()) {
            rewardedUnavailable = true
            onResult(false)
            return
        }
        onLoading(true)
        RewardedAd.load(activity, rewardAdId(), AdRequest.Builder().build(), object : com.google.android.gms.ads.rewarded.RewardedAdLoadCallback() {
            override fun onAdFailedToLoad(error: LoadAdError) {
                onLoading(false)
                rewardedUnavailable = true
                onResult(false)
            }

            override fun onAdLoaded(ad: RewardedAd) {
                onLoading(false)
                var earned = false
                ad.fullScreenContentCallback = object : com.google.android.gms.ads.FullScreenContentCallback() {
                    override fun onAdDismissedFullScreenContent() = onResult(earned)
                    override fun onAdFailedToShowFullScreenContent(error: com.google.android.gms.ads.AdError) {
                        rewardedUnavailable = true
                        onResult(false)
                    }
                }
                ad.setOnPaidEventListener { value -> Track.adImpression("rewarded", "rewarded", value, ad.responseInfo.loadedAdapterResponseInfo?.adSourceName) }
                if (activity.isFinishing || activity.isDestroyed) {
                    rewardedUnavailable = true
                    return onResult(false)
                }
                ad.show(activity) { earned = true }
            }
        })
    }

    fun hasNetwork(context: Context): Boolean = context.isNetworkAvailable()

    private fun Context.isNetworkAvailable(): Boolean {
        val connectivityManager =
            getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = connectivityManager.activeNetwork ?: return false
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } else {
            @Suppress("DEPRECATION")
            connectivityManager.activeNetworkInfo?.isConnectedOrConnecting == true
        }
    }
}
