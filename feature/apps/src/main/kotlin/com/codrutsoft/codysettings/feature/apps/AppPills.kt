package com.codrutsoft.codysettings.feature.apps

import com.codrutsoft.codysettings.core.logging.tr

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
            RemovalSafety.Recommended -> Pill(tr("Recommended"), PillTone.Primary)
            RemovalSafety.Advanced -> Pill(tr("Advanced"), PillTone.Secondary)
            RemovalSafety.Expert -> Pill(tr("Expert"), PillTone.Warning)
            RemovalSafety.Unsafe -> Pill(tr("Unsafe"), PillTone.Error)
            null -> Unit
        }
        if (app.isSystem) Pill(tr("System")) else Pill(tr("User"), PillTone.Tertiary)
        if (app.isUpdatedSystem) Pill(tr("Updated"))
        if (app.isUninstalled) Pill(tr("Uninstalled"), PillTone.Error)
        else if (!app.isEnabled) Pill(tr("Disabled"), PillTone.Error)
        if (app.isDebuggable) Pill(tr("Debuggable"), PillTone.Tertiary)
    }
}
