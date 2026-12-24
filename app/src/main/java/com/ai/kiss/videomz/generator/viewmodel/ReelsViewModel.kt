package com.ai.kiss.videomz.generator.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.ai.kiss.videomz.generator.model.Reel
import com.ai.kiss.videomz.generator.repo.ReelsRepo
import kotlin.concurrent.thread

/** State of the Reels tab; it survives rotation and theme changes. */
class ReelsViewModel(app: Application) : AndroidViewModel(app) {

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

    // only the likes are kept on the device (SharedPreferences); save stays per session
    private val prefs = app.getSharedPreferences("reels", Context.MODE_PRIVATE)
    private val liked = (prefs.getStringSet("liked", null) ?: emptySet()).toMutableSet()
    private val saved = mutableSetOf<String>()

    fun isLiked(reel: Reel) = reel.id in liked
    fun isSaved(reel: Reel) = reel.id in saved

    fun toggleLike(reel: Reel) {
        if (!liked.add(reel.id)) liked.remove(reel.id)
        prefs.edit().putStringSet("liked", HashSet(liked)).apply()
    }

    fun toggleSave(reel: Reel) {
        if (!saved.add(reel.id)) saved.remove(reel.id)
    }

    fun likeCount(reel: Reel) = reel.likes + if (isLiked(reel)) 1 else 0
}
