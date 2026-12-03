package com.aoclinic.ui.theme.v2

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class AoColors(
    val background: Color,
    val surface: Color,
    val surface2: Color,
    val tealTint: Color,
    val primary: Color,
    val primaryDark: Color,
    val onPrimary: Color,
    val ink: Color,
    val muted: Color,
    val outline: Color,
    val divider: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val dangerButton: Color,
    val brandHeader: Color,
    val isDark: Boolean
)

val LightAoColors = AoColors(
    background = Color(0xFFF2F7F7),
    surface = Color(0xFFFFFFFF),
    surface2 = Color(0xFFF2F7F7),
    tealTint = Color(0xFFE3F3F2),
    primary = Color(0xFF0E7C7B),
    primaryDark = Color(0xFF0A5C5B),
    onPrimary = Color(0xFFFFFFFF),
    ink = Color(0xFF0F2A2E),
    muted = Color(0xFF5B7478),
    outline = Color(0xFFD3E0E1),
    divider = Color(0xFFE1EAEB),
    success = Color(0xFF1E7F4F),
    successContainer = Color(0xFFE3F5EA),
    warning = Color(0xFF8A5A00),
    warningContainer = Color(0xFFFFF1D0),
    danger = Color(0xFFB42318),
    dangerContainer = Color(0xFFFDF1EF),
    dangerButton = Color(0xFFC8382B),
    brandHeader = Color(0xFF0E7C7B),
    isDark = false
)

val DarkAoColors = AoColors(
    background = Color(0xFF0A1822),
    surface = Color(0xFF12232F),
    surface2 = Color(0xFF1A2F3D),
    tealTint = Color(0xFF16363A),
    primary = Color(0xFF3CC4B9),
    primaryDark = Color(0xFF8EE3DB),
    onPrimary = Color(0xFF00302E),
    ink = Color(0xFFE8F2F2),
    muted = Color(0xFF93AEB2),
    outline = Color(0xFF2A4350),
    divider = Color(0xFF1F3340),
    success = Color(0xFF5FD39A),
    successContainer = Color(0xFF123B2A),
    warning = Color(0xFFF2C14E),
    warningContainer = Color(0xFF3A2E10),
    danger = Color(0xFFFF8A80),
    dangerContainer = Color(0xFF3A1A1A),
    dangerButton = Color(0xFFE5584A),
    brandHeader = Color(0xFF0B5F5E),
    isDark = true
)

val LocalAoColors = staticCompositionLocalOf { LightAoColors }
