package com.ai.kiss.videomz.generator.repo

import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.model.HeroBanner
import com.ai.kiss.videomz.generator.model.QuickAction
import com.ai.kiss.videomz.generator.model.Template
import com.ai.kiss.videomz.generator.model.TemplateCategory

/**
 * Single source of Home data. For now this is DEMO data (the same categories and templates as the
 * design); there is no template API yet. When it exists, replace the body of [loadCategories]
 * (it is called off the main thread and may throw, which the ViewModel turns into the error state).
 */
object HomeRepo {

    val heroBanners: List<HeroBanner> = listOf(
        HeroBanner(R.string.home_hero_1_title, R.string.home_hero_1_desc),
        HeroBanner(R.string.home_hero_2_title, R.string.home_hero_2_desc),
        HeroBanner(R.string.home_hero_3_title, R.string.home_hero_3_desc)
    )

    val quickActions: List<QuickAction> = listOf(
        QuickAction("text_to_video", R.string.home_quick_text_to_video, R.drawable.ic_d_type),
        QuickAction("image_to_video", R.string.home_quick_image_to_video, R.drawable.ic_d_video),
        QuickAction("ai_photo", R.string.home_quick_ai_photo, R.drawable.ic_d_camera)
    )

    /** Blocking call: run it on a background thread. */
    fun loadCategories(): List<TemplateCategory> = listOf(
        category("kissing_videos", "Kissing Videos", video = true,
            "French Kiss", "Sweet Kiss", "Hug", "Forehead Kiss", "Cheek Kiss", "Sunset Kiss"),
        category("romantic_moments", "Romantic Moments", video = true,
            "Ride", "Soak", "Elevate", "Romantic Date", "Sunset Together", "Wedding Moments"),
        category("clothes_changer", "Clothes Changer", video = false,
            "Casual Style", "Formal Look", "Party Outfit", "Wedding Look", "Street Fashion", "Luxury Style"),
        category("dance", "Dance", video = true,
            "Shake", "Twist", "Sway", "Freestyle", "Couple Dance", "Slow Dance"),
        category("hairstyle", "Hairstyle Transformations", video = false,
            "Fluffy", "Bangs", "Curly Hair", "Long Hair", "Short Hair", "Wavy Hair"),
        category("creative_styles", "Creative Styles", video = false,
            "Storybook Illustration", "Toonix", "Figure", "Anime", "Comic Art", "Cinematic Portrait"),
        category("kiss_me", "Kiss Me", video = true,
            "Kiss Me", "Cheek Kiss", "Romantic Surprise"),
        category("animate_photos", "AI Animate Photos", video = true,
            "Live Photo", "Old Memories", "Smile Animation", "Moving Portrait")
    )

    /** Every third template of a category is PRO, like in the design. */
    private fun category(id: String, title: String, video: Boolean, vararg names: String) = TemplateCategory(
        id = id,
        title = title,
        templates = names.mapIndexed { index, name ->
            Template(id = "${id}_$index", name = name, isPro = index % 3 == 2, isVideo = video)
        }
    )
}
