package com.ai.kiss.videomz.generator.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.ai.kiss.videomz.generator.model.Reel
import com.ai.kiss.videomz.generator.repo.ReelsRepo
import kotlin.concurrent.thread

/** State of the Reels tab; it survives rotation and theme changes. */
class ReelsViewModel : ViewModel() {

    private val _reels = MutableLiveData<List<Reel>?>(null) // null = not loaded yet
    val reelsLive: LiveData<List<Reel>?> = _reels
    val reels: List<Reel> get() = _reels.value.orEmpty()
    var loading = false
        private set

    fun load() {
        if (loading) return
        loading = true
        thread(name = "reels-load") {
            val list = runCatching { ReelsRepo.load() }.getOrNull().orEmpty()
            loading = false
            _reels.postValue(list)
        }
    }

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
