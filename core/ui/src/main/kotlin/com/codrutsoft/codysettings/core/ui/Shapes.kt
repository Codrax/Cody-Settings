package com.codrutsoft.codysettings.core.ui

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Material You style decorative shapes. */
enum class AccentShape {
    /** Wavy circle, like Material 3's "cookie" shapes. */
    Cookie,
    /** Six-point soft star. */
    SoftStar,
    Circle,
    RoundedSquare,
    Pill,
}

/**
 * A closed "wavy circle" path: [points] bumps around a circle of [radius],
 * each dipping inward by [depth] (0 = circle, 0.3 = pronounced star).
 */
fun wavyCirclePath(center: Offset, radius: Float, points: Int, depth: Float): Path {
    val path = Path()
    val steps = 240
    for (i in 0..steps) {
        val t = 2 * PI * i / steps
        val r = radius * (1 - depth * (1 - cos(points * t)) / 2)
        val x = center.x + (r * cos(t)).toFloat()
        val y = center.y + (r * sin(t)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/** Draws [shape] centered at [center], [size] across, rotated by [rotation] degrees. */
fun DrawScope.drawAccentShape(
    shape: AccentShape,
    center: Offset,
    size: Float,
    rotation: Float,
    color: Color,
    points: Int = 9,
) {
    val r = size / 2
    rotate(rotation, pivot = center) {
        when (shape) {
            AccentShape.Cookie -> drawPath(wavyCirclePath(center, r, points, 0.12f), color)
            AccentShape.SoftStar -> drawPath(wavyCirclePath(center, r, 6, 0.32f), color)
            AccentShape.Circle -> drawCircle(color, r, center)
            AccentShape.RoundedSquare -> drawPath(
                Path().apply {
                    addRoundRect(
                        RoundRect(
                            Rect(center.x - r, center.y - r, center.x + r, center.y + r),
                            CornerRadius(r * 0.45f),
                        ),
                    )
                },
                color,
            )
            AccentShape.Pill -> drawPath(
                Path().apply {
                    addRoundRect(
                        RoundRect(
                            Rect(center.x - r, center.y - r * 0.45f, center.x + r, center.y + r * 0.45f),
                            CornerRadius(r * 0.45f),
                        ),
                    )
                },
                color,
            )
        }
    }
}

/** A [Shape] version of the wavy circle, for clipping logos and icons. */
class WavyCircleShape(private val points: Int = 9, private val depth: Float = 0.12f) :
    Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline = Outline.Generic(
        wavyCirclePath(Offset(size.width / 2, size.height / 2), minOf(size.width, size.height) / 2, points, depth),
    )
}
