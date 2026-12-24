package com.ai.kiss.videomz.generator.view

import android.app.Activity
import android.widget.Toast
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.ads.AdsManager
import com.ai.kiss.videomz.generator.repo.RewardRepo

/**
 * Shared "not enough coins" handling and the rewarded-ad flow (a rewarded ad gives [RewardRepo.COINS] coins, at most
 * [RewardRepo.MAX_PER_DAY] a day). Used by every screen that checks the balance before a generation.
 */
object NoCoinsSheet {

    /** Not enough coins: always opens the "Get Coins" dialog (the old "You don't have enough coins" popup is no longer shown). */
    fun show(activity: Activity, cost: Int) {
        GetCoinsDialog.show(activity)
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
                RewardClaimedDialog.show(activity, info.rewardTokens) { GetCoinsDialog.show(activity) }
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
