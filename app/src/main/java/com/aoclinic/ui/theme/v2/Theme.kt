package com.aoclinic.ui.theme.v2

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.aoclinic.ui.components.v2.SystemBarIcons

object AoTheme {
    val colors: AoColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAoColors.current

    val shapes: AoShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalAoShapes.current

    val spacing: AoSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalAoSpacing.current
}

@Composable
fun AOClinicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val aoColors = if (darkTheme) DarkAoColors else LightAoColors
    SystemBarIcons(lightIcons = aoColors.isDark)

    val materialColorScheme = if (darkTheme) {
        darkColorScheme(
            primary = DarkAoColors.primary,
            onPrimary = DarkAoColors.onPrimary,
            background = DarkAoColors.background,
            surface = DarkAoColors.surface,
            surfaceVariant = DarkAoColors.surface2,
            surfaceContainer = DarkAoColors.surface2,
            surfaceContainerHigh = DarkAoColors.surface2,
            surfaceContainerHighest = DarkAoColors.surface2,
            surfaceContainerLow = DarkAoColors.surface,
            surfaceContainerLowest = DarkAoColors.background,
            surfaceDim = DarkAoColors.surface,
            surfaceBright = DarkAoColors.surface2,
            onBackground = DarkAoColors.ink,
            onSurface = DarkAoColors.ink,
            onSurfaceVariant = DarkAoColors.muted,
            outline = DarkAoColors.outline,
            error = Color(0xFFEF4444)
        )
    } else {
        lightColorScheme(
            primary = LightAoColors.primary,
            onPrimary = LightAoColors.onPrimary,
            background = LightAoColors.background,
            surface = LightAoColors.surface,
            surfaceVariant = LightAoColors.surface2,
            surfaceContainer = LightAoColors.surface2,
            surfaceContainerHigh = LightAoColors.surface2,
            surfaceContainerHighest = LightAoColors.surface2,
            surfaceContainerLow = LightAoColors.surface,
            surfaceContainerLowest = LightAoColors.background,
            surfaceDim = LightAoColors.surface,
            surfaceBright = LightAoColors.surface2,
            onBackground = LightAoColors.ink,
            onSurface = LightAoColors.ink,
            onSurfaceVariant = LightAoColors.muted,
            outline = LightAoColors.outline,
            error = Color(0xFFDC2626)
        )
    }

    CompositionLocalProvider(
        LocalAoColors provides aoColors,
        LocalAoShapes provides AoShapes(),
        LocalAoSpacing provides AoSpacing()
    ) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            typography = MaterialTypography,
            content = content
        )
    }
}
