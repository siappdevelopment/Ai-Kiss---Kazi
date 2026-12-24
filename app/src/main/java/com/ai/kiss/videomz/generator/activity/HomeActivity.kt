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
import com.ai.kiss.videomz.generator.repo.OnboardingRepo
import com.ai.kiss.videomz.generator.view.ConfirmSheet

/**
 * Main host: floating bottom navigation + a fragment container. Each tab's fragment is added once
 * and then only hidden / shown, so switching tabs never recreates it or reloads its data.
 */
class HomeActivity : AdScreenActivity() {

    /** the main screen: not a counted open (it has the exit dialog) */
    override val interScreen = false

    private lateinit var binding: ActivityHomeBinding
    private var currentTab = TAB_HOME
    private var barsBottom = 0

    /** The system bar room goes under the banner while it shows (the banner is the last thing on screen), else under the bottom bar. */
    private fun syncBottomInset() {
        val adShown = binding.frBanner.visibility == android.view.View.VISIBLE
        // only Home keeps the banner under the bottom bar; the other tabs show it above the bar
        val adBelow = adShown && currentTab == TAB_HOME
        val navBottom = (if (adBelow) 0 else barsBottom) + (6 * resources.displayMetrics.density).toInt()
        if (binding.navBar.paddingBottom != navBottom) binding.navBar.updatePadding(bottom = navBottom)
        val adBottom = if (adBelow) barsBottom else 0
        if (binding.frBanner.paddingBottom != adBottom) binding.frBanner.updatePadding(bottom = adBottom)
    }

    /** Home: banner at the very bottom, bar above it. Other tabs: bar at the very bottom, banner above it. */
    private fun placeBanner() {
        val below = currentTab == TAB_HOME
        val set = androidx.constraintlayout.widget.ConstraintSet()
        set.clone(binding.hostRoot)
        val bottom = androidx.constraintlayout.widget.ConstraintSet.BOTTOM
        val top = androidx.constraintlayout.widget.ConstraintSet.TOP
        val parent = androidx.constraintlayout.widget.ConstraintSet.PARENT_ID
        set.clear(R.id.fr_banner, bottom)
        set.clear(R.id.navBar, bottom)
        if (below) {
            set.connect(R.id.fr_banner, bottom, parent, bottom)
            set.connect(R.id.navBar, bottom, R.id.fr_banner, top)
        } else {
            set.connect(R.id.navBar, bottom, parent, bottom)
            set.connect(R.id.fr_banner, bottom, R.id.navBar, top)
        }
        set.applyTo(binding.hostRoot)
        syncBottomInset()
        placeCollapsibleNative()
    }

    private var collLoaded = false
    private var collCfg: com.ai.kiss.videomz.generator.ads.AdUnitConfig? = null

    /** The bottom ad of the open tab (type / on-off from its own config key), null = none. */
    private fun tabAd() = bottomConfig(
        when (currentTab) {
            TAB_REELS -> "banner_reels"
            TAB_TOOLS -> "native_ai_tools"
            else -> "banner_home"
        }
    )

    /** "native_coll" tabs show the collapsible native (own frame, nothing when it cannot load); the other types use the banner frame. */
    private fun useCollapsible() = tabAd()?.type == "native_coll"

    private fun placeCollapsibleNative() {
        val coll = binding.frCollNative
        val ad = tabAd()?.takeIf { it.type == "native_coll" }
        if (ad == null) {
            collRefresh.stop()
            coll.visibility = android.view.View.GONE
            if (binding.frBanner.childCount > 0) binding.frBanner.visibility = android.view.View.VISIBLE
            return
        }
        binding.frBanner.visibility = android.view.View.GONE
        if (collLoaded && collCfg == ad) {
            coll.visibility = android.view.View.VISIBLE
            collRefresh.start(ad) { loadColl(ad) }
            return
        }
        coll.removeAllViews() // another tab's config: its ad goes, this one loads
        collLoaded = true
        collCfg = ad
        loadColl(ad)
        collRefresh.start(ad) { loadColl(ad) }
    }

    private val collRefresh by lazy { com.ai.kiss.videomz.generator.ads.NativeRefresher(this, binding.frCollNative) }
    private val nativeRefresh by lazy { com.ai.kiss.videomz.generator.ads.NativeRefresher(this, binding.frBanner) }

    private fun loadColl(ad: com.ai.kiss.videomz.generator.ads.AdUnitConfig) {
        val coll = binding.frCollNative
        AdsManager.loadNativeCollapsible(this, coll, ad) {
            // no ad now (e.g. no network): nothing shows, and the next visit of the tab asks again
            collLoaded = false
            coll.visibility = android.view.View.GONE
        }
    }

    /** The tab's list ends above whichever bottom ad shows. */
    private fun syncContainerMargin() {
        val ad = if (binding.frCollNative.visibility == android.view.View.VISIBLE) binding.frCollNative else binding.frBanner
        val want = if (ad.visibility == android.view.View.VISIBLE) ad.height else 0
        val lp = binding.fragmentContainer.layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams
        if (lp.bottomMargin != want) {
            lp.bottomMargin = want
            binding.fragmentContainer.layoutParams = lp
        }
    }

