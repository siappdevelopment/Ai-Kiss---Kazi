package com.ai.kiss.videomz.generator.view

import android.app.Activity
import android.content.Context
import android.view.LayoutInflater
import androidx.lifecycle.Observer
import com.ai.kiss.videomz.generator.analytics.Track
import com.ai.kiss.videomz.generator.databinding.SheetEarnBinding
import com.ai.kiss.videomz.generator.repo.RewardRepo
import com.google.android.material.bottomsheet.BottomSheetDialog

/** Bottom sheet with the day's reward ads (same list as the Watch & Earn screen); shown once on a fresh install. */
object EarnSheet {
    private const val PREFS = "guide_prefs"
    private const val KEY = "earn_sheet_seen"
    private var current: BottomSheetDialog? = null

    val isShowing: Boolean get() = current?.isShowing == true

    fun shouldShow(c: Context) = !c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun showOnce(activity: Activity) {
        if (!shouldShow(activity) || current?.isShowing == true || activity.isFinishing || activity.isDestroyed) return
        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY, true)
            .apply()
        show(activity)
    }

    fun show(activity: Activity) {
        val b = SheetEarnBinding.inflate(LayoutInflater.from(activity))
        val dialog = BottomSheetDialog(activity)
        dialog.setContentView(b.root)
        var loading = false

        fun render(s: RewardRepo.State?) {
            s ?: return
            EarnAdsList.renderSummary(b.root, s)
            EarnAdsList.renderRows(b.listAds, s, loading) { watch() }
        }
        fun watchImpl() {
            if (loading) return
            loading = true
            EarnGuide.markUsed(activity)
            render(RewardRepo.state.value)
            NoCoinsSheet.watchForCoins(activity) {
                loading = false
                if (dialog.isShowing) render(RewardRepo.state.value)
            }
        }
        watchRef = ::watchImpl

        CoinBadge.bind(b.tvBalance)
        val observer = Observer<RewardRepo.State> { render(it) }
        RewardRepo.state.observeForever(observer)
        RewardRepo.refresh()
        b.btnClose.setOnClickListener { Track.dialogButton(Track.currentScreen, "neutral"); dialog.dismiss() }
        b.btnSeeAll.setOnClickListener {
            Track.dialogButton(Track.currentScreen, "positive")
            dialog.dismiss()
            activity.startActivity(android.content.Intent(activity, com.ai.kiss.videomz.generator.activity.WatchEarnActivity::class.java))
        }
        dialog.setOnShowListener {
            // half screen: opens at half the height, drag up for the rest, drag down to close
            dialog.findViewById<android.view.View>(com.google.android.material.R.id.design_bottom_sheet)?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
            dialog.behavior.peekHeight = activity.resources.displayMetrics.heightPixels / 2
            dialog.behavior.skipCollapsed = false
            dialog.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED
        }
        dialog.setOnDismissListener {
            RewardRepo.state.removeObserver(observer)
            if (current === dialog) current = null
        }
        current = dialog
        DialogGate.show(dialog)
    }

    private var watchRef: (() -> Unit)? = null
    private fun watch() { watchRef?.invoke() }
}
