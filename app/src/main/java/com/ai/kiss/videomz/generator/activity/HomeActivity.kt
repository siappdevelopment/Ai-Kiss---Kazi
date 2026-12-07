package com.ai.kiss.videomz.generator.activity

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ActivityHomeBinding
import com.ai.kiss.videomz.generator.fragment.HomeFragment
import com.ai.kiss.videomz.generator.fragment.MyWorkFragment
import com.ai.kiss.videomz.generator.fragment.ReelsFragment
import com.ai.kiss.videomz.generator.fragment.SettingFragment

/**
 * Main host: floating bottom navigation + a fragment container. Each tab's fragment is added once
 * and then only hidden / shown, so switching tabs never recreates it or reloads its data.
 */
class HomeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHomeBinding
    private var currentTab = TAB_HOME

    private val backToHome = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = selectTab(TAB_HOME)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.hostRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // The full-width bar extends behind the system navigation bar; keep its items above it
            binding.navBar.updatePadding(bottom = bars.bottom + (6 * resources.displayMetrics.density).toInt())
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

        binding.navHome.setOnClickListener { selectTab(TAB_HOME) }
        binding.navReels.setOnClickListener { selectTab(TAB_REELS) }
        binding.navGallery.setOnClickListener { selectTab(TAB_GALLERY) }
        binding.navSettings.setOnClickListener { selectTab(TAB_SETTINGS) }
        onBackPressedDispatcher.addCallback(this, backToHome)
        updateNav()
    }

    /** Opened again with EXTRA_OPEN_WORKS (e.g. from the generation screens): jump to My Works. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_WORKS, false)) selectTab(TAB_GALLERY)
    }

    /** Lets a tab (e.g. the empty My Work screen's "Create Now") switch to Home. */
    fun showHomeTab() = selectTab(TAB_HOME)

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
        TAB_GALLERY -> MyWorkFragment()
        TAB_SETTINGS -> SettingFragment()
        else -> HomeFragment()
    }

    private fun updateNav() {
        // Design: selected tab = foreground color, icon scaled 1.12, label bold (700 vs 500)
        listOf(
            Triple(binding.navHome, binding.ivNavHome, binding.tvNavHome) to TAB_HOME,
            Triple(binding.navReels, binding.ivNavReels, binding.tvNavReels) to TAB_REELS,
            Triple(binding.navGallery, binding.ivNavGallery, binding.tvNavGallery) to TAB_GALLERY,
            Triple(binding.navSettings, binding.ivNavSettings, binding.tvNavSettings) to TAB_SETTINGS
        ).forEach { (views, tab) ->
            val selected = currentTab == tab
            views.first.isSelected = selected
            views.second.animate().scaleX(if (selected) 1.12f else 1f).scaleY(if (selected) 1.12f else 1f)
                .setDuration(200).start()
            views.third.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        }
        // Back returns to Home first; on Home it falls through to the normal back behaviour
        backToHome.isEnabled = currentTab != TAB_HOME
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_TAB, currentTab)
    }

    companion object {
        /** Start Home with this extra (plus FLAG_ACTIVITY_CLEAR_TOP) to land on the My Works tab. */
        const val EXTRA_OPEN_WORKS = "open_works"
        private const val KEY_TAB = "current_tab"
        private const val TAB_HOME = "home"
        private const val TAB_REELS = "reels"
        private const val TAB_GALLERY = "gallery"
        private const val TAB_SETTINGS = "settings"
    }
}
