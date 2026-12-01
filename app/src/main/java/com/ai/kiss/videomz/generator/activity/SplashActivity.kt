package com.ai.kiss.videomz.generator.activity

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.ai.kiss.videomz.generator.databinding.ActivitySplashBinding
import com.ai.kiss.videomz.generator.repo.LanguageRepo
import com.ai.kiss.videomz.generator.repo.OnboardingRepo

/**
 * Splash following the design: a rounded logo tile scales/fades in, then the title and the tagline
 * fade in one after the other, while a thin progress line fills; then the app moves on.
 * All colors come from the splash_* resources, which switch between the light and dark theme.
 */
class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private var progressAnimator: ValueAnimator? = null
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
        // Logo tile: scale 0.8 -> 1 and fade in over 0.9s with an ease-out curve
        binding.ivLogo.apply {
            alpha = 0f
            scaleX = 0.8f
            scaleY = 0.8f
            animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setStartDelay(START_DELAY_MS).setDuration(900)
                .setInterpolator(PathInterpolator(0.2f, 0.8f, 0.2f, 1f)).start()
        }
        // Title and tagline fade in after the logo, one after the other
        fadeIn(binding.tvTitle, START_DELAY_MS + 200)
        fadeIn(binding.tvTagline, START_DELAY_MS + 400)

        // Progress line fills linearly over 2s of the 2.3s splash, then navigate
        progressAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SPLASH_DURATION_MS
            interpolator = LinearInterpolator()
            addUpdateListener {
                val fill = minOf(1f, (it.animatedValue as Float) * SPLASH_DURATION_MS / PROGRESS_DURATION_MS)
                binding.progressBar.setProgressCompat((fill * 100).toInt(), false)
            }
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

    private fun fadeIn(view: View, delay: Long) {
        view.alpha = 0f
        view.animate().alpha(1f).setStartDelay(delay).setDuration(1000).start()
    }

    private fun openNextScreen() {
        if (navigated || isFinishing || isDestroyed) return
        navigated = true
        // First launch: language -> intro screens; afterwards straight to the app.
        val next = when {
            !LanguageRepo.isLanguageChosen(this) -> LanguageActivity::class.java
            !OnboardingRepo.isDone(this) -> IntroOneActivity::class.java
            else -> HomeActivity::class.java
        }
        startActivity(Intent(this, next))
        finish()
    }

    override fun onDestroy() {
        progressAnimator?.cancel()
        super.onDestroy()
    }

    companion object {
        private const val START_DELAY_MS = 60L
        private const val SPLASH_DURATION_MS = 2300L
        private const val PROGRESS_DURATION_MS = 2000f
    }
}
