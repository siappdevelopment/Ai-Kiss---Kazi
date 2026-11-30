package com.ai.kiss.videomz.generator.viewmodel

import androidx.lifecycle.ViewModel
import com.ai.kiss.videomz.generator.model.AppLanguage
import com.ai.kiss.videomz.generator.repo.LanguageRepo

/** Holds selection + search state so it survives configuration changes. */
class LanguageViewModel : ViewModel() {

    var selectedCode: String = LanguageRepo.currentCode()
    var query: String = ""

    fun filtered(): List<AppLanguage> {
        val q = query.trim()
        if (q.isEmpty()) return LanguageRepo.languages
        return LanguageRepo.languages.filter {
            it.nativeName.contains(q, ignoreCase = true) || it.englishName.contains(q, ignoreCase = true)
        }
    }
}
