package com.ai.kiss.videomz.generator.viewmodel

import androidx.lifecycle.ViewModel
import com.ai.kiss.videomz.generator.model.Reel
import com.ai.kiss.videomz.generator.repo.ReelsRepo

/** State of the Reels tab; it survives rotation and theme changes. */
class ReelsViewModel : ViewModel() {

    val reels: List<Reel> = ReelsRepo.reels

    /** Index of the reel shown (or the last one shown while an ad page is on). */
    var index = 0

    /** Position in the pager (reels and ad pages together). */
    var pos = 0
    var playing = true
    var muted = true

    /** Playback progress of the current reel, 0..100. */
    var progress = 0f

    private val liked = mutableSetOf<String>()
    private val saved = mutableSetOf<String>()

    fun isLiked(reel: Reel) = reel.id in liked
    fun isSaved(reel: Reel) = reel.id in saved

    fun toggleLike(reel: Reel) {
        if (!liked.add(reel.id)) liked.remove(reel.id)
    }

    fun toggleSave(reel: Reel) {
        if (!saved.add(reel.id)) saved.remove(reel.id)
    }

    fun likeCount(reel: Reel) = reel.likes + if (isLiked(reel)) 1 else 0
}
