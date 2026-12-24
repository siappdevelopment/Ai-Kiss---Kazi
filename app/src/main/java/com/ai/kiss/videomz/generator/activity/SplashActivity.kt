package com.ai.kiss.videomz.generator.activity

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.core.view.updateLayoutParams
import com.ads.module.admob.AppOpenManager
import com.ads.module.ads.ERainAd
import com.ads.module.funtion.AdCallback
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.ads.AdRemoteConfig
import com.ai.kiss.videomz.generator.ads.AdsConstants
import com.ai.kiss.videomz.generator.ads.AdsManager
import com.ai.kiss.videomz.generator.ads.AdsPrefs
import com.ai.kiss.videomz.generator.ads.AppOpenLimiter
import com.ai.kiss.videomz.generator.ads.ConsentHandler
import com.ai.kiss.videomz.generator.ads.InstallReferrerHelper
import com.ai.kiss.videomz.generator.ads.RemoteConfigUtils
import com.ai.kiss.videomz.generator.ads.ResumeAdsEntryRule
import com.ai.kiss.videomz.generator.ads.inter_splash
import com.ai.kiss.videomz.generator.ads.isNetworkConnected
import com.ai.kiss.videomz.generator.ads.open_resume
import com.ai.kiss.videomz.generator.databinding.ActivitySplashBinding
import com.ai.kiss.videomz.generator.repo.LanguageRepo
import com.ai.kiss.videomz.generator.repo.OnboardingRepo

/**
 * Splash following the design: a full-screen video plays (muted); when it ends it shrinks into a
 * 96dp rounded logo while the title moves up and a thin progress line fills; then the app moves on.
 * All colors come from the app palette, so the fade and texts follow the light / dark theme.
 */
class SplashActivity : AppCompatActivity(), RemoteConfigUtils.Listener {

    private lateinit var binding: ActivitySplashBinding
    private val handler = Handler(Looper.getMainLooper())
    private var introStarted = false
    private var navigated = false
    private var progressAnimator: ValueAnimator? = null

    private val navigateRunnable = Runnable { onAnimationDone() }

    // ---- ads flow: consent -> Remote Config -> splash ad (shown when the animation is over) -> next screen ----
    private var getConfigSuccess = false
    private var configApplied = false
    private var animationDone = false
    private var adStarted = false
    private var paused = false
    private var splashAd = "app_open"
    private var consentHandler: ConsentHandler? = null
    private val openedAt = android.os.SystemClock.elapsedRealtime()
    private var stage = "start"

