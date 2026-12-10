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
        HeroBanner(R.string.ai_tool_butt, R.string.ai_tool_butt_sub, R.string.ai_tool_butt),
        HeroBanner(R.string.ai_tool_try_on, R.string.ai_tool_try_on_sub, R.string.ai_tool_try_on),
        HeroBanner(R.string.ai_tool_breast, R.string.ai_tool_breast_sub, R.string.ai_tool_breast),
        HeroBanner(R.string.ai_tool_lip, R.string.ai_tool_lip_sub, R.string.ai_tool_lip),
        HeroBanner(R.string.ai_tool_gloss, R.string.ai_tool_gloss_sub, R.string.ai_tool_gloss),
        HeroBanner(R.string.ai_tool_waist, R.string.ai_tool_waist_sub, R.string.ai_tool_waist)
    )

    val quickActions: List<QuickAction> = listOf(
        QuickAction("text_to_video", R.string.home_quick_text_to_video, R.drawable.ic_d_type),
        QuickAction("image_to_video", R.string.home_quick_image_to_video, R.drawable.ic_d_video),
        QuickAction("ai_photo", R.string.home_quick_ai_photo, R.drawable.ic_d_camera)
    )

    /** Blocking call: run it on a background thread. */
    fun loadCategories(): List<TemplateCategory> = listOf(
        category("kissing_videos", "Kissing Videos", video = true, two = true,
            "French Kiss", "Sweet Kiss", "Hug", "Forehead Kiss", "Cheek Kiss", "Sunset Kiss"),
        category("romantic_moments", "Romantic Moments", video = true, two = true,
            "Ride", "Soak", "Elevate", "Romantic Date", "Sunset Together", "Wedding Moments"),
        category("clothes_changer", "Clothes Changer", video = false, two = false,
            "Casual Style", "Formal Look", "Party Outfit", "Wedding Look", "Street Fashion", "Luxury Style"),
        category("dance", "Dance", video = true, two = false,
            "Shake", "Twist", "Sway", "Freestyle", "Couple Dance", "Slow Dance"),
        category("hairstyle", "Hairstyle Transformations", video = false, two = false,
            "Fluffy", "Bangs", "Curly Hair", "Long Hair", "Short Hair", "Wavy Hair"),
        category("creative_styles", "Creative Styles", video = false, two = false,
            "Storybook Illustration", "Toonix", "Figure", "Anime", "Comic Art", "Cinematic Portrait"),
        category("kiss_me", "Kiss Me", video = true, two = true,
            "Kiss Me", "Cheek Kiss", "Romantic Surprise"),
        category("animate_photos", "AI Animate Photos", video = true, two = false,
            "Live Photo", "Old Memories", "Smile Animation", "Moving Portrait")
    )

    /** Template images that exist in the design (the others keep the placeholder). */
    private val THUMBS = mapOf(
        "French Kiss" to R.drawable.tpl_french_kiss, "Sweet Kiss" to R.drawable.tpl_sweet_kiss,
        "Hug" to R.drawable.tpl_hug, "Cheek Kiss" to R.drawable.tpl_kissme,
        "Ride" to R.drawable.tpl_ride, "Soak" to R.drawable.tpl_soak, "Elevate" to R.drawable.tpl_elevate,
        "Casual Style" to R.drawable.tpl_casual, "Formal Look" to R.drawable.tpl_formal,
        "Street Fashion" to R.drawable.tpl_party, "Shake" to R.drawable.tpl_shake,
        "Twist" to R.drawable.tpl_twist, "Sway" to R.drawable.tpl_sway, "Fluffy" to R.drawable.tpl_fluffy,
        "Bangs" to R.drawable.tpl_bangs, "Storybook Illustration" to R.drawable.tpl_ghibli,
        "Toonix" to R.drawable.tpl_toonix, "Figure" to R.drawable.tpl_figure,
        "Kiss Me" to R.drawable.tpl_kissme, "Live Photo" to R.drawable.tpl_livephoto
    )

    /** Every third template of a category is PRO, like in the design. */
    private fun category(
        id: String, title: String, video: Boolean, two: Boolean = false, vararg names: String
    ) = TemplateCategory(
        id = id,
        title = title,
        templates = names.mapIndexed { index, name ->
            Template(
                id = "${id}_$index", name = name, isPro = index % 3 == 2, isVideo = video,
                thumbRes = THUMBS[name] ?: 0, twoPhotos = two
            )
        }
    )
}
