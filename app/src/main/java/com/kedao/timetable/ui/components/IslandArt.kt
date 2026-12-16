package com.kedao.timetable.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The small "island" brand mark: a floating pill island, a warm sun and a wave.
 * It is drawn rather than imported so it adapts cleanly to light, dark and dynamic color.
 */
@Composable
fun IslandMark(
    modifier: Modifier = Modifier,
    islandColor: Color = MaterialTheme.colorScheme.primary,
    sunColor: Color = MaterialTheme.colorScheme.tertiary,
    waveColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
    sunAlpha: Float = 1f,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawCircle(
            color = sunColor.copy(alpha = sunAlpha),
            radius = w * 0.155f,
            center = Offset(w * 0.73f, h * 0.28f),
        )
        drawRoundRect(
            color = islandColor,
            topLeft = Offset(w * 0.11f, h * 0.46f),
            size = Size(w * 0.78f, h * 0.24f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
        )
        val wave = Path().apply {
            moveTo(w * 0.06f, h * 0.84f)
            cubicTo(w * 0.22f, h * 0.72f, w * 0.34f, h * 0.94f, w * 0.50f, h * 0.82f)
            cubicTo(w * 0.64f, h * 0.72f, w * 0.78f, h * 0.94f, w * 0.94f, h * 0.82f)
        }
        drawPath(
            path = wave,
            color = waveColor,
            style = Stroke(width = w * 0.055f, cap = StrokeCap.Round),
        )
    }
}

/** A soft circular backdrop with the brand mark, used in empty and takeover states. */
@Composable
fun IslandEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 188.dp,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.primaryContainer.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size * 0.66f)
                .clip(CircleShape)
                .background(colors.surface.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center,
        ) {
            IslandMark(modifier = Modifier.size(size * 0.55f))
        }
    }
}
