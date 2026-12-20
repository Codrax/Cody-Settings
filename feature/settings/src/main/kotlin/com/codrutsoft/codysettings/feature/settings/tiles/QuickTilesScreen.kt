package com.codrutsoft.codysettings.feature.settings.tiles

import androidx.compose.ui.Alignment
import android.os.Build
import com.codrutsoft.codysettings.core.ui.PageColumn
import androidx.compose.foundation.layout.Row
import com.codrutsoft.codysettings.core.logging.tr

import android.app.StatusBarManager
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.feature.settings.Sim
import com.codrutsoft.codysettings.feature.settings.readSims
import com.codrutsoft.codysettings.feature.settings.reloadKey
import com.codrutsoft.codysettings.feature.settings.wifi.Hint

/** Turn tiles on, then add them to the Quick Settings panel. */
@Composable
fun QuickTilesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val enabled = remember { mutableStateMapOf<QuickTile, Boolean>().apply { QuickTile.entries.forEach { put(it, it.isEnabled(context)) } } }
    val sims by produceState<List<Sim>?>(null, reloadKey()) { value = readSims(context)?.sims }
    ScreenScaffold(title = tr("Quick Settings tiles"), onBack = onBack) { padding ->
        PageColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp)) {
            item { Hint(tr("Turn a tile on, then tap Add, or add it yourself from the Quick Settings edit (pencil) panel.")) }
            item {
                SettingsGroup {
                    QuickTile.entries.filter { enabled[it] == true || it.exists(context, sims) }.forEach { t ->
                        val on = enabled[t] == true
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Icon(painterResource(t.icon), null) },
                            headlineContent = { Text(t.label) },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (on && Build.VERSION.SDK_INT >= 33) TextButton(onClick = {
                                        t.requestAdd(context) { r ->
                                            val msg = when (r) {
                                                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> tr("Added")
                                                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> tr("Already in Quick Settings")
                                                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> null
                                                else -> tr("Couldn't add it here; use the Quick Settings edit panel")
                                            }
                                            msg?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                                        }
                                    }) { Text(tr("Add")) }
                                    Switch(checked = on, onCheckedChange = { v -> t.setEnabled(context, v); enabled[t] = v })
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
