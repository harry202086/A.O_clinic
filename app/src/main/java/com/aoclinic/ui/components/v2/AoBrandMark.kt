package com.aoclinic.ui.components.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.theme.v2.LocalAppColors

enum class AoBrandMarkVariant {
    Primary,
    Inverted
}

fun toothIcon(toothColor: Color): ImageVector {
    return ImageVector.Builder(
        name = "Tooth",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(toothColor),
            pathFillType = PathFillType.NonZero
        ) {
            moveTo(12f, 2f)
            curveTo(9.5f, 2f, 7.5f, 3f, 6f, 3f)
            curveTo(4f, 3f, 2.5f, 4.5f, 2.5f, 7.5f)
            curveTo(2.5f, 10f, 3.5f, 12f, 4.5f, 14.5f)
            curveTo(5.5f, 17f, 5.5f, 22f, 8f, 22f)
            curveTo(10f, 22f, 10f, 17f, 12f, 17f)
            curveTo(14f, 17f, 14f, 22f, 16f, 22f)
            curveTo(18.5f, 22f, 18.5f, 17f, 19.5f, 14.5f)
            curveTo(20.5f, 12f, 21.5f, 10f, 21.5f, 7.5f)
            curveTo(21.5f, 4.5f, 20f, 3f, 18f, 3f)
            curveTo(16.5f, 3f, 14.5f, 2f, 12f, 2f)
            close()
        }
    }.build()
}

@Composable
fun AoBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    variant: AoBrandMarkVariant = AoBrandMarkVariant.Primary
) {
    val colors = LocalAppColors.current
    val (bgColor, toothColor) = when (variant) {
        AoBrandMarkVariant.Primary -> colors.primary to Color.White
        AoBrandMarkVariant.Inverted -> Color.White to colors.primary
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = toothIcon(toothColor),
            contentDescription = null,
            tint = toothColor,
            modifier = Modifier.size(size * 0.57f)
        )
    }
}
