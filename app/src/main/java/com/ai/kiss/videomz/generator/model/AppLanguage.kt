package com.ai.kiss.videomz.generator.model

/** A language the app can be shown in. [code] is a BCP-47 tag and must match res/xml/locales_config.xml. */
data class AppLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String,
    val flag: String
)
