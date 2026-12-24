package com.ai.kiss.videomz.generator.activity

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import com.ai.kiss.videomz.generator.ads.AdScreenActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ActivityWatchEarnBinding
import com.ai.kiss.videomz.generator.view.EarnAdsList
import com.ai.kiss.videomz.generator.repo.RewardRepo
import com.ai.kiss.videomz.generator.view.CoinBadge
import com.ai.kiss.videomz.generator.view.NoCoinsSheet

/** Watch & Earn screen (opened from the Home toolbar): today's progress from the server and the "Watch ad" button. */
class WatchEarnActivity : AdScreenActivity() {
    /** Bottom ad: the "Watch_Earn_Screen" object of ad_config.json / Remote Config. */
    override val adKey = "Watch_Earn_Screen"
    override val interScreen = false


    private lateinit var binding: ActivityWatchEarnBinding
    private var loading = false

    private val tick = object : Runnable {
        override fun run() {
            render(RewardRepo.state.value)
            binding.root.postDelayed(this, 30_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityWatchEarnBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.earnRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, top = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars()).top, right = bars.right)
            // without a bottom ad the base class leaves the navigation bar room to us
            if (findViewById<android.view.View>(R.id.fr_banner) == null) v.updatePadding(bottom = bars.bottom)
            insets
        }

        CoinBadge.bind(binding.tvBalance)
        CoinBadge.bind(binding.tvBigBalance)
        binding.btnBack.setOnClickListener { finish() }
        RewardRepo.state.observe(this) { render(it) }
    }

    override fun onResume() {
        super.onResume()
        RewardRepo.refresh() // the server knows the day and the count
        binding.root.removeCallbacks(tick)
        binding.root.post(tick)
    }

    override fun onPause() {
        super.onPause()
        binding.root.removeCallbacks(tick)
    }

    private fun render(s: RewardRepo.State?) {
        s ?: return
        EarnAdsList.renderSummary(binding.root, s)
        EarnAdsList.renderRows(binding.listAds, s, loading) { watch() }
    }

    private fun watch() {
        if (loading) return
        loading = true
        render(RewardRepo.state.value)
        NoCoinsSheet.watchForCoins(this) {
            loading = false
            if (!isDestroyed) render(RewardRepo.state.value)
        }
    }
}
