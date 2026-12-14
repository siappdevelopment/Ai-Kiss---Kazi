package com.ai.kiss.videomz.generator.view

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.ai.kiss.videomz.generator.R

/**
 * "You earned +10 coins" celebration after a rewarded ad: a glowing coin spins in, the amount counts up,
 * confetti and small coins burst out, the new balance shows; it closes by itself (or on a tap / the button).
 */
object CoinEarnedDialog {

    /** A short "ka-ching": two quick tones and a double vibration tap. Never throws (silent mode / no vibrator are fine). */
    @Suppress("DEPRECATION")
    private fun feedback(activity: Activity) {
        runCatching {
            val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 80)
            tone.startTone(android.media.ToneGenerator.TONE_PROP_ACK, 350)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ runCatching { tone.release() } }, 700)
        }
        runCatching {
            val vibrator = if (android.os.Build.VERSION.SDK_INT >= 31)
                (activity.getSystemService(android.content.Context.VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager).defaultVibrator
            else activity.getSystemService(android.content.Context.VIBRATOR_SERVICE) as android.os.Vibrator
            vibrator.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 40, 60, 70), intArrayOf(0, 200, 0, 255), -1))
        }
    }

    fun show(activity: Activity, coins: Int) {
        if (activity.isFinishing || activity.isDestroyed) return
        val dp = activity.resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        val gold = Color.parseColor("#FFC83D")

        val dialog = Dialog(activity)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.7f)
        }

        val root = FrameLayout(activity)
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(px(32), px(26), px(32), px(22))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#3B2470"), Color.parseColor("#17112E"))).apply {
                cornerRadius = px(30).toFloat()
                setStroke(px(2), gold)
            }
            elevation = px(16).toFloat()
        }

        // coin + a soft gold glow behind it
        val coinBox = FrameLayout(activity)
        val glow = View(activity).apply {
            background = GradientDrawable().apply {
                gradientType = GradientDrawable.RADIAL_GRADIENT
                gradientRadius = px(90).toFloat()
                colors = intArrayOf(Color.parseColor("#99FFC83D"), Color.parseColor("#00FFC83D"))
            }
        }
        coinBox.addView(glow, FrameLayout.LayoutParams(px(180), px(180), Gravity.CENTER))
        val coin = ImageView(activity).apply { setImageResource(R.drawable.ic_d_coin) }
        coinBox.addView(coin, FrameLayout.LayoutParams(px(96), px(96), Gravity.CENTER))
        card.addView(coinBox, LinearLayout.LayoutParams(px(180), px(150)))

        val amount = TextView(activity).apply {
            text = activity.getString(R.string.coin_earned_amount, 0)
            setTextColor(gold)
            textSize = 44f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setShadowLayer(px(10).toFloat(), 0f, 0f, Color.parseColor("#99FFC83D"))
        }
        card.addView(amount, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(2) })
        val label = TextView(activity).apply {
            text = activity.getString(R.string.coin_earned_label, coins)
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        card.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(4) })
        val balance = TextView(activity).apply {
            text = activity.getString(R.string.coin_earned_balance, com.ai.kiss.videomz.generator.repo.CreditsRepo.balance)
            setTextColor(Color.parseColor("#CFC6EA"))
            textSize = 13f
            gravity = Gravity.CENTER
        }
        card.addView(balance, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(6) })
        val ok = TextView(activity).apply {
            setText(R.string.coin_earned_ok)
            setTextColor(Color.parseColor("#2B1B00"))
            textSize = 16f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { setColor(gold); cornerRadius = px(26).toFloat() }
            setOnClickListener { if (dialog.isShowing) dialog.dismiss() }
        }
        card.addView(ok, LinearLayout.LayoutParams(px(200), px(50)).apply { topMargin = px(20) })
        root.addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        dialog.setContentView(root)

        // confetti + small coins burst from the middle of the coin
        val colors = intArrayOf(gold, Color.parseColor("#FF5C8A"), Color.parseColor("#5CC8FF"), Color.WHITE, Color.parseColor("#7CFFB2"))
        val rnd = java.util.Random()
        val pieces = (0 until 26).map { n ->
            val v: View = if (n % 4 == 0) ImageView(activity).apply { setImageResource(R.drawable.ic_d_coin) } else View(activity).apply {
                background = GradientDrawable().apply { setColor(colors[n % colors.size]); cornerRadius = px(2).toFloat() }
            }
            v.alpha = 0f
            val size = if (n % 4 == 0) px(20) else px(8 + rnd.nextInt(6))
            root.addView(v, FrameLayout.LayoutParams(size, if (n % 4 == 0) size else size * 2, Gravity.CENTER))
            v
        }

        card.scaleX = 0.4f; card.scaleY = 0.4f; card.alpha = 0f
        coin.scaleX = 0.2f; coin.scaleY = 0.2f; coin.rotationY = 0f
        glow.alpha = 0f
        label.alpha = 0f; balance.alpha = 0f; ok.alpha = 0f; ok.translationY = px(14).toFloat()
        amount.scaleX = 0.6f; amount.scaleY = 0.6f

        dialog.setCanceledOnTouchOutside(true)
        dialog.show()
        feedback(activity)

        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(420).setInterpolator(OvershootInterpolator(1.5f)).start()
        // the coin grows in and spins twice, ending on its face
        coin.animate().scaleX(1f).scaleY(1f).rotationY(720f).setStartDelay(150).setDuration(900)
            .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
        glow.animate().alpha(1f).setStartDelay(200).setDuration(500).withEndAction {
            // breathing glow while the dialog is open
            android.animation.ObjectAnimator.ofFloat(glow, View.SCALE_X, 1f, 1.18f).apply { repeatCount = android.animation.ValueAnimator.INFINITE; repeatMode = android.animation.ValueAnimator.REVERSE; duration = 700; start() }
            android.animation.ObjectAnimator.ofFloat(glow, View.SCALE_Y, 1f, 1.18f).apply { repeatCount = android.animation.ValueAnimator.INFINITE; repeatMode = android.animation.ValueAnimator.REVERSE; duration = 700; start() }
        }.start()
        // +0 -> +coins counting up, then a pop
        android.animation.ValueAnimator.ofInt(0, coins).apply {
            startDelay = 450
            duration = 700
            addUpdateListener { amount.text = activity.getString(R.string.coin_earned_amount, it.animatedValue as Int) }
            start()
        }
        amount.animate().scaleX(1f).scaleY(1f).setStartDelay(450).setDuration(700).setInterpolator(OvershootInterpolator(2.2f)).start()
        label.animate().alpha(1f).setStartDelay(900).setDuration(300).start()
        balance.animate().alpha(1f).setStartDelay(1050).setDuration(300).start()
        ok.animate().alpha(1f).translationY(0f).setStartDelay(1150).setDuration(300).start()

        // burst: every piece flies out on its own angle, falls a little and fades
        pieces.forEachIndexed { i, v ->
            val angle = Math.toRadians(i * (360.0 / pieces.size) + rnd.nextInt(14))
            val dist = px(110 + rnd.nextInt(110)).toFloat()
            val dx = (Math.cos(angle) * dist).toFloat()
            val dy = (Math.sin(angle) * dist).toFloat() - px(30)
            v.rotation = rnd.nextInt(360).toFloat()
            v.animate().alpha(1f).translationX(dx).translationY(dy).rotation(v.rotation + 240f)
                .setStartDelay(250L + rnd.nextInt(150)).setDuration(650).setInterpolator(android.view.animation.DecelerateInterpolator())
                .withEndAction { v.animate().translationYBy(px(70).toFloat()).alpha(0f).setStartDelay(0).setDuration(600).start() }
                .start()
        }

        root.setOnClickListener { if (dialog.isShowing) dialog.dismiss() }
        root.postDelayed({
            if (dialog.isShowing && !activity.isFinishing && !activity.isDestroyed) dialog.dismiss()
        }, 3600)
    }
}
