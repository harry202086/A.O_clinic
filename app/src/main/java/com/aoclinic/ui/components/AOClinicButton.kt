package com.aoclinic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors

enum class ButtonVariant { PRIMARY, SUCCESS, DANGER, GHOST }

@Composable
fun AOClinicButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.PRIMARY,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    fillWidth: Boolean = true
) {
    val shape = ShapeButton
    
    val backgroundBrush = when (variant) {
        ButtonVariant.PRIMARY -> Brush.horizontalGradient(listOf(Cyan, Purple))
        ButtonVariant.SUCCESS -> Brush.horizontalGradient(listOf(Green, Cyan))
        else -> null
    }
    
    val backgroundColor = when (variant) {
        ButtonVariant.DANGER -> LocalAppColors.current.danger.copy(alpha = 0.08f)
        ButtonVariant.GHOST -> Color.Transparent
        else -> Color.Transparent
    }
    
    val contentColor = when (variant) {
        ButtonVariant.PRIMARY, ButtonVariant.SUCCESS -> Color.Black
        ButtonVariant.DANGER -> LocalAppColors.current.danger
        ButtonVariant.GHOST -> LocalAppColors.current.textMuted
    }
    
    val borderColor = when (variant) {
        ButtonVariant.DANGER -> LocalAppColors.current.danger
        ButtonVariant.GHOST -> LocalAppColors.current.outline
        else -> Color.Transparent
    }

    Surface(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .height(54.dp)
            .then(
                if (variant == ButtonVariant.PRIMARY && enabled) 
                    Modifier.shadow(8.dp, shape, ambientColor = LocalAppColors.current.primary, spotColor = LocalAppColors.current.primary)
                else Modifier
            ),
        shape = shape,
        color = backgroundColor,
        border = if (borderColor != Color.Transparent) androidx.compose.foundation.BorderStroke(1.dp, borderColor) else null
    ) {
        Box(
            modifier = Modifier
                .then(if (fillWidth) Modifier.fillMaxSize() else Modifier.fillMaxHeight().padding(horizontal = 16.dp))
                .then(if (backgroundBrush != null) Modifier.background(backgroundBrush) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = contentColor,
                    strokeWidth = 2.dp
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (icon != null) {
                        Icon(icon, null, tint = contentColor, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = text,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = contentColor
                        )
                    )
                }
            }
        }
    }
}
