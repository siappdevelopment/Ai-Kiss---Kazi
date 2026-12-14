package com.ai.kiss.videomz.generator.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.ai.kiss.videomz.generator.R

/** A row of [total] dots, the first [done] of them filled (today's rewarded ads). */
class DotProgressView @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : View(c, a) {
    private val on = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(c, R.color.app_fg) }
    private val off = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(c, R.color.app_border) }
    private var done = 0
    private var total = 25

    fun set(done: Int, total: Int) {
        this.done = done.coerceAtLeast(0)
        this.total = total.coerceAtLeast(1)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val gap = 3f * resources.displayMetrics.density
        val d = ((width - gap * (total - 1)) / total).coerceAtMost(height.toFloat())
        if (d <= 0f) return
        val cy = height / 2f
        for (i in 0 until total) {
            val cx = i * (d + gap) + d / 2f
            canvas.drawCircle(cx, cy, d / 2f, if (i < done) on else off)
        }
    }
}
