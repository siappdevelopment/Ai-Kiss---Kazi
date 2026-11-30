package com.ai.kiss.videomz.generator.repo

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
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

    // Keep in sync with res/xml/locales_config.xml.
    val languages: List<AppLanguage> = listOf(
        AppLanguage("en", "English", "English", "🇺🇸"),
        AppLanguage("en-GB", "English (UK)", "English (UK)", "🇬🇧"),
        AppLanguage("hi", "हिन्दी", "Hindi", "🇮🇳"),
        AppLanguage("ru", "Русский", "Russian", "🇷🇺"),
        AppLanguage("it", "Italiano", "Italian", "🇮🇹"),
        AppLanguage("fr", "Français", "French", "🇫🇷"),
        AppLanguage("es", "Español", "Spanish", "🇪🇸"),
        AppLanguage("ja", "日本語", "Japanese", "🇯🇵"),
        AppLanguage("ko", "한국어", "Korean", "🇰🇷"),
        AppLanguage("af", "Afrikaans", "Afrikaans", "🇿🇦"),
        AppLanguage("de", "Deutsch", "German", "🇩🇪"),
        AppLanguage("el", "Ελληνικά", "Greek", "🇬🇷"),
        AppLanguage("fil", "Filipino", "Filipino", "🇵🇭"),
        AppLanguage("id", "Bahasa Indonesia", "Indonesian", "🇮🇩"),
        AppLanguage("nl", "Nederlands", "Dutch", "🇳🇱"),
        AppLanguage("pt-BR", "Português (Brasil)", "Portuguese (Brazil)", "🇧🇷"),
        AppLanguage("pt-PT", "Português (Portugal)", "Portuguese (Portugal)", "🇵🇹"),
        AppLanguage("th", "ไทย", "Thai", "🇹🇭"),
        AppLanguage("tr", "Türkçe", "Turkish", "🇹🇷"),
        AppLanguage("zh", "中文", "Chinese", "🇨🇳")
    )

    /** Language code currently applied to the app (defaults to English). */
    fun currentCode(): String {
        val locales = AppCompatDelegate.getApplicationLocales()
        val tag = if (locales.isEmpty) null else locales[0]?.toLanguageTag()
        return languages.firstOrNull { it.code.equals(tag, ignoreCase = true) }?.code ?: DEFAULT_CODE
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
