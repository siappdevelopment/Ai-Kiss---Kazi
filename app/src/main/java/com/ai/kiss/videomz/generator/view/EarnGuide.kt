package com.ai.kiss.videomz.generator.view

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.ai.kiss.videomz.generator.R

/**
 * First-launch guide on Home: a bubble under the "coins | Watch Ads" chip saying "tap here, watch ads, get coins",
 * and the Watch Ads pill pulses while it is showing. Shown on every app launch until the user has tapped the chip or watched an ad.
 */
class EarnGuide(private val anchor: View, private val pulse: View) {
    private var popup: PopupWindow? = null

    val isShowing: Boolean get() = popup?.isShowing == true

    fun showIfNeeded() {
        val ctx = anchor.context
        if (isShowing || used(ctx) || shownThisLaunch || EarnSheet.isShowing) return
        if (!anchor.isAttachedToWindow || anchor.windowToken == null) return
        val d = ctx.resources.displayMetrics.density
        // fixed dark bubble with a light "Got it" pill, in both themes (as in the design)
        val bg = 0xFF141414.toInt()
        val fg = 0xFFFFFFFF.toInt()

        val arrow = object : View(ctx) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg }
            override fun onDraw(c: Canvas) {
                val p = Path().apply {
                    moveTo(0f, height.toFloat()); lineTo(width / 2f, 0f); lineTo(width.toFloat(), height.toFloat()); close()
                }
                c.drawPath(p, paint)
            }
        }
        val titleText = TextView(ctx).apply {
            text = ctx.getString(R.string.guide_earn_title)
            setTextColor(fg); textSize = 16f; setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val title = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(android.widget.ImageView(ctx).apply { setImageResource(R.drawable.ic_coin_gold) }, LinearLayout.LayoutParams((24 * d).toInt(), (24 * d).toInt()))
            addView(titleText, LinearLayout.LayoutParams(-2, -2).apply { marginStart = (10 * d).toInt() })
        }
        val body = TextView(ctx).apply {
            text = ctx.getString(R.string.guide_earn_body)
            setTextColor(0xFFD4D4D8.toInt()); textSize = 13.5f
            setPadding(0, (8 * d).toInt(), 0, (12 * d).toInt())
        }
        val ok = TextView(ctx).apply {
            text = ctx.getString(R.string.guide_earn_ok)
            setTextColor(bg); textSize = 14f; setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding((22 * d).toInt(), (9 * d).toInt(), (22 * d).toInt(), (9 * d).toInt())
            background = GradientDrawable().apply { setColor(fg); cornerRadius = 100 * d }
            setOnClickListener { dismiss() }
        }
        val bubble = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (14 * d).toInt())
            background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_earn_tip)
            addView(title); addView(body)
            addView(ok, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.END })
        }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(arrow, LinearLayout.LayoutParams((18 * d).toInt(), (10 * d).toInt()).apply {
                gravity = Gravity.END; marginEnd = (40 * d).toInt()
            })
            addView(bubble, LinearLayout.LayoutParams(minOf((300 * d).toInt(), ctx.resources.displayMetrics.widthPixels - (32 * d).toInt()), -2))
            setOnClickListener { dismiss() }
        }
        root.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val w = root.measuredWidth
        popup = PopupWindow(root, w, -2, false).apply {
            isOutsideTouchable = false
            elevation = 12 * d
            setBackgroundDrawable(null)
            showAsDropDown(anchor, anchor.width - w, (-2 * d).toInt())
        }
        shownThisLaunch = true
    }

    fun dismiss() {
        popup?.dismiss(); popup = null
    }

    companion object {
        private const val PREFS = "guide_prefs"
        private const val KEY = "earn_used"

        /** Once per app launch (process), so it shows again every time the app is opened. */
        private var shownThisLaunch = false

        fun used(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

        /** The user tapped the chip / watched an ad: the guide is not needed any more. */
        fun markUsed(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, true).apply()
    }
}
