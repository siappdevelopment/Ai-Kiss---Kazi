package com.ai.kiss.videomz.generator.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/** Soft golden rays behind the reward coin. */
class SunburstView @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : View(c, a) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        val r = minOf(width, height) / 2f
        if (r <= 0f) return
        val cx = width / 2f
        val cy = height / 2f
        paint.shader = RadialGradient(cx, cy, r, intArrayOf(0x66FFD54A, 0x33FFD54A, 0x00FFD54A), floatArrayOf(0.25f, 0.6f, 1f), Shader.TileMode.CLAMP)
        val rays = 14
        val half = Math.PI / rays / 2.2
        for (i in 0 until rays) {
            val a = Math.PI * 2 * i / rays
            path.reset()
            path.moveTo(cx, cy)
            path.lineTo(cx + (r * Math.cos(a - half)).toFloat(), cy + (r * Math.sin(a - half)).toFloat())
            path.lineTo(cx + (r * Math.cos(a + half)).toFloat(), cy + (r * Math.sin(a + half)).toFloat())
            path.close()
            canvas.drawPath(path, paint)
        }
    }
}
