package com.ai.kiss.videomz.generator.view

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Intent
import android.view.View
import com.ai.kiss.videomz.generator.activity.WatchEarnActivity

/**
 * The "[coin] 50 | Watch & Earn" chip of the screens (same as the Home toolbar): the balance stays live,
 * a tap opens the Watch & Earn screen, and the pill keeps a soft pulse while the chip is on screen.
 */
object EarnChip {
    fun bind(chip: View, balance: android.widget.TextView, pill: View) {
        CoinBadge.bind(balance)
        chip.setOnClickListener {
            EarnGuide.markUsed(chip.context)
            chip.context.startActivity(Intent(chip.context, WatchEarnActivity::class.java))
        }
        var pulser: ObjectAnimator? = null
        fun startPulse() {
            if (pulser?.isRunning == true) return
            pulser = ObjectAnimator.ofPropertyValuesHolder(
                pill,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.08f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.08f)
            ).apply { duration = 700; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE; this.start() }
        }
        fun stopPulse() { pulser?.cancel(); pulser = null; pill.scaleX = 1f; pill.scaleY = 1f }
        chip.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = startPulse()
            override fun onViewDetachedFromWindow(v: View) = stopPulse()
        })
        if (chip.isAttachedToWindow) startPulse()
    }
}
