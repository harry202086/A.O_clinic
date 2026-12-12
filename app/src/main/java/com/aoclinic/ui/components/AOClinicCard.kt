package com.aoclinic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun AOClinicCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    accentColor: Color = Color.Transparent,
    containerColor: Color = LocalAppColors.current.surfaceAlt,
    borderBrush: androidx.compose.ui.graphics.Brush? = null,
    padding: androidx.compose.ui.unit.Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(ShapeCard)
            .background(containerColor)
            .then(
                if (borderBrush != null) Modifier.border(1.dp, borderBrush, ShapeCard)
                else Modifier.border(1.dp, LocalAppColors.current.outline, ShapeCard)
            )
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            )
    ) {
        // Subtle inner shadow / highlight at the top
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(LocalAppColors.current.surfaceAlt.copy(alpha = 0.04f))
        )
        
        Row(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(padding)
            ) {
                content()
            }
        }

        if (accentColor != Color.Transparent) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .align(Alignment.CenterEnd)
                    .background(accentColor)
            )
        }
    }
}
