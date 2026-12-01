package com.ai.kiss.videomz.generator.model

import androidx.annotation.StringRes

/** A subscription plan row. [price] is display text only until real billing data is connected. */
data class PurchasePlan(
    val id: String,
    @StringRes val nameRes: Int,
    val discount: String?,
    val price: String
)

/** A one-time credit pack row. */
data class CreditPack(
    val id: String,
    val credits: Int,
    val price: String
)
