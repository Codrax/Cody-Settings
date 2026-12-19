package com.codrutsoft.codysettings.feature.apps

import com.codrutsoft.codysettings.core.logging.tr

import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.content.res.XmlResourceParser
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codrutsoft.codysettings.core.ui.ScreenScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser

/** The app's AndroidManifest.xml, decoded from the installed APK. */
@Composable
internal fun ManifestScreen(packageName: String, label: String, onBack: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    val text by produceState<Result<String>?>(null, packageName) {
        value = withContext(Dispatchers.IO) { runCatching { readManifest(context, packageName) } }
    }
    ScreenScaffold(
        title = tr("Manifest"),
        onBack = onBack,
        compactTitle = true,
        actions = {
            val xml = text?.getOrNull()
            if (xml != null) {
                IconButton(onClick = { openManifestExternally(context, packageName, xml) }) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, tr("Open in another app"))
                }
                IconButton(onClick = { copy(context, tr("Manifest"), xml) }) { Icon(Icons.Rounded.ContentCopy, tr("Copy")) }
                IconButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, "$label AndroidManifest.xml")
                        .putExtra(Intent.EXTRA_TEXT, xml)
                    context.startActivity(Intent.createChooser(send, tr("Share manifest")))
                }) { Icon(Icons.Rounded.Share, tr("Share")) }
            }
        },
    ) { padding ->
        val result = text
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopStart) {
            when {
                result == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                result.isFailure -> Text(
                    tr("Can't read the manifest: %1\$s", result.exceptionOrNull()?.message),
                    Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.error,
                )
                else -> SelectionContainer {
                    Text(
                        result.getOrThrow(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(16.dp),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/**
 * Saves [xml] as `<package>_AndroidManifest.xml` and opens it in the app the user picks (text editors, XML viewers…).
 * Shared through the Files feature's FileProvider (cache/edit/), read-only.
 */
internal fun openManifestExternally(context: Context, packageName: String, xml: String) {
    val dir = java.io.File(context.cacheDir, "edit/manifests").apply { mkdirs() }
    val file = java.io.File(dir, "${packageName}_AndroidManifest.xml").apply { writeText(xml) }
    val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    // XML viewers first; many text editors only say they open text/plain.
    fun viewAs(type: String) = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val view = listOf("text/xml", "application/xml", "text/plain")
        .map(::viewAs)
        .firstOrNull { context.packageManager.queryIntentActivities(it, 0).isNotEmpty() } ?: viewAs("text/plain")
    val chooser = Intent.createChooser(view, tr("Open manifest with")).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(chooser)
    } catch (e: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, tr("No app can open XML files"), android.widget.Toast.LENGTH_SHORT).show()
    }
}

/** Reads and opens the manifest of [packageName] in another app, without showing it here first. */
internal suspend fun openManifestExternally(context: Context, packageName: String) {
    val xml = withContext(Dispatchers.IO) { runCatching { readManifest(context, packageName) } }
    xml.onSuccess { openManifestExternally(context, packageName, it) }
        .onFailure { android.widget.Toast.makeText(context, tr("Can't read the manifest: %1\$s", it.message), android.widget.Toast.LENGTH_LONG).show() }
}

private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

/** Decodes the binary manifest through the app's own resources, so references show by name. */
private fun readManifest(context: Context, packageName: String): String {
    val other = context.createPackageContext(packageName, Context.CONTEXT_IGNORE_SECURITY)
    val res = other.resources
    val parser = other.assets.openXmlResourceParser("AndroidManifest.xml")
    return parser.use { toXml(it, res) }
}

private fun toXml(p: XmlResourceParser, res: Resources): String {
    val out = StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
    var depth = 0
    var openTag = false // the last start tag is still waiting for ">" or "/>"
    while (true) {
        when (p.next()) {
            XmlPullParser.END_DOCUMENT -> break
            XmlPullParser.START_TAG -> {
                if (openTag) out.append(">\n")
                val indent = "    ".repeat(depth)
                out.append(indent).append('<').append(p.name)
                if (depth == 0) out.append("\n").append(indent).append("    xmlns:android=\"").append(ANDROID_NS).append('"')
                for (i in 0 until p.attributeCount) {
                    val ns = p.getAttributeNamespace(i)
                    val prefix = when {
                        ns == ANDROID_NS -> "android:"
                        ns.isNullOrEmpty() -> ""
                        else -> ns.substringAfterLast('/') + ":"
                    }
                    out.append('\n').append(indent).append("    ").append(prefix).append(p.getAttributeName(i))
                        .append("=\"").append(escape(attributeValue(p, i, res))).append('"')
                }
                openTag = true
                depth++
            }
            XmlPullParser.END_TAG -> {
                depth--
                if (openTag) out.append(" />\n")
                else out.append("    ".repeat(depth)).append("</").append(p.name).append(">\n")
                openTag = false
            }
        }
    }
    return out.toString()
}

/** A resource reference reads as @type/name; anything else as written. */
private fun attributeValue(p: XmlResourceParser, i: Int, res: Resources): String {
    val raw = p.getAttributeValue(i) ?: ""
    if (raw.startsWith("@") || raw.startsWith("?")) {
        val id = p.getAttributeResourceValue(i, 0)
        if (id != 0) {
            val name = runCatching { res.getResourceName(id) }.getOrNull()
            if (name != null) {
                // "com.app:string/name" → "@string/name"; framework ones keep "android:".
                val pkg = name.substringBefore(':')
                val rest = name.substringAfter(':')
                return raw[0] + (if (pkg == "android") "android:" else "") + rest
            }
        }
    }
    return raw
}

private fun escape(s: String) = s.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")
