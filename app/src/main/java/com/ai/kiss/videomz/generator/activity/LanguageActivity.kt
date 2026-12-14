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
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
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
        val ready = fromSettings || viewModel.selectedCode.isNotBlank()
        binding.btnContinue.isEnabled = ready
        binding.btnContinue.animate().alpha(if (ready) 1f else 0.5f).setStartDelay(0).setDuration(150).start()
    }

    // ---- ads: native of the first-run Language screen (+ the one after the first tap); the Settings one has a bottom ad ----

    private var shimmer: com.facebook.shimmer.ShimmerFrameLayout? = null
    private var tapAdRequested = false

    private fun setupAd() {
        val frame = binding.adContainer
        if (fromSettings) {
            AdScreenActivity.bottomConfig("Language_Selection_Screen")?.takeIf { it.type.startsWith("native") }
                ?.let { AdsManager.loadNativeBottom(this, frame, it, it.type) }
            return
        }
        val first = AdsPrefs.firstLanguage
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

    /** Only the FIRST language the user selects: Native_After_Tap replaces the ad with a fresh one, once (a failed one keeps the current ad). */
    private fun onLanguageTapped() {
        if (fromSettings || tapAdRequested) return
        val cfg = AdRemoteConfig.getInstance()
        val tapUnit = if (AdsPrefs.firstLanguage) cfg.native_language_1_click else cfg.native_language_2_click
        if (!tapUnit.isEnable) return
        val type = AdsManager.languageNativeType()
        if (type.startsWith("banner")) return
        tapAdRequested = true // never reset: later taps do not refresh the ad again
        val frame = binding.adContainer
        val oldAd = AdsManager.nativeLanguageAdLive.value
        // refreshing: the ad is replaced by a shimmer that shows for at least REFRESH_SHIMMER_MS, then the new ad (or the old one when it failed)
        val sh = LayoutInflater.from(this).inflate(AdsManager.nativeShimmerLayout(type), frame, false) as com.facebook.shimmer.ShimmerFrameLayout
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
                else { sh.stopShimmer(); frame.removeAllViews(); frame.visibility = View.GONE }
            }, wait)
        }
        AdsManager.nativeLanguageClickAdLive.value = null
        var first = true
        var done = false
        AdsManager.nativeLanguageClickAdLive.observe(this) { ad ->
            if (first) { first = false; if (ad == null) return@observe } // the null we just set is not an answer
            if (done) return@observe
            done = true
            showAfterShimmer(ad ?: oldAd) // failed request: the old ad comes back
        }
        // no answer at all: do not leave the shimmer on screen
        frame.postDelayed({ if (!done && !isFinishing && !isDestroyed) { done = true; showAfterShimmer(oldAd) } }, 10_000L)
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
        com.ai.kiss.videomz.generator.analytics.Track.languageSelected(viewModel.selectedCode.ifBlank { "system" })
        LanguageRepo.apply(viewModel.selectedCode)
        LanguageRepo.markLanguageChosen(this)
        if (!fromSettings) AdsPrefs.firstLanguage = false
        // Opened from Settings: just go back. First run: continue to the intro screens.
        if (!fromSettings) {
            startActivity(Intent(this, IntroOneActivity::class.java))
        }
        finish()
    }

    companion object {
        const val EXTRA_FROM_SETTINGS = "extra_from_settings"
        private const val REFRESH_SHIMMER_MS = 1000L
    }

    private fun playEntrance(firstRun: Boolean) {
        if (!firstRun) return
        listOf(binding.headerRow, binding.searchCard, binding.rvLanguages, binding.btnContinue)
            .forEachIndexed { i, v ->
                v.alpha = 0f
                v.translationY = 24f
                v.animate().alpha(if (v === binding.btnContinue && !v.isEnabled) 0.5f else 1f).translationY(0f).setStartDelay(i * 70L).setDuration(350).start()
            }
    }
}
