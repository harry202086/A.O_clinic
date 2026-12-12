package com.aoclinic.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import com.aoclinic.ui.components.v2.SystemBarIcons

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
    surfaceDim         = Layer1,
    surfaceBright      = Layer2,
    surfaceContainerLowest = Ink,
    surfaceContainerLow  = Deep,
    surfaceContainer     = Layer1,
    surfaceContainerHigh = Layer2,
    surfaceContainerHighest = Layer3,
    onBackground       = TextPrimary,
    onSurface          = TextPrimary,
    onSurfaceVariant   = TextSecondary,
    error              = Color(0xFFFF8A80),
    outline            = Edge,
    outlineVariant     = Edge2,
)

private val LightColorScheme = lightColorScheme(
    primary            = Cyan,
    onPrimary          = Color(0xFF06232B),
    primaryContainer   = CyanDim,
    secondary          = Green,
    onSecondary        = Color(0xFF000000),
    secondaryContainer = GreenDim,
    tertiary           = Purple,
    background         = Color(0xFFF2F7F7),
    surface            = Color(0xFFFFFFFF),
    surfaceVariant     = Color(0xFFE9F1EF),
    surfaceDim         = Color(0xFFD9E5E3),
    surfaceBright      = Color(0xFFF2F7F7),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow  = Color(0xFFF3F7F6),
    surfaceContainer     = Color(0xFFE9F1EF),
    surfaceContainerHigh = Color(0xFFE2EBE9),
    surfaceContainerHighest = Color(0xFFDDE6E4),
    onBackground       = Color(0xFF10302C),
    onSurface          = Color(0xFF10302C),
    onSurfaceVariant   = Color(0xFF5F7774),
    error              = Color(0xFFB42318),
    outline            = EdgeOnLight,
    outlineVariant     = Edge2OnLight,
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
    isDark: Boolean = false,
    content: @Composable () -> Unit
) {
    val strings = if (isArabic) ArabicStrings else EnglishStrings
    GlobalStrings = strings
    val view = LocalView.current
    val barColor = if (isDark) Ink else Color(0xFFF2F7F7)
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window
            window?.let {
                it.statusBarColor = barColor.toArgb()
                it.navigationBarColor = barColor.toArgb()
            }
        }
    }
    SystemBarIcons(barColor = barColor, navBarColor = barColor)

    CompositionLocalProvider(LocalStrings provides strings) {
        MaterialTheme(
            colorScheme = if (isDark) DarkColorScheme else LightColorScheme,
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
