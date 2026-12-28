/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.utils
import metrolist.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource


import androidx.compose.ui.Modifier
// DESKTOP: cache gradient Brushes across frames instead of allocating Brush + List on every draw.
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp

fun Modifier.fadingEdge(
    left: Dp? = null,
    top: Dp? = null,
    right: Dp? = null,
    bottom: Dp? = null,
) = graphicsLayer(alpha = 0.99f)
    .drawWithCache {
        val topBrush = top?.let {
            Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.Black),
                startY = 0f,
                endY = it.toPx(),
            )
        }
        val bottomBrush = bottom?.let {
            Brush.verticalGradient(
                colors = listOf(Color.Black, Color.Transparent),
                startY = size.height - it.toPx(),
                endY = size.height,
            )
        }
        val leftBrush = left?.let {
            Brush.horizontalGradient(
                colors = listOf(Color.Black, Color.Transparent),
                startX = 0f,
                endX = it.toPx(),
            )
        }
        val rightBrush = right?.let {
            Brush.horizontalGradient(
                colors = listOf(Color.Transparent, Color.Black),
                startX = size.width - it.toPx(),
                endX = size.width,
            )
        }
        onDrawWithContent {
            drawContent()
            if (topBrush != null) {
                drawRect(brush = topBrush, blendMode = BlendMode.DstIn)
            }
            if (bottomBrush != null) {
                drawRect(brush = bottomBrush, blendMode = BlendMode.DstIn)
            }
            if (leftBrush != null) {
                drawRect(brush = leftBrush, blendMode = BlendMode.DstIn)
            }
            if (rightBrush != null) {
                drawRect(brush = rightBrush, blendMode = BlendMode.DstIn)
            }
        }
    }

fun Modifier.fadingEdge(
    horizontal: Dp? = null,
    vertical: Dp? = null,
) = fadingEdge(
    left = horizontal,
    right = horizontal,
    top = vertical,
    bottom = vertical,
)
