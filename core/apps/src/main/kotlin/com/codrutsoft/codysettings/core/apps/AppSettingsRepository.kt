package com.codrutsoft.codysettings.core.apps

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.shizuku.ShellResult
import com.codrutsoft.codysettings.core.shizuku.ShizukuShell

/** Android's three battery modes for an app. */
enum class BatteryMode(val label: String, val summary: String) {
    Unrestricted(tr("Unrestricted"), tr("Runs freely in the background. May use more battery.")),
    Optimized(tr("Optimized"), tr("Android balances background use and battery. Recommended.")),
    Restricted(tr("Restricted"), tr("Background activity is blocked. Notifications may be late.")),
}

/** A "special access" switch backed by an app op, like Settings › Special app access. */
data class SpecialAccess(
    val op: String,
    val title: String,
    val summary: String,
    /** Shown only for apps that ask for this permission; null = shown for every app. */
    val permission: String?,
    /** Mode used when switched off. */
    val offMode: String = "deny",
)

val SPECIAL_ACCESS = listOf(
    SpecialAccess(
        "PROJECT_MEDIA", tr("Record screen without asking"),
        tr("Skips the \"Start recording or casting?\" prompt, e.g. for Phone Link. ADB only."), null, offMode = "default",
    ),
    SpecialAccess("WRITE_SETTINGS", tr("Modify system settings"), tr("Change brightness, ringtone and other system settings"), "android.permission.WRITE_SETTINGS"),
    SpecialAccess("SYSTEM_ALERT_WINDOW", tr("Display over other apps"), tr("Draw on top of other apps"), "android.permission.SYSTEM_ALERT_WINDOW"),
    SpecialAccess("REQUEST_INSTALL_PACKAGES", tr("Install unknown apps"), tr("Install APKs from this app"), "android.permission.REQUEST_INSTALL_PACKAGES"),
    SpecialAccess("MANAGE_EXTERNAL_STORAGE", tr("All files access"), tr("Read and change every file in storage"), "android.permission.MANAGE_EXTERNAL_STORAGE"),
    SpecialAccess("SCHEDULE_EXACT_ALARM", tr("Alarms & reminders"), tr("Set exact alarms and time-critical reminders"), "android.permission.SCHEDULE_EXACT_ALARM"),
    SpecialAccess("GET_USAGE_STATS", tr("Usage access"), tr("See which apps you use and how often"), "android.permission.PACKAGE_USAGE_STATS", offMode = "ignore"),
)

/** Default-app roles worth showing, with readable names. */
val ROLES = linkedMapOf(
    "android.app.role.BROWSER" to tr("Browser"),
    "android.app.role.HOME" to tr("Home (launcher)"),
    "android.app.role.DIALER" to tr("Phone"),
    "android.app.role.SMS" to "SMS",
    "android.app.role.ASSISTANT" to tr("Digital assistant"),
    "android.app.role.CALL_SCREENING" to tr("Caller ID & spam"),
    "android.app.role.WALLET" to tr("Wallet"),
    "android.app.role.NOTES" to tr("Notes"),
)

data class LinkDomain(val domain: String, val verified: Boolean, val selected: Boolean)

/** Per-app settings that need Shizuku to read. */
data class PerAppSettings(
    /** null when the app has no notification permission entry (Android decides). */
    val notificationsAllowed: Boolean?,
    val manageIfUnused: Boolean,
    val battery: BatteryMode,
    /** The system exempts this app from battery optimization; the user can't change it. */
    val batteryLockedBySystem: Boolean,
    val backgroundData: Boolean,
    val unrestrictedData: Boolean,
    val dataSaverOn: Boolean,
    /** null when the app doesn't declare any web links. */
    val openLinks: Boolean?,
    val domains: List<LinkDomain>,
    /** Readable names of the default-app roles this app holds. */
    val roles: List<String>,
    /** App op name → mode ("allow", "default", "deny", "ignore", …). */
    val opModes: Map<String, String>,
)

/**
 * Reads and changes per-app settings through Shizuku. Every command here was checked
 * on Android 17 (emulator) with `adb shell`; Shizuku runs them with the same rights.
 */
object AppSettingsRepository {
    private val OPS = listOf("AUTO_REVOKE_PERMISSIONS_IF_UNUSED", "RUN_ANY_IN_BACKGROUND") + SPECIAL_ACCESS.map { it.op }

