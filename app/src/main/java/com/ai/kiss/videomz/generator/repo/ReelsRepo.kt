package com.ai.kiss.videomz.generator.repo

import com.ai.kiss.videomz.generator.model.Reel

/**
 * Source of the Reels tab: the photo templates Home shows (GET /api/images), one page per photo (no demo data). Blocking: run it off the main thread; it throws when the API gives nothing.
 */
object ReelsRepo {
    fun load(): List<Reel> {
        return HomeRepo.loadCategories().flatMap { c ->
            c.templates.filter { !it.thumbnailUrl.isNullOrBlank() }.map { Reel(it.id, it.name, c.title, it, likes = randomLikes(it.id)) }
        }
    }

    /** A like count for the reel: random-looking, but the same number every time for the same reel (seeded by its id). */
    private fun randomLikes(id: String): Int = kotlin.random.Random(id.hashCode().toLong()).nextInt(800, 98_000)
}
