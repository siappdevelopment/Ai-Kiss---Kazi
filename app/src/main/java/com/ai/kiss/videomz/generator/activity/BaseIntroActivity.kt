package com.ai.kiss.videomz.generator.activity

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Matrix
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.ads.AdRemoteConfig
import com.ai.kiss.videomz.generator.ads.AdsManager
import com.ai.kiss.videomz.generator.ads.AdsPrefs
import com.ai.kiss.videomz.generator.ads.bindNativeSlot
import com.ai.kiss.videomz.generator.databinding.ActivityIntroBinding
import com.ai.kiss.videomz.generator.repo.OnboardingRepo
import com.ai.kiss.videomz.generator.view.LoopingVideo

/**
 * Shared UI + behaviour for the three onboarding screens (design: video on top, headline, dots and
 * a button). Each screen only supplies its video, texts, position and what happens on Next (see
 * IntroOne/Two/ThreeActivity). Page 2 also plays the "Text to Video" demo and page 3 the
 * "Clothes Changer" demo on top of the media, driven by a 70ms tick like the design.
 */
abstract class BaseIntroActivity : AppCompatActivity() {

    /** Zero-based position of this page, used by the indicators and the page-specific demo. */
    protected abstract val pageIndex: Int
    @get:RawRes protected abstract val videoRes: Int
    @get:StringRes protected abstract val titleRes: Int
    @get:StringRes protected abstract val descriptionRes: Int
    @get:StringRes protected abstract val buttonTextRes: Int

    protected abstract fun onNextClicked()

    private lateinit var binding: ActivityIntroBinding
    private lateinit var video: LoopingVideo
    private val handler = Handler(Looper.getMainLooper())

    // Page 2 (Text to Video) demo state: 0 = typing, 1 = generating, 2 = video playing
    private var t2Phase = 0
    private var t2Chars = 0
    private var t2Progress = 0
    private var t2Hold = 0
    private var t2CardHidden = false

    // Page 3 (Clothes Changer) demo state: 0 = photo selected, 2 = outfit changed (video visible)
    private var t3Phase = 0
    private var t3Hold = 0

