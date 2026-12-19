package com.codrutsoft.codysettings.feature.other

import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.ui.AccentShape
import com.codrutsoft.codysettings.core.ui.drawAccentShape

/**
 * Header artwork for the Other tab: the Codrut Software logo on a slowly turning
 * six-point soft star, with rounded squares and circles around it.
 */
@Composable
internal fun OtherHero(versionName: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val spin by rememberInfiniteTransition(label = "hero").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(60_000, easing = LinearEasing), RepeatMode.Restart),
        label = "star",
    )

    Box(modifier.fillMaxWidth().height(280.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val c = Offset(w / 2, h / 2)
            drawAccentShape(AccentShape.SoftStar, c, h * 0.92f, spin, scheme.primaryContainer)
            drawAccentShape(AccentShape.RoundedSquare, Offset(w * 0.13f, h * 0.22f), h * 0.26f, 18f, scheme.tertiaryContainer)
            drawAccentShape(AccentShape.RoundedSquare, Offset(w * 0.86f, h * 0.8f), h * 0.2f, -22f, scheme.secondaryContainer)
            drawAccentShape(AccentShape.Circle, Offset(w * 0.85f, h * 0.18f), h * 0.14f, 0f, scheme.tertiary.copy(alpha = 0.35f))
            drawAccentShape(AccentShape.Circle, Offset(w * 0.17f, h * 0.8f), h * 0.18f, 0f, scheme.secondaryContainer)
            drawAccentShape(AccentShape.Circle, Offset(w * 0.06f, h * 0.52f), h * 0.05f, 0f, scheme.primary.copy(alpha = 0.5f))
            drawAccentShape(AccentShape.Pill, Offset(w * 0.74f, h * 0.42f), h * 0.12f, 35f, scheme.tertiary.copy(alpha = 0.3f))
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // The logo sits small inside a larger white disc, so none of it gets cut off.
            Box(
                Modifier
                    .size(88.dp)
                    .shadow(6.dp, CircleShape)
                    .background(Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.codrutsoft_logo),
                    contentDescription = tr("Codrut Software logo"),
                    modifier = Modifier.size(52.dp),
                )
            }
            Text(
                tr("Codrut Software"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onPrimaryContainer,
            )
            Text(
                tr("Cody Settings · %1\$s", versionName),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onPrimaryContainer.copy(alpha = 0.8f),
            )
        }
    }
}
