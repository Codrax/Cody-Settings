package com.codrutsoft.codysettings.feature.settings

import androidx.compose.foundation.lazy.LazyListScope
import com.codrutsoft.codysettings.core.logging.tr
import com.codrutsoft.codysettings.core.ui.AppNavigator
import com.codrutsoft.codysettings.core.ui.NavRequest
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.SearchHighlight
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup

/** A setting that lives on another page: opening it flashes its row there. No icon: that marks it as a link. */
internal data class RelatedLink(val title: String, val summary: String?, val route: String)

/** A "Related" section at the end of a page, with links to settings on other pages. */
internal fun LazyListScope.relatedLinks(vararg links: RelatedLink) = item(key = "related") {
    SectionHeader(tr("Related"))
    SettingsGroup {
        links.forEach { l ->
            NavigationRow(title = l.title, summary = l.summary, highlight = false, onClick = {
                SearchHighlight.set(l.title)
                AppNavigator.go(NavRequest.Open(l.route))
            })
        }
    }
}
