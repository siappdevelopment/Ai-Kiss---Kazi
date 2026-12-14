package com.ai.kiss.videomz.generator.repo

import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.api.MyTrendApi
import com.ai.kiss.videomz.generator.api.RemoteTemplate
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
        HeroBanner(R.string.ai_tool_butt, R.string.ai_tool_butt_sub, R.string.ai_tool_butt, R.drawable.buttt, 0.35f),
        HeroBanner(R.string.ai_tool_try_on, R.string.ai_tool_try_on_sub, R.string.ai_tool_try_on, R.drawable.clothes, 0.3f),
        HeroBanner(R.string.ai_tool_breast, R.string.ai_tool_breast_sub, R.string.ai_tool_breast,R.drawable.breast, 0.3f),
        HeroBanner(R.string.ai_tool_lip, R.string.ai_tool_lip_sub, R.string.ai_tool_lip, R.drawable.lip, 0.45f),
        HeroBanner(R.string.ai_tool_gloss, R.string.ai_tool_gloss_sub, R.string.ai_tool_gloss, R.drawable.redlip, 0.4f),
        HeroBanner(R.string.ai_tool_waist, R.string.ai_tool_waist_sub, R.string.ai_tool_waist, R.drawable.butt, 0.3f)
    )

    /** The slides the Home slider shows: Remote Config "AI_Tools" (normal_user / paid_user) switches a tool off here as in the AI Tool tab. */
    fun visibleHeroBanners(): List<HeroBanner> {
        val cfg = runCatching { com.ai.kiss.videomz.generator.ads.AdRemoteConfig.getInstance() }.getOrNull() ?: return heroBanners
        val keys = mapOf(
            R.string.ai_tool_butt to "butt_enhancement",
            R.string.ai_tool_try_on to "try_on_clothes_pro",
            R.string.ai_tool_breast to "breast_expansion",
            R.string.ai_tool_lip to "lip_bite_expressions",
            R.string.ai_tool_gloss to "red_lip_gloss",
            R.string.ai_tool_waist to "waist_slimming"
        )
        return heroBanners.filter { b -> keys[b.toolRes]?.let { cfg.aiToolVisible(it) } ?: true }
    }

    val quickActions: List<QuickAction> = listOf(
        QuickAction("text_to_video", R.string.home_quick_text_to_video, R.drawable.ic_d_type),
        QuickAction("image_to_video", R.string.home_quick_image_to_video, R.drawable.ic_d_video),
        QuickAction("ai_photo", R.string.home_quick_ai_photo, R.drawable.ic_d_camera)
    )

    /** Last result of [loadCategories]; the category screen reads it without touching the network. */
    @Volatile
    private var cached: List<TemplateCategory>? = null

    /** Home rows built from the last load (or the demo rows before any load). Safe on the main thread. */
    fun cachedCategories(): List<TemplateCategory> = cached ?: demoCategories()

    /**
     * Blocking call: run it on a background thread. The kissing / romantic video rows come from
     * GET /api/mytrend/templates; when that fails the demo rows stay, so Home is never empty.
     */
    fun loadCategories(): List<TemplateCategory> {
        val remote = runCatching { MyTrendApi.templates() }.getOrNull().orEmpty()
        val demo = demoCategories()
        val result = if (remote.isEmpty()) demo else remoteCategories(remote) + demo.filter { it.id !in REPLACED }
        cached = result
        return result
    }

    /** Groups the API templates by their category (one row when the API sends none). */
    private fun remoteCategories(list: List<RemoteTemplate>): List<TemplateCategory> =
        list.groupBy { it.category?.trim().orEmpty() }.entries.mapIndexed { i, (name, items) ->
            TemplateCategory(
                id = "mytrend_$i",
                title = name,
                titleRes = if (name.isEmpty()) R.string.home_trend_title else 0,
                templates = items.map {
                    Template(
                        id = it.id, name = it.name, thumbnailUrl = it.thumbUrl, videoUrl = it.videoUrl,
                        isVideo = true, twoPhotos = it.twoPhotos, remote = true, slotLabels = it.slotLabels,
                        // The API has no preview yet (preview_url is null): use a kiss picture of the design, stable per template
                        thumbRes = if (it.thumbUrl == null && it.videoUrl == null) KISS_THUMBS[kotlin.math.abs(it.id.hashCode()) % KISS_THUMBS.size] else 0
                    )
                }
            )
        }

    private val KISS_THUMBS = intArrayOf(
        R.drawable.tpl_french_kiss, R.drawable.tpl_sweet_kiss, R.drawable.tpl_kissme,
        R.drawable.tpl_hug, R.drawable.tpl_ride, R.drawable.tpl_soak, R.drawable.tpl_elevate
    )

    /** Demo rows that the API rows replace. */
    private val REPLACED = setOf("kissing_videos", "romantic_moments", "kiss_me")

    private fun demoCategories(): List<TemplateCategory> = listOf(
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
