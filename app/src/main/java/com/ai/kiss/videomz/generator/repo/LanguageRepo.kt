package com.ai.kiss.videomz.generator.repo

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.model.AppLanguage

/**
 * Single place for language handling: the supported list, the current language and applying a
 * new one. Uses AppCompat per-app locales (persisted by AppCompat; see AppLocalesMetadataHolderService
 * in the manifest), so no custom context wrapper is needed.
 */
object LanguageRepo {

    private const val PREFS = "language_prefs"
    private const val KEY_CHOSEN = "language_chosen"
    const val DEFAULT_CODE = "en"

    // Keep in sync with res/xml/locales_config.xml. Flags are the flat round drawables res/drawable/flag_*.
    val languages: List<AppLanguage> = listOf(
        AppLanguage("en", "English", "English", R.drawable.flag_us),
        AppLanguage("en-GB", "English (UK)", "English (UK)", R.drawable.flag_gb),
        AppLanguage("hi", "हिन्दी", "Hindi", R.drawable.flag_in),
        AppLanguage("ru", "Русский", "Russian", R.drawable.flag_ru),
        AppLanguage("it", "Italiano", "Italian", R.drawable.flag_it),
        AppLanguage("fr", "Français", "French", R.drawable.flag_fr),
        AppLanguage("es", "Español", "Spanish", R.drawable.flag_es),
        AppLanguage("ja", "日本語", "Japanese", R.drawable.flag_jp),
        AppLanguage("ko", "한국어", "Korean", R.drawable.flag_kr),
        AppLanguage("af", "Afrikaans", "Afrikaans", R.drawable.flag_za),
        AppLanguage("de", "Deutsch", "German", R.drawable.flag_de),
        AppLanguage("el", "Ελληνικά", "Greek", R.drawable.flag_gr),
        AppLanguage("fil", "Filipino", "Filipino", R.drawable.flag_ph),
        AppLanguage("id", "Bahasa Indonesia", "Indonesian", R.drawable.flag_id),
        AppLanguage("nl", "Nederlands", "Dutch", R.drawable.flag_nl),
        AppLanguage("pt-BR", "Português (Brasil)", "Portuguese (Brazil)", R.drawable.flag_br),
        AppLanguage("pt-PT", "Português (Portugal)", "Portuguese (Portugal)", R.drawable.flag_pt),
        AppLanguage("th", "ไทย", "Thai", R.drawable.flag_th),
        AppLanguage("tr", "Türkçe", "Turkish", R.drawable.flag_tr),
        AppLanguage("zh", "中文", "Chinese", R.drawable.flag_cn)
    )

    /** Language code currently applied to the app (defaults to English). */
    fun currentCode(): String {
        val locales = AppCompatDelegate.getApplicationLocales()
        val tag = if (locales.isEmpty) null else locales[0]?.toLanguageTag()
        return languages.firstOrNull { it.code.equals(tag, ignoreCase = true) }?.code ?: DEFAULT_CODE
    }

    /**
     * The supported language that best matches the device language (exact tag first, then same
     * language), or null when the device language is not supported. Shown as "Suggested".
     */
    fun suggestedCode(): String? {
        val device = java.util.Locale.getDefault()
        val tag = device.toLanguageTag()
        return languages.firstOrNull { it.code.equals(tag, ignoreCase = true) }?.code
            ?: languages.firstOrNull { it.code.substringBefore('-').equals(device.language, ignoreCase = true) }?.code
    }

    fun apply(code: String) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(code))
    }

    fun isLanguageChosen(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_CHOSEN, false)

    fun markLanguageChosen(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_CHOSEN, true).apply()
    }
}
