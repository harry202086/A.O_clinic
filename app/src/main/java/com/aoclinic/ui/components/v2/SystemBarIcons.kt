package com.aoclinic.ui.components.v2

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat

private fun luminance(color: Color): Float = color.luminance()

@Composable
fun SystemBarIcons(
    barColor: Color,
    navBarColor: Color = barColor
) {
    val lightIcons = luminance(barColor) < 0.5f
    val isLightNavBars = luminance(navBarColor) >= 0.5f
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowInsetsControllerCompat(window, view)
                insetsController.isAppearanceLightStatusBars = !lightIcons
                insetsController.isAppearanceLightNavigationBars = isLightNavBars
            }
        }
        DisposableEffect(view, barColor, navBarColor) {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowInsetsControllerCompat(window, view)
                insetsController.isAppearanceLightStatusBars = !lightIcons
                insetsController.isAppearanceLightNavigationBars = isLightNavBars
            }
            onDispose { }
        }
    }
}

@Composable
fun SystemBarIcons(lightIcons: Boolean) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowInsetsControllerCompat(window, view)
                insetsController.isAppearanceLightStatusBars = !lightIcons
            }
        }
        DisposableEffect(view, lightIcons) {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowInsetsControllerCompat(window, view)
                insetsController.isAppearanceLightStatusBars = !lightIcons
            }
            onDispose { }
        }
    }
}
