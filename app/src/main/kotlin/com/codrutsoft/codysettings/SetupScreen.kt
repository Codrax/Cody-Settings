package com.codrutsoft.codysettings

import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import com.codrutsoft.codysettings.core.preferences.AppPreferences
import com.codrutsoft.codysettings.core.shizuku.RootStatus
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.codrutsoft.codysettings.core.apps.AppRepository
import com.codrutsoft.codysettings.core.shizuku.ShizukuManager
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.shizuku.ShizukuState
import com.codrutsoft.codysettings.core.shizuku.summary
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import kotlinx.coroutines.launch

/** First launch: connect Shizuku and grant the permissions Cody Settings uses. Every step can be skipped. */
@Composable
internal fun SetupScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shizuku by ShizukuManager.state.collectAsState()
    val usage by AppRepository.hasUsageAccess.collectAsState()

    // Re-check after coming back from Shizuku or the Settings app.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        ShizukuManager.refresh()
        AppRepository.checkUsageAccess()
    }
    LaunchedEffect(Unit) { AppRepository.checkUsageAccess() }

    val allDone = shizuku is ShizukuState.Granted && usage
    ScreenScaffold(title = tr("Welcome")) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            // Room at the bottom so the floating button never covers the last step.
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 112.dp)) {
                item {
                    Text(
                        tr("Cody Settings reaches hidden settings through Shizuku (no root needed) or root. Set up what you want now; you can run this again from Other › Settings."),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
                item { AccessStep(shizuku) }
                item {
                    SetupStep(
                        icon = Icons.Rounded.QueryStats,
                        title = tr("Usage access"),
                        body = tr("Shows when each app was last used, its storage and its data usage."),
                        status = if (usage) tr("Allowed") else tr("Not allowed"),
                        done = usage,
                        actionLabel = if (usage) null else tr("Allow"),
                        onAction = {
                            // With Shizuku the permission can be granted directly; otherwise the user flips it.
                            if (ShizukuShell.isAvailable) {
                                scope.launch {
                                    val r = ShizukuShell.run("cmd appops set ${context.packageName} GET_USAGE_STATS allow")
                                    AppRepository.checkUsageAccess()
                                    if (!r.ok) context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                }
                            } else {
                                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                            }
                        },
                    )
                }
            }
            // Floating Material You button: filled with the accent once everything is set up, tonal while skipping.
            androidx.compose.material3.ExtendedFloatingActionButton(
                onClick = onFinish,
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                containerColor = if (allDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                contentColor = if (allDone) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                icon = { Icon(if (allDone) Icons.AutoMirrored.Rounded.ArrowForward else Icons.Rounded.SkipNext, null) },
                text = { Text(if (allDone) tr("Get started") else tr("Skip for now"), style = MaterialTheme.typography.titleMedium) },
            )
        }
    }
}

@Composable
private fun SetupStep(
    icon: ImageVector,
    title: String,
    body: String,
    status: String,
    done: Boolean,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(28.dp),
        color = if (done) doneColor() else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(if (done) Icons.Rounded.CheckCircle else icon, contentDescription = null, Modifier.size(28.dp), tint = if (done) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(status, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(body, style = MaterialTheme.typography.bodyMedium)
            if (actionLabel != null) {
                Spacer(Modifier.height(4.dp))
                FilledTonalButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

/**
 * How the app gets shell access: Shizuku (no root, restart after each reboot) or root. Picking one
 * sets "Use root"; the card then shows that way's state and next step.
 */
@Composable
private fun AccessStep(shizuku: ShizukuState) {
    val context = LocalContext.current
    val prefs = AppPreferences.get(context)
    val settings by prefs.settings.collectAsState()
    val rootStatus by ShizukuManager.rootStatus.collectAsState()
    val root = settings.useRoot
    // Root counts as done only once su answered; Shizuku once it's granted (not through su).
    val done = if (root) rootStatus == RootStatus.Works else shizuku is ShizukuState.Granted && !shizuku.viaSu

    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(28.dp),
        color = if (done) doneColor() else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(if (done) Icons.Rounded.CheckCircle else Icons.Rounded.Bolt, contentDescription = null, Modifier.size(28.dp), tint = if (done) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                Column(Modifier.weight(1f)) {
                    Text(tr("Shell access"), style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (root) when (rootStatus) {
                            RootStatus.Off, RootStatus.Checking -> tr("Asking for root…")
                            RootStatus.Works -> tr("Root granted")
                            RootStatus.Failed -> tr("Root not granted")
                        } else shizuku.summary(),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !root,
                    onClick = { prefs.setUseRoot(false) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    icon = { SegmentedButtonDefaults.Icon(!root) { Icon(Icons.Rounded.Bolt, null, Modifier.size(18.dp)) } },
                ) { Text(tr("Shizuku")) }
                SegmentedButton(
                    selected = root,
                    onClick = { prefs.setUseRoot(true) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    icon = { SegmentedButtonDefaults.Icon(root) { Icon(Icons.Rounded.Tag, null, Modifier.size(18.dp)) } },
                ) { Text(tr("Root")) }
            }
            Text(
                if (root) tr("For rooted phones. Cody Settings runs its commands through su, so nothing has to be started after a reboot. Your root manager (Magisk, KernelSU…) asks once.")
                else tr("No root needed. Needed to change hidden settings, uninstall system apps, toggle permissions and more. Shizuku has to be started again after every reboot."),
                style = MaterialTheme.typography.bodyMedium,
            )
            val action: Pair<String, () -> Unit>? = if (root) {
                if (rootStatus == RootStatus.Failed) tr("Try again") to { ShizukuManager.retryRoot() } else null
            } else when (shizuku) {
                ShizukuState.NotInstalled -> tr("Get Shizuku") to { ShizukuManager.openShizukuApp(context) }
                ShizukuState.PermissionNeeded -> tr("Allow") to { ShizukuManager.requestPermission() }
                is ShizukuState.Granted -> null
                else -> tr("Open Shizuku") to { ShizukuManager.openShizukuApp(context) }
            }
            if (action != null) FilledTonalButton(onClick = action.second) { Text(action.first) }
        }
    }
}


/**
 * A finished step: the panel colour tinted with the accent. Android 17's dark "primary container" is a light colour,
 * which made finished panels glare in dark mode.
 */
@Composable
private fun doneColor() = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    .compositeOver(MaterialTheme.colorScheme.surfaceContainerHigh)
