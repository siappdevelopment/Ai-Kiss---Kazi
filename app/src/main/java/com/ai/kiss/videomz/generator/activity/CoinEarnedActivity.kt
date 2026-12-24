package com.ai.kiss.videomz.generator.activity

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.ads.AdScreenActivity
import com.ai.kiss.videomz.generator.databinding.ActivityCoinEarnedBinding
import com.ai.kiss.videomz.generator.repo.CreditsRepo
import com.ai.kiss.videomz.generator.repo.RewardRepo
import com.ai.kiss.videomz.generator.view.CoinEarnedDialog

/** Opens after a rewarded ad was claimed: says how many coins came in, the new balance and the ads left today; native ad at the bottom. */
class CoinEarnedActivity : AdScreenActivity() {
    /** Bottom ad: the "Coin_Earned_Screen" object of ad_config.json / Remote Config. */
    override val adKey = "Coin_Earned_Screen"
    override val interScreen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val b = ActivityCoinEarnedBinding.inflate(layoutInflater)
        setContentView(b.root)
        ViewCompat.setOnApplyWindowInsetsListener(b.coinRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, top = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars()).top, right = bars.right)
            // without a bottom ad the base class leaves the navigation bar room to us
            if (findViewById<View>(R.id.fr_banner) == null) v.updatePadding(bottom = bars.bottom)
            insets
        }

        val coins = intent.getIntExtra(EXTRA_COINS, RewardRepo.coins)
        b.tvAmount.text = getString(R.string.coin_earned_amount, coins)
        b.tvBalance.text = getString(R.string.coin_earned_balance, CreditsRepo.balance)
        val left = RewardRepo.state.value?.remaining ?: 0
        b.tvDesc.text = if (left > 0) getString(R.string.coin_earned_desc_more, coins, left)
        else getString(R.string.coin_earned_desc_done, coins)
        val st = RewardRepo.state.value
        b.dots.set(st?.watched ?: 0, st?.limit ?: 25)
        b.tvDots.text = getString(R.string.coin_earned_progress, st?.watched ?: 0, st?.limit ?: 25)
        b.btnMore.text = getString(R.string.coin_earned_more)
        b.btnMore.visibility = if (left > 0) View.VISIBLE else View.GONE

        b.btnClose.setOnClickListener { finish() }
        b.btnContinue.setOnClickListener { finish() }
        b.btnMore.setOnClickListener {
            startActivity(Intent(this, WatchEarnActivity::class.java))
            finish()
        }

        // "SPONSORED" + divider only while the bottom ad is really on screen
        findViewById<android.view.ViewGroup>(R.id.fr_banner)?.let { fr ->
            fr.viewTreeObserver.addOnGlobalLayoutListener {
                val v = if (fr.visibility == View.VISIBLE && fr.childCount > 0) View.VISIBLE else View.GONE
                b.adDivider.visibility = v
                b.tvSponsored.visibility = v
            }
        }

        // small pop-in + the old ka-ching feedback
        b.ivCoin.scaleX = 0f; b.ivCoin.scaleY = 0f
        b.ivCoin.animate().scaleX(1f).scaleY(1f).setDuration(450)
            .setInterpolator(android.view.animation.OvershootInterpolator(2f)).start()
        CoinEarnedDialog.feedback(this)
    }

    companion object {
        private const val EXTRA_COINS = "coins"
        fun newIntent(context: Context, coins: Int) =
            Intent(context, CoinEarnedActivity::class.java).putExtra(EXTRA_COINS, coins)
    }
}
