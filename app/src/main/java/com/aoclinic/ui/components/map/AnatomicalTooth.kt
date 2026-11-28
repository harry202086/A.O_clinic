package com.aoclinic.ui.components.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.R
import com.aoclinic.domain.UnitRole
import com.aoclinic.ui.theme.AOColors
import com.aoclinic.ui.theme.Cyan
import com.aoclinic.ui.theme.Gold
import com.aoclinic.ui.theme.MonoStyle
import com.aoclinic.ui.theme.TextSecondary

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AnatomicalTooth(
    state: ToothVisualState,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    width: Dp = 19.dp,
    height: Dp = 34.dp,
    modifier: Modifier = Modifier
) {
    val isUpper = state.orientation == ToothOrientation.MAXILLARY_UPPER
    val shadowGlow = AOColors.AccentBlue.copy(alpha = 0.4f)

    val toothDrawableRes = when (state.anatomyType) {
        ToothAnatomyType.INCISOR -> R.drawable.ic_tooth_incisor
        ToothAnatomyType.CANINE -> R.drawable.ic_tooth_canine
        ToothAnatomyType.PREMOLAR -> R.drawable.ic_tooth_premolar
        ToothAnatomyType.MOLAR -> R.drawable.ic_tooth_molar
    }

    val toothColor = if (isSelected) Cyan else if (state.isMissing) Color.Red.copy(alpha = 0.3f) else state.borderColor

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .then(
                if (isSelected) Modifier.shadow(8.dp, RoundedCornerShape(6.dp), spotColor = shadowGlow, ambientColor = shadowGlow)
                else Modifier
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 1.dp)
    ) {
        // Upper Tooth: Tooth Number at Top
        if (isUpper) {
            Text(
                text = if (state.toothNumber > 50) (state.toothNumber % 10).toString() else (state.toothNumber % 10).toString(),
                fontSize = 8.sp,
                style = MonoStyle,
                color = if (isSelected) Cyan else TextSecondary,
                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
        }

        // Anatomical Tooth Container
        Box(
            modifier = Modifier
                .size(width = width, height = height)
                .clip(RoundedCornerShape(4.dp))
                .background(if (isSelected) Cyan.copy(alpha = 0.25f) else Color.Transparent)
                .border(
                    width = if (isSelected) 1.5.dp else 0.5.dp,
                    color = if (isSelected) Cyan else Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(4.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            // Vector Drawable Tooth Image
            Image(
                painter = painterResource(id = toothDrawableRes),
                contentDescription = "Tooth #${state.toothNumber}",
                colorFilter = ColorFilter.tint(toothColor),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.dp)
                    .graphicsLayer {
                        rotationX = if (isUpper) 0f else 180f
                    }
            )

            // Canvas for Clinical Overlays (Surface Facets, Crown Caps, Missing Cross-out, RPD Markers)
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawClinicalOverlays(
                    width = size.width,
                    height = size.height,
                    state = state
                )
            }

            // Unit Role Indicator Badge (Abutment / Pontic)
            if (state.unitRole != null) {
                val roleLabel = when (state.unitRole) {
                    UnitRole.ABUTMENT -> "A"
                    UnitRole.PONTIC -> "P"
                    UnitRole.CANTILEVER -> "C"
                }
                Box(
                    modifier = Modifier
                        .align(if (isUpper) Alignment.BottomCenter else Alignment.TopCenter)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (state.unitRole == UnitRole.PONTIC) Gold else Cyan),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = roleLabel,
                        fontSize = 6.sp,
                        color = Color.Black,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            // Planned Badge Indicator
            if (state.badgeLabel != null && state.unitRole == null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(Color.Yellow.copy(alpha = 0.8f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = state.badgeLabel,
                        fontSize = 6.sp,
                        color = Color.Black,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }

        // Lower Tooth: Tooth Number at Bottom
        if (!isUpper) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (state.toothNumber > 50) (state.toothNumber % 10).toString() else (state.toothNumber % 10).toString(),
                fontSize = 8.sp,
                style = MonoStyle,
                color = if (isSelected) Cyan else TextSecondary,
                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold
            )
        }
    }
}

private fun DrawScope.drawClinicalOverlays(
    width: Float,
    height: Float,
    state: ToothVisualState
) {
    // Crown Cap for Crowned / Abutment tooth
    if (state.isCrowned) {
        val capRect = Rect(left = width * 0.2f, top = height * 0.25f, right = width * 0.8f, bottom = height * 0.75f)
        drawRoundRect(
            color = Color(0xFFFBBF24).copy(alpha = 0.3f),
            topLeft = Offset(capRect.left, capRect.top),
            size = Size(capRect.width, capRect.height),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f),
            style = Fill
        )
        drawRoundRect(
            color = Color(0xFFFBBF24),
            topLeft = Offset(capRect.left, capRect.top),
            size = Size(capRect.width, capRect.height),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f),
            style = Stroke(width = 1.5f)
        )
    }

    // Surface Facet Highlights (M, O, D, B, L)
    if (state.surfaces.isNotEmpty()) {
        val facetColor = Color(0xFF00E5A0).copy(alpha = 0.7f)
        if ("O" in state.surfaces || "I" in state.surfaces) {
            drawCircle(
                color = facetColor,
                radius = width * 0.15f,
                center = Offset(width * 0.5f, height * 0.5f)
            )
        }
        if ("M" in state.surfaces) {
            drawRect(
                color = facetColor,
                topLeft = Offset(width * 0.15f, height * 0.3f),
                size = Size(width * 0.2f, height * 0.4f)
            )
        }
        if ("D" in state.surfaces) {
            drawRect(
                color = facetColor,
                topLeft = Offset(width * 0.65f, height * 0.3f),
                size = Size(width * 0.2f, height * 0.4f)
            )
        }
    }

    // Missing Tooth Cross-out
    if (state.isMissing) {
        drawLine(
            color = Color.Red,
            start = Offset(width * 0.15f, height * 0.15f),
            end = Offset(width * 0.85f, height * 0.85f),
            strokeWidth = 2f
        )
        drawLine(
            color = Color.Red,
            start = Offset(width * 0.85f, height * 0.15f),
            end = Offset(width * 0.15f, height * 0.85f),
            strokeWidth = 2f
        )
    }

    // Clasp / Rest Markers for RPD
    if (state.isClaspTooth) {
        drawCircle(
            color = Color(0xFFFBBF24),
            radius = width * 0.12f,
            center = Offset(width * 0.2f, height * 0.2f),
            style = Stroke(width = 2f)
        )
    }
    if (state.isRestTooth) {
        drawRect(
            color = Color(0xFFFBBF24),
            topLeft = Offset(width * 0.35f, height * 0.2f),
            size = Size(width * 0.3f, height * 0.2f),
            style = Fill
        )
    }
}
