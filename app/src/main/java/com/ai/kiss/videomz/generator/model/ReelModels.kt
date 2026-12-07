package com.ai.kiss.videomz.generator.model

import androidx.annotation.DrawableRes

/** One reel of the Reels tab: a template showcase with its counters. */
data class Reel(
    val id: String,
    val name: String,
    val category: String,
    @DrawableRes val thumbRes: Int,
    val isVideo: Boolean,
    val twoPhotos: Boolean,
    val likes: Int,
    val shares: Int
)
