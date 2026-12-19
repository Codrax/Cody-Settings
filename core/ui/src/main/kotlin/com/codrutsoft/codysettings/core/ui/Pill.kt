package com.codrutsoft.codysettings.core.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Color family of a [Pill]. */
enum class PillTone { Neutral, Primary, Secondary, Tertiary, Warning, Error }

/** Small rounded label, e.g. "System" or "Disabled" under an app. */
@Composable
fun Pill(text: String, tone: PillTone = PillTone.Neutral, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val (bg, fg) = when (tone) {
        PillTone.Neutral -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
        PillTone.Primary -> scheme.primaryContainer to scheme.onPrimaryContainer
        PillTone.Secondary -> scheme.secondaryContainer to scheme.onSecondaryContainer
        PillTone.Tertiary -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        PillTone.Warning -> scheme.tertiary to scheme.onTertiary
        PillTone.Error -> scheme.errorContainer to scheme.onErrorContainer
    }
    Surface(modifier = modifier, shape = RoundedCornerShape(50), color = bg, contentColor = fg) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
