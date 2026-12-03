package com.aoclinic.ui.theme.v2

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.aoclinic.ui.theme.ArabicStrings
import com.aoclinic.ui.theme.EnglishStrings
import com.aoclinic.ui.theme.LocalStrings
import java.util.Locale

@Composable
fun ScreenTheme(
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val uiPrefs = remember(context) { UiPrefs(context) }

    val deviceLanguage = Locale.getDefault().language
    val isArabic = resolveIsArabic(uiPrefs.language, deviceLanguage)

    val isDark = when (uiPrefs.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val appColors = if (isDark) DarkAppColors else LightAppColors
    val strings = if (isArabic) ArabicStrings else EnglishStrings
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = appColors.primary,
            onPrimary = appColors.onPrimary,
            background = appColors.background,
            surface = appColors.surface,
            surfaceVariant = appColors.surfaceAlt,
            onBackground = appColors.text,
            onSurface = appColors.text,
            onSurfaceVariant = appColors.textMuted,
            error = appColors.danger,
            outline = appColors.outline
        )
    } else {
        lightColorScheme(
            primary = appColors.primary,
            onPrimary = appColors.onPrimary,
            background = appColors.background,
            surface = appColors.surface,
            surfaceVariant = appColors.surfaceAlt,
            onBackground = appColors.text,
            onSurface = appColors.text,
            onSurfaceVariant = appColors.textMuted,
            error = appColors.danger,
            outline = appColors.outline
        )
    }

    CompositionLocalProvider(
        LocalAppColors provides appColors,
        LocalLayoutDirection provides layoutDirection,
        LocalStrings provides strings
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