    // Back on another tab returns to Home; Back on Home leaves the app, with the "come back" notification
    private val backToHome = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (currentTab != TAB_HOME) {
                selectTab(TAB_HOME)
            } else if (runCatching { AdRemoteConfig.getInstance().exitDialogEnabled }.getOrDefault(true)) {
                showExitDialog()
            } else {
                leaveApp()
            }
        }

        fun leaveApp() {
            com.ai.kiss.videomz.generator.notify.ExitNotification.show(this@HomeActivity)
            isEnabled = false
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private var exitDialog: com.google.android.material.bottomsheet.BottomSheetDialog? = null
    private var exitAdFrame: android.widget.FrameLayout? = null

    /** Loads the big native ad of the exit sheet now (Exit_Dialog: Native), so it is ready when Back opens the sheet. */
    private fun preloadExitAd() {
        val cfg = runCatching { AdRemoteConfig.getInstance() }.getOrNull() ?: return
        val ad = cfg.exit_native
        exitAdFrame = null
        if (!cfg.exitDialogEnabled || !ad.isEnable || ad.id.isBlank()) return
        val frame = android.widget.FrameLayout(this)
        exitAdFrame = frame
        AdsManager.loadNativeBottom(this, frame, ad, "native_300")
    }

    /** "Exit app?" bottom sheet: Stay / Exit buttons on top, the big native ad (Exit_Dialog: isEnable / Native in the ad config) under them. */
    private fun showExitDialog() {
        if (exitDialog?.isShowing == true) return
        val view = layoutInflater.inflate(R.layout.dialog_exit, null)
        val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        dialog.setContentView(view)
        // the sheet container gets the pink rounded base (the default sheet background is replaced)
        dialog.findViewById<android.widget.FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
            ?.setBackgroundResource(R.drawable.bg_exit_pink_sheet)
        dialog.window?.setDimAmount(0.65f)
        dialog.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        view.findViewById<android.view.View>(R.id.btnExitStay).setOnClickListener { dialog.dismiss() }
        view.findViewById<android.view.View>(R.id.btnExitConfirm).setOnClickListener {
            dialog.dismiss()
            backToHome.leaveApp()
        }
        // the ad was loaded ahead (preloadExitAd): it only moves into the sheet; none ready = no ad
        val holder = view.findViewById<android.widget.FrameLayout>(R.id.frExitNative)
        exitAdFrame?.let { frame ->
            (frame.parent as? android.view.ViewGroup)?.removeView(frame)
            holder.addView(frame, android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
        dialog.setOnDismissListener {
            exitDialog = null
            holder.removeAllViews()
            if (!isFinishing) preloadExitAd() // the next time the sheet opens it has a fresh ad
        }
        exitDialog = dialog
        dialog.show()
    }

    override fun onDestroy() {
        exitDialog?.dismiss()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preloadExitAd()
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
        placeBanner() // restored tab may not be Home
        com.ai.kiss.videomz.generator.analytics.UserEvents.onMainScreen() // mainscreen_normal_user / mainscreen_paid_user (first time) or mainscreen_repeat_user
        binding.navHome.setOnClickListener { selectTab(TAB_HOME) }
        binding.navReels.setOnClickListener { selectTab(TAB_REELS) }
        binding.navTools.setOnClickListener { selectTab(TAB_TOOLS) }
        binding.navSettings.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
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
        // the list ends above the ad (and the bar) while a bottom ad shows
        binding.frBanner.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            // a banner reload may show the frame again while the collapsible native owns the place
            if (useCollapsible() && v.visibility == android.view.View.VISIBLE) v.visibility = android.view.View.GONE
            syncBottomInset()
            syncContainerMargin()
        }
        binding.frCollNative.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> syncContainerMargin() }
        // a frame that turns GONE is not laid out, so the listeners above miss it and the list kept the old
        // ad height as an empty gap: every layout pass checks again (no change = nothing done)
        binding.hostRoot.viewTreeObserver.addOnGlobalLayoutListener {
            syncBottomInset()
            syncContainerMargin()
        }
        applyBanner()
    }

    private var bannerCtl: BannerController? = null
    private var bannerCfg: com.ai.kiss.videomz.generator.ads.AdUnitConfig? = null

    /** The bottom ad of this tab in the banner frame (banner or a plain native by its "type"); swapped when the tab's config differs from the one showing. */
    private fun applyBanner() {
        if (useCollapsible()) { nativeRefresh.stop(); return }
        val config = tabAd()
        if (config == bannerCfg) {
            if (config?.type?.startsWith("native") == true) nativeRefresh.start(config) { AdsManager.loadNativeBottom(this, binding.frBanner, config, config.type) }
            return
        }
        nativeRefresh.stop()
        bannerCfg = config
        bannerCtl?.stop()
        bannerCtl = null
        binding.frBanner.removeAllViews()
        when {
            config == null -> binding.frBanner.visibility = android.view.View.GONE
            config.type.startsWith("native") -> {
                AdsManager.loadNativeBottom(this, binding.frBanner, config, config.type)
                nativeRefresh.start(config) { AdsManager.loadNativeBottom(this, binding.frBanner, config, config.type) }
            }
            else -> bannerCtl = BannerController.attach(this, config, R.id.fr_banner)
        }
    }

    /** Opened again with EXTRA_SHOW_HOME (e.g. "Create Now" on My Works): jump to the Home tab. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_SHOW_HOME, false)) selectTab(TAB_HOME)
        com.ai.kiss.videomz.generator.view.NotifReward.capture(this, intent)
    }

    override fun onResume() {
        super.onResume()
        if (OnboardingRepo.isAgeConfirmed(this)) com.ai.kiss.videomz.generator.view.NotifReward.showPending(this)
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
        applyBanner()
        placeBanner()
        updateNav()
    }

    private fun createFragment(tab: String): Fragment = when (tab) {
        TAB_REELS -> ReelsFragment()
        TAB_TOOLS -> AiToolsFragment()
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
