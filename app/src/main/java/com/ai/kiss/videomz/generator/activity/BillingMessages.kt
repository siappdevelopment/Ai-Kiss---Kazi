package com.ai.kiss.videomz.generator.activity

import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.repo.BillingRepo

/** User-facing text for a billing result. */
internal fun billingMessage(message: BillingRepo.Message): Int = when (message) {
    BillingRepo.Message.SUCCESS -> R.string.billing_success
    BillingRepo.Message.CANCELLED -> R.string.billing_cancelled
    BillingRepo.Message.FAILED -> R.string.billing_failed
    BillingRepo.Message.UNAVAILABLE -> R.string.billing_unavailable
    BillingRepo.Message.NOTHING_TO_RESTORE -> R.string.purchase_nothing_to_restore
    BillingRepo.Message.RESTORED -> R.string.billing_restored
}
