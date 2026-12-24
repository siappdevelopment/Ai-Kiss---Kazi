package com.ai.kiss.videomz.generator.view

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.Window
import androidx.lifecycle.Observer
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.analytics.Track
import com.ai.kiss.videomz.generator.databinding.DialogGetCoinsBinding
import com.ai.kiss.videomz.generator.repo.CreditsRepo
import com.ai.kiss.videomz.generator.repo.RewardRepo

/** The "Get Coins" dialog shown by every Watch & Earn entry: balance, today's ad earnings, Watch Ad and Purchase Coins. */
object GetCoinsDialog {
    private var current: Dialog? = null
    val isShowing: Boolean get() = current?.isShowing == true

    fun show(activity: Activity) {
        if (current?.isShowing == true || activity.isFinishing || activity.isDestroyed) return
        EarnGuide.markUsed(activity)
        val b = DialogGetCoinsBinding.inflate(LayoutInflater.from(activity))
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setContentView(b.root)
        var loading = false

        fun render() {
            b.tvAvailable.text = activity.getString(R.string.get_coins_available, CreditsRepo.balance)
            val s = RewardRepo.state.value ?: return
            val per = s.coins
            b.tvEarnLine.text = activity.getString(R.string.get_coins_earn_line, per)
            b.tvCoinsToday.text = activity.getString(R.string.get_coins_today_value, s.watched * per, s.limit * per)
            b.barToday.progress = if (s.limit > 0) s.watched * 1000 / s.limit else 0
            b.tvAdsWatched.text = activity.getString(R.string.get_coins_ads_watched, s.watched, s.limit)
            b.btnWatch.text = activity.getString(R.string.get_coins_watch, per)
            b.btnWatch.alpha = if (s.remaining > 0 && !loading) 1f else 0.5f
        }
        val balanceObserver = Observer<Int> { render() }
        val stateObserver = Observer<RewardRepo.State> { render() }
        CreditsRepo.live.observeForever(balanceObserver)
        RewardRepo.state.observeForever(stateObserver)
        RewardRepo.refresh()
        render()

        b.btnClose.setOnClickListener { Track.dialogButton(Track.currentScreen, "neutral"); dialog.dismiss() }
        b.btnWatch.setOnClickListener {
            if (loading) return@setOnClickListener
            Track.dialogButton(Track.currentScreen, "positive")
            loading = true
            render()
            NoCoinsSheet.watchForCoins(activity) {
                loading = false
                if (dialog.isShowing) render()
            }
        }
        dialog.setOnDismissListener {
            CreditsRepo.live.removeObserver(balanceObserver)
            RewardRepo.state.removeObserver(stateObserver)
            if (current === dialog) current = null
        }
        current = dialog
        DialogGate.show(dialog)
        dialog.window?.setLayout(
            minOf((360 * activity.resources.displayMetrics.density).toInt(), (activity.resources.displayMetrics.widthPixels * 0.92f).toInt()),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }
}
