package com.ai.kiss.videomz.generator.activity

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.ads.AdRemoteConfig
import com.ai.kiss.videomz.generator.ads.AdScreenActivity
import com.ai.kiss.videomz.generator.ads.AdsManager
import com.ai.kiss.videomz.generator.ads.AdsPrefs
import com.ai.kiss.videomz.generator.ads.bindNativeSlot
import com.ai.kiss.videomz.generator.ads.populateNativeAdView
import com.ai.kiss.videomz.generator.adapter.LanguageAdapter
import com.ai.kiss.videomz.generator.databinding.ActivityLanguageBinding
import com.ai.kiss.videomz.generator.repo.LanguageRepo
import com.ai.kiss.videomz.generator.viewmodel.LanguageViewModel

class LanguageActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLanguageBinding
    private val viewModel: LanguageViewModel by viewModels()
    private lateinit var adapter: LanguageAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityLanguageBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.languageRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            // keyboard open: the content ends above it instead of being drawn under it
            v.setPadding(bars.left, insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars()).top, bars.right, maxOf(bars.bottom, ime.bottom))
            onKeyboardChanged(insets.isVisible(WindowInsetsCompat.Type.ime()))
            insets
        }
        // an ad shown while the keyboard is open (language tap refresh, a late load) is hidden until it closes
        binding.adContainer.viewTreeObserver.addOnGlobalLayoutListener {
            val frame = binding.adContainer
            if (keyboardOpen && frame.visibility == View.VISIBLE) {
                adHiddenByKeyboard = true
                frame.visibility = View.GONE
            }
        }

        // first-run screen opens with nothing selected; Continue waits for the user's own pick
        if (!fromSettings && savedInstanceState == null) viewModel.selectedCode = ""
        adapter = LanguageAdapter(viewModel.selectedCode, viewModel.suggestedCode) { language ->
            viewModel.selectedCode = language.code
            adapter.setSelected(language.code)
            updateContinue()
            onLanguageTapped()
        }
        binding.rvLanguages.layoutManager = LinearLayoutManager(this)
        binding.rvLanguages.adapter = adapter
        refreshList()

        binding.etSearch.setText(viewModel.query)
        binding.etSearch.doAfterTextChanged {
            viewModel.query = it?.toString().orEmpty()
            refreshList()
        }

        binding.btnContinue.setOnClickListener { onContinue() }
        binding.btnTick.setOnClickListener { onContinue() }
        if (fromSettings) {
            // Opened from Settings: "Done" + a Back button. Back (button or system) leaves without
            // applying anything; only Done applies the selected language.
            binding.btnContinue.setText(R.string.language_done)
            binding.btnBack.visibility = View.VISIBLE
            binding.btnBack.setOnClickListener { finish() }
        }
        updateContinue()
        playEntrance(savedInstanceState == null)
        setupAd()
    }

    private fun updateContinue() {
        if (fromSettings) {
            // Settings: the "Done" button is always there
            binding.btnContinue.visibility = View.VISIBLE
            binding.btnTick.visibility = View.GONE
            return
        }
        // first run: nothing selected (the tap hand is showing) = no button; once a language is picked a tick icon replaces Continue
        val picked = viewModel.selectedCode.isNotBlank()
        binding.btnContinue.visibility = View.GONE
        if (picked && binding.btnTick.visibility != View.VISIBLE) {
            binding.btnTick.visibility = View.VISIBLE
            binding.btnTick.scaleX = 0f; binding.btnTick.scaleY = 0f
            binding.btnTick.animate().scaleX(1f).scaleY(1f).setDuration(200).start()
        } else if (!picked) {
            binding.btnTick.visibility = View.GONE
        }
    }

    // ---- ads: native of the first-run Language screen (+ the one after the first tap); the Settings one has a bottom ad ----

    private var shimmer: com.facebook.shimmer.ShimmerFrameLayout? = null
    private var tapAdRequested = false
    private var keyboardOpen = false
    private var adHiddenByKeyboard = false

    /** The native ad is hidden while the keyboard is open (search) and comes back when it closes. */
    private fun onKeyboardChanged(open: Boolean) {
        if (open == keyboardOpen) return
        keyboardOpen = open
        val frame = binding.adContainer
        if (open) {
            adHiddenByKeyboard = frame.visibility == View.VISIBLE
            if (adHiddenByKeyboard) frame.visibility = View.GONE
        } else if (adHiddenByKeyboard) {
            adHiddenByKeyboard = false
            if (frame.childCount > 0) frame.visibility = View.VISIBLE
        }
    }

    private fun setupAd() {
        val frame = binding.adContainer
        if (fromSettings) {
            AdScreenActivity.bottomConfig("Language_Selection_Screen")?.takeIf { it.type.startsWith("native") }
                ?.let { AdsManager.loadNativeBottom(this, frame, it, it.type) }
            return
        }
        val first = AdsPrefs.firstLanguage
        AdsManager.preloadLanguageInter(this) // ready by the time Continue is tapped
        val cfg = AdRemoteConfig.getInstance()
        if (!cfg.unit(if (first) "native_language_1" else "native_language_2").isEnable) return
        val type = AdsManager.languageNativeType()
        if (type.startsWith("banner")) return
        // the splash already asked for it; ask here only when it did not (a slow start)
        if (!AdsManager.languageRequested) AdsManager.loadNativeLanguage(this, first, AdsManager.nativeAdLayout(type))
        shimmer = bindNativeSlot(this, frame, AdsManager.nativeLanguageAdLive, type)
        // the native of page 1 of the intro loads while the user picks a language
        frame.postDelayed({
            if (!isFinishing && 1 !in AdsManager.requestedOnboardingPages) {
                AdsManager.loadNativeOnboarding1(this, first, AdsManager.nativeAdLayout(AdsManager.onboardingNativeType(1)))
            }
        }, 100L)
    }

    /** Only the FIRST language the user selects: Native_After_Tap replaces the ad with a fresh one, once (if that fails, the old ad stays). */
    private fun onLanguageTapped() {
        if (fromSettings || tapAdRequested) return
        val cfg = AdRemoteConfig.getInstance()
        val tapUnit = if (AdsPrefs.firstLanguage) cfg.native_language_1_click else cfg.native_language_2_click
        if (!tapUnit.isEnable) return
        val type = AdsManager.languageNativeType()
        if (type.startsWith("banner")) return
        tapAdRequested = true // never reset: later taps do not refresh the ad again
        val frame = binding.adContainer
        // refreshing: the ad is replaced by a shimmer that shows for at least REFRESH_SHIMMER_MS, then the new ad (or nothing when it failed)
        val sh = LayoutInflater.from(this).inflate(AdsManager.nativeShimmerLayout(type), frame, false) as com.facebook.shimmer.ShimmerFrameLayout
        // the ad box keeps its height through ad -> shimmer -> new ad, so the list above it does not jump
        frame.minimumHeight = frame.height
        // the ad already on screen: it comes back when the new one does not arrive
        val oldAd = frame.getChildAt(0) as? com.google.android.gms.ads.nativead.NativeAdView
        frame.removeAllViews()
        frame.addView(sh)
        frame.visibility = View.VISIBLE
        sh.startShimmer()
        shimmer = sh
        val shownAt = android.os.SystemClock.elapsedRealtime()
        fun showAfterShimmer(ad: com.ads.module.ads.wrapper.ApNativeAd?) {
            val wait = (REFRESH_SHIMMER_MS - (android.os.SystemClock.elapsedRealtime() - shownAt)).coerceAtLeast(0L)
            frame.postDelayed({
                if (isFinishing || isDestroyed) return@postDelayed
                if (ad != null) populateNativeAdView(this, ad, frame, sh)
                else {
                    sh.stopShimmer()
                    // the first ad may have arrived while the shimmer was up: leave it
                    if (frame.getChildAt(0) is com.google.android.gms.ads.nativead.NativeAdView) return@postDelayed
                    frame.removeAllViews()
                    if (oldAd != null) frame.addView(oldAd) else frame.visibility = View.GONE
                }
            }, wait)
        }
        AdsManager.nativeLanguageClickAdLive.value = null
        var first = true
        var done = false
        AdsManager.nativeLanguageClickAdLive.observe(this) { ad ->
            if (first) { first = false; if (ad == null) return@observe } // the null we just set is not an answer
            if (done) return@observe
            done = true
            showAfterShimmer(ad) // failed request: the slot is hidden
        }
        // no answer at all: do not leave the shimmer on screen
        frame.postDelayed({ if (!done && !isFinishing && !isDestroyed) { done = true; showAfterShimmer(null) } }, 10_000L)
        AdsManager.loadNativeLanguageClick(this, AdsPrefs.firstLanguage, AdsManager.nativeAdLayout(type))
    }

    private val fromSettings: Boolean
        get() = intent.getBooleanExtra(EXTRA_FROM_SETTINGS, false)

    private var leaveCounted = false

    /** Opened from Settings: leaving it (Back / Done) counts for "interads": "back". The first-run Language screen is not counted. */
    override fun finish() {
        if (fromSettings && !leaveCounted && !isFinishing) {
            leaveCounted = true
            if (com.ai.kiss.videomz.generator.ads.AdsManager.onScreenBack(this) { super.finish() }) return
        }
        super.finish()
    }

    private fun refreshList() {
        val list = viewModel.filtered()
        adapter.submitList(list)
        binding.tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun onContinue() {
        // first run only: the Continue / tick button shows "Language_Button_Interstitial" first when it is on
        if (fromSettings) {
            saveAndLeave()
            finish()
        } else AdsManager.onLanguageContinue(this, proceed = { saveAndLeave() }, close = { finish() })
    }

    private fun saveAndLeave() {
        com.ai.kiss.videomz.generator.analytics.Track.languageSelected(viewModel.selectedCode.ifBlank { "system" })
        LanguageRepo.apply(viewModel.selectedCode)
        LanguageRepo.markLanguageChosen(this)
        if (!fromSettings) AdsPrefs.firstLanguage = false
        // Opened from Settings: just go back. First run: continue to the intro screens.
        if (!fromSettings) {
            startActivity(Intent(this, IntroOneActivity::class.java))
        }
    }

    companion object {
        const val EXTRA_FROM_SETTINGS = "extra_from_settings"
        private const val REFRESH_SHIMMER_MS = 1000L
    }

    private fun playEntrance(firstRun: Boolean) {
        if (!firstRun) return
        listOf(binding.headerRow, binding.searchCard, binding.rvLanguages)
            .forEachIndexed { i, v ->
                v.alpha = 0f
                v.translationY = 24f
                v.animate().alpha(1f).translationY(0f).setStartDelay(i * 70L).setDuration(350).start()
            }
    }
}
