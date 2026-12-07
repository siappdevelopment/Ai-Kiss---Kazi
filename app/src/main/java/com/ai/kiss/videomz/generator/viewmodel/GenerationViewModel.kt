package com.ai.kiss.videomz.generator.viewmodel

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.ai.kiss.videomz.generator.model.WorkItem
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
    private val io = Executors.newSingleThreadExecutor()

    private val _phase = MutableLiveData(GenPhase.RUNNING)
    val phase: LiveData<GenPhase> = _phase
    private val _progress = MutableLiveData(0)
    val progress: LiveData<Int> = _progress

    var isVideo = true
        private set
    var result: WorkItem? = null
        private set
    private var started = false

    private val tick = object : Runnable {
        override fun run() {
            val next = (_progress.value ?: 0) + 1
            _progress.value = next
            if (next >= 100) finish() else handler.postDelayed(this, STEP_MS)
        }
    }

    /** Starts once; a rotation (same ViewModel) does not restart a running job. */
    fun startIfNeeded(video: Boolean) {
        if (started) return
        started = true
        isVideo = video
        run()
    }

    /** Retry after a failure: a fresh run from 0%. */
    fun retry() {
        run()
    }

    private fun run() {
        handler.removeCallbacks(tick)
        result = null
        _progress.value = 0
        _phase.value = GenPhase.RUNNING
        handler.postDelayed(tick, STEP_MS)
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
                _phase.value = if (saved != null) GenPhase.RESULT else GenPhase.FAILED
            }
        }
    }

    /** Debug aid and the real failure hook: stops the job and shows the failed screen. */
    fun fail() {
        handler.removeCallbacks(tick)
        _phase.value = GenPhase.FAILED
    }

    fun cancel() {
        handler.removeCallbacks(tick)
    }

    override fun onCleared() {
        handler.removeCallbacks(tick)
        io.shutdown()
    }

    private companion object {
        const val STEP_MS = 80L
    }
}
