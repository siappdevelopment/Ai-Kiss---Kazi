package com.ai.kiss.videomz.generator.view

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.animation.OvershootInterpolator
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.analytics.Track
import com.ai.kiss.videomz.generator.databinding.DialogRewardClaimedBinding
import com.ai.kiss.videomz.generator.repo.CreditsRepo
import com.ai.kiss.videomz.generator.repo.RewardRepo

/** "Congratulations! Reward Claimed" dialog shown after a rewarded ad was claimed (replaces the Coin Earned screen). */
object RewardClaimedDialog {
    fun show(activity: Activity, coins: Int, onDone: (() -> Unit)? = null) {
        if (activity.isFinishing || activity.isDestroyed) return
        val b = DialogRewardClaimedBinding.inflate(LayoutInflater.from(activity))
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setContentView(b.root)

        b.tvAmount.text = activity.getString(R.string.reward_claimed_amount, coins)
        b.tvTotal.text = activity.getString(R.string.reward_claimed_total_value, CreditsRepo.balance)
        val left = RewardRepo.state.value?.remaining ?: 0
        b.tvLeft.text = activity.getString(R.string.reward_claimed_left, left)
        b.tvLeft.visibility = if (left > 0) View.VISIBLE else View.GONE

        b.btnClose.setOnClickListener { Track.dialogButton(Track.currentScreen, "neutral"); dialog.dismiss() }
        b.btnOk.setOnClickListener { Track.dialogButton(Track.currentScreen, "positive"); dialog.dismiss() }
        dialog.setOnDismissListener { onDone?.invoke() }

        // The window fills the screen and the card sits in its centre (the confetti also covers the whole screen)
        val dm = activity.resources.displayMetrics
        b.card.layoutParams = (b.card.layoutParams as android.widget.FrameLayout.LayoutParams).apply {
            width = minOf((360 * dm.density).toInt(), (dm.widthPixels * 0.92f).toInt())
        }
        b.card.isClickable = true
        b.root.setOnClickListener { dialog.dismiss() }
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        // over "Get Coins" it is stacked on top: closing that one and opening it again afterwards made the screen blink
        if (GetCoinsDialog.isShowing) dialog.show() else DialogGate.show(dialog)
        b.ivCoin.scaleX = 0f; b.ivCoin.scaleY = 0f
        b.ivCoin.animate().scaleX(1f).scaleY(1f).setDuration(450).setInterpolator(OvershootInterpolator(2f)).start()
        b.confetti.burst()
        CoinEarnedDialog.feedback(activity)
    }
}
