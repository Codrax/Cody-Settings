package com.codrutsoft.codysettings.core.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Changes whenever a screen finishes re-reading its values (e.g. after a Shizuku command).
 * Switches waiting on a change then drop their temporary value and show the real one.
 */
val LocalSettingsSync = compositionLocalOf<Any?> { null }

/** The value the user just picked, shown until the real value is re-read (or 8 s pass). */
@Composable
fun rememberPending(real: Any?): MutableState<Boolean?> {
    val pending = remember { mutableStateOf<Boolean?>(null) }
    val sync = LocalSettingsSync.current
    // Done as soon as the real value matches what was picked.
    LaunchedEffect(real) { if (pending.value == real) pending.value = null }
    // Or once every read after the change has finished (e.g. the change failed and the value stayed).
    // The sync value seen when the switch was flipped is remembered, so an older read finishing doesn't count.
    val syncAtChange = remember { mutableStateOf<Any?>(null) }
    LaunchedEffect(pending.value) { if (pending.value != null) syncAtChange.value = sync }
    LaunchedEffect(sync) {
        val now = sync as? Int ?: return@LaunchedEffect
        val then = syncAtChange.value as? Int ?: return@LaunchedEffect
        if (pending.value != null && now > then) {
            delay(300) // the new value can arrive just after the command finishes
            pending.value = null
        }
    }
    LaunchedEffect(pending.value) {
        if (pending.value != null) {
            delay(8_000)
            pending.value = null
        }
    }
    return pending
}

/**
 * A switch that moves as soon as it's tapped or dragged, with a small spinner inside its knob
 * while the change is applied (so nothing around it moves), then shows the value actually read back.
 */
@Composable
fun OptimisticSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    /** Pass your own to also flip it from elsewhere (e.g. tapping the whole row). */
    pending: MutableState<Boolean?> = rememberPending(checked),
) {
    SwitchWithSpinner(checked, pending, onCheckedChange, enabled)
}

/** [showSpinner] false: the switch still holds the picked value until it's read back, just without the spinner. */
@Composable
internal fun SwitchWithSpinner(
    checked: Boolean,
    pending: MutableState<Boolean?>,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean,
    showSpinner: Boolean = true,
    /** False: don't move until the real value changes (the caller asks first). */
    optimistic: Boolean = true,
) {
    Switch(
        checked = pending.value ?: checked,
        enabled = enabled,
        onCheckedChange = {
            if (optimistic) pending.value = it
            onCheckedChange(it)
        },
        thumbContent = if (showSpinner && pending.value != null) {
            { CircularProgressIndicator(Modifier.size(SwitchDefaults.IconSize), strokeWidth = 2.dp) }
        } else null,
    )
}

private typealias Modifier = androidx.compose.ui.Modifier
