package com.ai.kiss.videomz.generator.repo

import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.model.CreditPack
import com.ai.kiss.videomz.generator.model.PurchasePlan

/**
 * Plans and credit packs shown on the purchase screen.
 * TODO: replace the static prices with product details from Google Play Billing when it is added.
 */
object PurchaseRepo {

    const val DEFAULT_PLAN_ID = "monthly"

    val plans: List<PurchasePlan> = listOf(
        PurchasePlan("monthly", R.string.purchase_plan_monthly, "-50%", "₹6,800.00/Month", credits = 700),
        PurchasePlan("yearly", R.string.purchase_plan_yearly, "-80%", "₹16,900.00/Year", credits = 8400),
        PurchasePlan("weekly", R.string.purchase_plan_weekly, null, "₹1,700.00/Week", credits = 150)
    )

    val creditPacks: List<CreditPack> = listOf(
        CreditPack("credits_100", 100, "₹1,700.00"),
        CreditPack("credits_500", 500, "₹6,800.00"),
        CreditPack("credits_1000", 1000, "₹11,800.00"),
        CreditPack("credits_2000", 2000, "₹20,300.00"),
        CreditPack("credits_4000", 4000, "₹33,900.00")
    )
}
