package com.codrutsoft.codysettings.core.logging

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import java.util.Locale

/**
 * The app's texts in the language picked in Android's Settings > Apps > Cody Settings > Language.
 *
 * Code keeps the English text; [tr] looks up its translation in res/values-xx/tr.xml, where each text is
 * stored under "t_" + a hash of the English (tools/translations makes those files). A text with no
 * translation shows in English.
 */
object Tr {
    @Volatile private var res: Resources? = null
    private val ids = HashMap<String, Int>()
    private var pkg = ""

    /** The language the process started with; a different one means the app restarts (see MainActivity). */
    var startLocale: Locale? = null
        private set

    fun init(context: Context) {
        pkg = context.packageName
        update(context.resources)
        if (startLocale == null) startLocale = context.resources.configuration.locales[0]
    }

    /** The resources in the language now in use (the activity's, which follow the per-app language). */
    fun update(resources: Resources) { res = resources }

    /** FNV-1a, 64 bit, of the UTF-8 text: the same in tools/translations/tr.py. */
    fun key(text: String): String {
        var h = -0x340d631b7bdddcdbL
        for (b in text.toByteArray(Charsets.UTF_8)) { h = h xor (b.toLong() and 0xff); h *= 0x100000001b3L }
        return "t_" + java.lang.Long.toHexString(h)
    }

    @SuppressLint("DiscouragedApi")
    internal fun lookup(en: String): String {
        val r = res ?: return en
        val id = synchronized(ids) { ids.getOrPut(en) { r.getIdentifier(key(en), "string", pkg) } }
        if (id == 0) return en
        val s = runCatching { r.getString(id) }.getOrDefault(en)
        // Android drops spaces at the ends of resource texts: put back the ones the English has (" · needs root").
        val lead = en.takeWhile { it == ' ' }
        val trail = en.takeLastWhile { it == ' ' }.takeIf { it.length < en.length }.orEmpty()
        return lead + s.trim(' ') + trail
    }
}

/** [en] in the app's language. */
fun tr(en: String): String = Tr.lookup(en)

/** [en] in the app's language, with %1$s... filled in from [args]. */
fun tr(en: String, vararg args: Any?): String = runCatching { String.format(Tr.lookup(en), *args) }.getOrElse { String.format(en, *args) }