    suspend fun load(app: AppEntry): PerAppSettings? {
        if (!ShizukuShell.isAvailable) return null
        val p = Shell.safe(app.packageName)
        val u = Shell.userId
        val script = buildString {
            appendLine("echo @@notif; dumpsys package $p | grep -m1 'android.permission.POST_NOTIFICATIONS: granted='")
            appendLine("echo @@ops; for op in ${OPS.joinToString(" ")}; do echo \"#\$op\"; cmd appops get $p \$op; done")
            appendLine("echo @@idle; dumpsys deviceidle whitelist | grep ',$p,'")
            appendLine("echo @@deny; cmd netpolicy list restrict-background-blacklist")
            appendLine("echo @@allow; cmd netpolicy list restrict-background-whitelist")
            appendLine("echo @@saver; cmd netpolicy get restrict-background")
            appendLine("echo @@links; pm get-app-links --user $u $p")
            appendLine("echo @@roles; for r in ${ROLES.keys.joinToString(" ")}; do echo \"\$r=\$(cmd role get-role-holders --user $u \$r)\"; done")
            appendLine("echo @@end")
        }
        val r = ShizukuShell.run(script)
        if (r.output.isBlank()) return null
        val sections = splitSections(r.output)

        val notif = sections["notif"].orEmpty().firstOrNull()?.let { it.contains("granted=true") }

        val ops = parseOps(sections["ops"].orEmpty())
        val idle = sections["idle"].orEmpty().filter { it.isNotBlank() }
        val restricted = ops["RUN_ANY_IN_BACKGROUND"] == "ignore"
        val userExempt = idle.any { it.startsWith("user,") }
        val systemExempt = idle.any { it.startsWith("system") }
        val battery = when {
            restricted -> BatteryMode.Restricted
            userExempt || systemExempt -> BatteryMode.Unrestricted
            else -> BatteryMode.Optimized
        }

        fun uids(section: String) = sections[section].orEmpty().joinToString(" ")
            .substringAfter(':', "").split(' ').mapNotNull { it.trim().toIntOrNull() }.toSet()
        val denied = uids("deny")
        val allowed = uids("allow")
        val saver = sections["saver"].orEmpty().any { it.contains("enabled") }

        val (openLinks, domains) = parseLinks(sections["links"].orEmpty())

        val roles = sections["roles"].orEmpty().mapNotNull { line ->
            val role = line.substringBefore('=')
            val holders = line.substringAfter('=', "").split(' ', ';', ',').map { it.trim() }
            if (p in holders) ROLES[role] else null
        }

        return PerAppSettings(
            notificationsAllowed = notif,
            // "default" means Android manages it, which is on unless the app is exempt.
            manageIfUnused = ops["AUTO_REVOKE_PERMISSIONS_IF_UNUSED"] != "ignore",
            battery = battery,
            batteryLockedBySystem = systemExempt,
            backgroundData = app.uid !in denied,
            unrestrictedData = app.uid in allowed,
            dataSaverOn = saver,
            openLinks = openLinks,
            domains = domains,
            roles = roles,
            opModes = ops,
        )
    }

    // ----- writes -----

    suspend fun setRuntimePermission(pkg: String, permission: String, grant: Boolean): ShellResult =
        ShizukuShell.run("pm ${if (grant) "grant" else "revoke"} ${Shell.safe(pkg)} ${Shell.safe(permission)}")

    suspend fun setNotifications(pkg: String, allow: Boolean) =
        setRuntimePermission(pkg, "android.permission.POST_NOTIFICATIONS", allow)

    suspend fun setOp(pkg: String, op: String, mode: String): ShellResult {
        require(mode in setOf("allow", "ignore", "deny", "default", "foreground"))
        return ShizukuShell.run("cmd appops set ${Shell.safe(pkg)} ${Shell.safe(op)} $mode")
    }

    suspend fun setManageIfUnused(pkg: String, on: Boolean) =
        setOp(pkg, "AUTO_REVOKE_PERMISSIONS_IF_UNUSED", if (on) "allow" else "ignore")

