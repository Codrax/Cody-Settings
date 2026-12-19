package com.codrutsoft.codysettings.feature.settings

import com.codrutsoft.codysettings.core.ui.shellAdb
import com.codrutsoft.codysettings.core.ui.helperAdb
import com.codrutsoft.codysettings.core.ui.settingsAdb

import com.codrutsoft.codysettings.core.logging.tr

import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.NetworkCell
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup
import com.codrutsoft.codysettings.core.ui.SwitchRow
import com.codrutsoft.codysettings.feature.settings.shell.WifiMain
import com.codrutsoft.codysettings.feature.settings.wifi.Hint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

/** TelephonyManager.NETWORK_TYPE_* numbers per generation; a network type n is bit (n - 1) of the allowed mask. */
private val G2 = listOf(1, 2, 4, 7, 11, 16)
private val G3 = listOf(3, 5, 6, 8, 9, 10, 12, 14, 15, 17)
private val G4 = listOf(13, 18, 19)
private val G5 = listOf(20)
private fun mask(types: List<Int>) = types.fold(0L) { m, t -> m or (1L shl (t - 1)) }

/** Network mode choices, best first: (id, label, allowed types). */
private val MODES = listOf(
    Triple("5g", "5G / 4G / 3G / 2G", G5 + G4 + G3 + G2),
    Triple("4g", "4G / 3G / 2G", G4 + G3 + G2),
    Triple("3g", "3G / 2G", G3 + G2),
    Triple("2g", tr("2G only"), G2),
)

private data class MobileState(
    val roaming: Boolean?,
    /** Names of the allowed network types, as `cmd phone` prints them. */
    val allowed: List<String>,
    val dataSaver: Boolean,
    val alwaysOn: Boolean?,
)

private fun networkTypeName(t: Int) = when (t) {
    20 -> "5G"
    13, 19 -> tr("4G (LTE)")
    18 -> tr("Wi-Fi calling (IWLAN)")
    3, 8, 9, 10, 15, 17, 5, 6, 12, 14 -> "3G"
    1, 2, 4, 7, 16, 11 -> "2G"
    else -> null
}

/** Mobile data used since [start], or null without usage access. */
private fun usageSince(context: Context, start: Long): Long? = runCatching {
    val nsm = context.getSystemService(NetworkStatsManager::class.java)
    @Suppress("DEPRECATION")
    val b = nsm.querySummaryForDevice(ConnectivityManager.TYPE_MOBILE, null, start, System.currentTimeMillis())
    b.rxBytes + b.txBytes
}.getOrNull()

