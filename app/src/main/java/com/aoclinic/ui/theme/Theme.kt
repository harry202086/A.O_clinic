package com.aoclinic.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import com.aoclinic.ui.components.v2.SystemBarIcons
import com.aoclinic.ui.theme.v2.LocalAppColors

private val DarkColorScheme = darkColorScheme(
    primary            = Cyan,
    onPrimary          = Color(0xFF000000),
    primaryContainer   = CyanDim,
    secondary          = Green,
    onSecondary        = Color(0xFF000000),
    secondaryContainer = GreenDim,
    tertiary           = Purple,
    background         = Ink,
    surface            = Layer1,
    surfaceVariant     = Layer2,
    onBackground       = TextPrimary,
    onSurface          = TextPrimary,
    onSurfaceVariant   = TextSecondary,
    error              = Red,
    outline            = Edge,
    outlineVariant     = Edge2,
)

// Composition Local for strings
val LocalStrings = compositionLocalOf { EnglishStrings }

/**
 * Global accessor for strings outside of Composable context.
 * Default is English, updated by AOClinicTheme.
 */
var GlobalStrings: AppStrings = EnglishStrings

@Composable
fun AOClinicTheme(
    isArabic: Boolean = false,
    content: @Composable () -> Unit
) {
    val strings = if (isArabic) ArabicStrings else EnglishStrings
    GlobalStrings = strings
    val view = LocalView.current
    val appColors = LocalAppColors.current
    val isDark = appColors.background.luminance() < 0.5f

    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window
            window?.let {
                it.statusBarColor = appColors.background.toArgb()
                it.navigationBarColor = appColors.background.toArgb()
            }
        }
    }
    SystemBarIcons(lightIcons = isDark)

    CompositionLocalProvider(LocalStrings provides strings) {
        MaterialTheme(
            colorScheme = DarkColorScheme,
            typography  = getAppTypography(isArabic),
            shapes      = AppShapes,
            content     = content
        )
    }
}

// Usage in any screen: val L = LocalStrings.current
private fun Context.findActivity(): Activity? {
    var c = this; while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }; return null
}
