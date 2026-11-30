package com.ai.kiss.videomz.generator.activity

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.ai.kiss.videomz.generator.databinding.ActivitySplashBinding
import com.ai.kiss.videomz.generator.repo.LanguageRepo
import com.ai.kiss.videomz.generator.repo.OnboardingRepo

class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private var progressAnimator: ValueAnimator? = null
    private var pulseAnimator: ObjectAnimator? = null
    private var navigated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.splashRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        startAnimations()
    }

    private fun startAnimations() {
        // Logo + title: gentle fade / scale in
        binding.ivLogo.apply {
            alpha = 0f
            scaleX = 0.9f
            scaleY = 0.9f
            animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(600).setInterpolator(AccelerateDecelerateInterpolator()).start()
        }
        binding.tvTitle.apply {
            alpha = 0f
            animate().alpha(1f).setStartDelay(250).setDuration(500).start()
        }

        // "Loading" text pulse
        pulseAnimator = ObjectAnimator.ofFloat(binding.tvLoading, "alpha", 1f, 0.4f).apply {
            duration = 700
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }

        // Progress bar fills smoothly, then move to next screen
        progressAnimator = ValueAnimator.ofInt(0, 100).apply {
            duration = SPLASH_DURATION_MS
            interpolator = LinearInterpolator()
            addUpdateListener { binding.progressBar.setProgressCompat(it.animatedValue as Int, false) }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (!cancelled) openNextScreen()
                }
            })
            start()
        }
    }

    private fun openNextScreen() {
        if (navigated || isFinishing || isDestroyed) return
        navigated = true
        // First launch: language -> intro screens; afterwards straight to the app.
        val next = when {
            !LanguageRepo.isLanguageChosen(this) -> LanguageActivity::class.java
            !OnboardingRepo.isDone(this) -> IntroOneActivity::class.java
            else -> MainActivity::class.java
        }
        startActivity(Intent(this, next))
        finish()
    }

    override fun onDestroy() {
        progressAnimator?.cancel()
        pulseAnimator?.cancel()
        super.onDestroy()
    }

    companion object {
        private const val SPLASH_DURATION_MS = 2500L
    }
}
