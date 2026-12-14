package com.ai.kiss.videomz.generator.view

import android.app.Activity
import android.widget.Toast
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.ads.AdsManager
import com.ai.kiss.videomz.generator.repo.CreditsRepo
import com.ai.kiss.videomz.generator.repo.RewardRepo

/**
 * "You don't have enough coins" sheet: Cancel, or Watch Ad (a rewarded ad gives [RewardRepo.COINS] coins, at most
 * [RewardRepo.MAX_PER_DAY] a day). Used by every screen that checks the balance before a generation.
 */
object NoCoinsSheet {

    fun show(activity: Activity, cost: Int) {
        val have = CreditsRepo.balance
        val s = RewardRepo.state.value
        val canWatch = RewardRepo.canWatch()
        val body = if (canWatch) {
            activity.getString(R.string.no_coins_body, cost, have, RewardRepo.coins, s?.watched ?: 0, s?.limit ?: 5)
        } else {
            activity.getString(R.string.no_coins_body_limit, cost, have, s?.limit ?: 5, RewardRepo.formatWait(s?.resetsInSeconds() ?: 0))
        }
        showPopup(activity, body, if (canWatch) activity.getString(R.string.no_coins_watch, RewardRepo.coins) else null)
        RewardRepo.refresh() // the next popup shows the server's latest numbers
    }

