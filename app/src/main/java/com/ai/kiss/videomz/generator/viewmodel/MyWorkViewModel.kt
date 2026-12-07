package com.ai.kiss.videomz.generator.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.model.MyWorkUiState
import com.ai.kiss.videomz.generator.model.WorkItem
import com.ai.kiss.videomz.generator.repo.WorkRepo
import java.util.concurrent.Executors

/**
 * Loads the saved creations from disk. The first load shows the spinner; later [refresh] calls
 * (when the tab becomes visible again) update the list silently. Overlapping loads are ignored.
 */
class MyWorkViewModel(application: Application) : AndroidViewModel(application) {

    private val executor = Executors.newSingleThreadExecutor()
    private val _state = MutableLiveData<MyWorkUiState>()
    val state: LiveData<MyWorkUiState> = _state

    /** One-shot message (string resource) for a toast; the fragment clears it with [messageShown]. */
    private val _message = MutableLiveData<Int?>()
    val message: LiveData<Int?> = _message

    fun messageShown() {
        _message.value = null
    }

    /** Copies the creation to the public gallery off the main thread and reports the result. */
    fun download(item: WorkItem) {
        executor.execute {
            val ok = WorkRepo.saveToGallery(getApplication(), item)
            _message.postValue(if (ok) R.string.my_works_downloaded else R.string.my_works_download_failed)
        }
    }

    @Volatile
    private var loading = false

    init {
        load(silent = false)
    }

    /** Selected filter chip (kept across rotation): FILTER_ALL, FILTER_VIDEOS or FILTER_PHOTOS. */
    var filter: Int = FILTER_ALL

    /** Deletes the file off the main thread, then reloads the list silently. */
    fun delete(item: WorkItem) {
        executor.execute {
            WorkRepo.delete(item)
            loading = false
            load(silent = true)
        }
    }

    fun refresh() = load(silent = true)

    fun retry() = load(silent = false)

    private fun load(silent: Boolean) {
        if (loading) return
        loading = true
        if (!silent) _state.value = MyWorkUiState.Loading
        executor.execute {
            val result = try {
                WorkRepo.seedSamplesIfDebug(getApplication())
                val works = WorkRepo.listWorks(getApplication())
                if (works.isEmpty()) MyWorkUiState.Empty else MyWorkUiState.Success(works)
            } catch (e: Exception) {
                MyWorkUiState.Error
            }
            _state.postValue(result)
            loading = false
        }
    }

    override fun onCleared() {
        executor.shutdownNow()
    }

    companion object {
        const val FILTER_ALL = 0
        const val FILTER_VIDEOS = 1
        const val FILTER_PHOTOS = 2
    }
}
