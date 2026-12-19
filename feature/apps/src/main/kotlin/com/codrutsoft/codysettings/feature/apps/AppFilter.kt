package com.codrutsoft.codysettings.feature.apps

import com.codrutsoft.codysettings.core.logging.tr

import com.codrutsoft.codysettings.core.ui.searchHas
import com.codrutsoft.codysettings.core.ui.searchStarts
import com.codrutsoft.codysettings.core.apps.AppEntry
import com.codrutsoft.codysettings.core.preferences.AppsSort

/**
 * Filter pills above the list. An app is shown when its kind (User/System) is selected
 * AND its state (Enabled/Disabled/Uninstalled) is selected.
 */
internal enum class AppFilter(val label: String) {
    User(tr("User")),
    System(tr("System")),
    Enabled(tr("Enabled")),
    Disabled(tr("Disabled")),
    Uninstalled(tr("Uninstalled")),
}

internal val DefaultFilters = setOf(AppFilter.User, AppFilter.System, AppFilter.Enabled, AppFilter.Disabled)

internal fun List<AppEntry>.filtered(
    query: String,
    filters: Set<AppFilter>,
    sort: AppsSort,
    permission: String? = null,
    descending: Boolean = sort.defaultDescending,
    sizes: Map<String, Long>? = null,
): List<AppEntry> {
    val q = query.trim()
    return asSequence()
        .filter { app ->
            val kindOk = if (app.isSystem) AppFilter.System in filters else AppFilter.User in filters
            val stateOk = when {
                app.isUninstalled -> AppFilter.Uninstalled in filters
                app.isEnabled -> AppFilter.Enabled in filters
                else -> AppFilter.Disabled in filters
            }
            kindOk && stateOk
        }
        .filter { app ->
            permission == null || permission in app.permissions
        }
        .filter { q.isEmpty() || it.label.searchHas(q) || it.packageName.searchHas(q) }
        .let { seq ->
            val comparator: Comparator<AppEntry> = when (sort) {
                AppsSort.Name -> compareBy { it.label.lowercase() }
                AppsSort.RecentlyUpdated -> compareBy { it.lastUpdateTime }
                AppsSort.RecentlyInstalled -> compareBy { it.firstInstallTime }
                AppsSort.Size -> compareBy { sizes?.get(it.packageName) ?: 0L }
            }
            seq.sortedWith(if (descending) comparator.reversed() else comparator)
        }
        .toList()
}