    /** The popup in the middle of the screen: coin badge, title, text, the primary "Watch Ad" button and Cancel. */
    private fun showPopup(activity: Activity, body: String, watchText: String?) {
        if (activity.isFinishing || activity.isDestroyed) return
        val dp = activity.resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        val dialog = android.app.Dialog(activity)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        dialog.window?.setDimAmount(0.6f)

        val card = android.widget.LinearLayout(activity).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            setPadding(px(24), px(28), px(24), px(18))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(activity.getColor(R.color.app_bg))
                cornerRadius = px(28).toFloat()
            }
            elevation = px(12).toFloat()
        }
        // coin on a soft gold disc
        val badge = android.widget.FrameLayout(activity).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(android.graphics.Color.parseColor("#FFF3D1"))
            }
        }
        val coin = android.widget.ImageView(activity).apply { setImageResource(R.drawable.ic_d_coin) }
        badge.addView(coin, android.widget.FrameLayout.LayoutParams(px(52), px(52), android.view.Gravity.CENTER))
        card.addView(badge, android.widget.LinearLayout.LayoutParams(px(92), px(92)))

        fun label(text: CharSequence, sp: Float, color: Int, bold: Boolean, top: Int) = android.widget.TextView(activity).apply {
            this.text = text
            textSize = sp
            setTextColor(color)
            gravity = android.view.Gravity.CENTER
            if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
            setLineSpacing(0f, 1.1f)
        }.also {
            card.addView(it, android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = px(top) })
        }
        label(activity.getString(R.string.no_coins_title), 20f, activity.getColor(R.color.app_fg), true, 18)
        label(body, 14f, activity.getColor(R.color.app_text_secondary), false, 8)

        if (watchText != null) {
            val watchBtn = android.widget.TextView(activity).apply {
                text = watchText
                textSize = 15f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(activity.getColor(R.color.app_bg))
                gravity = android.view.Gravity.CENTER
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(activity.getColor(R.color.app_fg))
                    cornerRadius = px(26).toFloat()
                }
                setOnClickListener { dialog.dismiss(); watch(activity) }
            }
            card.addView(watchBtn, android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, px(52)).apply { topMargin = px(22) })
        }
        val cancel = android.widget.TextView(activity).apply {
            setText(R.string.setting_cancel)
            textSize = 15f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(activity.getColor(R.color.app_text_secondary))
            gravity = android.view.Gravity.CENTER
            setOnClickListener { dialog.dismiss() }
        }
        card.addView(cancel, android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, px(46)).apply { topMargin = px(if (watchText != null) 6 else 22) })

        dialog.setContentView(card)
        dialog.window?.setLayout(minOf(px(340), (activity.resources.displayMetrics.widthPixels * 0.88f).toInt()), android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.window?.setGravity(android.view.Gravity.CENTER)
        dialog.setCanceledOnTouchOutside(true)

        card.scaleX = 0.8f; card.scaleY = 0.8f; card.alpha = 0f
        dialog.show()
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(280).setInterpolator(android.view.animation.OvershootInterpolator(1.4f)).start()
        // the coin wobbles once the card has landed
        coin.animate().rotation(14f).setStartDelay(260).setDuration(120).withEndAction {
            coin.animate().rotation(-12f).setDuration(160).withEndAction { coin.animate().rotation(0f).setDuration(120).start() }.start()
        }.start()
    }

    /**
     * Loads and shows a rewarded ad with a "Loading ad..." progress dialog on screen until the ad is ready (or failed).
     * [onResult] gets true only when the reward was earned.
     */
    fun loadRewarded(activity: Activity, onResult: (Boolean) -> Unit) {
        var dialog: androidx.appcompat.app.AlertDialog? = null
        AdsManager.showRewarded(
            activity,
            onLoading = { loading ->
                if (loading) {
                    if (activity.isFinishing || activity.isDestroyed) return@showRewarded
                    val pad = (24 * activity.resources.displayMetrics.density).toInt()
                    val row = android.widget.LinearLayout(activity).apply {
                        orientation = android.widget.LinearLayout.HORIZONTAL
                        gravity = android.view.Gravity.CENTER_VERTICAL
                        setPadding(pad, pad, pad, pad)
                        addView(com.google.android.material.progressindicator.CircularProgressIndicator(activity).apply { isIndeterminate = true })
                        addView(android.widget.TextView(activity).apply {
                            setText(R.string.reward_loading)
                            textSize = 15f
                            setTextColor(activity.getColor(R.color.app_fg))
                            setPadding(pad, 0, 0, 0)
                        })
                    }
                    dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
                        .setView(row).setCancelable(false).show()
                } else {
                    dialog?.dismiss()
                    dialog = null
                }
            },
            onResult = { earned ->
                dialog?.dismiss()
                dialog = null
                onResult(earned)
            }
        )
    }

    private fun watch(activity: Activity) = watchForCoins(activity)

    /**
     * The whole "watch an ad, get coins" flow, all checked by the server: status (limit left?) → rewarded ad → claim.
     * A claim that fails (no internet) shows a Retry dialog, the ad is not shown again. [onDone] gets true when coins were added.
     */
    fun watchForCoins(activity: Activity, onDone: ((Boolean) -> Unit)? = null) {
        RewardRepo.refresh { s ->
            if (activity.isFinishing || activity.isDestroyed) return@refresh
            when {
                s == null -> {
                    Toast.makeText(activity, R.string.reward_no_internet, Toast.LENGTH_LONG).show()
                    onDone?.invoke(false)
                }
                s.remaining <= 0 -> {
                    Toast.makeText(activity, activity.getString(R.string.setting_reward_limit, s.limit, RewardRepo.formatWait(s.resetsInSeconds())), Toast.LENGTH_LONG).show()
                    onDone?.invoke(false)
                }
                else -> loadRewarded(activity) { earned ->
                    if (earned) claim(activity, onDone)
                    else {
                        Toast.makeText(activity, R.string.setting_reward_failed, Toast.LENGTH_SHORT).show()
                        onDone?.invoke(false)
                    }
                }
            }
        }
    }

    private fun claim(activity: Activity, onDone: ((Boolean) -> Unit)?) {
        RewardRepo.claim { result ->
            if (activity.isFinishing || activity.isDestroyed) return@claim
            result.onSuccess { info ->
                activity.startActivity(com.ai.kiss.videomz.generator.activity.CoinEarnedActivity.newIntent(activity, info.rewardTokens))
                onDone?.invoke(true)
            }.onFailure { e ->
                if ((e as? com.ai.kiss.videomz.generator.api.ApiException)?.code == "LIMIT") {
                    val s = RewardRepo.state.value
                    Toast.makeText(activity, activity.getString(R.string.setting_reward_limit, s?.limit ?: 0, RewardRepo.formatWait(s?.resetsInSeconds() ?: 0)), Toast.LENGTH_LONG).show()
                    onDone?.invoke(false)
                } else {
                    com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.reward_claim_failed_title)
                        .setMessage(R.string.reward_claim_failed_body)
                        .setCancelable(false)
                        .setPositiveButton(R.string.reward_retry) { _, _ -> claim(activity, onDone) }
                        .setNegativeButton(android.R.string.cancel) { _, _ -> onDone?.invoke(false) }
                        .show()
                }
            }
        }
    }
}
