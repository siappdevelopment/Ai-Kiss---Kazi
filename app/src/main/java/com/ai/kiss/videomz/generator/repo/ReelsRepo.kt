package com.ai.kiss.videomz.generator.repo

import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.model.Reel

/**
 * Source of the Reels tab. DEMO data (the same reels as the design); there is no reels API yet.
 * When it exists, replace [reels] with a loaded list.
 */
object ReelsRepo {

    val reels: List<Reel> = listOf(
        reel("french_kiss", "French Kiss", "Kissing Videos", R.drawable.tpl_french_kiss, true, true, 38, 24),
        reel("soak", "Soak", "Romantic Moments", R.drawable.tpl_soak, true, true, 45, 27),
        reel("casual", "Casual Style", "Clothes Changer", R.drawable.tpl_casual, false, false, 31, 12),
        reel("shake", "Shake", "Dance", R.drawable.tpl_shake, true, false, 52, 19),
        reel("fluffy", "Fluffy", "Hairstyle Transformations", R.drawable.tpl_fluffy, false, false, 27, 9),
        reel("toonix", "Toonix", "Creative Styles", R.drawable.tpl_toonix, false, false, 64, 31),
        reel("sweet_kiss", "Sweet Kiss", "Kissing Videos", R.drawable.tpl_sweet_kiss, true, true, 41, 22),
        reel("elevate", "Elevate", "Romantic Moments", R.drawable.tpl_elevate, true, true, 36, 15)
    )

    private fun reel(
        id: String, name: String, category: String, thumb: Int,
        video: Boolean, two: Boolean, likes: Int, shares: Int
    ) = Reel(id, name, category, thumb, video, two, likes, shares)
}
