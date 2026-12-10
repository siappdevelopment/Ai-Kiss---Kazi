package com.ai.kiss.videomz.generator.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import com.ai.kiss.videomz.generator.repo.CreditsRepo

/** State of the Lip Bite screen; it survives rotation. */
class LipBiteViewModel : ViewModel() {

    var photo: Uri? = null
    var cameraUri: Uri? = null

    /** Panel counts the API accepts, and a few of its aspect ratios. Defaults: 4 panels, 1:1. */
    var gridIndex = 1
    var aspectIndex = 0

    val credits: Int get() = CreditsRepo.balance
    val isValid: Boolean get() = photo != null

    val gridCount: Int get() = GRIDS[gridIndex]
    val aspect: String get() = ASPECTS[aspectIndex]

    /** Flat price from the server catalog. */
    val cost: Int get() = com.ai.kiss.videomz.generator.repo.ToolCatalog.cost("lip_bite_expressions")

    companion object {
        val GRIDS = listOf(1, 4, 6, 9)
        val ASPECTS = listOf("1:1", "3:4", "9:16", "16:9")
    }
}
