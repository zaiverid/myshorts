package com.example.utils

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

object LocaleHelper {
    const val LANG_ENGLISH = "en"
    const val LANG_INDONESIAN = "in"

    fun setAppLanguage(languageTag: String) {
        val locales = LocaleListCompat.forLanguageTags(languageTag)
        AppCompatDelegate.setApplicationLocales(locales)
    }

    fun getCurrentLanguageTag(): String {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) {
            return LANG_ENGLISH
        }
        val tag = locales.toLanguageTags()
        return if (tag.startsWith("in") || tag.startsWith("id")) {
            LANG_INDONESIAN
        } else {
            LANG_ENGLISH
        }
    }
}
