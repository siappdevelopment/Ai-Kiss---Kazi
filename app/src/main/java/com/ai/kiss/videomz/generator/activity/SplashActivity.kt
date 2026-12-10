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
    private var player: MediaPlayer? = null
    private var playerReady = false
    private var morphStarted = false
    private var navigated = false
    private var morphAnimator: ValueAnimator? = null
    private var progressAnimator: ValueAnimator? = null
    private var videoWidth = 0
    private var videoHeight = 0
    private var cornerPx = 0f

    private val videoTimeout = Runnable { startMorph() }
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
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 13+: the notification permission is asked here, on the splash
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            !com.ai.kiss.videomz.generator.notify.ExitNotification.canNotify(this) && savedInstanceState == null
        ) {
            com.ai.kiss.videomz.generator.analytics.Track.permissionAsked(android.Manifest.permission.POST_NOTIFICATIONS, "splash")
            askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        enableEdgeToEdge()
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val density = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.splashRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // The video and the fade go behind the bars; only the progress line keeps clear of them
            binding.progressBar.updateLayoutParams<FrameLayout.LayoutParams> {
                bottomMargin = bars.bottom + (PROGRESS_BOTTOM_DP * density).toInt()
            }
            insets
        }

        // the last run stopped on the splash (crash / killed): report it once
        getSharedPreferences("track", MODE_PRIVATE).let { sp ->
            sp.getString("splash_stage", null)?.let { com.ai.kiss.videomz.generator.analytics.Track.splashNotCompleted(it) }
            sp.edit().putString("splash_stage", "start").apply()
        }
        setupVideoView()
        // Title starts 260dp below the centre (design: top 660 of 800)
        binding.splashRoot.doOnLayout { binding.textBlock.translationY = binding.splashRoot.height / 2f + dp(TITLE_START_DP) }

        // Safety net like the design: never wait longer than 7s for the video to finish
        handler.postDelayed(videoTimeout, VIDEO_TIMEOUT_MS)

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

    private fun setupVideoView() {
        binding.videoView.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, cornerPx)
            }
        }
        binding.videoView.clipToOutline = true
        // Keep the video centre-cropped ("cover") whatever size the box has during the morph
        binding.videoView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyCenterCrop() }
        binding.videoView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                preparePlayer(Surface(surface))
            }

            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit

            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                releasePlayer()
                return true
            }

            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
        }
    }

    private fun preparePlayer(surface: Surface) {
        releasePlayer()
        try {
            val mp = MediaPlayer()
            resources.openRawResourceFd(R.raw.splash_video).use { mp.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            mp.setSurface(surface)
            mp.setVolume(0f, 0f)
            mp.isLooping = false
            mp.setOnVideoSizeChangedListener { _, w, h ->
                videoWidth = w
                videoHeight = h
                applyCenterCrop()
            }
            mp.setOnPreparedListener {
                playerReady = true
                if (morphStarted) {
                    // Came back after the video had ended: just show its last frame
                    it.seekTo((it.duration - 100).coerceAtLeast(0))
                } else if (!isFinishing) {
                    it.start()
                }
            }
            mp.setOnCompletionListener { startMorph() }
            mp.setOnErrorListener { _, _, _ ->
                startMorph()
                true
            }
            player = mp
            mp.prepareAsync()
        } catch (e: Exception) {
            // No video: go on with the logo animation right away
            startMorph()
        }
    }

    /** Scales the video inside its box so it fills the box without distortion (centre crop). */
    private fun applyCenterCrop() {
        val view = binding.videoView
        val vw = view.width.toFloat()
        val vh = view.height.toFloat()
        if (vw == 0f || vh == 0f || videoWidth == 0 || videoHeight == 0) return
        val scale = maxOf(vw / videoWidth, vh / videoHeight)
        val matrix = Matrix()
        matrix.setScale(videoWidth * scale / vw, videoHeight * scale / vh, vw / 2f, vh / 2f)
        view.setTransform(matrix)
    }

    /** Video finished: shrink it into the logo tile, move the title up, fill the progress, then leave. */
    private fun startMorph() {
        if (morphStarted || isFinishing || isDestroyed) return
        val root = binding.splashRoot
        if (root.width == 0 || root.height == 0) {
            root.post { startMorph() }
            return
        }
        morphStarted = true
        handler.removeCallbacks(videoTimeout)

        val rootW = root.width
        val rootH = root.height
        val logo = dp(LOGO_DP).toInt()
        val logoLeft = (rootW - logo) / 2
        val logoTop = (rootH / 2f + dp(LOGO_TOP_FROM_CENTER_DP)).toInt()
        val radius = dp(LOGO_RADIUS_DP)
        val elevation = dp(LOGO_ELEVATION_DP)
        val textStart = rootH / 2f + dp(TITLE_START_DP)
        val textEnd = rootH / 2f + dp(TITLE_END_DP)

        val video = binding.videoView
        video.updateLayoutParams<FrameLayout.LayoutParams> { gravity = Gravity.TOP or Gravity.START }

        morphAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = MORPH_MS
            interpolator = PathInterpolator(0.6f, 0f, 0.2f, 1f)
            addUpdateListener {
                val f = it.animatedValue as Float
                video.updateLayoutParams<FrameLayout.LayoutParams> {
                    width = lerp(rootW.toFloat(), logo.toFloat(), f).toInt()
                    height = lerp(rootH.toFloat(), logo.toFloat(), f).toInt()
                    leftMargin = lerp(0f, logoLeft.toFloat(), f).toInt()
                    topMargin = lerp(0f, logoTop.toFloat(), f).toInt()
                }
                cornerPx = radius * f
                video.invalidateOutline()
                video.elevation = elevation * f
                binding.textBlock.translationY = lerp(textStart, textEnd, f)
            }
            start()
        }
        binding.fadeBottom.animate().alpha(0f).setDuration(FADE_MS).start()

        // Progress line: fades in after 0.6s, fills linearly over 1.6s after 0.8s
        binding.progressBar.animate().alpha(1f).setStartDelay(600).setDuration(500).start()
        progressAnimator = ValueAnimator.ofInt(0, 100).apply {
            startDelay = 800
            duration = PROGRESS_MS
            interpolator = LinearInterpolator()
            addUpdateListener { binding.progressBar.setProgressCompat(it.animatedValue as Int, false) }
            start()
        }
        handler.postDelayed(navigateRunnable, NAVIGATE_AFTER_MORPH_MS)
    }

    private fun openNextScreen() {
        if (navigated || isFinishing || isDestroyed) return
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
        // Continue a video that was paused when the app went to the background
        if (!morphStarted && playerReady) runCatching { player?.start() }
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
        if (!morphStarted && playerReady) runCatching { player?.pause() }
        super.onPause()
    }

    private fun releasePlayer() {
        playerReady = false
        player?.let {
            it.setOnCompletionListener(null)
            it.setOnErrorListener(null)
            it.setOnPreparedListener(null)
            runCatching { it.release() }
        }
        player = null
    }

    override fun onDestroy() {
        consentHandler?.clear()
        handler.removeCallbacksAndMessages(null)
        morphAnimator?.cancel()
        progressAnimator?.cancel()
        binding.videoView.surfaceTextureListener = null
        releasePlayer()
        super.onDestroy()
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    private fun lerp(from: Float, to: Float, f: Float): Float = from + (to - from) * f

    companion object {
        private const val VIDEO_TIMEOUT_MS = 7000L
        private const val MAX_SPLASH_MS = 14000L // hard limit for a slow / no-internet start (an ad on screen is never cut)
        private const val MORPH_MS = 900L
        private const val FADE_MS = 800L
        private const val PROGRESS_MS = 1600L
        private const val NAVIGATE_AFTER_MORPH_MS = 2800L

        // Design values (360 x 800 frame), kept as offsets from the screen centre so every size matches
        private const val LOGO_DP = 96f
        private const val LOGO_RADIUS_DP = 28f
        private const val LOGO_ELEVATION_DP = 10f
        private const val LOGO_TOP_FROM_CENTER_DP = -100f
        private const val TITLE_START_DP = 260f
        private const val TITLE_END_DP = 20f
        private const val PROGRESS_BOTTOM_DP = 90
    }
}
