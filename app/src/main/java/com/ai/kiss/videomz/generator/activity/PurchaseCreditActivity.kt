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
import com.ai.kiss.videomz.generator.repo.BillingRepo
import com.ai.kiss.videomz.generator.repo.CreditsRepo
import com.ai.kiss.videomz.generator.repo.PurchaseRepo
import com.ai.kiss.videomz.generator.viewmodel.PurchaseCreditViewModel

/**
 * Credits screen (design "Credits"): current balance, one-time credit packs and the Buy button.
 * Opened from the Premium screen and from "Not enough credits". Follows the app theme (light / dark).
 */
class PurchaseCreditActivity : AppCompatActivity(), BillingRepo.Listener {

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

        binding.tvBalance.text = CreditsRepo.balance.toString()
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
            item.tvPackPrice.text = packPrice(pack)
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
            R.string.credits_buy, getString(R.string.credits_pack_title, pack.credits), packPrice(pack)
        )
    }

    /** Real Play price when loaded, else the design's text. */
    private fun packPrice(pack: CreditPack) = BillingRepo.priceOfPack(pack.id) ?: pack.price

    override fun onStart() {
        super.onStart()
        BillingRepo.listener = this
        binding.tvBalance.text = CreditsRepo.balance.toString()
        BillingRepo.restore(silent = true)
    }

    override fun onStop() {
        if (BillingRepo.listener === this) BillingRepo.listener = null
        super.onStop()
    }

    override fun onPricesChanged() {
        PurchaseRepo.creditPacks.forEach { packViews[it.id]?.tvPackPrice?.text = packPrice(it) }
        selectedPack()?.let { selectPack(it) }
    }

    override fun onMessage(message: BillingRepo.Message) {
        binding.tvBalance.text = CreditsRepo.balance.toString()
        Toast.makeText(this, billingMessage(message), Toast.LENGTH_SHORT).show()
    }

    private fun startPurchase(pack: CreditPack) = BillingRepo.buyPack(this, pack.id)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        /** Optional: the user's current credit balance shown on the balance card (default 0). */
        const val EXTRA_CURRENT_CREDITS = "extra_current_credits"
    }
}
