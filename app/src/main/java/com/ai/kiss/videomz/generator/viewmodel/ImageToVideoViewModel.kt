package com.ai.kiss.videomz.generator.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel

/** State of the Image to Video screen; it survives rotation so photos, prompt and options are kept. */
class ImageToVideoViewModel : ViewModel() {

    /** false = One Photo, true = Two Photos. */
    var twoPhotos = false
    var photoA: Uri? = null
    var photoB: Uri? = null
    var prompt = ""

    /** Selected index of each option row (design defaults: 5s, 1080p). */
    var durationIndex = 0
    var resolutionIndex = 1
    var sound = false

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

    /** Switching the mode clears the photos, like the design. */
    fun setMode(two: Boolean) {
        twoPhotos = two
        photoA = null
        photoB = null
    }

    /** Valid when every needed photo is set; the motion prompt is optional. */
    val isValid: Boolean get() = if (twoPhotos) photoA != null && photoB != null else photoA != null
}
