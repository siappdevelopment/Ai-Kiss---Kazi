package com.ai.kiss.videomz.generator.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import com.ai.kiss.videomz.generator.repo.CreditsRepo

/** State of the AI Photo screen; it survives rotation so photos, direction and options are kept. */
class AiPhotoViewModel : ViewModel() {

    /** Up to 3 reference photos; the first (main) one is required. */
    val photos = arrayOfNulls<Uri>(SLOTS)
    var prompt = ""

    /** Design defaults: Cinematic, 9:16. */
    var styleIndex = 2
    var aspectIndex = 0

    var cameraUri: Uri? = null
    var pendingSlot = -1

    var suggestionIndex = 0

    val credits: Int get() = CreditsRepo.balance

    val isValid: Boolean get() = photos[0] != null

    companion object {
        const val SLOTS = 3
    }
}
