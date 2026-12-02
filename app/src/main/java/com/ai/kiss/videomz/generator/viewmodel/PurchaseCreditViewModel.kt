package com.ai.kiss.videomz.generator.viewmodel

import androidx.lifecycle.ViewModel
import com.ai.kiss.videomz.generator.repo.PurchaseRepo

/** Keeps the selected credit pack across configuration changes. */
class PurchaseCreditViewModel : ViewModel() {
    var selectedPackId: String = PurchaseRepo.DEFAULT_CREDIT_PACK_ID
}
