package com.ai.kiss.videomz.generator.viewmodel

import androidx.lifecycle.ViewModel
import com.ai.kiss.videomz.generator.repo.PurchaseRepo

/** Keeps the selected plan across configuration changes. */
class PurchaseViewModel : ViewModel() {
    var selectedPlanId: String = PurchaseRepo.DEFAULT_PLAN_ID
}
