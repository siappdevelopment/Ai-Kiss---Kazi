package com.ai.kiss.videomz.generator.viewmodel

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.ai.kiss.videomz.generator.model.WorkItem
import com.ai.kiss.videomz.generator.repo.ToolRepo
import com.ai.kiss.videomz.generator.repo.ToolRequest
import com.ai.kiss.videomz.generator.repo.WorkRepo
import java.util.concurrent.Executors

enum class GenPhase { RUNNING, FAILED, RESULT }

/**
 * State of the generation flow (progress -> failed / result). It survives rotation, so the
 * progress keeps running. PROTOTYPE: there is no AI backend, so the progress is simulated and a
 * demo file is saved as the result; replace [tick] / [finish] with the real job when it exists.
 */
class GenerationViewModel(app: Application) : AndroidViewModel(app) {

    private val handler = Handler(Looper.getMainLooper())
    private val io = Executors.newCachedThreadPool()

    private val _phase = MutableLiveData(GenPhase.RUNNING)
    val phase: LiveData<GenPhase> = _phase
    private val _progress = MutableLiveData(0)
    val progress: LiveData<Int> = _progress

    var isVideo = true
        private set
    var result: WorkItem? = null

    /** The interstitial between 100% and the result screen was handled (shown, or not available) for this result. */
    var resultAdDone = false
    private var started = false

    /** Why the last API job failed (the server's own message when it sent one). */
    var errorMessage: String? = null
        private set

    /** Set for an API-backed tool; null = the old simulated demo generation. */
    private var tool: ToolRequest? = null

    /** This job's card in My Works (PendingJobs); null when none. */
    private var pendingId: Long? = null

    /** True once the screen is gone: a job that ends now leaves a failed card instead of the failed screen. */
    @Volatile
    private var detached = false

    /** Bumped on every run / cancel so a finished old job can tell it is no longer wanted. */
    private var jobId = 0

    private val tick = object : Runnable {
        override fun run() {
            val current = _progress.value ?: 0
            if (tool != null) {
                // Real job: creep up to 90% while the API works; the job itself completes it
                if (current < (if (tool?.mytrend == true) TREND_HOLD else API_HOLD)) _progress.value = current + 1
                handler.postDelayed(this, if (tool?.mytrend == true) TREND_STEP_MS else API_STEP_MS)
                return
            }
            val next = current + 1
            _progress.value = next
            if (next >= 100) finish() else handler.postDelayed(this, STEP_MS)
        }
    }

    /** My Works opened a finished file: go straight to the result (no job, no generation ad). */
    fun showExisting(item: WorkItem) {
        if (started) return
        started = true
        isVideo = item.isVideo
        result = item
        resultAdDone = true
        _progress.value = 100
        _phase.value = GenPhase.RESULT
    }

    /** Starts once; a rotation (same ViewModel) does not restart a running job. */
    fun startIfNeeded(video: Boolean, toolRequest: ToolRequest? = null) {
        if (started) return
        started = true
        isVideo = video
        tool = toolRequest
        trendPaid = toolRequest?.mytrend == true && toolRequest.cost > 0
        com.ai.kiss.videomz.generator.analytics.Track.generationStart(kindName(), tool?.cost ?: 0)
        run()
    }

    private fun kindName() = tool?.toolId ?: if (isVideo) "video" else "photo"

    /** Retry after a failure: a fresh run from 0%. */
    fun retry() {
        // a mytrend video is paid in the app (the server does not charge it): a failed one was refunded, so a retry pays again
        val t = tool
        if (t?.mytrend == true && t.cost > 0 && !trendPaid) {
            if (!com.ai.kiss.videomz.generator.repo.CreditsRepo.spendLocal(t.cost)) {
                errorMessage = getApplication<Application>().getString(com.ai.kiss.videomz.generator.R.string.tpl_no_credits_title)
                _phase.value = GenPhase.FAILED
                return
            }
            trendPaid = true
        }
        run()
    }

    /** The coins of a mytrend video were taken by the screen before it started. */
    private var trendPaid = false

    private fun refundTrend() {
        val t = tool ?: return
        if (t.mytrend && t.cost > 0 && trendPaid) {
            com.ai.kiss.videomz.generator.repo.CreditsRepo.refundLocal(t.cost)
            trendPaid = false
        }
    }

