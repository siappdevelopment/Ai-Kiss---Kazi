package com.ai.kiss.videomz.generator.view

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.api.ApiException
import com.ai.kiss.videomz.generator.repo.RewardRepo
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Reward coins for tapping a push notification. The notification carries a Custom data key "campaign_id"
 * (and "coin", only shown in the popup). The coins themselves come from the server through the same
 * reward claim as a watched ad ([RewardRepo.claim]), so they stay on the server and survive a reinstall.
 *
 * Flow: [capture] (splash / home intent) -> pending campaign saved -> [showPending] on Home -> popup ->
 * Claim -> [RewardRepo.claim] -> campaign marked claimed (never offered again) -> [RewardClaimedDialog].
 */
object NotifReward {
    const val EXTRA_CAMPAIGN = "campaign_id"
    const val EXTRA_COIN = "coin"

    private const val PREFS = "notif_reward"
    private const val KEY_PENDING = "pending_id"
    private const val KEY_PENDING_COIN = "pending_coin"
    private const val KEY_CLAIMED = "claimed_ids"

    private var showing = false

    /** Reads the campaign from a notification tap. Call with the launching intent (also on a new intent). */
    fun capture(context: Context, intent: Intent?) {
        // Console custom data "coin" (and optionally "campaign_id"); without a campaign_id the message id of the push is the id
        val coinExtra = intent?.getStringExtra(EXTRA_COIN)?.trim().orEmpty()
        val id = intent?.getStringExtra(EXTRA_CAMPAIGN)?.trim().orEmpty().ifEmpty {
            if (coinExtra.isEmpty()) "" else intent?.getStringExtra("google.message_id")?.trim().orEmpty()
        }
        if (id.isEmpty()) return
        intent?.removeExtra(EXTRA_CAMPAIGN) // a recreated activity must not offer it again
        intent?.removeExtra(EXTRA_COIN)
        intent?.removeExtra("google.message_id")
        val p = prefs(context)
        if (id in claimed(context)) return
        p.edit().putString(KEY_PENDING, id).putString(KEY_PENDING_COIN, intent?.getStringExtra(EXTRA_COIN).orEmpty()).apply()
    }

    /** Shows the Claim popup when a notification campaign is waiting. Call from Home. */
    fun showPending(activity: Activity) {
        if (showing || activity.isFinishing || activity.isDestroyed) return
        val p = prefs(activity)
        val id = p.getString(KEY_PENDING, null) ?: return
        if (id in claimed(activity)) {
            p.edit().remove(KEY_PENDING).apply()
            return
        }
        val coin = p.getString(KEY_PENDING_COIN, "").orEmpty()
        val body = if (coin.isNotEmpty()) activity.getString(R.string.notif_reward_body, coin) else activity.getString(R.string.notif_reward_body_plain)
        showing = true
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.notif_reward_title)
            .setMessage(body)
            .setCancelable(false)
            .setPositiveButton(R.string.notif_reward_claim) { _, _ -> claim(activity, id) }
            .setNegativeButton(R.string.setting_cancel) { _, _ -> p.edit().remove(KEY_PENDING).apply() }
            .setOnDismissListener { showing = false }
            .show()
    }

    private fun claim(activity: Activity, id: String) {
        showing = true
        RewardRepo.claim { result ->
            showing = false
            if (activity.isFinishing || activity.isDestroyed) return@claim
            result.onSuccess { info ->
                markClaimed(activity, id)
                RewardClaimedDialog.show(activity, info.rewardTokens)
            }.onFailure { e ->
                if ((e as? ApiException)?.code == "LIMIT") {
                    val s = RewardRepo.state.value
                    Toast.makeText(
                        activity,
                        activity.getString(R.string.setting_reward_limit, s?.limit ?: 0, RewardRepo.formatWait(s?.resetsInSeconds() ?: 0)),
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.reward_claim_failed_title)
                        .setMessage(R.string.notif_reward_failed_body)
                        .setCancelable(false)
                        .setPositiveButton(R.string.reward_retry) { _, _ -> claim(activity, id) }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                }
            }
        }
    }

    private fun markClaimed(context: Context, id: String) {
        val all = claimed(context) + id
        prefs(context).edit().putStringSet(KEY_CLAIMED, all).remove(KEY_PENDING).apply()
    }

    private fun claimed(context: Context): Set<String> = prefs(context).getStringSet(KEY_CLAIMED, emptySet()) ?: emptySet()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
