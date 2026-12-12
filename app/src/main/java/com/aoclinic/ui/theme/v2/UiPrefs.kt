package com.aoclinic.ui.theme.v2

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.staticCompositionLocalOf

enum class AppLanguage {
    SYSTEM,
    AR,
    EN
}

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

val LocalThemeMode = staticCompositionLocalOf { ThemeMode.DARK }
val LocalThemeModeSetter = staticCompositionLocalOf<(ThemeMode) -> Unit> { {} }

fun resolveIsArabic(lang: AppLanguage, deviceLanguage: String): Boolean {
    return when (lang) {
        AppLanguage.SYSTEM -> deviceLanguage.lowercase().startsWith("ar")
        AppLanguage.AR -> true
        AppLanguage.EN -> false
    }
}

class UiPrefs(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("ui_prefs", Context.MODE_PRIVATE)

    var language: AppLanguage
        get() {
            val name = prefs.getString(KEY_LANGUAGE, AppLanguage.SYSTEM.name) ?: AppLanguage.SYSTEM.name
            return try { AppLanguage.valueOf(name) } catch (_: Exception) { AppLanguage.SYSTEM }
        }
        set(value) {
            prefs.edit().putString(KEY_LANGUAGE, value.name).apply()
        }

    var themeMode: ThemeMode
        get() {
            val name = prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.name) ?: ThemeMode.DARK.name
            return try { ThemeMode.valueOf(name) } catch (_: Exception) { ThemeMode.DARK }
        }
        set(value) {
            prefs.edit().putString(KEY_THEME_MODE, value.name).apply()
        }

    companion object {
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_THEME_MODE = "theme_mode"
    }
}
