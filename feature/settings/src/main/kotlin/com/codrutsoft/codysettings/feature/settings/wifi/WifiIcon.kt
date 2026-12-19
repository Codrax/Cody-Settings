package com.codrutsoft.codysettings.feature.settings.wifi

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Wi-Fi signal fan. Every bar is drawn faint, then the bars the signal reaches are drawn solid on top.
 * Not in range ([level] null): just the faint fan. [saved] adds a check badge at the bottom right.
 */
@Composable
fun WifiIcon(
    level: Int?,
    saved: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    background: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    /** Needs a password and isn't saved: a small lock in the corner. */
    locked: Boolean = false,
) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val center = Offset(w / 2f, h * 0.86f)
        val radius = h * 0.78f
        val gap = radius * 0.07f
        val bars = level?.coerceIn(1, 4)
        for (i in 0 until 4) {
            val inner = if (i == 0) 0f else radius * i / 4f + gap / 2f
            val outer = radius * (i + 1) / 4f - gap / 2f
            val path = Path().apply {
                arcTo(Rect(center, outer), -135f, 90f, forceMoveTo = true)
                if (inner > 0f) arcTo(Rect(center, inner), -45f, -90f, forceMoveTo = false) else lineTo(center.x, center.y)
                close()
            }
            // Out of range: only the faint fan, no solid bars.
            drawPath(path, color.copy(alpha = if (bars == null) 0.35f else 0.22f))
            if (bars != null && i < bars) drawPath(path, color)
        }
        if (saved) {
            val r = w * 0.19f
            val c = Offset(w - r, h - r)
            drawCircle(background, r + 1.5.dp.toPx(), c)
            drawCircle(color, r, c)
            val check = Path().apply {
                moveTo(c.x - r * 0.5f, c.y + r * 0.02f)
                lineTo(c.x - r * 0.12f, c.y + r * 0.4f)
                lineTo(c.x + r * 0.52f, c.y - r * 0.36f)
            }
            drawPath(check, background, style = Stroke(width = r * 0.32f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else if (locked) {
            // Padlock: a body and a shackle, on a cut-out like the saved badge.
            val bw = w * 0.30f
            val bh = h * 0.22f
            val left = w - bw
            val top = h - bh
            val shackle = bw * 0.30f
            drawRoundRect(background, Offset(left - 1.5.dp.toPx(), top - shackle * 1.6f), androidx.compose.ui.geometry.Size(bw + 3.dp.toPx(), bh + shackle * 1.6f + 1.5.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(bw * 0.25f))
            drawArc(
                color, 180f, 180f, false, Offset(left + bw / 2f - shackle, top - shackle), androidx.compose.ui.geometry.Size(shackle * 2f, shackle * 2f),
                style = Stroke(width = bw * 0.13f),
            )
            drawLine(color, Offset(left + bw / 2f - shackle, top), Offset(left + bw / 2f - shackle, top + bh * 0.1f), bw * 0.13f)
            drawLine(color, Offset(left + bw / 2f + shackle, top), Offset(left + bw / 2f + shackle, top + bh * 0.1f), bw * 0.13f)
            drawRoundRect(color, Offset(left, top), androidx.compose.ui.geometry.Size(bw, bh), androidx.compose.ui.geometry.CornerRadius(bw * 0.15f))
        }
    }
}
