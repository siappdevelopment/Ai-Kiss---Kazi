package com.ai.kiss.videomz.generator.model

import androidx.annotation.StringRes

/**
 * A subscription plan row of the Premium screen. [price] and [discount] are display text only until
 * real billing data is connected.
 */
data class PurchasePlan(
    val id: String,
    @StringRes val nameRes: Int,
    /** e.g. "-87%"; null = no discount badge. */
    val discount: String?,
    val price: String,
    /** "per week" / "per month" / "per year". */
    @StringRes val perRes: Int,
    /** Credits granted by this plan; shown as "N credits included". */
    val credits: Int,
    /** Shows the "Best Value" tag on top of the row. */
    val bestValue: Boolean = false
)

/** A one-time credit pack row of the Credits screen. */
data class CreditPack(
    val id: String,
    val credits: Int,
    val price: String
) {
    /** Videos this pack pays for (a video costs 30 credits). */
    val videos: Int get() = credits / CREDITS_PER_VIDEO

    companion object {
        const val CREDITS_PER_VIDEO = 30
    }
}
