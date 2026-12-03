package com.aoclinic.ui.components.v2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.theme.v2.AoTheme

@Composable
fun AoCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = AoTheme.shapes.card,
        colors = CardDefaults.cardColors(
            containerColor = AoTheme.colors.surface
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (AoTheme.colors.isDark) 0.dp else 2.dp
        ),
        border = if (AoTheme.colors.isDark) BorderStroke(1.dp, AoTheme.colors.outline) else null,
        modifier = modifier,
        content = content
    )
}
