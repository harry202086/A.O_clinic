package com.aoclinic.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun GlassyContainer(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(LocalAppColors.current.surfaceAlt.copy(alpha = 0.03f))
            .border(
                BorderStroke(
                    0.5.dp,
                    Brush.verticalGradient(
                        listOf(
                            LocalAppColors.current.surfaceAlt.copy(alpha = 0.15f),
                            LocalAppColors.current.surfaceAlt.copy(alpha = 0.05f)
                        )
                    )
                ),
                RoundedCornerShape(28.dp)
            )
    ) {
        // Optional: Add a subtle blur if supported/desired. 
        // Note: Real backdrop blur requires Android 12+ or specialized shaders.
        // For compatibility, we use a slightly more opaque background.
        content()
    }
}
