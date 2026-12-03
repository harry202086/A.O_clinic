package com.aoclinic.ui.components.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.theme.v2.AoTheme

enum class AoPillTone {
    Success,
    Warning,
    Info,
    Neutral
}

@Composable
fun AoPill(
    text: String,
    modifier: Modifier = Modifier,
    tone: AoPillTone = AoPillTone.Neutral,
    icon: ImageVector? = null
) {
    val (bgColor, textColor) = when (tone) {
        AoPillTone.Success -> AoTheme.colors.successContainer to AoTheme.colors.success
        AoPillTone.Warning -> AoTheme.colors.warningContainer to AoTheme.colors.warning
        AoPillTone.Info -> AoTheme.colors.tealTint to AoTheme.colors.primary
        AoPillTone.Neutral -> AoTheme.colors.surface2 to AoTheme.colors.ink
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(AoTheme.shapes.chip)
            .background(bgColor)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = textColor
        )
    }
}
