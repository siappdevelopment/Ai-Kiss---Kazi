package com.ai.kiss.videomz.generator.model

import androidx.annotation.DrawableRes

/**
 * A language the app can be shown in. [code] is a BCP-47 tag and must match res/xml/locales_config.xml;
 * [flagRes] is the flat round flag drawable shown in the list.
 */
data class AppLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String,
    @DrawableRes val flagRes: Int
)
