package com.aoclinic.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.ui.theme.v2.LocalAppColors
import androidx.compose.material.ripple.rememberRipple

/**
 * AO Clinic Unified Design System - Pure Glass Edition
 * Laws: No Material Surfaces, No System Shadows, Absolute Transparency.
 */

object GlassDesign {
    val SurfaceColor = Color(0x12FFFFFF)
    val SurfaceColorLight = Color(0x0DFFFFFF)
    val PrimaryGlow = PrimaryBlue.copy(alpha = 0.08f)
    val SecondaryGlow = Color(0xFF8B5CF6).copy(alpha = 0.05f)
    
    val CardCornerRadius = 24.dp
    val RowCornerRadius = 16.dp
    val ButtonCornerRadius = 18.dp

    // Normalized Spacing & Touch Tokens
    val Spacing4 = 4.dp
    val Spacing8 = 8.dp
    val Spacing12 = 12.dp
    val Spacing16 = 16.dp
    val Spacing20 = 20.dp
    val Spacing24 = 24.dp
    val Spacing32 = 32.dp
    val MinTouchTarget = 48.dp
}

@Composable
fun GlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    // High-Performance Static Background
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LocalAppColors.current.background)
    ) {
        // We use a single Box with a pre-computed gradient to avoid Canvas overhead
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        0.0f to GlassDesign.PrimaryGlow,
                        1.0f to Color.Transparent,
                        center = Offset(1200f, 0f),
                        radius = 1500f
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        0.0f to GlassDesign.SecondaryGlow,
                        1.0f to Color.Transparent,
                        center = Offset(0f, 2000f),
                        radius = 1500f
                    )
                )
        )
        content()
    }
}

@Composable
fun AOClinicRow(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = GlassDesign.SurfaceColorLight,
    border: BorderStroke? = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(GlassDesign.RowCornerRadius)
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    )
                } else Modifier
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            content()
        }
    }
}

/**
 * Pure Typography: AOClinicText
 * Law: BasicText + Platform Style to eliminate all implicit boxes/padding.
 */
@Composable
fun AOClinicText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color? = null,
    fontWeight: FontWeight? = null,
    fontSize: Int? = null,
    isTitle: Boolean = false,
    textAlign: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Start,
    style: TextStyle = LocalTextStyle.current,
    maxLines: Int = Int.MAX_VALUE
) {
    val finalColor = color ?: if (isTitle) LocalAppColors.current.text else (if (style.color != Color.Unspecified) style.color else LocalAppColors.current.text)
    val finalFontWeight = fontWeight ?: if (isTitle) FontWeight.Bold else style.fontWeight ?: FontWeight.Normal
    val finalSize = fontSize?.sp ?: if (isTitle) 18.sp else if (style.fontSize != TextUnit.Unspecified) style.fontSize else 14.sp
    
    val pureStyle = style.merge(TextStyle(
        fontFamily = CairoFont,
        fontWeight = finalFontWeight,
        fontSize = finalSize,
        color = finalColor,
        textAlign = textAlign,
        background = Color.Transparent,
        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
    ))

    BasicText(
        text = text,
        modifier = modifier,
        style = pureStyle,
        maxLines = maxLines
    )
}

/**
 * Semantic and Specialized Colors for the AO Clinic Brand.
 */
object AOColors {
    // Brand Palette
    val Primary = Color(0xFF6366F1)
    val Secondary = Color(0xFF94A3B8)
    val Tertiary = Color(0xFFF59E0B)

    // Financial Semantics
    val MoneyPositive = Color(0xFF10B981) // Success/Income
    val MoneyNegative = Color(0xFFEF4444) // Debt/Refund/Expense
    val MoneyNeutral = Color(0xFF3B82F6)  // Wallet/Payments
    val MoneyWarning = Color(0xFFF59E0B)  // Pending/Overdue

    // Status Semantics
    val Success = Color(0xFF10B981)
    val Warning = Color(0xFFF59E0B)
    val Error = Color(0xFFEF4444)
    val Info = Color(0xFF3B82F6)

    // Background & Surface Helpers (For Dark Theme emphasis)
    val SurfaceDark = Color(0xFF0F172A)
    val SurfaceGlass = Color(0xFF1E293B).copy(alpha = 0.7f)
    val BorderLight = Color(0xFFFFFFFF).copy(alpha = 0.08f)

    val DialogBackground = Color(0xFF1E293B)
    val ScaffoldBackground = Color(0xFF070B14)
    val AccentBlue = Color(0xFF38BDF8)
    val AccentPink = Color(0xFFEC4899)
    val AccentPurple = Color(0xFF8B5CF6)
    val DeepDark = Color(0xFF0C1828)
    val TextTertiary = Color(0xFF3A5070)
    val Gold = Color(0xFFFBBF24)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AOClinicTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default,
    readOnly: Boolean = false,
    textColor: Color? = null,
    labelColor: Color? = null,
    borderColor: Color? = null
) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = LocalAppColors.current.surfaceAlt,
        border = BorderStroke(0.5.dp, borderColor ?: MaterialTheme.colorScheme.outline)
    ) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            readOnly = readOnly,
            label = { Text(label, color = labelColor ?: Color.White.copy(0.6f)) },
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedTextColor = textColor ?: Color.White,
                unfocusedTextColor = textColor ?: Color.White,
                cursorColor = PrimaryBlue,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent
            )
        )
    }
}
