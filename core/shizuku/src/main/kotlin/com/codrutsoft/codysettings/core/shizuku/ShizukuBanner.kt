package com.codrutsoft.codysettings.core.shizuku

import androidx.compose.runtime.getValue
import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** One-line description of the Shizuku state, for settings rows. */
fun ShizukuState.summary(): String = when (this) {
    is ShizukuState.Granted -> if (viaSu) tr("Using root (su) instead of Shizuku")
    else "Connected via ${if (viaRoot) "root" else "ADB"} · API $version"
    ShizukuState.PermissionNeeded -> tr("Running, permission not granted")
    ShizukuState.Denied -> tr("Permission denied")
    ShizukuState.NotRunning -> tr("Not running")
    ShizukuState.NotInstalled -> tr("Not installed")
    ShizukuState.Unsupported -> tr("Version too old")
}

/**
 * Banner that appears only while Shizuku is NOT connected,
 * with the one action that fixes it. Shows nothing once access works.
 */
@Composable
fun ShizukuBanner(modifier: Modifier = Modifier) {
    val state by ShizukuManager.state.collectAsState()
    val context = LocalContext.current

    AnimatedVisibility(visible = state !is ShizukuState.Granted, modifier = modifier) {
        val (title, body, action) = when (state) {
            ShizukuState.NotInstalled -> Triple(
                tr("Shizuku isn't installed"),
                tr("Hidden settings need Shizuku (no root required)."),
                tr("Get Shizuku"),
            )
            ShizukuState.NotRunning -> Triple(
                tr("Shizuku isn't running"),
                tr("Start it in the Shizuku app. Without root, this is needed after every reboot."),
                tr("Open Shizuku"),
            )
            ShizukuState.Unsupported -> Triple(tr("Shizuku is too old"), tr("Update to version 11 or newer."), tr("Open Shizuku"))
            ShizukuState.PermissionNeeded -> Triple(tr("Allow Shizuku access"), tr("Shizuku is running. Let Cody Settings use it."), tr("Allow"))
            ShizukuState.Denied -> Triple(
                tr("Shizuku access denied"),
                tr("Allow Cody Settings in the Shizuku app's authorized apps."),
                tr("Open Shizuku"),
            )
            is ShizukuState.Granted -> return@AnimatedVisibility
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ) {
            Row(
                modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null)
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(body, style = MaterialTheme.typography.bodySmall)
                }
                FilledTonalButton(
                    onClick = {
                        if (state == ShizukuState.PermissionNeeded) ShizukuManager.requestPermission()
                        else ShizukuManager.openShizukuApp(context)
                    },
                ) { Text(action) }
            }
        }
    }
}