    private val tick = object : Runnable {
        override fun run() {
            when (pageIndex) {
                PAGE_TEXT_TO_VIDEO -> tickTextToVideo()
                PAGE_CLOTHES -> tickClothes()
            }
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityIntroBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (savedInstanceState == null) com.ai.kiss.videomz.generator.analytics.Track.introView(pageIndex + 1)

        binding.tvTitle.setText(titleRes)
        binding.tvDescription.setText(descriptionRes)
        binding.btnNext.setText(buttonTextRes)
        binding.btnNext.setOnClickListener { onNextClicked() }

        setupPage()
        setupIndicators()
        if (savedInstanceState == null) playEntrance()
        setupAd()
    }

    /**
     * Native ad of this page (Onboarding_Screen "PageN_Native"): the first page also starts the loads of the next pages and
     * of the interstitial shown after the last "Get Started", so each page finds its ad ready.
     */
    private fun setupAd() {
        val page = pageIndex + 1
        val first = AdsPrefs.firstOnBoarding
        val cfg = runCatching { AdRemoteConfig.getInstance() }.getOrNull() ?: return
        if (page == 1) {
            for (n in 2..PAGE_COUNT) loadPageAd(n, first)
            AdsManager.loadInterOnboarding(this)
        }
        val unit = when (page) {
            1 -> if (first) cfg.native_onboarding_1_1 else cfg.native_onboarding_2_1
            2 -> if (first) cfg.native_onboarding_1_2 else cfg.native_onboarding_2_2
            else -> if (first) cfg.native_onboarding_1_3 else cfg.native_onboarding_2_3
        }
        if (!unit.isEnable) return
        loadPageAd(page, first)
        val live = when (page) {
            1 -> AdsManager.nativeOnboarding1AdLive
            2 -> AdsManager.nativeOnboarding2AdLive
            else -> AdsManager.nativeOnboarding3AdLive
        }
        bindNativeSlot(this, binding.adContainer, live, AdsManager.onboardingNativeType(page))
    }

    /** Asks for the native of [page] unless something already did. */
    private fun loadPageAd(page: Int, first: Boolean) {
        if (page in AdsManager.requestedOnboardingPages) return
        val layout = AdsManager.nativeAdLayout(AdsManager.onboardingNativeType(page))
        when (page) {
            1 -> AdsManager.loadNativeOnboarding1(this, first, layout)
            2 -> AdsManager.loadNativeOnboarding2(this, first, layout)
            else -> AdsManager.loadNativeOnboarding3(this, first, layout)
        }
    }

    /** Video + the overlays of this page. */
    private fun setupPage() {
        video = LoopingVideo(this, binding.videoView, videoRes)
        when (pageIndex) {
            PAGE_TEXT_TO_VIDEO -> {
                binding.ivPoster.setImageResource(R.drawable.intro_t2_poster)
                binding.ivPoster.visibility = View.VISIBLE
                binding.cardT2.visibility = View.VISIBLE
                // The video only shows while "Done"; before that the poster is visible
                binding.videoView.alpha = 0f
                renderTextToVideo()
            }
            PAGE_CLOTHES -> {
                binding.ivPoster.setImageResource(R.drawable.intro_t3_photo)
                binding.ivPoster.visibility = View.VISIBLE
                binding.chipT3.visibility = View.VISIBLE
                binding.cardOriginal.visibility = View.VISIBLE
                binding.videoView.alpha = 0f
                topCropOriginal()
                renderClothes()
            }
            else -> video.play()
        }
    }

    /** The "Original" photo is cropped from the top ("center top / cover"), not from the centre. */
    private fun topCropOriginal() {
        binding.ivOriginal.doOnLayout { iv ->
            val drawable = (iv as android.widget.ImageView).drawable ?: return@doOnLayout
            val scale = maxOf(
                iv.width.toFloat() / drawable.intrinsicWidth,
                iv.height.toFloat() / drawable.intrinsicHeight
            )
            val dx = (iv.width - drawable.intrinsicWidth * scale) / 2f
            iv.imageMatrix = Matrix().apply {
                setScale(scale, scale)
                postTranslate(dx, 0f)
            }
        }
    }

    // ---- page 2: Text to Video demo ---------------------------------------------------------

    private fun tickTextToVideo() {
        val prompt = getString(R.string.intro_t2_prompt)
        when (t2Phase) {
            0 -> if (t2Chars < prompt.length) {
                t2Chars = minOf(t2Chars + 3, prompt.length)
            } else if (++t2Hold > 3) {
                t2Phase = 1
                t2Hold = 0
            }
            1 -> {
                t2Progress += 10
                if (t2Progress >= 100) {
                    t2Phase = 2
                    t2Progress = 100
                    t2Hold = 0
                    video.play()
                }
            }
            else -> if (++t2Hold > 85) {
                t2Phase = 0
                t2Chars = 0
                t2Progress = 0
                t2Hold = 0
                video.pauseAndRewind()
            }
        }
        renderTextToVideo()
    }

    private fun renderTextToVideo() {
        val prompt = getString(R.string.intro_t2_prompt)
        val text = SpannableStringBuilder(prompt.take(t2Chars))
        if (t2Phase == 0) {
            // Blinking-caret stand-in: a thin "|" in the secondary color while typing
            text.append("|")
            text.setSpan(
                ForegroundColorSpan(ContextCompat.getColor(this, R.color.app_text_secondary)),
                text.length - 1, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        binding.tvT2Text.text = text
        binding.progressT2.setProgressCompat(t2Progress, false)
        binding.tvT2Button.text = when (t2Phase) {
            0 -> getString(R.string.intro_t2_generate)
            1 -> getString(R.string.intro_percent, t2Progress)
            else -> getString(R.string.intro_t2_done)
        }
        // While the video plays the card fades out and slides down 16dp (0.5s)
        val hide = t2Phase == 2
        if (hide != t2CardHidden) {
            t2CardHidden = hide
            binding.cardT2.animate().alpha(if (hide) 0f else 1f)
                .translationY(if (hide) dp(16).toFloat() else 0f).setDuration(500).start()
        }
        binding.videoView.alpha = if (hide) 1f else 0f
    }

    // ---- page 3: Clothes Changer demo --------------------------------------------------------

    private fun tickClothes() {
        if (t3Phase == 0) {
            if (++t3Hold > 2) {
                t3Phase = 2
                t3Hold = 0
                video.play()
            }
        } else if (++t3Hold > 85) {
            t3Phase = 0
            t3Hold = 0
        }
        renderClothes()
    }

    private fun renderClothes() {
        val done = t3Phase == 2
        binding.ivT3Icon.setImageResource(if (done) R.drawable.ic_d_check else R.drawable.ic_d_image)
        binding.tvT3Text.setText(if (done) R.string.intro_t3_done else R.string.intro_t3_selected)
        binding.videoView.animate().alpha(if (done) 1f else 0f).setDuration(600).start()
    }

    // ---- navigation --------------------------------------------------------------------------

    /**
     * Goes to the next onboarding page. The slide animation (forward AND back) comes from the
     * activity theme's windowAnimationStyle, so no per-call transition options are needed.
     * This page stays in the back stack, so Back returns to it without re-creating anything.
     */
    protected fun openNext(target: Class<out AppCompatActivity>) {
        startActivity(Intent(this, target))
    }

    /**
     * Marks onboarding as done and opens the purchase screen. No CLEAR_TASK here: that flag turns
     * the change into a task-level transition (black gap). The intro pages are cleared when the
     * purchase screen opens Main with CLEAR_TASK.
     */
    protected fun finishOnboarding() {
        OnboardingRepo.markDone(this)
        com.ai.kiss.videomz.generator.analytics.Track.introComplete()
        AdsPrefs.firstOnBoarding = false
        // Get_Started_Interstitial: shown when on and ready, otherwise straight on (the user never waits for an ad)
        AdsManager.showInterOnboarding(this) {
            // straight to Home (the purchase screen is no longer part of the first-run flow); CLEAR_TASK removes the intro pages
            startActivity(
                Intent(this, HomeActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
            finish()
        }
    }

    // ---- indicators + entrance ---------------------------------------------------------------

    private fun setupIndicators() {
        val dot = dp(6)
        val activeWidth = dp(22)
        binding.indicatorContainer.removeAllViews()
        for (i in 0 until PAGE_COUNT) {
            val active = i == pageIndex
            val view = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(dot, dot).apply {
                    if (i < PAGE_COUNT - 1) marginEnd = dp(6)
                }
                setBackgroundResource(
                    if (active) R.drawable.bg_intro_dot_active else R.drawable.bg_intro_dot_inactive
                )
            }
            binding.indicatorContainer.addView(view)
            if (active) {
                // The active dot stretches into a pill (6 -> 22dp)
                ValueAnimator.ofInt(dot, activeWidth).apply {
                    duration = 300
                    startDelay = 250
                    addUpdateListener {
                        view.layoutParams = (view.layoutParams as LinearLayout.LayoutParams).also { lp ->
                            lp.width = it.animatedValue as Int
                        }
                    }
                    start()
                }
            }
        }
    }

    private fun playEntrance() {
        // Content stays visible while the screen slides in (no alpha 0 / start delay), otherwise the
        // page looks blank during the transition. Only small shifts are animated.
        listOf(binding.tvTitle, binding.tvDescription, binding.btnNext).forEachIndexed { i, v ->
            v.alpha = 0.4f
            v.translationY = dp(16).toFloat()
            v.animate().alpha(1f).translationY(0f)
                .setStartDelay(i * 60L).setDuration(380).start()
        }
    }

    // ---- lifecycle ---------------------------------------------------------------------------

    override fun onResume() {
        super.onResume()
        video.onResume()
        if (pageIndex == PAGE_TEXT_TO_VIDEO || pageIndex == PAGE_CLOTHES) {
            handler.removeCallbacks(tick)
            handler.postDelayed(tick, TICK_MS)
        }
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        video.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        video.release()
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val PAGE_COUNT = 3
        private const val PAGE_TEXT_TO_VIDEO = 1
        private const val PAGE_CLOTHES = 2
        private const val TICK_MS = 70L
    }
}
