package com.ai.kiss.videomz.generator.activity

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ActivityPurchaseCreditBinding
import com.ai.kiss.videomz.generator.databinding.ItemCreditPackBinding
import com.ai.kiss.videomz.generator.model.CreditPack
import com.ai.kiss.videomz.generator.repo.PurchaseRepo
import com.ai.kiss.videomz.generator.viewmodel.PurchaseCreditViewModel

/**
 * Credits screen (design "Credits"): current balance, one-time credit packs and the Buy button.
 * Opened from the Premium screen and from "Not enough credits". Follows the app theme (light / dark).
 */
class PurchaseCreditActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPurchaseCreditBinding
    private val viewModel: PurchaseCreditViewModel by viewModels()
    private val packViews = mutableMapOf<String, ItemCreditPackBinding>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityPurchaseCreditBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val density = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.creditRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, right = bars.right)
            binding.btnBack.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = bars.top + (8 * density).toInt()
            }
            binding.ctaBar.updatePadding(bottom = bars.bottom + (16 * density).toInt())
            insets
        }

        binding.tvBalance.text = intent.getIntExtra(EXTRA_CURRENT_CREDITS, 0).toString()
        binding.btnBack.setOnClickListener { finish() }
        binding.btnBuy.setOnClickListener { selectedPack()?.let { startPurchase(it) } }

        buildPacks()
    }

    private fun buildPacks() {
        val inflater = LayoutInflater.from(this)
        PurchaseRepo.creditPacks.forEachIndexed { index, pack ->
            val item = ItemCreditPackBinding.inflate(inflater, binding.packsContainer, false)
            item.tvCredits.text = getString(R.string.credits_pack_title, pack.credits)
            item.tvVideos.text = getString(R.string.credits_pack_videos, pack.videos)
            item.tvPackPrice.text = pack.price
            item.root.setOnClickListener { selectPack(pack) }
            // 12dp between the rows
            (item.root.layoutParams as ViewGroup.MarginLayoutParams).topMargin = if (index == 0) 0 else dp(12)
            binding.packsContainer.addView(item.root)
            packViews[pack.id] = item
        }
        (selectedPack() ?: PurchaseRepo.creditPacks.firstOrNull())?.let { selectPack(it) }
    }

    private fun selectedPack(): CreditPack? =
        PurchaseRepo.creditPacks.firstOrNull { it.id == viewModel.selectedPackId }

    private fun selectPack(pack: CreditPack) {
        viewModel.selectedPackId = pack.id
        packViews.forEach { (id, item) -> item.root.isSelected = id == pack.id }
        binding.btnBuy.text = getString(
            R.string.credits_buy, getString(R.string.credits_pack_title, pack.credits), pack.price
        )
    }

    /** Hook for Google Play Billing. Until it is connected this only informs the user. */
    private fun startPurchase(pack: CreditPack) {
        val name = getString(R.string.credits_pack_title, pack.credits)
        Toast.makeText(this, getString(R.string.purchase_billing_soon, name), Toast.LENGTH_SHORT).show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        /** Optional: the user's current credit balance shown on the balance card (default 0). */
        const val EXTRA_CURRENT_CREDITS = "extra_current_credits"
    }
}
