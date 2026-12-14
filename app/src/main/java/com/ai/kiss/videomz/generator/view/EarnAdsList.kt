package com.ai.kiss.videomz.generator.view

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.databinding.ItemEarnAdBinding
import com.ai.kiss.videomz.generator.repo.RewardRepo

/** Shared by the Watch & Earn screen and the first-launch sheet: today's summary card + one row per ad (Claimed / Watch). */
object EarnAdsList {

    fun renderSummary(root: ViewGroup, s: RewardRepo.State) {
        val c = root.context
        root.findViewById<TextView>(R.id.tvReward).text = c.getString(R.string.earn_reward_line, RewardRepo.coins)
        root.findViewById<TextView>(R.id.tvProgress).text = c.getString(R.string.earn_progress, s.watched, s.limit)
        root.findViewById<DotProgressView>(R.id.progress).set(s.watched, s.limit)
        val done = s.loaded && s.remaining <= 0
        root.findViewById<TextView>(R.id.tvStatus).text =
            if (done) c.getString(R.string.earn_all_done) else c.getString(R.string.earn_left, s.remaining.coerceAtLeast(0))
        val resets = s.resetsInSeconds()
        root.findViewById<TextView>(R.id.tvResets).apply {
            text = if (resets > 0) c.getString(R.string.earn_resets, RewardRepo.formatWait(resets)) else ""
        }
        // Watch & Earn screen only: earned today / still to earn / daily max, in coins
        val per = RewardRepo.coins
        root.findViewById<TextView>(R.id.tvStatEarned)?.text = "+" + s.watched * per
        root.findViewById<TextView>(R.id.tvStatLeft)?.text = (s.remaining.coerceAtLeast(0) * per).toString()
        root.findViewById<TextView>(R.id.tvStatMax)?.text = (s.limit * per).toString()
    }

    fun renderRows(list: LinearLayout, s: RewardRepo.State, loading: Boolean, onWatch: () -> Unit) {
        val c = list.context
        val total = s.limit.coerceAtLeast(0)
        val limitReached = s.loaded && s.remaining <= 0
        if (list.childCount != total) {
            list.removeAllViews()
            repeat(total) { ItemEarnAdBinding.inflate(LayoutInflater.from(c), list, true) }
        }
        for (i in 0 until total) {
            val row = ItemEarnAdBinding.bind(list.getChildAt(i))
            val claimed = i < s.watched
            row.tvAdTitle.text = c.getString(R.string.earn_ad_n, i + 1)
            row.ivState.setImageResource(if (claimed) R.drawable.ic_d_check else R.drawable.ic_d_play)
            row.ivState.setBackgroundResource(if (claimed) R.drawable.bg_earn_state_on else R.drawable.bg_earn_state_off)
            row.ivState.imageTintList = android.content.res.ColorStateList.valueOf(c.getColor(if (claimed) R.color.app_color_on else R.color.app_fg))
            row.tvAdCoins.text = if (claimed) c.getString(R.string.earn_coins_earned, RewardRepo.coins) else c.getString(R.string.earn_reward_line, RewardRepo.coins)
            row.btnAd.setText(if (claimed) R.string.earn_claimed else R.string.setting_reward_watch)
            row.btnAd.minWidth = 0
            if (claimed) {
                row.btnAd.background = null
                row.btnAd.setPadding(0, 0, 0, 0)
                row.btnAd.setTextColor(c.getColor(R.color.app_text_secondary))
                row.btnAd.setOnClickListener(null)
                row.btnAd.isClickable = false
                row.btnAd.alpha = 1f
            } else {
                val d = c.resources.displayMetrics.density
                row.btnAd.setBackgroundResource(R.drawable.bg_purchase_pill)
                row.btnAd.setPadding((16 * d).toInt(), (8 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
                row.btnAd.setTextColor(c.getColor(R.color.app_color_on))
                row.btnAd.setOnClickListener { onWatch() }
                row.btnAd.alpha = if (loading || limitReached) 0.5f else 1f
            }
        }
    }
}
