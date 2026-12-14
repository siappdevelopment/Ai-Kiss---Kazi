package com.ai.kiss.videomz.generator.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.ai.kiss.videomz.generator.model.HomeItem
import com.ai.kiss.videomz.generator.model.HomeUiState
import com.ai.kiss.videomz.generator.repo.HomeRepo
import java.util.concurrent.Executors

/**
 * Loads Home data once and keeps it across configuration changes, so rotating the screen or
 * returning to it never repeats the load. [load] ignores calls while a load is running.
 */
class HomeViewModel : ViewModel() {

    private val executor = Executors.newSingleThreadExecutor()
    private val _state = MutableLiveData<HomeUiState>()
    val state: LiveData<HomeUiState> = _state

    @Volatile
    private var loading = false

    init {
        load()
    }

    fun load() {
        if (loading) return
        loading = true
        _state.value = HomeUiState.Loading
        executor.execute {
            val result = try {
                // Categories without templates are not shown at all
                val categories = HomeRepo.loadCategories().filter { it.templates.isNotEmpty() }
                if (categories.isEmpty()) {
                    HomeUiState.Empty
                } else {
                    val items = buildList<HomeItem> {
                        add(HomeItem.Header)
                        // all tools switched off in "AI_Tools": no slider at all
                        HomeRepo.visibleHeroBanners().takeIf { it.isNotEmpty() }?.let { add(HomeItem.Hero(it)) }
                        categories.forEach { add(HomeItem.Category(it)) }
                    }
                    HomeUiState.Success(items)
                }
            } catch (e: Exception) {
                HomeUiState.Error
            }
            _state.postValue(result)
            loading = false
        }
    }

    override fun onCleared() {
        executor.shutdownNow()
    }
}