    private fun run() {
        handler.removeCallbacks(tick)
        result = null
        errorMessage = null
        _progress.value = 0
        resultAdDone = false
        _phase.value = GenPhase.RUNNING
        jobId++
        dropPending()
        if (tool != null) pendingId = com.ai.kiss.videomz.generator.repo.PendingJobs.start(isVideo)
        handler.postDelayed(tick, if (tool?.mytrend == true) TREND_STEP_MS else if (tool != null) API_STEP_MS else STEP_MS)
        tool?.let { runApiJob(it, jobId) }
    }

    private fun dropPending() {
        pendingId?.let { com.ai.kiss.videomz.generator.repo.PendingJobs.remove(it) }
        pendingId = null
    }

    /** Submit -> poll -> download on a background thread; the result is posted back to the UI. */
    private fun runApiJob(request: ToolRequest, id: Int) {
        val context = getApplication<Application>()
        val card = pendingId
        io.execute {
            val saved = runCatching { ToolRepo.generate(context, request, cancelled = { id != jobId }, onProgress = { p ->
                card?.let { com.ai.kiss.videomz.generator.repo.PendingJobs.progress(it, p) }
                // The server's own progress moves the ring ahead of the slow creep (never backwards, never past 95)
                handler.post { if (id == jobId && p.coerceAtMost(95) > (_progress.value ?: 0)) _progress.value = p.coerceAtMost(95) }
            }) }
            handler.post {
                if (id != jobId) {
                    card?.let { com.ai.kiss.videomz.generator.repo.PendingJobs.remove(it) }
                    return@post
                }
                handler.removeCallbacks(tick)
                val item = saved.getOrNull()
                val failure = (saved.exceptionOrNull() as? com.ai.kiss.videomz.generator.api.ApiException)?.message
                if (card != null) {
                    // Finished: the file is already in My Works. Failed while the screen is gone: keep a failed card
                    if (item == null && detached) com.ai.kiss.videomz.generator.repo.PendingJobs.fail(card, failure)
                    else com.ai.kiss.videomz.generator.repo.PendingJobs.remove(card)
                }
                if (item != null) {
                    result = item
                    _progress.value = 100
                    _phase.value = GenPhase.RESULT.also { com.ai.kiss.videomz.generator.analytics.Track.generationResult(kindName(), true) }
                } else {
                    refundTrend()
                    errorMessage = when (val e = saved.exceptionOrNull()) {
                        is com.ai.kiss.videomz.generator.api.ApiException -> e.message
                        is java.io.IOException -> "Please check your internet connection and try again."
                        else -> null
                    }
                    _phase.value = GenPhase.FAILED.also { com.ai.kiss.videomz.generator.analytics.Track.generationResult(kindName(), false) }
                }
            }
        }
    }

    private fun finish() {
        val context = getApplication<Application>()
        val video = isVideo
        io.execute {
            val saved = WorkRepo.saveDemoResult(context, video)
            handler.post {
                // Ignore a result that arrives after Cancel / Retry restarted the flow
                if (_phase.value != GenPhase.RUNNING || (_progress.value ?: 0) < 100) return@post
                result = saved
                _phase.value = (if (saved != null) GenPhase.RESULT else GenPhase.FAILED).also { com.ai.kiss.videomz.generator.analytics.Track.generationResult(kindName(), saved != null) }
            }
        }
    }

    /** Debug aid and the real failure hook: stops the job and shows the failed screen. */
    fun fail() {
        jobId++
        refundTrend()
        handler.removeCallbacks(tick)
        _phase.value = GenPhase.FAILED.also { com.ai.kiss.videomz.generator.analytics.Track.generationResult(kindName(), false) }
    }

    fun cancel() {
        jobId++
        refundTrend()
        dropPending()
        handler.removeCallbacks(tick)
    }

    override fun onCleared() {
        // A running job is NOT cancelled here: "Continue in background" closes the screen but the job
        // goes on, shows as a card in My Works and saves its file when ready.
        detached = true
        handler.removeCallbacks(tick)
        io.shutdown()
    }

    private companion object {
        const val STEP_MS = 80L
        const val API_STEP_MS = 700L
        const val API_HOLD = 90
        // Video job: queue + render takes minutes, so creep slowly up to 60% and let the server's progress do the rest
        const val TREND_STEP_MS = 1500L
        const val TREND_HOLD = 60
    }
}
