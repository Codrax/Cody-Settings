package com.codrutsoft.codysettings.feature.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.apps.AppEntry
import com.codrutsoft.codysettings.core.apps.RemovalSafety
import com.codrutsoft.codysettings.core.ui.Pill
import com.codrutsoft.codysettings.core.ui.PillTone

/** Status pills for one app: removal safety, System/User, Disabled, Uninstalled, etc. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppPills(app: AppEntry, modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when (app.safety) {
            RemovalSafety.Recommended -> Pill("Recommended", PillTone.Primary)
            RemovalSafety.Advanced -> Pill("Advanced", PillTone.Secondary)
            RemovalSafety.Expert -> Pill("Expert", PillTone.Warning)
            RemovalSafety.Unsafe -> Pill("Unsafe", PillTone.Error)
            null -> Unit
        }
        if (app.isSystem) Pill("System") else Pill("User", PillTone.Tertiary)
        if (app.isUpdatedSystem) Pill("Updated")
        if (app.isUninstalled) Pill("Uninstalled", PillTone.Error)
        else if (!app.isEnabled) Pill("Disabled", PillTone.Error)
        if (app.isDebuggable) Pill("Debuggable", PillTone.Tertiary)
    }
}
