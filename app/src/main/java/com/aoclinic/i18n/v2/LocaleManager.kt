package com.aoclinic.i18n.v2

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

object LocaleManager {

    /**
     * Switches the application locale using AppCompatDelegate.
     *
     * @param languageTag Language tag such as "en" or "ar".
     */
    fun setLanguage(languageTag: String) {
        val appLocales = LocaleListCompat.forLanguageTags(languageTag)
        AppCompatDelegate.setApplicationLocales(appLocales)
    }

    /**
     * Exposes the current active language tag.
     * If no app-specific locale is set, returns the device's default locale language tag.
     */
    fun getCurrentLanguageTag(): String {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        return if (!appLocales.isEmpty) {
            appLocales[0]?.language ?: Locale.getDefault().language
        } else {
            Locale.getDefault().language
        }
    }
}
