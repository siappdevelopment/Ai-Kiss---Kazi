package com.ai.kiss.videomz.generator.model

/** One saved creation (a generated image or video file). */
data class WorkItem(
    val path: String,
    val isVideo: Boolean,
    val createdAt: Long
)

/** What the My Works screen is currently showing. */
sealed interface MyWorkUiState {
    data object Loading : MyWorkUiState
    data class Success(val works: List<WorkItem>) : MyWorkUiState
    data object Empty : MyWorkUiState
    data object Error : MyWorkUiState
}
