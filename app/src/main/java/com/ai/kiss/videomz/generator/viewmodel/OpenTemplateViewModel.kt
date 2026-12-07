package com.ai.kiss.videomz.generator.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel

/** State of the template detail screen; it survives rotation so picked photos and the consent are kept. */
class OpenTemplateViewModel : ViewModel() {

    var photoA: Uri? = null
    var photoB: Uri? = null
    var consent = false

    /** Preview playback (0..100) and whether it is running. */
    var previewProgress = 0
    var previewPlaying = false

    /** File the camera is currently writing to (kept across rotation while the camera app is open). */
    var cameraUri: Uri? = null

    /** Slot (0 = first, 1 = second) waiting for the photo picker's / camera's result. */
    var pendingSlot = -1

    /** TODO: replace with the real credit balance once billing exists. */
    val credits: Int get() = com.ai.kiss.videomz.generator.repo.CreditsRepo.balance

    fun photo(slot: Int): Uri? = if (slot == 0) photoA else photoB

    fun setPhoto(slot: Int, uri: Uri?) {
        if (slot == 0) photoA = uri else photoB = uri
    }

    /** Valid when every needed photo is set and the consent is confirmed (same rule as the design). */
    fun isValid(twoPhotos: Boolean): Boolean =
        (if (twoPhotos) photoA != null && photoB != null else photoA != null) && consent
}
