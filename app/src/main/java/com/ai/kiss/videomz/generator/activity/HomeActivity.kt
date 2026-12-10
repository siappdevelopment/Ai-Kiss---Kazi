package com.ai.kiss.videomz.generator.activity

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.ads.AdRemoteConfig
import com.ai.kiss.videomz.generator.ads.AdScreenActivity
import com.ai.kiss.videomz.generator.ads.AdsManager
import com.ai.kiss.videomz.generator.ads.AppOpenLimiter
import com.ai.kiss.videomz.generator.ads.BannerController
import com.ai.kiss.videomz.generator.databinding.ActivityHomeBinding
import com.ai.kiss.videomz.generator.fragment.HomeFragment
import com.ai.kiss.videomz.generator.fragment.AiToolsFragment
import com.ai.kiss.videomz.generator.fragment.ReelsFragment
import com.ai.kiss.videomz.generator.fragment.SettingFragment
import com.ai.kiss.videomz.generator.repo.OnboardingRepo
import com.ai.kiss.videomz.generator.view.ConfirmSheet

/**
 * Main host: floating bottom navigation + a fragment container. Each tab's fragment is added once
 * and then only hidden / shown, so switching tabs never recreates it or reloads its data.
 */
class HomeActivity : AdScreenActivity() {

    private lateinit var binding: ActivityHomeBinding
    private var currentTab = TAB_HOME
    private var barsBottom = 0

    /** The system bar room goes under the banner while it shows (the banner is the last thing on screen), else under the bottom bar. */
    private fun syncBottomInset() {
        val adShown = binding.frBanner.visibility == android.view.View.VISIBLE
        val navBottom = (if (adShown) 0 else barsBottom) + (6 * resources.displayMetrics.density).toInt()
        if (binding.navBar.paddingBottom != navBottom) binding.navBar.updatePadding(bottom = navBottom)
        val adBottom = if (adShown) barsBottom else 0
        if (binding.frBanner.paddingBottom != adBottom) binding.frBanner.updatePadding(bottom = adBottom)
    }

    // Back on another tab returns to Home; Back on Home leaves the app, with the "come back" notification
    private val backToHome = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (currentTab != TAB_HOME) {
                selectTab(TAB_HOME)
            } else {
                com.ai.kiss.videomz.generator.notify.ExitNotification.show(this@HomeActivity)
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.hostRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // The full-width bar extends behind the system navigation bar; keep its items above it
            barsBottom = bars.bottom
            syncBottomInset()
            insets // not consumed: fragments apply their own system-bar padding
        }

        currentTab = savedInstanceState?.getString(KEY_TAB) ?: TAB_HOME
        if (savedInstanceState == null) {
            // Home is the default tab
            supportFragmentManager.beginTransaction()
                .setReorderingAllowed(true)
                .add(R.id.fragmentContainer, HomeFragment(), TAB_HOME)
                .commit()
        }

