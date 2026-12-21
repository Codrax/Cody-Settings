package com.codrutsoft.codysettings.core.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.logging.tr

@Composable
private fun pulse(): Float {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "skeleton",
    )
    return alpha
}

@Composable
private fun Block(width: Dp, height: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .width(width)
            .height(height)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), RoundedCornerShape(height / 2)),
    )
}

/** Gray placeholder of a card with [rows] rows, while its content loads. */
@Composable
fun SkeletonCard(rows: Int) {
    Box(Modifier.alpha(pulse())) { SkeletonRows(rows) }
}

@Composable
private fun SkeletonRows(rows: Int) {
    SettingsGroup {
        repeat(rows) { row ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), CircleShape))
                Spacer(Modifier.width(16.dp))
                Column {
                    Block(if (row % 2 == 0) 140.dp else 110.dp, 14.dp)
                    Spacer(Modifier.height(8.dp))
                    Block(if (row % 3 == 0) 200.dp else 170.dp, 10.dp)
                }
            }
        }
    }
}

/** Gray placeholder of a page while it loads: a header and a card per entry of [groups], each with that many rows. */
@Composable
fun LoadingSkeleton(vararg groups: Int) {
    Column(Modifier.alpha(pulse())) {
        groups.forEachIndexed { index, rows ->
            Block(if (index % 2 == 0) 72.dp else 96.dp, 12.dp, Modifier.padding(start = 32.dp, top = 22.dp, bottom = 10.dp))
            SkeletonRows(rows)
        }
    }
}

fun LazyListScope.loadingSkeleton(vararg groups: Int) = item(key = "skeleton") { LoadingSkeleton(*groups) }

/** Spinner and text inside a card, for lists that fill in as they're found (networks, devices). */
@Composable
fun ListLoading(text: String = tr("Loading...")) {
    SettingsGroup {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(16.dp))
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Shown when a page's data couldn't be read. The reason is in the app's log. */
@Composable
fun LoadFailed(text: String = tr("Couldn't load these settings")) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

fun LazyListScope.loadFailed(text: String? = null) = item(key = "loadFailed") { if (text == null) LoadFailed() else LoadFailed(text) }
