package com.ai.kiss.videomz.generator.repo

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData

/** One generation that is still running (or just failed) while its screen may already be closed. */
data class PendingJob(
    val id: Long,
    val isVideo: Boolean,
    val startedAt: Long,
    /** Server-reported progress 0..100; 0 = not known yet (queued). */
    val progress: Int = 0,
    val failed: Boolean = false,
    val message: String? = null
)

/**
 * What My Works shows as "processing" cards. The generation itself runs in GenerationViewModel's
 * thread, which keeps going after "Continue in background"; this registry only mirrors it. When a
 * job ends, the finished file is already in My Works, so the card is simply removed (My Works
 * reloads its list). A job that fails while nobody watches stays as a failed card until dismissed.
 * Lives in memory only: a killed app process loses the cards (the server job is not resumed).
 */
object PendingJobs {
    private val lock = Any()
    private var nextId = 1L
    private var items = listOf<PendingJob>()
    private val _jobs = MutableLiveData<List<PendingJob>>(emptyList())
    val jobs: LiveData<List<PendingJob>> = _jobs

    fun start(isVideo: Boolean): Long = synchronized(lock) {
        val id = nextId++
        items = items + PendingJob(id, isVideo, System.currentTimeMillis())
        publish()
        id
    }

    fun progress(id: Long, percent: Int) = change(id) { it.copy(progress = percent.coerceIn(0, 100)) }

    fun fail(id: Long, message: String?) = change(id) { it.copy(failed = true, message = message) }

    fun remove(id: Long) = synchronized(lock) {
        items = items.filter { it.id != id }
        publish()
    }

    private fun change(id: Long, f: (PendingJob) -> PendingJob) = synchronized(lock) {
        items = items.map { if (it.id == id) f(it) else it }
        publish()
    }

    private fun publish() = _jobs.postValue(items)
}
