package com.aoclinic.ui.theme.v2

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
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
            onBackground = DarkAoColors.ink,
            onSurface = DarkAoColors.ink,
            outline = DarkAoColors.outline,
            error = DarkAoColors.danger
        )
    } else {
        lightColorScheme(
            primary = LightAoColors.primary,
            onPrimary = LightAoColors.onPrimary,
            background = LightAoColors.background,
            surface = LightAoColors.surface,
            onBackground = LightAoColors.ink,
            onSurface = LightAoColors.ink,
            outline = LightAoColors.outline,
            error = LightAoColors.danger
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
