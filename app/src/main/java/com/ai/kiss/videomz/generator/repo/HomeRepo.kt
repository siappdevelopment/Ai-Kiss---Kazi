package com.ai.kiss.videomz.generator.repo

import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.model.QuickAction
import com.ai.kiss.videomz.generator.model.Template
import com.ai.kiss.videomz.generator.model.TemplateCategory

/**
 * Single source of Home data. The project has no template API yet, so this returns a local list;
 * when the API exists, replace the body of [loadCategories] (it is called off the main thread and
 * may throw, which the ViewModel turns into the error state).
 */
object HomeRepo {

    val quickActions: List<QuickAction> = listOf(
        QuickAction("text_to_video", R.string.home_quick_text_to_video, R.drawable.ic_quick_text_video),
        QuickAction("image_to_video", R.string.home_quick_image_to_video, R.drawable.ic_quick_image_video),
        QuickAction("ai_photo", R.string.home_quick_ai_photo, R.drawable.ic_quick_photo)
    )

    /** Blocking call: run it on a background thread. */
    fun loadCategories(): List<TemplateCategory> = listOf(
        category("kissing_video", "Kissing video", "French Kiss", "Kiss", "Hug"),
        category("romantic_moments", "Romantic Moments", "Ride", "Soak", "Elevate"),
        category("clothes_changer", "Clothes Changer", "Style 1", "Style 2", "Style 3"),
        category("dance", "Dance", "Shake", "Twist", "Sway"),
        category("hairstyle", "Hairstyle Transformations", "Fluffy", "Bangs"),
        category("style", "Style", "Ghibli", "Toonix", "Figure"),
        category("kiss_me", "Kiss me", "Kiss me"),
        category("animate_photos", "AI Animate Photos", "Live Photo")
    )

    private fun category(id: String, title: String, vararg names: String) = TemplateCategory(
        id = id,
        title = title,
        templates = names.map { Template(id = "${id}_$it", name = it) }
    )
}
