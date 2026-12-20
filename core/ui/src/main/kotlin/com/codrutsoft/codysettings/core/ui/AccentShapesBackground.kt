package com.codrutsoft.codysettings.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalWindowInfo
import kotlin.random.Random

private data class ShapeSpec(
    val shape: AccentShape,
    val x: Float,
    val y: Float,
    val size: Float,
    val rotation: Float,
    val colorIndex: Int,
    val points: Int,
)

/**
 * A few large, soft shapes in the wallpaper's accent colors, scattered around the edges.
 * The layout is random each time a screen opens, and survives rotation.
 */
@Composable
fun AccentShapesBackground(modifier: Modifier = Modifier, seed: Int = rememberSaveable { Random.nextInt() }) {
    val specs = remember(seed) {
        val random = Random(seed)
        // Alternate sides so shapes frame the content instead of sitting under it.
        List(6) { i ->
            val left = i % 2 == 0
            ShapeSpec(
                shape = AccentShape.entries[random.nextInt(AccentShape.entries.size)],
                x = if (left) random.nextFloat() * 0.35f - 0.15f else 0.8f + random.nextFloat() * 0.35f,
                y = (i / 6f) + random.nextFloat() * 0.18f,
                size = 0.35f + random.nextFloat() * 0.35f,
                rotation = random.nextFloat() * 360f,
                colorIndex = random.nextInt(4),
                points = 7 + random.nextInt(6),
            )
        }
    }
    val scheme = MaterialTheme.colorScheme
    val colors = listOf(
        scheme.primaryContainer.copy(alpha = 0.28f),
        scheme.secondaryContainer.copy(alpha = 0.3f),
        scheme.tertiaryContainer.copy(alpha = 0.28f),
        scheme.primary.copy(alpha = 0.06f),
    )
    // Placed by the window, not the page: pages grow when the bottom bar hides, and the shapes should stay put.
    val window = LocalWindowInfo.current.containerSize
    Canvas(modifier.fillMaxSize()) {
        specs.forEach { s ->
            drawAccentShape(
                shape = s.shape,
                center = Offset(s.x * size.width, s.y * window.height),
                size = s.size * size.width,
                rotation = s.rotation,
                color = colors[s.colorIndex],
                points = s.points,
            )
        }
    }
}

/** Set by [PageStack]: it draws one still background for all its pages, so pages skip their own. */
val LocalSharedBackground = compositionLocalOf { false }

/** Surface color plus (if turned on) the accent shapes for [seed]: the same seed draws the same shapes. */
@Composable
fun PageBackground(seed: Int, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        if (LocalAppSettings.current.backgroundShapes) AccentShapesBackground(seed = seed)
    }
}
