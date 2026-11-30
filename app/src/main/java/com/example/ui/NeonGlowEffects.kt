package com.example.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Draws a layered contact + atmospheric drop shadow and dual-tone diffused neon bloom
 * behind a rounded rectangle using GPU-cached gradients (drawWithCache) with zero per-frame
 * offscreen blur passes or object allocations so scrolling stays 60/120fps fluid.
 */
fun Modifier.diffusedNeonBoxGlow(
    startColor: Color,
    endColor: Color,
    cornerRadius: Dp = 20.dp,
    glowRadius: Dp = 14.dp,
    glowAlpha: Float = 0.28f,
    shadowAlpha: Float = 0.48f,
    shadowOffsetY: Dp = 4.dp
): Modifier = this.drawWithCache {
    val cornerPx = cornerRadius.toPx()
    val glowPx = glowRadius.toPx().coerceAtLeast(1f)
    val offsetYPx = shadowOffsetY.toPx()

    val outerExpand = glowPx * 0.72f
    val midExpand = glowPx * 0.36f
    val contactExpand = glowPx * 0.14f

    val outerGlowBrush = Brush.horizontalGradient(
        colors = listOf(
            startColor.copy(alpha = glowAlpha * 0.24f),
            endColor.copy(alpha = glowAlpha * 0.22f)
        )
    )
    val midGlowBrush = Brush.horizontalGradient(
        colors = listOf(
            startColor.copy(alpha = glowAlpha * 0.48f),
            endColor.copy(alpha = glowAlpha * 0.44f)
        )
    )
    val shadowOuterColor = Color.Black.copy(alpha = shadowAlpha * 0.30f)
    val shadowContactColor = Color.Black.copy(alpha = shadowAlpha * 0.56f)

    val outerSize = Size(size.width + outerExpand * 2f, size.height + outerExpand * 2f)
    val midSize = Size(size.width + midExpand * 2f, size.height + midExpand * 2f)
    val contactSize = Size(size.width + contactExpand * 2f, size.height + contactExpand * 2f)

    val outerCorner = CornerRadius(cornerPx + outerExpand, cornerPx + outerExpand)
    val midCorner = CornerRadius(cornerPx + midExpand, cornerPx + midExpand)
    val contactCorner = CornerRadius(cornerPx + contactExpand, cornerPx + contactExpand)

    onDrawBehind {
        // 1. Soft atmospheric drop shadow underneath
        drawRoundRect(
            color = shadowOuterColor,
            topLeft = Offset(-midExpand * 0.6f, offsetYPx - midExpand * 0.3f),
            size = Size(size.width + midExpand * 1.2f, size.height + midExpand),
            cornerRadius = midCorner
        )

        // 2. Tight contact shadow directly under bottom edge
        drawRoundRect(
            color = shadowContactColor,
            topLeft = Offset(-contactExpand, offsetYPx * 0.45f),
            size = contactSize,
            cornerRadius = contactCorner
        )

        // 3. Outer diffused dual-tone neon bloom
        drawRoundRect(
            brush = outerGlowBrush,
            topLeft = Offset(-outerExpand, -outerExpand),
            size = outerSize,
            cornerRadius = outerCorner
        )

        // 4. Inner concentrated dual-tone neon halo
        drawRoundRect(
            brush = midGlowBrush,
            topLeft = Offset(-midExpand, -midExpand),
            size = midSize,
            cornerRadius = midCorner
        )
    }
}

/**
 * Draws a smooth radial neon halo + soft dark drop shadow behind a circular icon/button,
 * cached per layout size for zero per-frame allocations during LazyRow/LazyColumn scrolls.
 */
fun Modifier.diffusedNeonCircleGlow(
    glowColor: Color,
    glowRadius: Dp = 12.dp,
    glowAlpha: Float = 0.36f,
    shadowAlpha: Float = 0.45f
): Modifier = this.drawWithCache {
    val radius = (size.minDimension / 2f).coerceAtLeast(1f)
    val glowPx = glowRadius.toPx().coerceAtLeast(1f)
    val center = Offset(size.width / 2f, size.height / 2f)
    val shadowCenter = Offset(center.x, center.y + glowPx * 0.25f)
    val shadowRadius = radius + glowPx * 0.90f
    val glowTotalRadius = radius + glowPx

    val shadowBrush = Brush.radialGradient(
        colors = listOf(
            Color.Black.copy(alpha = shadowAlpha),
            Color.Transparent
        ),
        center = shadowCenter,
        radius = shadowRadius
    )
    val glowBrush = Brush.radialGradient(
        colors = listOf(
            glowColor.copy(alpha = glowAlpha),
            glowColor.copy(alpha = glowAlpha * 0.35f),
            Color.Transparent
        ),
        center = center,
        radius = glowTotalRadius
    )

    onDrawBehind {
        drawCircle(
            brush = shadowBrush,
            radius = shadowRadius,
            center = shadowCenter
        )
        drawCircle(
            brush = glowBrush,
            radius = glowTotalRadius,
            center = center
        )
    }
}

/**
 * Adds a subtle top-down specular glass sheen and dual-corner ambient tint inside a clipped surface,
 * cached with drawWithCache so brushes are never recreated on scroll frames.
 */
fun Modifier.neonSurfaceSheen(
    primary: Color,
    secondary: Color,
    sheenAlpha: Float = 0.055f,
    accentAlpha: Float = 0.09f
): Modifier = this.drawWithCache {
    val topCenter = Offset(size.width * 0.08f, size.height * 0.05f)
    val topRadius = (size.maxDimension * 0.65f).coerceAtLeast(1f)
    val bottomCenter = Offset(size.width * 0.92f, size.height * 0.95f)
    val bottomRadius = (size.maxDimension * 0.55f).coerceAtLeast(1f)

    val topWashBrush = Brush.radialGradient(
        colors = listOf(primary.copy(alpha = accentAlpha), Color.Transparent),
        center = topCenter,
        radius = topRadius
    )
    val bottomWashBrush = Brush.radialGradient(
        colors = listOf(secondary.copy(alpha = accentAlpha * 0.85f), Color.Transparent),
        center = bottomCenter,
        radius = bottomRadius
    )
    val verticalSheenBrush = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = sheenAlpha),
        0.38f to Color.Transparent,
        1.0f to Color.Black.copy(alpha = 0.14f)
    )

    onDrawBehind {
        drawCircle(brush = topWashBrush, radius = topRadius, center = topCenter)
        drawCircle(brush = bottomWashBrush, radius = bottomRadius, center = bottomCenter)
        drawRect(brush = verticalSheenBrush)
    }
}

/**
 * Directional studio rim border brush: catches overhead light on the top-left edge
 * and transitions softly into secondary neon on the bottom-right.
 */
fun neonRimBrush(
    primary: Color,
    secondary: Color,
    topAlpha: Float = 0.72f,
    bottomAlpha: Float = 0.34f
): Brush = Brush.linearGradient(
    colors = listOf(
        primary.copy(alpha = topAlpha),
        Color.White.copy(alpha = (topAlpha * 0.28f).coerceIn(0f, 0.32f)),
        secondary.copy(alpha = bottomAlpha)
    )
)
