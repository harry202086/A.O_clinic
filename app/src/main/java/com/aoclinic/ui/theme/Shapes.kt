package com.aoclinic.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small      = RoundedCornerShape(10.dp),
    medium     = RoundedCornerShape(14.dp),
    large      = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

val ShapeCard   = RoundedCornerShape(16.dp)
val ShapeButton = RoundedCornerShape(14.dp)
val ShapeChip   = RoundedCornerShape(20.dp)
val ShapeSheet  = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
val ShapeAvatar = RoundedCornerShape(13.dp)
val ShapeInput  = RoundedCornerShape(12.dp)
