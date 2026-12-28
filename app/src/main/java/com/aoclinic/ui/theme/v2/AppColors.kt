package com.aoclinic.ui.theme.v2

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class AppColors(
    val background: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val primary: Color,
    val onPrimary: Color,
    val text: Color,
    val textMuted: Color,
    val success: Color,
    val warning: Color,
    val warningStrong: Color,
    val danger: Color,
    val outline: Color,
    val chipNeutral: Color,
    val brandHeader: Color
)

val LightAppColors = AppColors(
    background   = Color(0xFFF3F7F6),
    surface      = Color(0xFFFFFFFF),
    surfaceAlt   = Color(0xFFE9F1EF),
    primary      = Color(0xFF0F766E),
    onPrimary    = Color(0xFFFFFFFF),
    text         = Color(0xFF10302C),
    textMuted    = Color(0xFF5F7774),
    success      = Color(0xFF15803D),
    warning      = Color(0xFFB45309),
    warningStrong = Color(0xFF92400E),
    danger       = Color(0xFFB42318),
    outline      = Color(0xFFD5E2DF),
    chipNeutral  = Color(0xFFE6EEEC),
    brandHeader  = Color(0xFF0F766E)
)

val DarkAppColors = AppColors(
    background   = Color(0xFF05090F),
    surface      = Color(0xFF0F1828),
    surfaceAlt   = Color(0xFF141F34),
    primary      = Color(0xFF2DD4BF),
    onPrimary    = Color(0xFF042F2A),
    text         = Color(0xFFE6F2F0),
    textMuted    = Color(0xFF9DB5B1),
    success      = Color(0xFF4ADE80),
    warning      = Color(0xFFFBBF24),
    warningStrong = Color(0xFFF59E0B),
    danger       = Color(0xFFF87171),
    outline      = Color(0xFF2A4440),
    chipNeutral  = Color(0xFF1F3835),
    brandHeader  = Color(0xFF0B5F5E)
)

val LocalAppColors = staticCompositionLocalOf { LightAppColors }
