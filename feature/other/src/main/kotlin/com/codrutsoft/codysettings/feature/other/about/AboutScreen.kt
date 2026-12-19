package com.codrutsoft.codysettings.feature.other.about

import com.codrutsoft.codysettings.core.logging.tr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Copyright
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.graphics.drawable.toBitmap
import com.codrutsoft.codysettings.core.shizuku.ShizukuManager
import com.codrutsoft.codysettings.core.shizuku.summary
import com.codrutsoft.codysettings.core.ui.IconTone
import com.codrutsoft.codysettings.core.ui.NavigationRow
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import com.codrutsoft.codysettings.core.ui.SectionHeader
import com.codrutsoft.codysettings.core.ui.SettingsGroup

private const val COPYRIGHT = "© 2026 Cody Settings"
private const val UAD_URL = "https://github.com/Universal-Debloater-Alliance/universal-android-debloater-next-generation"
private const val SHIZUKU_URL = "https://github.com/RikkaApps/Shizuku"

/** A link on the About page: opens [url], or copies [copyText] when there's no URL. */
private data class AboutLink(
    val title: String,
    val summary: String,
    val icon: ImageVector,
    val tone: IconTone,
    val url: String? = null,
    val copyText: String? = null,
)

private val LINKS = listOf(
    AboutLink(tr("Codrut Software"), "www.codrutsoft.com", Icons.Rounded.Language, IconTone.Primary, url = "https://www.codrutsoft.com"),
    AboutLink(tr("Codrut"), "codrut.net", Icons.Rounded.Public, IconTone.Secondary, url = "https://codrut.net"),
    AboutLink(tr("Email"), "codrut@codrutsoft.com", Icons.Rounded.Email, IconTone.Primary, url = "mailto:codrut@codrutsoft.com"),
    AboutLink(tr("Instagram"), "@_codrutx", Icons.Rounded.PhotoCamera, IconTone.Secondary, url = "https://www.instagram.com/_codrutx"),
    AboutLink(tr("Matrix"), "@codrut:codrutsoft.com", Icons.Rounded.AlternateEmail, IconTone.Tertiary, url = "https://matrix.to/#/@codrut:codrutsoft.com"),
    AboutLink(tr("Discord"), tr("@codrutx · tap to copy"), Icons.Rounded.Forum, IconTone.Tertiary, copyText = "codrutx"),
)

internal data class AppVersion(val name: String, val code: Long, val debug: Boolean)

internal fun appVersion(context: Context): AppVersion {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    val debug = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    return AppVersion(info.versionName ?: "?", PackageInfoCompat.getLongVersionCode(info), debug)
}

@Composable
fun AboutScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val version = remember { appVersion(context) }
    val appIcon = remember {
        context.packageManager.getApplicationIcon(context.packageName).toBitmap(256, 256).asImageBitmap()
    }
    val shizuku by ShizukuManager.state.collectAsState()

    ScreenScaffold(title = tr("About"), onBack = onBack, modifier = modifier) { padding ->
        com.codrutsoft.codysettings.core.ui.PageColumn(modifier = Modifier.fillMaxSize(), contentPadding = padding) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Image(appIcon, contentDescription = null, modifier = Modifier.size(96.dp))
                    Text(tr("Cody Settings"), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        tr("A cleaner, more powerful Settings app"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item { SectionHeader(tr("App")) }
            item {
                SettingsGroup {
                    NavigationRow(
                        title = tr("Version"),
                        summary = "${version.name} (${version.code})" + if (version.debug) tr(" · debug") else "",
                        icon = Icons.Rounded.NewReleases,
                    )
                    NavigationRow(
                        title = tr("Copyright"),
                        summary = COPYRIGHT,
                        icon = Icons.Rounded.Copyright,
                        iconTone = IconTone.Secondary,
                    )
                }
            }

            item { SectionHeader(tr("Links")) }
            item {
                SettingsGroup {
                    LINKS.forEach { link ->
                        NavigationRow(
                            title = link.title,
                            summary = link.summary,
                            icon = link.icon,
                            iconTone = link.tone,
                            trailing = {
                                Icon(
                                    if (link.url != null) Icons.AutoMirrored.Rounded.OpenInNew else Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                )
                            },
                            onClick = { openLink(context, link) },
                        )
                    }
                }
            }

            item { SectionHeader(tr("Credits")) }
            item {
                SettingsGroup {
                    NavigationRow(
                        title = tr("Universal Android Debloater"),
                        summary = tr("App removal ratings and descriptions · GPL-3.0"),
                        icon = Icons.Rounded.Shield,
                        iconTone = IconTone.Secondary,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UAD_URL)))
                        },
                    )
                    NavigationRow(
                        title = tr("Shizuku"),
                        summary = tr("ADB-level access without root · Apache-2.0"),
                        icon = Icons.Rounded.Bolt,
                        iconTone = IconTone.Tertiary,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_URL)))
                        },
                    )
                }
            }

            item { SectionHeader(tr("Device")) }
            item {
                SettingsGroup {
                    NavigationRow(
                        title = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
                        summary = tr("Android %1\$s (API %2\$s) · %3\$s", Build.VERSION.RELEASE, Build.VERSION.SDK_INT, Build.DEVICE),
                        icon = Icons.Rounded.Smartphone,
                    )
                    NavigationRow(
                        title = tr("Shizuku"),
                        summary = shizuku.summary(),
                        icon = Icons.Rounded.Bolt,
                        iconTone = IconTone.Tertiary,
                    )
                }
            }
        }
    }
}

private fun openLink(context: Context, link: AboutLink) {
    when {
        link.url != null -> {
            val uri = Uri.parse(link.url)
            val intent = if (uri.scheme == "mailto") Intent(Intent.ACTION_SENDTO, uri) else Intent(Intent.ACTION_VIEW, uri)
            runCatching { context.startActivity(intent) }.onFailure {
                Toast.makeText(context, tr("No app can open %1\$s", link.summary), Toast.LENGTH_SHORT).show()
            }
        }
        link.copyText != null -> {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            clipboard.setPrimaryClip(ClipData.newPlainText(link.title, link.copyText))
            // Android 13+ shows its own "copied" confirmation.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, tr("Copied %1\$s", link.copyText), Toast.LENGTH_SHORT).show()
            }
        }
    }
}
