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
        private set
    private var started = false

    /** Why the last API job failed (the server's own message when it sent one). */
    var errorMessage: String? = null
        private set

    /** Set for an API-backed tool; null = the old simulated demo generation. */
    private var tool: ToolRequest? = null

    /** Bumped on every run / cancel so a finished old job can tell it is no longer wanted. */
    private var jobId = 0

    private val tick = object : Runnable {
        override fun run() {
            val current = _progress.value ?: 0
            if (tool != null) {
                // Real job: creep up to 90% while the API works; the job itself completes it
                if (current < API_HOLD) _progress.value = current + 1
                handler.postDelayed(this, API_STEP_MS)
                return
            }
            val next = current + 1
            _progress.value = next
            if (next >= 100) finish() else handler.postDelayed(this, STEP_MS)
        }
    }

    /** Starts once; a rotation (same ViewModel) does not restart a running job. */
    fun startIfNeeded(video: Boolean, toolRequest: ToolRequest? = null) {
        if (started) return
        started = true
        isVideo = video
        tool = toolRequest
        com.ai.kiss.videomz.generator.analytics.Track.generationStart(kindName(), tool?.cost ?: 0)
        run()
    }

    private fun kindName() = tool?.toolId ?: if (isVideo) "video" else "photo"

    /** Retry after a failure: a fresh run from 0%. */
    fun retry() {
        run()
    }

    private fun run() {
        handler.removeCallbacks(tick)
        result = null
        errorMessage = null
        _progress.value = 0
        _phase.value = GenPhase.RUNNING
        jobId++
        handler.postDelayed(tick, if (tool != null) API_STEP_MS else STEP_MS)
        tool?.let { runApiJob(it, jobId) }
    }

    /** Submit -> poll -> download on a background thread; the result is posted back to the UI. */
    private fun runApiJob(request: ToolRequest, id: Int) {
        val context = getApplication<Application>()
        io.execute {
            val saved = runCatching { ToolRepo.generate(context, request, cancelled = { id != jobId }) }
            handler.post {
                if (id != jobId) return@post
                handler.removeCallbacks(tick)
                val item = saved.getOrNull()
                if (item != null) {
                    result = item
                    _progress.value = 100
                    _phase.value = GenPhase.RESULT.also { com.ai.kiss.videomz.generator.analytics.Track.generationResult(kindName(), true) }
                } else {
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
        handler.removeCallbacks(tick)
        _phase.value = GenPhase.FAILED.also { com.ai.kiss.videomz.generator.analytics.Track.generationResult(kindName(), false) }
    }

    fun cancel() {
        jobId++
        handler.removeCallbacks(tick)
    }

    override fun onCleared() {
        handler.removeCallbacks(tick)
        io.shutdown()
    }

    private companion object {
        const val STEP_MS = 80L
        const val API_STEP_MS = 700L
        const val API_HOLD = 90
    }
}
