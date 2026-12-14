package com.ai.kiss.videomz.generator.model

/** One reel of the Reels tab: an API template (mytrend) with its real preview video. */
data class Reel(
    val id: String,
    val name: String,
    val category: String,
    /** The template behind the reel (preview video url, photo slots...); Remix opens it. */
    val template: Template,
    val likes: Int = 0,
    val shares: Int = 0
) {
    val videoUrl: String? get() = template.videoUrl
}
