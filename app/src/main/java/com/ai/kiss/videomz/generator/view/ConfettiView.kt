package com.ai.kiss.videomz.generator.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.random.Random

/** One-shot confetti burst (small coloured paper pieces) that shoots up from the top-centre and falls. Call [burst] once. */
class ConfettiView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private class P(val vx: Float, val vy: Float, val w: Float, val h: Float, val rot: Float, val spin: Float, val color: Int)

    private val colors = intArrayOf(
        0xFFFF4D6D.toInt(), 0xFFFFC107.toInt(), 0xFF4CAF50.toInt(), 0xFF29B6F6.toInt(),
        0xFFAB47BC.toInt(), 0xFFFF9800.toInt(), 0xFFEC407A.toInt(), 0xFF26C6DA.toInt()
    )
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var parts: List<P> = emptyList()
    private var t = 0f   // seconds
    private var ox = 0f
    private var oy = 0f

    fun burst() {
        if (width == 0) { post { burst() }; return }
        val d = resources.displayMetrics.density
        ox = width / 2f; oy = height * 0.2f
        parts = List(80) {
            val ang = Math.toRadians(Random.nextDouble(-160.0, -20.0))   // upwards fan
            val sp = Random.nextFloat() * 420f * d + 160f * d
            P((Math.cos(ang) * sp).toFloat(), (Math.sin(ang) * sp).toFloat(),
                (4 + Random.nextFloat() * 5) * d, (6 + Random.nextFloat() * 7) * d,
                Random.nextFloat() * 360f, (Random.nextFloat() - 0.5f) * 720f, colors.random())
        }
        ValueAnimator.ofFloat(0f, 2.6f).apply {
            duration = 2600; interpolator = LinearInterpolator()
            addUpdateListener { t = it.animatedValue as Float; invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) { parts = emptyList(); invalidate() }
            })
            start()
        }
    }

    override fun onDraw(c: Canvas) {
        if (parts.isEmpty()) return
        val g = 900f * resources.displayMetrics.density
        val fade = if (t > 2f) 1f - (t - 2f) / 0.6f else 1f
        for (p in parts) {
            val x = ox + p.vx * t
            val y = oy + p.vy * t + 0.5f * g * t * t
            if (y > height) continue
            paint.color = p.color
            paint.alpha = (255 * fade.coerceIn(0f, 1f)).toInt()
            c.save(); c.translate(x, y); c.rotate(p.rot + p.spin * t)
            c.drawRect(-p.w / 2, -p.h / 2, p.w / 2, p.h / 2, paint)
            c.restore()
        }
    }
}
