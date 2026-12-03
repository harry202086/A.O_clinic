package com.aoclinic.ui.theme.v2

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class AoShapes(
    val input: RoundedCornerShape = RoundedCornerShape(14.dp),
    val button: RoundedCornerShape = RoundedCornerShape(14.dp),
    val card: RoundedCornerShape = RoundedCornerShape(20.dp),
    val bigHeaderBottom: RoundedCornerShape = RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp),
    val chip: RoundedCornerShape = RoundedCornerShape(10.dp)
)

val LocalAoShapes = staticCompositionLocalOf { AoShapes() }

@Immutable
data class AoSpacing(
    val xxs: Dp = 4.dp,
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 24.dp,
    val xl: Dp = 32.dp
)

val LocalAoSpacing = staticCompositionLocalOf { AoSpacing() }
