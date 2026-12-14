package com.ai.kiss.videomz.generator.repo

import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.api.MyTrendApi
import com.ai.kiss.videomz.generator.api.RemoteTemplate
import com.ai.kiss.videomz.generator.model.HeroBanner
import com.ai.kiss.videomz.generator.model.QuickAction
import com.ai.kiss.videomz.generator.model.Template
import com.ai.kiss.videomz.generator.model.TemplateCategory

/**
 * Single source of Home data: the template rows come only from GET /api/mytrend/templates (no demo data).
 * [loadCategories] is called off the main thread and throws when the API gives nothing, which the ViewModel
 * turns into the error state (message + Retry).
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

    /** Home rows built from the last load (empty before any load). Safe on the main thread. */
    fun cachedCategories(): List<TemplateCategory> = cached.orEmpty()

    /**
     * Blocking call: run it on a background thread. The kissing / romantic video rows come from
     * GET /api/mytrend/templates. No answer or an empty list = an exception (Home shows its error + Retry).
     */
    fun loadCategories(): List<TemplateCategory> {
        val remote = MyTrendApi.templates()
        if (remote.isEmpty()) throw IllegalStateException("No templates from the server")
        return remoteCategories(remote).also { cached = it }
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
}
