package com.ai.kiss.videomz.generator.repo

import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.model.CreditPack
import com.ai.kiss.videomz.generator.model.PurchasePlan

/**
 * Plans and credit packs of the purchase screens (the values of the design).
 * TODO: replace the static prices with product details from Google Play Billing when it is added.
 */
object PurchaseRepo {

    /** The design opens with the yearly plan selected. */
    const val DEFAULT_PLAN_ID = "yearly"

    /** The Credits screen opens with the 500 credits pack selected. */
    const val DEFAULT_CREDIT_PACK_ID = "credits_500"

    /** Benefits listed under the title, in order. */
    val benefits: List<Int> = listOf(
        R.string.purchase_benefit_1,
        R.string.purchase_benefit_2,
        R.string.purchase_benefit_3,
        R.string.purchase_benefit_4,
        R.string.purchase_benefit_5
    )

    // Discounts are relative to paying the weekly price every week: 100 - 100 * price / (weekly * weeks)
    val plans: List<PurchasePlan> = listOf(
        PurchasePlan("weekly", R.string.purchase_plan_weekly, null, "₹340.00", R.string.purchase_per_week, credits = 100),
        PurchasePlan("monthly", R.string.purchase_plan_monthly, "-19%", "₹1,100.00", R.string.purchase_per_month, credits = 500),
        PurchasePlan(
            "yearly", R.string.purchase_plan_yearly, "-87%", "₹2,250.00", R.string.purchase_per_year,
            credits = 6000, bestValue = true
        )
    )

    val creditPacks: List<CreditPack> = listOf(
        CreditPack("credits_100", 100, "₹1,700.00"),
        CreditPack("credits_500", 500, "₹6,800.00"),
        CreditPack("credits_1000", 1000, "₹11,800.00"),
        CreditPack("credits_2000", 2000, "₹20,300.00")
    )
}
