package com.aoclinic.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.aoclinic.ui.theme.v2.LocalAppColors
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString

@Serializable
data class DrawPath(
    val points: List<Point>,
    val color: Int,
    val strokeWidth: Float
)

@Serializable
data class Point(val x: Float, val y: Float)

@Composable
fun AnnotationCanvas(
    modifier: Modifier = Modifier,
    initialPathsJson: String? = null,
    onPathsChanged: (String) -> Unit,
    strokeColor: Color = LocalAppColors.current.danger,
    strokeWidth: Float = 5f,
    isEnabled: Boolean = true
) {
    val json = remember { Json { ignoreUnknownKeys = true } }
    var currentPathPoints = remember { mutableStateListOf<Offset>() }
    val paths = remember { 
        val list = mutableStateListOf<DrawPath>()
        initialPathsJson?.let {
            try {
                val decoded = json.decodeFromString<List<DrawPath>>(it)
                list.addAll(decoded)
            } catch (e: Exception) {}
        }
        list
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(isEnabled) {
                if (!isEnabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset ->
                        currentPathPoints.add(offset)
                    },
                    onDrag = { change, _ ->
                        currentPathPoints.add(change.position)
                    },
                    onDragEnd = {
                        if (currentPathPoints.isNotEmpty()) {
                            val newPath = DrawPath(
                                points = currentPathPoints.map { Point(it.x, it.y) },
                                color = strokeColor.value.toInt(),
                                strokeWidth = strokeWidth
                            )
                            paths.add(newPath)
                            currentPathPoints.clear()
                            onPathsChanged(json.encodeToString(paths.toList()))
                        }
                    }
                )
            }
    ) {
        // Draw existing paths
        paths.forEach { drawPath ->
            val path = Path().apply {
                drawPath.points.forEachIndexed { index, point ->
                    if (index == 0) moveTo(point.x, point.y)
                    else lineTo(point.x, point.y)
                }
            }
            drawPath(
                path = path,
                color = Color(drawPath.color.toULong()),
                style = Stroke(width = drawPath.strokeWidth, cap = StrokeCap.Round)
            )
        }

        // Draw current path being dragged
        if (currentPathPoints.isNotEmpty()) {
            val path = Path().apply {
                currentPathPoints.forEachIndexed { index, offset ->
                    if (index == 0) moveTo(offset.x, offset.y)
                    else lineTo(offset.x, offset.y)
                }
            }
            drawPath(
                path = path,
                color = strokeColor,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
    }
}
