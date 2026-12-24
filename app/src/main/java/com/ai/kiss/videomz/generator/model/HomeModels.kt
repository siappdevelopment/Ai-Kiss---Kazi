package com.ai.kiss.videomz.generator.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

/** One template card. [thumbnailUrl] is for a future image loader; until then a placeholder is shown. */
data class Template(
    val id: String,
    val name: String,
    val thumbnailUrl: String? = null,
    /** Shows the PRO badge on the card. */
    val isPro: Boolean = false,
    /** Shows the play badge on the card. */
    val isVideo: Boolean = false,
    /** Real preview image (drawable) when the design has one for this template; 0 = use the placeholder. */
    @DrawableRes val thumbRes: Int = 0,
    /** The template needs two photos (couple) instead of one. */
    val twoPhotos: Boolean = false,
    /** Preview video url of an API template (mytrend). */
    val videoUrl: String? = null,
    /** True for a template from the free mytrend API: real generation, no coins. */
    val remote: Boolean = false,
    /** Who goes in each photo slot ("Person on the left"...), from the API. */
    val slotLabels: List<String> = emptyList(),
    /** Still-image template of GET /api/images: the generate endpoint (null for the other kinds). */
    val endpoint: String? = null,
    /** Coin cost from the API (0 = use the screen's default). */
    val cost: Int = 0,
    /** Extra form fields the API lists for this template (style_title, style_desc, ...). */
    val apiFields: List<String> = emptyList()
)

/** A named group of templates shown as one horizontal row. */
data class TemplateCategory(
    val id: String,
    val title: String,
    val templates: List<Template>,
    /** Title string used when [title] is empty (API rows without a category name). */
    @StringRes val titleRes: Int = 0
)

/** The three big action tiles at the top of Home. */
data class QuickAction(
    val id: String,
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int
)

/** One slide of the hero banner. */
data class HeroBanner(
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    /** The AI tool this slide opens (its title string); 0 = none. */
    @StringRes val toolRes: Int = 0,
    /** Photo behind the slide (0 = the plain hero background) and the height point (0..1) kept in view. */
    @DrawableRes val photoRes: Int = 0,
    val focusY: Float = 0.35f
)

/** Rows of the outer (vertical) Home list. */
sealed interface HomeItem {
    val key: String

    /** Logo + title, credits chip and the premium (crown) button. */
    data object Header : HomeItem {
        override val key: String = "header"
    }

    data class Hero(val banners: List<HeroBanner>) : HomeItem {
        override val key: String = "hero"
    }

    data class QuickActions(val actions: List<QuickAction>) : HomeItem {
        override val key: String = "quick_actions"
    }

    data class Category(val category: TemplateCategory) : HomeItem {
        override val key: String = "category_${category.id}"
    }
}

/** What the Home screen is currently showing. */
sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Success(val items: List<HomeItem>) : HomeUiState
    data object Empty : HomeUiState
    data object Error : HomeUiState
}