        setupAds()
        com.ai.kiss.videomz.generator.analytics.UserEvents.onMainScreen() // mainscreen_normal_user / mainscreen_paid_user (first time) or mainscreen_repeat_user
        binding.navHome.setOnClickListener { selectTab(TAB_HOME) }
        binding.navReels.setOnClickListener { selectTab(TAB_REELS) }
        binding.navTools.setOnClickListener { selectTab(TAB_TOOLS) }
        binding.navSettings.setOnClickListener { selectTab(TAB_SETTINGS) }
        onBackPressedDispatcher.addCallback(this, backToHome)
        updateNav()
        if (savedInstanceState == null) showAgeGateIfNeeded()
    }

    /** First launch only: the user must confirm they are 18+ (Exit closes the app); asked again until confirmed. */
    private fun showAgeGateIfNeeded() {
        if (OnboardingRepo.isAgeConfirmed(this)) return
        val sheet = ConfirmSheet.show(
            context = this,
            icon = R.drawable.ic_d_shield,
            title = R.string.age_gate_title,
            message = R.string.age_gate_body,
            primary = R.string.age_gate_confirm,
            onPrimary = { OnboardingRepo.markAgeConfirmed(this) },
            secondary = R.string.age_gate_exit,
            onSecondary = { finishAffinity() }
        )
        // Must be answered: no tap-outside, back or swipe-down dismissal
        sheet.setCancelable(false)
        sheet.setCanceledOnTouchOutside(false)
        sheet.behavior.isHideable = false
        sheet.behavior.isDraggable = false
    }

    /**
     * Home banner (Home_Screen) above the bottom bar. The interstitial count starts here and a shown
     * return-to-app App Open ad is counted from now on (the splash one is not).
     */
    private fun setupAds() {
        AdsManager.startInterCounting(this)
        AppOpenLimiter.active = true
        val cfg = AdRemoteConfig.getInstance()
        val home = cfg.banner_home
        val base = cfg.unit("bottom_default")
        val config = home.copy(
            id = home.id.ifEmpty { base.bannerId },
            reloadIntervalSeconds = home.reloadIntervalSeconds ?: base.reloadIntervalSeconds
        )
        // the list ends above the ad (and the bar) while the banner shows
        val container = binding.fragmentContainer
        binding.frBanner.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            syncBottomInset()
            val want = if (v.visibility == android.view.View.VISIBLE) v.height else 0
            val lp = container.layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams
            if (lp.bottomMargin != want) {
                lp.bottomMargin = want
                container.layoutParams = lp
            }
        }
        if (config.isEnable && config.id.isNotBlank()) BannerController.attach(this, config, R.id.fr_banner)
    }

    /** Opened again with EXTRA_SHOW_HOME (e.g. "Create Now" on My Works): jump to the Home tab. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_SHOW_HOME, false)) selectTab(TAB_HOME)
    }

    private fun selectTab(tab: String) {
        if (tab == currentTab) return
        val fm = supportFragmentManager
        val transaction = fm.beginTransaction().setReorderingAllowed(true)
        fm.findFragmentByTag(currentTab)?.let { transaction.hide(it) }
        val target = fm.findFragmentByTag(tab)
        if (target == null) transaction.add(R.id.fragmentContainer, createFragment(tab), tab)
        else transaction.show(target)
        transaction.commit()
        currentTab = tab
        updateNav()
    }

    private fun createFragment(tab: String): Fragment = when (tab) {
        TAB_REELS -> ReelsFragment()
        TAB_TOOLS -> AiToolsFragment()
        TAB_SETTINGS -> SettingFragment()
        else -> HomeFragment()
    }

    private fun updateNav() {
        // Design: selected tab = foreground color, icon scaled 1.12, label bold (700 vs 500)
        listOf(
            Triple(binding.navHome, binding.ivNavHome, binding.tvNavHome) to TAB_HOME,
            Triple(binding.navReels, binding.ivNavReels, binding.tvNavReels) to TAB_REELS,
            Triple(binding.navTools, binding.ivNavTools, binding.tvNavTools) to TAB_TOOLS,
            Triple(binding.navSettings, binding.ivNavSettings, binding.tvNavSettings) to TAB_SETTINGS
        ).forEach { (views, tab) ->
            val selected = currentTab == tab
            views.first.isSelected = selected
            views.second.animate().scaleX(if (selected) 1.12f else 1f).scaleY(if (selected) 1.12f else 1f)
                .setDuration(200).start()
            views.third.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        }
        // Back returns to Home first; on Home it falls through to the normal back behaviour
        backToHome.isEnabled = true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_TAB, currentTab)
    }

    companion object {
        /** Start Home with this extra (plus FLAG_ACTIVITY_CLEAR_TOP) to land on the Home tab. */
        const val EXTRA_SHOW_HOME = "show_home"
        private const val KEY_TAB = "current_tab"
        private const val TAB_HOME = "home"
        private const val TAB_REELS = "reels"
        private const val TAB_TOOLS = "tools"
        private const val TAB_SETTINGS = "settings"
    }
}