    private val askNotifications = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
        com.ai.kiss.videomz.generator.analytics.Track.permissionResult(android.Manifest.permission.POST_NOTIFICATIONS, granted, "splash")
        notifAsking = false
        runAfterDialog()
    }

    // ---- the splash ad / next screen wait while the notification permission or the GDPR dialog is on screen ----
    private var notifAsking = false
    private var afterDialog: (() -> Unit)? = null

    /**
     * Only the two real dialogs block: the notification permission (until its answer) and the GDPR form
     * (consent not answered yet and the form holds the focus). Home (paused) or the notification shade
     * (focus lost, consent not pending) do not block, so the app moves on in the background as before.
     */
    private fun dialogOpen(): Boolean =
        notifAsking || (consentHandler?.isAsking == true && !hasWindowFocus() && !paused)

    /** A dialog is open: keep [action] for when it closes. */
    private fun waitForDialog(action: () -> Unit): Boolean {
        if (!dialogOpen()) return false
        afterDialog = action
        return true
    }

    private fun runAfterDialog() {
        if (dialogOpen()) return
        afterDialog?.let { afterDialog = null; it() }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) runAfterDialog()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 13+: the notification permission is asked here, on the splash
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            !com.ai.kiss.videomz.generator.notify.ExitNotification.canNotify(this) && savedInstanceState == null
        ) {
            com.ai.kiss.videomz.generator.analytics.Track.permissionAsked(android.Manifest.permission.POST_NOTIFICATIONS, "splash")
            notifAsking = true
            askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        com.ai.kiss.videomz.generator.view.NotifReward.capture(this, intent) // notification reward campaign (shown on Home)
        enableEdgeToEdge()
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val density = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.splashRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // only the progress line keeps clear of the bars
            binding.progressBar.updateLayoutParams<FrameLayout.LayoutParams> {
                bottomMargin = bars.bottom + (PROGRESS_BOTTOM_DP * density).toInt()
            }
            binding.tvAdsNotice.updateLayoutParams<FrameLayout.LayoutParams> {
                bottomMargin = bars.bottom + (56 * density).toInt()
            }
            insets
        }

        // the last run stopped on the splash (crash / killed): report it once
        getSharedPreferences("track", MODE_PRIVATE).let { sp ->
            sp.getString("splash_stage", null)?.let { com.ai.kiss.videomz.generator.analytics.Track.splashNotCompleted(it) }
            sp.edit().putString("splash_stage", "start").apply()
        }
        setupLogo()
        startIntro()

        // Whatever is slow (consent, config, ad on a bad network), the splash never waits longer than this
        handler.postDelayed({ if (!isFinishing && !navigated && !adStarted) openNextScreen() }, MAX_SPLASH_MS)
        startAds()
    }

    /** The install referrer tells normal from paid users; consent first (only when needed), then Remote Config. */
    private fun startAds() {
        InstallReferrerHelper.start(this)
        RemoteConfigUtils.init(this, this)
        stage = "consent"
        consentHandler = ConsentHandler(activity = this, onConsentFlowCompleted = { loadingRemoteConfig() })
        consentHandler?.onAnswered = { runAfterDialog() }
        if (!AdsPrefs.isConfirmConsent && !AdsPrefs.isUserGlobal && hasInternet()) consentHandler?.requestConsent()
        else loadingRemoteConfig()
    }

    /** Waits for Remote Config, at most DEFAULT_TIME_SPLASH. */
    private fun loadingRemoteConfig() {
        stage = "remote_config"
        object : android.os.CountDownTimer(AdsConstants.DEFAULT_TIME_SPLASH, 100) {
            override fun onTick(millisUntilFinished: Long) {
                if (getConfigSuccess && millisUntilFinished < AdsConstants.DEFAULT_LIMIT_TIME_SPLASH) {
                    checkRemoteConfigResult()
                    cancel()
                }
            }

            override fun onFinish() {
                if (!getConfigSuccess) {
                    com.ai.kiss.videomz.generator.analytics.Track.rcFetchTimeout(RemoteConfigUtils.adKey, AdsConstants.DEFAULT_TIME_SPLASH)
                    checkRemoteConfigResult()
                }
            }
        }.start()
    }

    private fun checkRemoteConfigResult() {
        if (isFinishing || isDestroyed || configApplied) return
        // the user type (normal / paid) must be known before the config is read
        InstallReferrerHelper.whenReady { if (!isFinishing && !isDestroyed && !configApplied) applyRemoteConfig() }
    }

    private fun applyRemoteConfig() {
        configApplied = true
        stage = "animation"
        AdRemoteConfig.initialize(this, RemoteConfigUtils.getAdRemoteConfig())
        com.ai.kiss.videomz.generator.analytics.UserEvents.onOpen() // normal_user / paid_user (first time) or repeat_user
        // The Language screen shows a native ad on the first run: load it now, while the animation plays
        if (!LanguageRepo.isLanguageChosen(this)) {
            AdsManager.loadNativeLanguage(this, AdsPrefs.firstLanguage, AdsManager.nativeAdLayout(AdsManager.languageNativeType()))
        }
        if (ResumeAdsEntryRule.shouldEnableOpenResume()) AppOpenManager.getInstance().setAppResumeAdId(AdRemoteConfig.open_resume.id)
        // on / off by Remote Config and by the count of the last 24 hours (appopen_count_by_day)
        AppOpenLimiter.apply()
        if (animationDone) showSplashAd()
    }

    override fun loadSuccess() {
        getConfigSuccess = true
    }

    /** A network that really reaches the internet (Wi-Fi without internet, or a captive portal, only has the transport). */
    private fun hasInternet(): Boolean {
        if (!isNetworkConnected()) return false
        val cm = getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /** The animation is over: show the splash ad when the config is ready, otherwise wait for it (the hard limit above applies). */
    private fun onAnimationDone() {
        animationDone = true
        if (navigated || isFinishing || isDestroyed) return
        if (configApplied) showSplashAd()
    }

    /** Splash_Screen "Splash_Ad": "app_open" (App Open ad), "inter" (interstitial) or "none". Any failure goes straight on. */
    private fun showSplashAd() {
        if (adStarted || navigated || isFinishing || isDestroyed) return
        if (waitForDialog { showSplashAd() }) return
        splashAd = AdRemoteConfig.getInstance().unit("splash_ad").type.ifEmpty { "app_open" }
        val splashInter = AdRemoteConfig.inter_splash
        val splashOpen = AdRemoteConfig.getInstance().unit("appopen_splash")
        val toNext = object : AdCallback() {
            override fun onNextAction() {
                super.onNextAction()
                openNextScreen()
            }

            override fun onAdFailedToLoad(adError: com.google.android.gms.ads.LoadAdError?) {
                super.onAdFailedToLoad(adError)
                openNextScreen()
            }
        }
        when {
            splashAd == "app_open" && splashOpen.isEnable && hasInternet() -> {
                adStarted = true
                stage = "ad_loading"
                AppOpenManager.getInstance().loadOpenAppAdSplash(this, splashOpen.id, 1500, 8000, true, toNext)
            }
            splashAd == "inter" && splashInter.isEnable && hasInternet() -> {
                adStarted = true
                stage = "ad_loading"
                ERainAd.getInstance().loadSplashInterstitialAds(this, splashInter.id, 8000, 1500, toNext)
            }
            else -> openNextScreen()
        }
    }

    private fun setupLogo() {
        // rounded logo tile
        binding.ivLogo.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(LOGO_RADIUS_DP))
            }
        }
        binding.ivLogo.clipToOutline = true
    }

    /** Logo pops in, the title fades in, the progress line fills; then the splash ad / next screen. */
    private fun startIntro() {
        if (introStarted) return
        introStarted = true
        val logo = binding.ivLogo
        logo.scaleX = 0.85f; logo.scaleY = 0.85f
        logo.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(500).start()
        binding.textBlock.translationY = dp(12f)
        binding.textBlock.animate().alpha(1f).translationY(0f).setStartDelay(250).setDuration(500).start()

        binding.progressBar.animate().alpha(1f).setStartDelay(300).setDuration(400).start()
        binding.tvAdsNotice.animate().alpha(1f).setStartDelay(300).setDuration(400).start()
        progressAnimator = ValueAnimator.ofInt(0, 100).apply {
            startDelay = 400
            duration = PROGRESS_MS
            interpolator = LinearInterpolator()
            addUpdateListener { binding.progressBar.setProgressCompat(it.animatedValue as Int, false) }
            start()
        }
        handler.postDelayed(navigateRunnable, SPLASH_SHOW_MS)
    }

    private fun openNextScreen() {
        if (navigated || isFinishing || isDestroyed) return
        // after the splash ad nothing else is open; before it, wait for the permission / GDPR dialog to close
        if (!adStarted && waitForDialog { openNextScreen() }) return
        navigated = true
        getSharedPreferences("track", MODE_PRIVATE).edit().remove("splash_stage").apply()
        com.ai.kiss.videomz.generator.analytics.Track.splashDone(
            android.os.SystemClock.elapsedRealtime() - openedAt, if (adStarted) splashAd else "none"
        )
        // First launch: language -> intro screens; afterwards straight to the app.
        val next = when {
            !LanguageRepo.isLanguageChosen(this) -> LanguageActivity::class.java
            !OnboardingRepo.isDone(this) -> IntroOneActivity::class.java
            else -> HomeActivity::class.java
        }
        startActivity(Intent(this, next))
        finish()
    }

    override fun onResume() {
        super.onResume()
        paused = false
        if (adStarted && !navigated) {
            // back from the ad (or the app was stopped on the splash ad): do not stay on the splash
            val back = object : AdCallback() {
                override fun onNextAction() {
                    super.onNextAction()
                    openNextScreen()
                }
            }
            if (splashAd == "app_open") AppOpenManager.getInstance().onCheckShowAppOpenSplashWhenFail(this, back, 1000)
            else ERainAd.getInstance().onCheckShowSplashWhenFail(this, back, 1000)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Home / recents while still on the splash (an ad opening on top is not leaving)
        if (!navigated && !adStarted) com.ai.kiss.videomz.generator.analytics.Track.splashExit(
            "home", stage, android.os.SystemClock.elapsedRealtime() - openedAt, hasInternet()
        )
    }

    override fun onPause() {
        paused = true
        super.onPause()
        runAfterDialog() // Home while something was waiting for the GDPR form: go on in the background, as before
    }

    override fun onDestroy() {
        consentHandler?.clear()
        handler.removeCallbacksAndMessages(null)
        progressAnimator?.cancel()
        super.onDestroy()
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    private fun lerp(from: Float, to: Float, f: Float): Float = from + (to - from) * f

    companion object {
        private const val MAX_SPLASH_MS = 14000L // hard limit for a slow / no-internet start (an ad on screen is never cut)
        private const val PROGRESS_MS = 1600L
        private const val SPLASH_SHOW_MS = 2200L // the animation is over after this

        // Design values (360 x 800 frame), kept as offsets from the screen centre so every size matches
        private const val LOGO_RADIUS_DP = 28f
        private const val PROGRESS_BOTTOM_DP = 90
    }
}