@Composable
internal fun MobileDataScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toggles by rememberToggleStates()
    val on = toggles[QuickToggle.MobileData] == true
    val subId = remember { SubscriptionManager.getDefaultDataSubscriptionId() }
    val slot = remember { if (Build.VERSION.SDK_INT >= 29) SubscriptionManager.getSlotIndex(subId).coerceAtLeast(0) else 0 }
    val tm = remember { context.getSystemService(TelephonyManager::class.java).let { if (subId >= 0) it.createForSubscriptionId(subId) else it } }
    var state by remember { mutableStateOf<MobileState?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var usage by remember { mutableStateOf<Pair<Long?, Long?>>(null to null) }

    suspend fun read() {
        val helper = helperCommand(context, WifiMain::class.java)
        val r = ShizukuShell.run(
            "echo \"roam=$($helper roamget $subId 2>/dev/null)\"; echo \"types=$(cmd phone get-allowed-network-types-for-users -s $slot | tail -1)\"; " +
                "echo \"saver=$(cmd netpolicy get restrict-background)\"; echo \"always=$(settings get global mobile_data_always_on)\"",
        )
        if (r.ok) {
            val m = r.output.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
            state = MobileState(
                roaming = m["roam"]?.toBooleanStrictOrNull(),
                allowed = m["types"].orEmpty().split('|').map { it.trim() }.filter { it.isNotEmpty() },
                dataSaver = m["saver"].orEmpty().contains("enabled"),
                alwaysOn = m["always"]?.takeIf { it != "null" }?.let { it == "1" },
            )
        }
        // The phone's own view: operator, network, signal. Network type needs READ_PHONE_STATE (granted here once).
        withContext(Dispatchers.IO) {
            val lines = buildList {
                tm.simOperatorName?.takeIf { it.isNotBlank() }?.let { add("SIM" to it) }
                tm.networkOperatorName?.takeIf { it.isNotBlank() }?.let { add(tr("Network") to it + if (tm.isNetworkRoaming) tr(" · roaming") else "") }
                runCatching { @Suppress("MissingPermission") tm.dataNetworkType }.getOrNull()?.let(::networkTypeName)?.let { add(tr("Connected over") to it) }
                if (Build.VERSION.SDK_INT >= 28) tm.signalStrength?.let { s ->
                    val dbm = s.cellSignalStrengths.firstOrNull()?.dbm?.takeIf { it != Int.MAX_VALUE }
                    add(tr("Signal") to listOf(tr("None"), tr("Poor"), tr("Moderate"), tr("Good"), tr("Great"))[s.level.coerceIn(0, 4)] + (dbm?.let { tr(" (%1\$s dBm)", it) } ?: ""))
                }
            }
            info = lines
            val cal = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }
            val today = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }
            usage = usageSince(context, cal.timeInMillis) to usageSince(context, today.timeInMillis)
        }
        loaded = true
    }
    LaunchedEffect(reloadKey()) {
        if (ShizukuShell.isAvailable) {
            val pkg = context.packageName
            ShizukuShell.run("pm grant $pkg android.permission.READ_PHONE_STATE; appops set $pkg GET_USAGE_STATS allow")
        }
        while (true) { read(); delay(5_000) }
    }
    fun run(label: String, cmd: String) {
        scope.launch {
            val r = ShizukuShell.run(cmd)
            if (!r.ok) Toast.makeText(context, "$label: ${r.message.removePrefix("error: ")}", Toast.LENGTH_LONG).show()
            read()
        }
    }

    ScreenScaffold(title = tr("Mobile data"), onBack = onBack) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp)) {
            item { SettingsGroup { ToggleRow(QuickToggle.MobileData, on, tr("Enabled")) } }
            if (info.isNotEmpty()) item {
                SectionHeader(tr("Now"))
                SettingsGroup {
                    info.forEach { (t, v) ->
                        NavigationRow(
                            title = t, summary = v, showChevron = false,
                            icon = when (t) { tr("SIM") -> Icons.Rounded.SimCard; tr("Signal") -> Icons.Rounded.SignalCellularAlt; else -> Icons.Rounded.NetworkCell },
                        )
                    }
                }
            }
            val (month, today) = usage
            if (month != null) item {
                SectionHeader(tr("Data used"))
                SettingsGroup {
                    NavigationRow(title = tr("This month"), summary = Formatter.formatFileSize(context, month), icon = Icons.Rounded.DataUsage, showChevron = false)
                    today?.let { NavigationRow(title = tr("Today"), summary = Formatter.formatFileSize(context, it), icon = Icons.Rounded.DataUsage, showChevron = false) }
                }
            }
            val s = state
            if (!loaded) item { ShellLoading() }
            if (loaded && s == null) item { Hint(tr("Needs Shizuku (or root) for the settings below")) }
            if (s != null) item {
                SectionHeader(tr("Settings"))
                SettingsGroup {
                    s.roaming?.let { r ->
                        SwitchRow(
                            title = tr("Data roaming"), summary = tr("Use mobile data in other countries' networks (charges may apply)"), icon = Icons.Rounded.Public,
                            checked = r, onCheckedChange = { v -> run(tr("Data roaming"), helperCommand(context, WifiMain::class.java) + " roam $subId ${if (v) "on" else "off"}") }, adb = helperAdb(com.codrutsoft.codysettings.feature.settings.shell.WifiMain::class.java, null, "roam $subId ${if (r) "on" else "off"}"),
                        )
                    }
                    if (s.allowed.isNotEmpty()) {
                        val current = when {
                            "NR" in s.allowed -> "5g"
                            "LTE" in s.allowed -> "4g"
                            s.allowed.any { it in listOf("UMTS", "HSPA", "HSPA+", "HSDPA") } -> "3g"
                            else -> "2g"
                        }
                        ChoiceRow(
                            title = tr("Preferred network type"),
                            options = MODES.map { it.first to it.second },
                            selected = current,
                            icon = Icons.Rounded.SwapVert,
                            onSelect = { id ->
                                val types = MODES.first { it.first == id }.third
                                run(tr("Network type"), "cmd phone set-allowed-network-types-for-users -s $slot ${java.lang.Long.toBinaryString(mask(types))}")
                            }, adb = shellAdb("cmd phone get-allowed-network-types-for-users -s $slot", "cmd phone set-allowed-network-types-for-users -s $slot ${java.lang.Long.toBinaryString(mask(MODES.first { it.first == current }.third))}"),
                        )
                    }
                    SwitchRow(
                        title = tr("Data saver"), summary = tr("Apps can't use data in the background, on any network"), icon = Icons.Rounded.DataSaverOn,
                        checked = s.dataSaver, onCheckedChange = { v -> run(tr("Data saver"), "cmd netpolicy set restrict-background $v") }, adb = shellAdb("cmd netpolicy get restrict-background", "cmd netpolicy set restrict-background ${s.dataSaver}"),
                    )
                    s.alwaysOn?.let { a ->
                        SwitchRow(
                            title = tr("Mobile data always active"), summary = tr("Keep mobile data ready while on Wi-Fi, for faster switching (uses more battery)"),
                            icon = Icons.Rounded.NetworkCell,
                            checked = a, onCheckedChange = { v -> run(tr("Mobile data always active"), "settings put global mobile_data_always_on ${if (v) 1 else 0}") }, adb = settingsAdb("global", "mobile_data_always_on", if (a) "1" else "0"),
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.size(12.dp))
                SettingsGroup {
                    NavigationRow(
                        title = tr("Android's mobile network settings"), summary = tr("APNs, carrier, data limits"),
                        icon = Icons.Rounded.SignalCellularAlt,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                        onClick = { openSystemPage(context, listOf(Settings.ACTION_NETWORK_OPERATOR_SETTINGS, Settings.ACTION_DATA_ROAMING_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS), "Mobile network") },
                    )
                }
            }
        }
    }
}
