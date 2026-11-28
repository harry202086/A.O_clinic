package com.aoclinic.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.theme.BackgroundDark
import com.aoclinic.ui.theme.PrimaryBlue

@Composable
fun ClinicLogo(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(300.dp)
            .background(BackgroundDark), // Deep background like in the image
        contentAlignment = Alignment.Center
    ) {
        // 1. Background Bokeh/Glow Effects
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Soft background glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(PrimaryBlue.copy(alpha = 0.15f), Color.Transparent),
                    center = center,
                    radius = size.width * 0.4f
                )
            )
            
            // Subtle bokeh circles
            drawCircle(
                color = Color.White.copy(alpha = 0.03f),
                radius = 40f,
                center = androidx.compose.ui.geometry.Offset(size.width * 0.2f, size.height * 0.3f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.02f),
                radius = 60f,
                center = androidx.compose.ui.geometry.Offset(size.width * 0.8f, size.height * 0.7f)
            )
        }

        // 2. The Main Blue Ring
        Box(
            modifier = Modifier
                .size(220.dp)
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            PrimaryBlue.copy(alpha = 0.8f),
                            PrimaryBlue.copy(alpha = 0.2f),
                            PrimaryBlue.copy(alpha = 0.8f)
                        )
                    ),
                    shape = CircleShape
                )
                .blur(0.5.dp)
        )

        // 3. The Logo Content (Tooth + AO) with Neon Glow
        Box(
            modifier = Modifier.size(160.dp),
            contentAlignment = Alignment.Center
        ) {
            // Shadow/Glow Layer (Optimized - Drawing path with thicker stroke instead of blur)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val glowColor = PrimaryBlue.copy(alpha = 0.2f)
                
                val paths = getLogoPaths(w, h)
                paths.forEach { path ->
                    drawPath(
                        path = path,
                        color = glowColor,
                        style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // Main White Line Layer
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                
                val paths = getLogoPaths(w, h)
                paths.forEach { path ->
                    drawPath(
                        path = path,
                        color = Color.White,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                
                // Extra Inner Glow for the lines
                paths.forEach { path ->
                    drawPath(
                        path = path,
                        color = PrimaryBlue.copy(alpha = 0.3f),
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }
    }
}

private fun getLogoPaths(w: Float, h: Float): List<Path> {
    // Tooth Path - More accurate to the image
    val toothPath = Path().apply {
        moveTo(w * 0.5f, h * 0.2f)
        // Top left curve
        cubicTo(w * 0.35f, h * 0.15f, w * 0.18f, h * 0.25f, w * 0.22f, h * 0.45f)
        // Left side to root
        cubicTo(w * 0.25f, h * 0.75f, w * 0.42f, h * 0.92f, w * 0.48f, h * 0.82f)
        // Root split
        cubicTo(w * 0.5f, h * 0.78f, w * 0.52f, h * 0.82f, w * 0.55f, h * 0.9f)
        // Right side from root
        cubicTo(w * 0.65f, h * 0.95f, w * 0.82f, h * 0.75f, w * 0.85f, h * 0.45f)
        // Top right curve
        cubicTo(w * 0.88f, h * 0.25f, w * 0.7f, h * 0.15f, w * 0.5f, h * 0.2f)
        close()
    }

    // Letter A
    val pathA = Path().apply {
        moveTo(w * 0.32f, h * 0.62f)
        lineTo(w * 0.48f, h * 0.35f)
        lineTo(w * 0.58f, h * 0.52f)
        // Bar of A
        moveTo(w * 0.38f, h * 0.55f)
        lineTo(w * 0.52f, h * 0.55f)
    }

    // Letter O (partially behind A)
    val pathO = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(
            left = w * 0.52f,
            top = h * 0.42f,
            right = w * 0.78f,
            bottom = h * 0.68f
        ))
    }

    return listOf(toothPath, pathA, pathO)
}
