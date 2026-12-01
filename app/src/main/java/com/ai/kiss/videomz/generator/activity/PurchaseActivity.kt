package com.ai.kiss.videomz.generator.activity

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ActivityPurchaseBinding
import com.ai.kiss.videomz.generator.databinding.ItemCreditPackBinding
import com.ai.kiss.videomz.generator.databinding.ItemPurchasePlanBinding
import com.ai.kiss.videomz.generator.model.PurchasePlan
import com.ai.kiss.videomz.generator.repo.PurchaseRepo
import com.ai.kiss.videomz.generator.viewmodel.PurchaseViewModel

/** Shown once after the intro screens. Close / Back continues to the main screen. */
class PurchaseActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPurchaseBinding
    private val viewModel: PurchaseViewModel by viewModels()
    private val planViews = mutableMapOf<String, ItemPurchasePlanBinding>()
    private var pulseAnimator: ObjectAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityPurchaseBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val extraBottom = (24 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.topBar.updatePadding(top = bars.top + dp(8), left = bars.left + dp(16), right = bars.right + dp(16))
            binding.content.updatePadding(bottom = bars.bottom + extraBottom)
            insets
        }

        // Title starts about 27% down the screen, like the reference
        binding.topSpacer.layoutParams = binding.topSpacer.layoutParams.apply {
            height = (resources.displayMetrics.heightPixels * 0.27f).toInt()
        }

        buildPlans()
        buildCreditPacks()
        setupClicks()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = openMain()
        })

        if (savedInstanceState == null) playEntrance()
        startContinuePulse()
    }

    private fun buildPlans() {
        val inflater = LayoutInflater.from(this)
        PurchaseRepo.plans.forEach { plan ->
            val item = ItemPurchasePlanBinding.inflate(inflater, binding.plansContainer, false)
            item.tvPlanName.setText(plan.nameRes)
            item.tvPlanPrice.text = plan.price
            if (plan.discount != null) {
                item.tvBadge.text = plan.discount
                item.tvBadge.visibility = android.view.View.VISIBLE
            }
            item.root.setOnClickListener { selectPlan(plan, animate = true) }
            binding.plansContainer.addView(item.root)
            planViews[plan.id] = item
        }
        PurchaseRepo.plans.firstOrNull { it.id == viewModel.selectedPlanId }
            ?.let { selectPlan(it, animate = false) }
    }

    private fun selectPlan(plan: PurchasePlan, animate: Boolean) {
        viewModel.selectedPlanId = plan.id
        // Credits line updates together with the selection (also covers the default plan on start)
        binding.tvFeatureCredits.text = getString(R.string.purchase_feature_3, plan.credits)
        planViews.forEach { (id, item) ->
            val selected = id == plan.id
            if (animate && selected && !item.root.isSelected) {
                item.root.animate().scaleX(1.02f).scaleY(1.02f).setDuration(110).withEndAction {
                    item.root.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
                }.start()
            }
            item.root.isSelected = selected
            item.ivRadio.isSelected = selected
        }
    }

    private fun buildCreditPacks() {
        val inflater = LayoutInflater.from(this)
        PurchaseRepo.creditPacks.forEach { pack ->
            val item = ItemCreditPackBinding.inflate(inflater, binding.packsContainer, false)
            item.tvCredits.text = getString(R.string.purchase_credits_format, pack.credits)
            item.tvPackPrice.text = pack.price
            item.btnBuy.setOnClickListener { startPurchase(item.tvCredits.text.toString()) }
            binding.packsContainer.addView(item.root)
        }
    }

    private fun setupClicks() {
        binding.btnClose.setOnClickListener { openMain() }
        binding.btnRestore.setOnClickListener {
            Toast.makeText(this, R.string.purchase_nothing_to_restore, Toast.LENGTH_SHORT).show()
        }
        binding.btnContinue.setOnClickListener {
            val plan = PurchaseRepo.plans.first { it.id == viewModel.selectedPlanId }
            startPurchase(getString(plan.nameRes))
        }
        val linkClick = android.view.View.OnClickListener {
            Toast.makeText(this, R.string.purchase_link_unavailable, Toast.LENGTH_SHORT).show()
        }
        binding.tvUserAgreement.setOnClickListener(linkClick)
        binding.tvPrivacy.setOnClickListener(linkClick)
    }

    /** Hook for Google Play Billing. Until it is connected this only informs the user. */
    private fun startPurchase(productName: String) {
        Toast.makeText(this, getString(R.string.purchase_billing_soon, productName), Toast.LENGTH_SHORT).show()
    }

    private fun openMain() {
        if (intent.getBooleanExtra(EXTRA_FROM_HOME, false)) {
            // Opened from Home: go back to it as it was (no recreation, scroll position kept)
            finish()
            return
        }
        startActivity(
            Intent(this, HomeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        finish()
    }

    private fun playEntrance() {
        // Content stays visible while the screen slides in (no alpha 0 / long delays) so the
        // page never looks blank during the transition.
        val parts = listOf(
            binding.tvTitle, binding.featuresContainer, binding.plansContainer,
            binding.tvAutoRenew, binding.btnContinue, binding.moreGroup
        )
        parts.forEachIndexed { i, v ->
            v.alpha = 0.4f
            v.translationY = dp(20).toFloat()
            v.animate().alpha(1f).translationY(0f)
                .setStartDelay(i * 50L).setDuration(400).start()
        }
    }

    /** Gentle breathing effect on the main Continue button. */
    private fun startContinuePulse() {
        pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
            binding.btnContinue,
            PropertyValuesHolder.ofFloat("scaleX", 1f, 1.03f),
            PropertyValuesHolder.ofFloat("scaleY", 1f, 1.03f)
        ).apply {
            duration = 900
            startDelay = 1200
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    override fun onDestroy() {
        pulseAnimator?.cancel()
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        /** Set when Home opened this screen: closing then just returns to the existing Home. */
        const val EXTRA_FROM_HOME = "extra_from_home"
    }
}
