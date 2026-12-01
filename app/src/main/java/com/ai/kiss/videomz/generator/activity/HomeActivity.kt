package com.ai.kiss.videomz.generator.activity

import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ActivityHomeBinding
import com.ai.kiss.videomz.generator.fragment.ComingSoonFragment
import com.ai.kiss.videomz.generator.fragment.HomeFragment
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

        val navMargin = (12 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(binding.hostRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.navBar.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = bars.bottom + navMargin
            }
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
        binding.navGallery.setOnClickListener { selectTab(TAB_GALLERY) }
        binding.navSettings.setOnClickListener { selectTab(TAB_SETTINGS) }
        onBackPressedDispatcher.addCallback(this, backToHome)
        updateNav()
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
        TAB_GALLERY -> ComingSoonFragment.newInstance(R.string.home_nav_gallery)
        TAB_SETTINGS -> SettingFragment()
        else -> HomeFragment()
    }

    private fun updateNav() {
        binding.navHome.isSelected = currentTab == TAB_HOME
        binding.navGallery.isSelected = currentTab == TAB_GALLERY
        binding.navSettings.isSelected = currentTab == TAB_SETTINGS
        // Back returns to Home first; on Home it falls through to the normal back behaviour
        backToHome.isEnabled = currentTab != TAB_HOME
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_TAB, currentTab)
    }

    private companion object {
        const val KEY_TAB = "current_tab"
        const val TAB_HOME = "home"
        const val TAB_GALLERY = "gallery"
        const val TAB_SETTINGS = "settings"
    }
}
