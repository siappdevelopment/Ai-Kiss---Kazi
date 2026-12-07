package com.ai.kiss.videomz.generator.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel

/** State of the Text to Video screen; it survives rotation so the prompt, options and photo are kept. */
class TextToVideoViewModel : ViewModel() {

    var prompt = ""
    var referenceUri: Uri? = null

    /** Selected index of each option row (design defaults: 5s, 1080p, 9:16). */
    var durationIndex = 0
    var resolutionIndex = 1
    var aspectIndex = 0
    var sound = false

    /** File the camera is currently writing to (kept across rotation while the camera app is open). */
    var cameraUri: Uri? = null

    /** TODO: replace with the real credit balance once billing exists. */
    val credits: Int get() = com.ai.kiss.videomz.generator.repo.CreditsRepo.balance

    /** Same rule as the design: a non-blank prompt is enough, the reference image is optional. */
    val isValid: Boolean get() = prompt.isNotBlank()
}
