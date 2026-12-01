package com.ai.kiss.videomz.generator.activity

import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ActivityIntroBinding
import com.ai.kiss.videomz.generator.repo.OnboardingRepo

/**
 * Shared UI + behaviour for the three onboarding screens. Each screen only supplies its own
 * image, texts, position and what happens on Next (see IntroOne/Two/ThreeActivity).
 */
abstract class BaseIntroActivity : AppCompatActivity() {

    /** Zero-based position of this page, used by the indicators. */
    protected abstract val pageIndex: Int
    @get:DrawableRes protected abstract val imageRes: Int
    @get:StringRes protected abstract val titleRes: Int
    @get:StringRes protected abstract val descriptionRes: Int
    @get:StringRes protected abstract val buttonTextRes: Int

    protected abstract fun onNextClicked()

    private lateinit var binding: ActivityIntroBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityIntroBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.introRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        binding.ivIntro.setImageResource(imageRes)
        binding.tvTitle.setText(titleRes)
        binding.tvDescription.setText(descriptionRes)
        binding.btnNext.setText(buttonTextRes)
        binding.btnNext.setOnClickListener { onNextClicked() }

        setupIndicators()
        if (savedInstanceState == null) playEntrance()
    }

    /**
     * Goes to the next onboarding page. The slide animation (forward AND back) comes from the
     * activity theme's windowAnimationStyle, so no per-call transition options are needed.
     * This page stays in the back stack, so Back returns to it without re-creating anything.
     */
    protected fun openNext(target: Class<out AppCompatActivity>) {
        startActivity(Intent(this, target))
    }

    /**
     * Marks onboarding as done and opens the purchase screen. No CLEAR_TASK here: that flag turns
     * the change into a task-level transition (black gap). The intro pages are cleared when the
     * purchase screen opens Main with CLEAR_TASK.
     */
    protected fun finishOnboarding() {
        OnboardingRepo.markDone(this)
        startActivity(Intent(this, PurchaseActivity::class.java))
    }

    private fun setupIndicators() {
        val dot = dp(10)
        val activeWidth = dp(28)
        binding.indicatorContainer.removeAllViews()
        for (i in 0 until PAGE_COUNT) {
            val active = i == pageIndex
            val view = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(if (active) dot else dot, dot).apply {
                    marginEnd = dp(8)
                }
                setBackgroundResource(
                    if (active) R.drawable.bg_indicator_active else R.drawable.bg_indicator_inactive
                )
            }
            binding.indicatorContainer.addView(view)
            if (active) {
                // The active dot stretches into a pill
                ValueAnimator.ofInt(dot, activeWidth).apply {
                    duration = 350
                    startDelay = 250
                    addUpdateListener {
                        view.layoutParams = (view.layoutParams as LinearLayout.LayoutParams).also { lp ->
                            lp.width = it.animatedValue as Int
                        }
                    }
                    start()
                }
            }
        }
    }

    private fun playEntrance() {
        // Content stays visible while the screen slides in (no alpha 0 / start delay), otherwise the
        // page looks blank during the transition. Only scale / small shifts are animated.
        binding.ivIntro.apply {
            scaleX = 0.94f
            scaleY = 0.94f
            animate().scaleX(1f).scaleY(1f).setDuration(450).start()
        }
        listOf(binding.tvTitle, binding.tvDescription, binding.bottomRow).forEachIndexed { i, v ->
            v.alpha = 0.4f
            v.translationY = dp(16).toFloat()
            v.animate().alpha(1f).translationY(0f)
                .setStartDelay(i * 60L).setDuration(380).start()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val PAGE_COUNT = 3
    }
}
