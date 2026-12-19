package com.codrutsoft.codysettings.feature.settings.nfc

import com.codrutsoft.codysettings.core.logging.tr

import android.content.ComponentName
import android.content.Context
import android.os.Build
import com.codrutsoft.codysettings.core.logging.AppLog
import com.codrutsoft.codysettings.core.shizuku.ShellResult
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell
import com.codrutsoft.codysettings.feature.settings.helperCommand
import com.codrutsoft.codysettings.feature.settings.shell.NfcMain
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** A card-emulation service: a payment app's card, or an "other" service (transit, keys, loyalty…). */
data class NfcService(
    val component: ComponentName,
    val description: String,
    /** false = handled by a secure element (SIM/eSE) rather than the app. */
    val onHost: Boolean,
    /** Only for "other" services, on Androids that let you switch them (15+). */
    val enabled: Boolean?,
)

data class NfcSnapshot(
    /** NfcAdapter.STATE_*: 1 off, 2 turning on, 3 on, 4 turning off. */
    val state: Int,
    /** Null where the phone doesn't support it. */
    val secure: Boolean?,
    val powerSave: Boolean?,
    val reader: Boolean?,
    /** Package → may open when a tag is read; null where unsupported. */
    val tagApps: Map<String, Boolean>?,
    val payment: List<NfcService>,
    val other: List<NfcService>,
    /** The default payment app's package (wallet role on 15+, else the default payment service). */
    val defaultPayment: String?,
    /** true = "unless another payment app is open". */
    val foreground: Boolean,
) {
    val on get() = state == 3 || state == 2
}

object NfcRepository {
    private const val TAG = "NFC"
    const val WALLET_ROLE = "android.app.role.WALLET"
    private val _snapshot = MutableStateFlow<NfcSnapshot?>(null)
    val snapshot: StateFlow<NfcSnapshot?> = _snapshot
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val user get() = android.os.Process.myUid() / 100_000
    /** Android 15 made the default payment app a role ("Wallet"). */
    val usesWalletRole get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    private fun command(context: Context, args: String) = helperCommand(context, NfcMain::class.java) + " " + args

    suspend fun refresh(context: Context) {
        if (!ShizukuShell.isAvailable) {
            _error.value = tr("Needs Shizuku (or root) to read NFC")
            return
        }
        val r = ShizukuShell.run(
            command(context, "dump $user") +
                "; echo \"pay=$(settings get secure nfc_payment_default_component)\"" +
                "; echo \"fg=$(settings get secure nfc_payment_foreground)\"" +
                (if (usesWalletRole) "; echo \"wallet=$(cmd role get-role-holders --user $user $WALLET_ROLE)\"" else ""),
        )
        val json = r.output.lines().lastOrNull { it.startsWith("{") }
        if (json == null) {
            _error.value = r.message.ifBlank { tr("Couldn't read NFC") }.removePrefix("error: ")
            return
        }
        val extra = r.output.lines().filter { '=' in it && !it.startsWith("{") }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
        runCatching { parse(JSONObject(json), extra) }
            .onSuccess { _snapshot.value = it; _error.value = null }
            .onFailure { AppLog.e(TAG, "Couldn't parse the NFC dump", it); _error.value = tr("Couldn't read NFC") }
    }

    private fun parse(o: JSONObject, extra: Map<String, String>): NfcSnapshot {
        fun opt(k: String) = if (o.has(k)) o.getBoolean(k) else null
        val pay = extra["pay"]?.takeIf { it.isNotBlank() && it != "null" }?.let { ComponentName.unflattenFromString(it)?.packageName }
        val wallet = extra["wallet"]?.lines()?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() && it != "null" }
        return NfcSnapshot(
            state = o.getInt("state"),
            secure = opt("secure"),
            powerSave = opt("powerSave"),
            reader = opt("reader"),
            tagApps = o.optJSONObject("tagApps")?.let { m -> m.keys().asSequence().associateWith { m.getBoolean(it) } },
            payment = services(o.optJSONArray("payment")),
            other = services(o.optJSONArray("other")),
            defaultPayment = if (usesWalletRole) wallet else pay,
            foreground = extra["fg"] == "1",
        )
    }

    private fun services(a: JSONArray?): List<NfcService> = if (a == null) emptyList() else (0 until a.length()).map {
        val s = a.getJSONObject(it)
        NfcService(
            ComponentName.unflattenFromString(s.getString("component"))!!,
            s.optString("description"),
            s.optBoolean("onHost", true),
            if (s.has("enabled")) s.getBoolean("enabled") else null,
        )
    }

    private suspend fun run(label: String, cmd: String): ShellResult =
        ShizukuShell.run(cmd).also { if (!it.ok) AppLog.w(TAG, "$label failed: ${it.message}") else AppLog.i(TAG, label) }

    suspend fun setSecure(context: Context, on: Boolean) = run("require unlock $on", command(context, "secure ${if (on) "on" else "off"}"))
    suspend fun setPowerSave(context: Context, on: Boolean) = run("power saving $on", command(context, "powersave ${if (on) "on" else "off"}"))
    suspend fun setReader(context: Context, on: Boolean) = run("reader $on", command(context, "reader ${if (on) "on" else "off"}"))
    suspend fun setOther(context: Context, service: ComponentName, on: Boolean) =
        run("other ${service.flattenToShortString()} $on", command(context, "other $user ${service.flattenToString()} ${if (on) "on" else "off"}"))
    suspend fun setTagApp(context: Context, pkg: String, on: Boolean) = run("tag app $pkg $on", command(context, "tagapp $user $pkg ${if (on) "on" else "off"}"))

    /** [pkg] null = no default payment app. */
    suspend fun setDefaultPayment(context: Context, pkg: String?, services: List<NfcService>): ShellResult = when {
        usesWalletRole && pkg == null -> run("wallet none", "cmd role clear-role-holders --user $user $WALLET_ROLE")
        usesWalletRole -> run("wallet $pkg", "cmd role add-role-holder --user $user $WALLET_ROLE $pkg")
        else -> {
            val c = services.firstOrNull { it.component.packageName == pkg }?.component?.flattenToString() ?: "none"
            run("payment $c", command(context, "payment $user $c"))
        }
    }

    suspend fun setForeground(on: Boolean) = run("payment foreground $on", "settings put secure nfc_payment_foreground ${if (on) 1 else 0}")
}

/** Developer options for NFC; names as Android's Settings app uses them. Need root (persist.*) and a restart. */
enum class NfcProperty(val key: String, val title: String, val summary: String, val on: String, val off: String) {
    SnoopLog("persist.nfc.snoop_log_mode", tr("NFC NCI unfiltered log"), tr("Log full NFC packets (may include private data) · restart to apply"), "full", "filtered"),
    VendorLog("persist.nfc.vendor_debug_enabled", tr("NFC verbose vendor log"), tr("Extra vendor logs in bug reports · restart to apply"), "true", "false"),
    ;

    companion object {
        suspend fun read(): Map<String, String> {
            val r = ShizukuShell.run(entries.joinToString("; ") { "echo \"${it.key}=$(getprop ${it.key})\"" })
            return r.output.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
        }

        suspend fun write(p: NfcProperty, on: Boolean): ShellResult {
            val value = if (on) p.on else p.off
            val r = ShizukuShell.run("setprop ${p.key} $value; getprop ${p.key}")
            return if (r.output.trim().lines().lastOrNull() == value) ShellResult(0, "ok", "")
            else ShellResult(1, "", if (ShizukuShell.usesSu) r.message else tr("Android only lets root (or its Settings app) change this"))
        }
    }
}
