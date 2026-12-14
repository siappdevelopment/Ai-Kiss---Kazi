package com.ai.kiss.videomz.generator.activity

import android.content.Intent
import android.os.Bundle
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

        adapter = LanguageAdapter(viewModel.selectedCode, viewModel.suggestedCode) { language ->
            viewModel.selectedCode = language.code
            adapter.setSelected(language.code)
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
        playEntrance(savedInstanceState == null)
        setupAd()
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

    /** First tap on a language: Native_After_Tap replaces the ad with a fresh one. */
    private fun onLanguageTapped() {
        if (fromSettings || tapAdRequested) return
        val cfg = AdRemoteConfig.getInstance()
        val tapUnit = if (AdsPrefs.firstLanguage) cfg.native_language_1_click else cfg.native_language_2_click
        if (!tapUnit.isEnable) return
        val type = AdsManager.languageNativeType()
        if (type.startsWith("banner")) return
        tapAdRequested = true
        AdsManager.nativeLanguageClickAdLive.value = null
        AdsManager.nativeLanguageClickAdLive.observe(this) { ad ->
            val sh = shimmer
            if (ad != null && sh != null && !isFinishing && !isDestroyed) populateNativeAdView(this, ad, binding.adContainer, sh)
        }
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
    }

    private fun playEntrance(firstRun: Boolean) {
        if (!firstRun) return
        listOf(binding.headerRow, binding.searchCard, binding.rvLanguages, binding.btnContinue)
            .forEachIndexed { i, v ->
                v.alpha = 0f
                v.translationY = 24f
                v.animate().alpha(1f).translationY(0f).setStartDelay(i * 70L).setDuration(350).start()
            }
    }
}
