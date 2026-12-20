/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.tenki

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import org.breezyweather.R
import org.breezyweather.domain.settings.SettingsManager
import org.xmlpull.v1.XmlPullParser
import java.util.Date
import java.util.Locale

/**
 * shiroikuma fork: the app's own language — the first section of the UI page.
 *
 * The same mechanism as upstream's language setting (AppCompat's per-app locales, stored by the
 * system or, below Android 13, by AppCompat's own service), so the two can never disagree. The list
 * is the declaration the build writes (`xml/locales_config`), which the build cuts down to the
 * languages the app is fully or mostly translated into — so the picker, upstream's setting and the
 * system's own per-app language screen all show the same few.
 */
object TenkiLanguage {

    /** One line of the picker. [tag] is stored and applied; [shownTag] and [country] pick what is drawn. */
    data class Entry(val tag: String, val name: String, val region: String, val shownTag: String, val country: String)

    /**
     * The country each language is shown with when its tag names none: the main country of the
     * language, as ICU's likely subtags say — except Portuguese, which is Portugal's (白い熊,
     * 2026-11-27). Esperanto has none and keeps the globe.
     */
    private val COUNTRY = mapOf(
        "ar" to "EG", "az" to "AZ", "be" to "BY", "bg" to "BG", "bs" to "BA", "ca" to "ES", "cs" to "CZ",
        "da" to "DK", "de" to "DE", "el" to "GR", "en" to "US", "es" to "ES", "et" to "EE", "fa" to "IR",
        "fi" to "FI", "fr" to "FR", "ga" to "IE", "gl" to "ES", "he" to "IL", "hr" to "HR", "hu" to "HU",
        "id" to "ID", "it" to "IT", "ja" to "JP", "kn" to "IN", "ko" to "KR", "lt" to "LT", "lv" to "LV",
        "mk" to "MK", "nl" to "NL", "pl" to "PL", "pt" to "PT", "ro" to "RO", "ru" to "RU", "sk" to "SK",
        "sr" to "RS", "sv" to "SE", "ta" to "IN", "th" to "TH", "tr" to "TR", "uk" to "UA", "ur" to "PK",
        "vi" to "VN"
    )

    fun declaredTags(context: Context): List<String> {
        val tags = ArrayList<String>()
        runCatching {
            context.resources.getXml(R.xml.locales_config).use { parser ->
                while (parser.next() != XmlPullParser.END_DOCUMENT) {
                    if (parser.eventType == XmlPullParser.START_TAG && parser.name == "locale") {
                        parser.getAttributeValue("http://schemas.android.com/apk/res/android", "name")?.let { tags += it }
                    }
                }
            }
        }
        return tags
    }

    fun entry(tag: String): Entry {
        val locale = Locale.forLanguageTag(tag)
        val country = locale.country.ifEmpty { COUNTRY[locale.language].orEmpty() }
        val name = locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }
            .let { if (tag == "zh-CN" || tag == "zh-TW") locale.getDisplayName(locale) else it }
        val region = if (country.isEmpty()) "" else Locale(locale.language, country).getDisplayCountry(locale)
        val shown = if (locale.country.isEmpty() && country.isNotEmpty()) "${locale.language}-$country" else tag
        return Entry(tag, name.ifEmpty { tag }, region, shown, country)
    }

    /** Japanese and English, pinned on top of the picker in that order. */
    fun pinned(): List<Entry> = listOf(entry("ja"), entry("en-US").copy(tag = "en"))

    /** Every other declared language, sorted by its own name. */
    fun others(context: Context): List<Entry> = declaredTags(context)
        .filter { it != "ja" && it != "en" && !it.startsWith("en-") }
        .map(::entry)
        .sortedBy { it.name.lowercase() }

    /** The tag in force: empty while the app follows the system. */
    fun current(): String = AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag().orEmpty()

    fun currentName(context: Context): String = current().let { tag ->
        if (tag.isEmpty()) context.getString(R.string.tenki_language_system) else entry(tag).name
    }

    /** Applies [tag] (empty for the system's language) at once, to this app only. */
    fun set(context: Context, tag: String) {
        AppCompatDelegate.setApplicationLocales(
            if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)
        )
        context.getSharedPreferences(TenkiUiConfig.PREFS, Context.MODE_PRIVATE).edit()
            .putString("app_language", tag).apply()
        // Upstream's own language setting refreshes what it caches on this
        SettingsManager.getInstance(context).languageUpdateLastTimestamp = Date().time
    }

    /** The flag drawn for an entry; the globe for "System default" and for a language with no country. */
    fun flag(context: Context, country: String): Int {
        val id = if (country.isEmpty()) {
            0
        } else {
            context.resources.getIdentifier("tenki_flag_" + country.lowercase(), "drawable", context.packageName)
        }
        return if (id != 0) id else R.drawable.tenki_flag_globe
    }
}