    /** Same steps as Android's own battery page (AOSP BatteryOptimizeUtils). */
    suspend fun setBattery(pkg: String, mode: BatteryMode): ShellResult {
        val p = Shell.safe(pkg)
        return ShizukuShell.run(
            when (mode) {
                BatteryMode.Unrestricted -> "cmd appops set $p RUN_ANY_IN_BACKGROUND allow && dumpsys deviceidle whitelist +$p"
                BatteryMode.Optimized -> "cmd appops set $p RUN_ANY_IN_BACKGROUND allow && dumpsys deviceidle whitelist -$p"
                BatteryMode.Restricted -> "cmd appops set $p RUN_ANY_IN_BACKGROUND ignore && dumpsys deviceidle whitelist -$p"
            },
        )
    }

    suspend fun setBackgroundData(uid: Int, allowed: Boolean) =
        ShizukuShell.run("cmd netpolicy ${if (allowed) "remove" else "add"} restrict-background-blacklist $uid")

    suspend fun setUnrestrictedData(uid: Int, on: Boolean) =
        ShizukuShell.run("cmd netpolicy ${if (on) "add" else "remove"} restrict-background-whitelist $uid")

    /** Data Saver for the whole phone. */
    suspend fun setDataSaver(on: Boolean) = ShizukuShell.run("cmd netpolicy set restrict-background $on")

    suspend fun setOpenLinks(pkg: String, on: Boolean) =
        ShizukuShell.run("pm set-app-links-allowed --user ${Shell.userId} --package ${Shell.safe(pkg)} $on")

    /** Adds or removes one site from the links this app opens (verified sites can't be changed). */
    suspend fun setLinkSelected(pkg: String, domain: String, on: Boolean) =
        ShizukuShell.run(
            "pm set-app-links-user-selection --user ${Shell.userId} --package ${Shell.safe(pkg)} $on ${Shell.quote(domain)}",
        )

    suspend fun setAllLinksSelected(pkg: String, on: Boolean) =
        ShizukuShell.run("pm set-app-links-user-selection --user ${Shell.userId} --package ${Shell.safe(pkg)} $on all")

    // ----- parsing -----

    private fun splitSections(text: String): Map<String, List<String>> {
        val map = LinkedHashMap<String, MutableList<String>>()
        var current: MutableList<String>? = null
        text.lines().forEach { line ->
            if (line.startsWith("@@")) current = mutableListOf<String>().also { map[line.removePrefix("@@").trim()] = it }
            else current?.add(line)
        }
        return map
    }

    /** `cmd appops get` prints "OP: mode; …" when set, otherwise "Default mode: mode". */
    private fun parseOps(lines: List<String>): Map<String, String> {
        val result = HashMap<String, String>()
        var op: String? = null
        lines.forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("#") -> op = line.removePrefix("#")
                op != null && line.startsWith("$op:") ->
                    result[op!!] = line.substringAfter(':').substringBefore(';').trim()
                op != null && line.startsWith("Default mode:") && op !in result ->
                    result[op!!] = line.substringAfter(':').trim()
            }
        }
        return result
    }

    private fun parseLinks(lines: List<String>): Pair<Boolean?, List<LinkDomain>> {
        val states = LinkedHashMap<String, String>()
        val enabled = HashSet<String>()
        // Sites the app lists without asking Android to verify them only show up in these two lists.
        val disabled = LinkedHashSet<String>()
        var allowed: Boolean? = null
        var mode = ""
        lines.forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("Domain verification state:") -> mode = "state"
                line.startsWith("User ") -> mode = "user"
                line.startsWith("Verification link handling allowed:") -> allowed = line.endsWith("true")
                line == "Enabled:" -> mode = "enabled"
                line == "Disabled:" -> mode = "disabled"
                line.isEmpty() || line.endsWith(":") && !line.contains(' ') && mode != "state" -> Unit
                mode == "state" && line.contains(": ") -> states[line.substringBefore(": ")] = line.substringAfter(": ")
                mode == "enabled" -> enabled += line
                mode == "disabled" -> disabled += line
            }
        }
        val all = LinkedHashSet<String>().apply { addAll(states.keys); addAll(enabled); addAll(disabled) }
        if (all.isEmpty()) return null to emptyList()
        val verifiedStates = setOf("verified", "system_configured", "approved", "migrated", "restored", "pre_verified")
        val domains = all.map { domain ->
            LinkDomain(domain, verified = states[domain] in verifiedStates, selected = domain in enabled)
        }
        return allowed to domains
    }
}
