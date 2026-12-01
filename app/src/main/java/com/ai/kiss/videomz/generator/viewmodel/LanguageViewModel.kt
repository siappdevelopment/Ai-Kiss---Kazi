package com.ai.kiss.videomz.generator.viewmodel

import androidx.lifecycle.ViewModel
import com.ai.kiss.videomz.generator.model.AppLanguage
import com.ai.kiss.videomz.generator.repo.LanguageRepo

/** Holds selection + search state so it survives configuration changes. */
class LanguageViewModel : ViewModel() {

    var selectedCode: String = LanguageRepo.currentCode()
    var query: String = ""

    /** Language matching the device language, shown first and tagged "Suggested". */
    val suggestedCode: String? = LanguageRepo.suggestedCode()

    fun filtered(): List<AppLanguage> {
        val q = query.trim()
        if (q.isEmpty()) {
            val all = LanguageRepo.languages
            val suggested = all.firstOrNull { it.code == suggestedCode } ?: return all
            return listOf(suggested) + all.filter { it !== suggested }
        }
        return LanguageRepo.languages.filter {
            it.nativeName.contains(q, ignoreCase = true) || it.englishName.contains(q, ignoreCase = true)
        }
    }
}
