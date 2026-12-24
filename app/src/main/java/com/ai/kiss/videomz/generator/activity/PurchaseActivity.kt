package com.ai.kiss.videomz.generator.activity

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.ads.RemoteConfigUtils
import com.ai.kiss.videomz.generator.databinding.ActivityPurchaseBinding
import com.ai.kiss.videomz.generator.databinding.ItemBenefitBinding
import com.ai.kiss.videomz.generator.databinding.ItemPurchasePlanBinding
import com.ai.kiss.videomz.generator.model.PurchasePlan
import com.ai.kiss.videomz.generator.repo.BillingRepo
import com.ai.kiss.videomz.generator.repo.PurchaseRepo
import com.ai.kiss.videomz.generator.viewmodel.PurchaseViewModel

/**
 * Premium screen (design "Premium"): photo header, benefits, the three plans and Continue.
 * Shown once after the intro screens, and from Home / Settings / "Not enough credits".
 * Close / Back returns to where the user came from. The design keeps this screen dark in both themes.
 */
class PurchaseActivity : AppCompatActivity(), BillingRepo.Listener {

    private lateinit var binding: ActivityPurchaseBinding
    private val viewModel: PurchaseViewModel by viewModels()
    private val planViews = mutableMapOf<String, ItemPurchasePlanBinding>()
    private var pulseAnimator: ObjectAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        // The Premium design is always dark (its own dark palette), whatever the app theme is
        delegate.localNightMode = AppCompatDelegate.MODE_NIGHT_YES
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) window.decorView.post { com.ai.kiss.videomz.generator.ads.AdsManager.onScreenOpened(this) }
        enableEdgeToEdge()
        binding = ActivityPurchaseBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val density = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.purchaseRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // Design: content starts 150dp from the top, 24dp at the bottom
            binding.content.updatePadding(
                top = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars()).top + (150 * density).toInt(),
                bottom = bars.bottom + (24 * density).toInt()
            )
            binding.btnClose.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars()).top + (8 * density).toInt()
                marginStart = bars.left + (12 * density).toInt()
            }
            binding.btnRestore.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                marginEnd = bars.right + (12 * density).toInt()
            }
            insets
        }

        buildBenefits()
        buildPlans()
        showCreditsBannerIfNeeded()
        setupClicks()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = openMain()
        })

        if (savedInstanceState == null) playEntrance()
        startContinuePulse()
    }

    private fun buildBenefits() {
        val inflater = LayoutInflater.from(this)
        PurchaseRepo.benefits.forEachIndexed { index, textRes ->
            val row = ItemBenefitBinding.inflate(inflater, binding.featuresContainer, false)
            row.tvBenefit.setText(textRes)
            // 7dp between the lines
            (row.root.layoutParams as ViewGroup.MarginLayoutParams).topMargin = if (index == 0) 0 else dp(7)
            binding.featuresContainer.addView(row.root)
        }
    }

    private fun buildPlans() {
        val inflater = LayoutInflater.from(this)
        PurchaseRepo.plans.forEachIndexed { index, plan ->
            val item = ItemPurchasePlanBinding.inflate(inflater, binding.plansContainer, false)
            item.tvPlanName.setText(plan.nameRes)
            item.tvPlanSub.text = getString(R.string.purchase_credits_included, plan.credits)
            item.tvPrice.text = BillingRepo.priceOfPlan(plan.id) ?: plan.price
            item.tvPer.setText(plan.perRes)
            if (plan.discount != null) {
                item.tvDiscount.text = plan.discount
                item.tvDiscount.visibility = View.VISIBLE
            }
            item.tvBestValue.visibility = if (plan.bestValue) View.VISIBLE else View.GONE
            item.root.setOnClickListener { selectPlan(plan) }
            // 8dp between the rows
            (item.root.layoutParams as ViewGroup.MarginLayoutParams).topMargin = if (index == 0) 0 else dp(8)
            binding.plansContainer.addView(item.root)
            planViews[plan.id] = item
        }
        PurchaseRepo.plans.firstOrNull { it.id == viewModel.selectedPlanId }?.let { selectPlan(it) }
    }

    private fun selectPlan(plan: PurchasePlan) {
        viewModel.selectedPlanId = plan.id
        planViews.forEach { (id, item) ->
            val selected = id == plan.id
            item.root.isSelected = selected
            item.ivRadio.isSelected = selected
        }
    }

    /** "You need N credits ..." notice, only when the screen was opened because of missing credits. */
    private fun showCreditsBannerIfNeeded() {
        val needed = intent.getIntExtra(EXTRA_NEEDED_CREDITS, -1)
        if (needed < 0) return
        val current = intent.getIntExtra(EXTRA_CURRENT_CREDITS, 0)
        binding.tvBanner.text = getString(R.string.purchase_banner_credits, needed, current)
        binding.bannerCredits.visibility = View.VISIBLE
    }

    private fun setupClicks() {
        binding.btnClose.setOnClickListener { openMain() }
        val restore = View.OnClickListener { BillingRepo.restore() }
        binding.btnRestore.setOnClickListener(restore)
        binding.tvRestorePurchases.setOnClickListener(restore)
        binding.btnContinue.setOnClickListener {
            BillingRepo.buyPlan(this, viewModel.selectedPlanId)
        }
        // Terms of Use and Privacy Policy links come from Firebase Remote Config
        binding.tvUserAgreement.setOnClickListener { openLink(RemoteConfigUtils.getTermsOfUseUrl()) }
        binding.tvPrivacy.setOnClickListener { openLink(RemoteConfigUtils.getPrivacyPolicyUrl()) }
    }

    /** Opens [url] in the browser; a blank Remote Config value shows "Link not available yet". */
    private fun openLink(url: String) {
        if (url.isBlank()) {
            Toast.makeText(this, R.string.purchase_link_unavailable, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.purchase_link_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onStart() {
        super.onStart()
        BillingRepo.listener = this
    }

    override fun onStop() {
        if (BillingRepo.listener === this) BillingRepo.listener = null
        super.onStop()
    }

    override fun onPricesChanged() {
        PurchaseRepo.plans.forEach { planViews[it.id]?.tvPrice?.text = BillingRepo.priceOfPlan(it.id) ?: it.price }
    }

    override fun onMessage(message: BillingRepo.Message) {
        com.ai.kiss.videomz.generator.analytics.Track.purchaseResult(message.name)
        Toast.makeText(this, billingMessage(message), Toast.LENGTH_SHORT).show()
        if (message == BillingRepo.Message.SUCCESS) openMain()
    }

    private fun openMain() {
        if (intent.getBooleanExtra(EXTRA_FROM_HOME, false)) {
            // Opened from another screen: go back to it as it was (no recreation, scroll position kept)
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
            binding.tvAutoRenew, binding.btnContinue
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
            // Only the height breathes: growing the width pushed the pill past its parent and clipped the sides
            PropertyValuesHolder.ofFloat("scaleY", 1f, 1.05f)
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
        /** Set when another screen opened this one: closing then just returns to it. */
        const val EXTRA_FROM_HOME = "extra_from_home"

        /** Optional: show the "You need N credits" notice (credits needed / credits the user has). */
        const val EXTRA_NEEDED_CREDITS = "extra_needed_credits"
        const val EXTRA_CURRENT_CREDITS = "extra_current_credits"
    }

    // counted like the AdScreenActivity screens: "interads" "open" = an ad when this screen opens, "back" = an ad when it is left
    private var leaveCounted = false

    override fun finish() {
        if (!leaveCounted && !isFinishing) {
            leaveCounted = true
            if (com.ai.kiss.videomz.generator.ads.AdsManager.onScreenBack(this) { super.finish() }) return
        }
        super.finish()
    }
}
