/*
 * 白い熊 天気 (shiroikuma-tenki) fork: the custom-UI config store.
 * SPDX-License-Identifier: LGPL-3.0-only
 */

package org.breezyweather.tenki

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONObject

/**
 * SharedPreferences-backed configuration for the 白い熊 天気 UI.
 *
 * Every knob the UI page exposes lives here, seeded to the house black-yellow scheme: black
 * background, pure yellow (`#FFFF00` — never a softer yellow) text and borders. Sizes are stored
 * as plain integers (sp for text, dp for everything else) so a slider can drive them straight,
 * and every border/divider/roundness knob is allowed to reach **0** = "draw nothing".
 *
 * The store is deliberately flat and string-keyed: [toJson]/[fromJson] then serialise the whole
 * thing for the Export/Import panel without a schema to maintain in two places.
 */
class TenkiUiConfig(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    init {
        // shiroikuma fork: a graph size we ship a new default for is let go of once, so the new
        // one is what the card actually opens at. See [CHART_DEFAULTS_REV].
        if (prefs.getInt(KEY_CHART_DEFAULTS_REV, 0) < CHART_DEFAULTS_REV) {
            prefs.edit {
                remove(KEY_HOURLY_CHART_HEIGHT)
                remove(KEY_DAILY_CHART_HEIGHT)
                putInt(KEY_CHART_DEFAULTS_REV, CHART_DEFAULTS_REV)
            }
        }
    }

    private fun int(key: String, def: Int) = prefs.getInt(key, def)
    private fun putInt(key: String, v: Int) = prefs.edit { putInt(key, v) }
    private fun str(key: String, def: String = "") = prefs.getString(key, def) ?: def
    private fun putStr(key: String, v: String) = prefs.edit { putString(key, v) }
    private fun bool(key: String, def: Boolean) = prefs.getBoolean(key, def)
    private fun putBool(key: String, v: Boolean) = prefs.edit { putBoolean(key, v) }

    // ------------------------------------------------------------------ master

    /**
     * Whether the house theme paints the app at all. On by default — the fork ships black-yellow.
     * Off hands the app back to upstream's Material 3 / dynamic-colour theme, which is the only
     * honest escape hatch from a fully custom palette.
     */
    var enabled: Boolean
        get() = bool(KEY_ENABLED, true)
        set(v) = putBool(KEY_ENABLED, v)

    // ---------------------------------------------------------------- colours

    var background: Int
        get() = int(KEY_BG, BLACK)
        set(v) = putInt(KEY_BG, v)

    /** Cards, sheets, dialogs — anything drawn on top of [background]. */
    var surface: Int
        get() = int(KEY_SURFACE, BLACK)
        set(v) = putInt(KEY_SURFACE, v)

    var textColor: Int
        get() = int(KEY_TEXT, YELLOW)
        set(v) = putInt(KEY_TEXT, v)

    /** Secondary/summary text. Defaults to a dimmed yellow so rows stay readable. */
    var textDimColor: Int
        get() = int(KEY_TEXT_DIM, YELLOW_DIM)
        set(v) = putInt(KEY_TEXT_DIM, v)

    var accentColor: Int
        get() = int(KEY_ACCENT, YELLOW)
        set(v) = putInt(KEY_ACCENT, v)

    var borderColor: Int
        get() = int(KEY_BORDER, YELLOW)
        set(v) = putInt(KEY_BORDER, v)

    var dividerColor: Int
        get() = int(KEY_DIVIDER, YELLOW)
        set(v) = putInt(KEY_DIVIDER, v)

    var iconColor: Int
        get() = int(KEY_ICON, YELLOW)
        set(v) = putInt(KEY_ICON, v)

    /** Warnings — the "no backup directory set" line, failures. */
    var warnColor: Int
        get() = int(KEY_WARN, RED)
        set(v) = putInt(KEY_WARN, v)

    // ------------------------------------------------------------- typography

    /** "" = system default; `@sans` / `@serif` / … = built-in; else an imported file name. */
    var fontFamily: String
        get() = str(KEY_FONT_FAMILY)
        set(v) = putStr(KEY_FONT_FAMILY, v)

    /** 100..900 in Compose terms; 400 = regular. */
    var fontWeight: Int
        get() = int(KEY_FONT_WEIGHT, 400)
        set(v) = putInt(KEY_FONT_WEIGHT, v)

    var fontItalic: Boolean
        get() = bool(KEY_FONT_ITALIC, false)
        set(v) = putBool(KEY_FONT_ITALIC, v)

    /** Body text, sp. */
    var fontSize: Int
        get() = int(KEY_FONT_SIZE, 16)
        set(v) = putInt(KEY_FONT_SIZE, v)

    /** Section headings, sp. */
    var headingSize: Int
        get() = int(KEY_HEADING_SIZE, 20)
        set(v) = putInt(KEY_HEADING_SIZE, v)

    var headingWeight: Int
        get() = int(KEY_HEADING_WEIGHT, 700)
        set(v) = putInt(KEY_HEADING_WEIGHT, v)

    /** Summaries / secondary lines, sp. */
    var labelSize: Int
        get() = int(KEY_LABEL_SIZE, 13)
        set(v) = putInt(KEY_LABEL_SIZE, v)

    /** Extra letter spacing, hundredths of an em (0 = none). */
    var letterSpacing: Int
        get() = int(KEY_LETTER_SPACING, 0)
        set(v) = putInt(KEY_LETTER_SPACING, v)

    /** Line height as a percentage of the font size (100 = single). */
    var lineHeightPct: Int
        get() = int(KEY_LINE_HEIGHT, 130)
        set(v) = putInt(KEY_LINE_HEIGHT, v)

    // --------------------------------------------------------- shape & border

    /** dp; 0 = square corners. */
    var cornerRadius: Int
        get() = int(KEY_CORNER, 12)
        set(v) = putInt(KEY_CORNER, v)

    /** dp; 0 = no border drawn at all. */
    var borderWidth: Int
        get() = int(KEY_BORDER_W, 1)
        set(v) = putInt(KEY_BORDER_W, v)

    /** dp; 0 = no divider drawn. */
    var dividerWidth: Int
        get() = int(KEY_DIVIDER_W, 1)
        set(v) = putInt(KEY_DIVIDER_W, v)

    // ----------------------------------------------------------------- icons

    /** dp. */
    var iconSize: Int
        get() = int(KEY_ICON_SIZE, 24)
        set(v) = putInt(KEY_ICON_SIZE, v)

    /** 0..100 % of half the icon: 0 = square, 100 = circle. */
    var iconRoundness: Int
        get() = int(KEY_ICON_ROUND, 0)
        set(v) = putInt(KEY_ICON_ROUND, v)

    // --------------------------------------------------------------- density

    /** dp of vertical padding inside a list row. 白い熊's rule: tight by default. */
    var rowPadding: Int
        get() = int(KEY_ROW_PAD, 4)
        set(v) = putInt(KEY_ROW_PAD, v)

    /** dp of space between top-level groups — the only place padding is welcome. */
    var groupSpacing: Int
        get() = int(KEY_GROUP_SPACING, 10)
        set(v) = putInt(KEY_GROUP_SPACING, v)

    /** dp of indent added per nesting level on the UI page. */
    var indentStep: Int
        get() = int(KEY_INDENT, 18)
        set(v) = putInt(KEY_INDENT, v)

    // ---------------------------------------------------------------- header

    /**
     * How far the animated header is pushed from the ground colour towards the accent, 0..100 %.
     *
     * Upstream draws a live weather scene behind the temperature — a blue-to-white cloudscape, rain,
     * a meteor shower. We keep the scene and re-ink it: every pixel's brightness is mapped onto a
     * background → accent ramp, so the clouds read as the house yellow instead of white. 0 turns the
     * animation off altogether and leaves a flat ground, which is also the cheapest on battery; 100
     * takes the brightest cloud all the way to pure accent, which will fight the text sitting on it.
     */
    var headerIntensity: Int
        get() = int(KEY_HEADER_INTENSITY, 50)
        set(v) = putInt(KEY_HEADER_INTENSITY, v)

    // ------------------------------------------------------ trend charts

    /** Height of the hourly forecast graph, in dp — the card grows and shrinks with it. */
    var hourlyChartHeight: Int
        get() = int(KEY_HOURLY_CHART_HEIGHT, DEFAULT_HOURLY_CHART_HEIGHT)
        set(v) = putInt(KEY_HOURLY_CHART_HEIGHT, v)

    /**
     * Height of the daily forecast graph, in dp. Taller than the hourly one by default because a
     * day column carries more chrome — two label rows and two icons — above and below its plot.
     */
    var dailyChartHeight: Int
        get() = int(KEY_DAILY_CHART_HEIGHT, DEFAULT_DAILY_CHART_HEIGHT)
        set(v) = putInt(KEY_DAILY_CHART_HEIGHT, v)

    /**
     * How many hours of history the hourly graph opens with.
     *
     * Together with [hourlyHoursAhead] this is the width of the opening window: the columns share
     * the screen between them, and the vertical scale is fitted to exactly these hours. Everything
     * beyond stays scrollable.
     */
    var hourlyHoursBack: Int
        get() = int(KEY_HOURLY_HOURS_BACK, DEFAULT_HOURLY_HOURS_BACK)
        set(v) = putInt(KEY_HOURLY_HOURS_BACK, v)

    /** How many hours ahead the hourly graph opens with. See [hourlyHoursBack]. */
    var hourlyHoursAhead: Int
        get() = int(KEY_HOURLY_HOURS_AHEAD, DEFAULT_HOURLY_HOURS_AHEAD)
        set(v) = putInt(KEY_HOURLY_HOURS_AHEAD, v)

    /**
     * How far the hourly columns have been pinched apart, as a percentage — 100 being the width the
     * settings above ask for, 200 twice that with half as many hours on screen.
     *
     * Kept here rather than on the chart because the cards are recycled: a zoom held only by the
     * view would be lost the moment the card scrolled off the screen and came back.
     */
    var hourlyColumnZoom: Int
        get() = int(KEY_HOURLY_COLUMN_ZOOM, DEFAULT_COLUMN_ZOOM)
        set(v) = putInt(KEY_HOURLY_COLUMN_ZOOM, v)

    /** The same for the daily columns, which have no hours-ahead setting of their own. */
    var dailyColumnZoom: Int
        get() = int(KEY_DAILY_COLUMN_ZOOM, DEFAULT_COLUMN_ZOOM)
        set(v) = putInt(KEY_DAILY_COLUMN_ZOOM, v)

    /**
     * How many days the daily graph opens with.
     *
     * The daily card's answer to [hourlyHoursBack] + [hourlyHoursAhead]: these days share the width
     * between them — a column is the screen divided by this, not a fixed dp — and the temperature
     * scale is fitted to exactly them, so the warmest day you can see reaches the top of the pane.
     * The rest of the week stays there and scrolls.
     */
    var dailyDaysVisible: Int
        get() = int(KEY_DAILY_DAYS_VISIBLE, DEFAULT_DAILY_DAYS_VISIBLE)
        set(v) = putInt(KEY_DAILY_DAYS_VISIBLE, v)

    /**
     * Whether a swipe on one of a card's stacked charts carries the others with it.
     *
     * On by default: the charts already share a column axis, so scrolling them apart is the one way
     * left to compare the wrong day with the wrong day.
     */
    var chartScrollSync: Boolean
        get() = bool(KEY_CHART_SCROLL_SYNC, true)
        set(v) = putBool(KEY_CHART_SCROLL_SYNC, v)

    /**
     * Whether a card with several sources shows them as tabs, one at a time, rather than stacked.
     * On by default; each card can flip it for itself with the switch at its top right.
     */
    var sourcesAsTabs: Boolean
        get() = bool(KEY_SOURCES_AS_TABS, true)
        set(v) = putBool(KEY_SOURCES_AS_TABS, v)

    /** A card's own choice, or the default when it has made none. */
    fun sourcesAsTabsFor(card: String): Boolean = bool(KEY_SOURCES_AS_TABS + "_" + card, sourcesAsTabs)

    fun setSourcesAsTabsFor(card: String, v: Boolean) = putBool(KEY_SOURCES_AS_TABS + "_" + card, v)

    /** Forgets every card's own choice, so all of them follow the default again. */
    fun clearSourcesAsTabsPerCard() = prefs.edit {
        prefs.all.keys.filter { it.startsWith(KEY_SOURCES_AS_TABS + "_") }.forEach { remove(it) }
    }

    /**
     * Whether the Meteomap's clock reads 24-hour. On by default: a map of a country that keeps a
     * 24-hour clock has no business showing AM and PM.
     */
    var meteomapClock24h: Boolean
        get() = bool(KEY_METEOMAP_CLOCK_24H, true)
        set(v) = putBool(KEY_METEOMAP_CLOCK_24H, v)

    /**
     * The city labels switched **off** on the Meteomap, comma separated.
     *
     * Stored as the exclusions rather than the inclusions so a city added in a later build shows up
     * without anybody having to go and enable it.
     */
    var meteomapHiddenCities: String
        get() = str(KEY_METEOMAP_HIDDEN_CITIES)
        set(v) = putStr(KEY_METEOMAP_HIDDEN_CITIES, v)

    /** How big a city's reading is printed on the map, in dp. */
    var meteomapValueSize: Int
        get() = int(KEY_METEOMAP_VALUE_SIZE, DEFAULT_METEOMAP_VALUE_SIZE)
        set(v) = putInt(KEY_METEOMAP_VALUE_SIZE, v)

    /** And its name, under it. */
    var meteomapNameSize: Int
        get() = int(KEY_METEOMAP_NAME_SIZE, DEFAULT_METEOMAP_NAME_SIZE)
        set(v) = putInt(KEY_METEOMAP_NAME_SIZE, v)

    // ------------------------------------------------------ export directory

    /** SAF tree uri of the backup folder, "" when never set. */
    var exportDir: String
        get() = str(KEY_EXPORT_DIR)
        set(v) = putStr(KEY_EXPORT_DIR, v)

    // ------------------------------------------------------- recent colours

    /**
     * Most-recently-picked colours, newest first — the one-click swatch row above the RGBA
     * sliders. Seeded with the house palette so the row is useful on a fresh install.
     */
    fun recentColors(): List<Int> {
        val raw = str(KEY_RECENT)
        if (raw.isBlank()) return DEFAULT_SWATCHES
        return raw.split(',').mapNotNull { it.trim().toIntOrNull() }.ifEmpty { DEFAULT_SWATCHES }
    }

    fun rememberColor(color: Int) {
        val next = (listOf(color) + recentColors().filter { it != color }).take(MAX_RECENT)
        putStr(KEY_RECENT, next.joinToString(","))
    }

    // --------------------------------------------------------- serialisation

    /** Every knob as JSON — what the Export/Import panel writes into the backup zip. */
    fun toJson(): JSONObject = JSONObject().apply {
        prefs.all.forEach { (key, value) ->
            when (value) {
                is Int -> put(key, value)
                is Boolean -> put(key, value)
                is String -> put(key, value)
                else -> Unit
            }
        }
    }

    /** Restores a [toJson] snapshot. Unknown keys are ignored, so old backups still import. */
    /** `commit = true`: a restore must be on disk before the caller is told it is — see
     *  [org.breezyweather.tenki.TenkiBackup.restore], which is force-stopped the moment it replies. */
    fun fromJson(json: JSONObject) {
        prefs.edit(commit = true) {
            json.keys().forEach { key ->
                when (val value = json.get(key)) {
                    is Int -> putInt(key, value)
                    is Boolean -> putBoolean(key, value)
                    is String -> putString(key, value)
                    else -> Unit
                }
            }
        }
    }

    private fun colorKey(slot: TenkiUiState.ColorSlot) = when (slot) {
        TenkiUiState.ColorSlot.BACKGROUND -> KEY_BG
        TenkiUiState.ColorSlot.SURFACE -> KEY_SURFACE
        TenkiUiState.ColorSlot.TEXT -> KEY_TEXT
        TenkiUiState.ColorSlot.TEXT_DIM -> KEY_TEXT_DIM
        TenkiUiState.ColorSlot.ACCENT -> KEY_ACCENT
        TenkiUiState.ColorSlot.BORDER -> KEY_BORDER
        TenkiUiState.ColorSlot.DIVIDER -> KEY_DIVIDER
        TenkiUiState.ColorSlot.ICON -> KEY_ICON
        TenkiUiState.ColorSlot.WARN -> KEY_WARN
    }

    /** shiroikuma fork: one foundation colour back to its default. */
    fun resetColor(slot: TenkiUiState.ColorSlot) = prefs.edit(commit = true) { remove(colorKey(slot)) }

    fun isColorSet(slot: TenkiUiState.ColorSlot) = prefs.contains(colorKey(slot))

    /** shiroikuma fork: the UI page's own arrangement — section order and open sections — kept here
     *  so that it travels in the export with the colours. */
    var pageOrder: String
        get() = str(KEY_PAGE_ORDER)
        set(v) = putStr(KEY_PAGE_ORDER, v)
    var pageOpen: String
        get() = str(KEY_PAGE_OPEN)
        set(v) = putStr(KEY_PAGE_OPEN, v)

    /** Back to the house black-yellow defaults. */
    fun resetToDefaults() {
        // The backup directory is not a look, and re-picking a SAF tree means another permission
        // dance — a "restore the defaults" of the *theme* must not throw it away.
        val keptExportDir = exportDir
        prefs.edit { clear() }
        if (keptExportDir.isNotBlank()) exportDir = keptExportDir
    }

    companion object {
        const val PREFS = "tenki_ui"
        private const val KEY_PAGE_ORDER = "page_order"
        private const val KEY_PAGE_OPEN = "page_open"

        /** Pure yellow — 白い熊's yellow is never a softer shade. */
        const val YELLOW = 0xFFFFFF00.toInt()
        const val YELLOW_DIM = 0xFFB3B300.toInt()
        const val BLACK = 0xFF000000.toInt()
        const val RED = 0xFFFF3B30.toInt()

        private const val MAX_RECENT = 8
        private val DEFAULT_SWATCHES = listOf(
            YELLOW,
            BLACK,
            YELLOW_DIM,
            RED,
            0xFFFFFFFF.toInt(),
            0xFF808080.toInt(),
            0xFF00FF00.toInt(),
            0xFF00FFFF.toInt()
        )

        private const val KEY_ENABLED = "enabled"

        private const val KEY_BG = "color_background"
        private const val KEY_SURFACE = "color_surface"
        private const val KEY_TEXT = "color_text"
        private const val KEY_TEXT_DIM = "color_text_dim"
        private const val KEY_ACCENT = "color_accent"
        private const val KEY_BORDER = "color_border"
        private const val KEY_DIVIDER = "color_divider"
        private const val KEY_ICON = "color_icon"
        private const val KEY_WARN = "color_warn"

        private const val KEY_FONT_FAMILY = "font_family"
        private const val KEY_FONT_WEIGHT = "font_weight"
        private const val KEY_FONT_ITALIC = "font_italic"
        private const val KEY_FONT_SIZE = "font_size"
        private const val KEY_HEADING_SIZE = "heading_size"
        private const val KEY_HEADING_WEIGHT = "heading_weight"
        private const val KEY_LABEL_SIZE = "label_size"
        private const val KEY_LETTER_SPACING = "letter_spacing"
        private const val KEY_LINE_HEIGHT = "line_height_pct"

        private const val KEY_CORNER = "shape_corner"
        private const val KEY_BORDER_W = "shape_border_width"
        private const val KEY_DIVIDER_W = "shape_divider_width"

        private const val KEY_ICON_SIZE = "icon_size"
        private const val KEY_ICON_ROUND = "icon_roundness"

        private const val KEY_ROW_PAD = "density_row_padding"
        private const val KEY_GROUP_SPACING = "density_group_spacing"
        private const val KEY_INDENT = "density_indent"

        private const val KEY_HEADER_INTENSITY = "header_intensity"
        private const val KEY_HOURLY_CHART_HEIGHT = "hourly_chart_height"
        private const val KEY_DAILY_CHART_HEIGHT = "daily_chart_height"
        private const val KEY_HOURLY_HOURS_BACK = "hourly_hours_back"
        private const val KEY_HOURLY_HOURS_AHEAD = "hourly_hours_ahead"
        private const val KEY_HOURLY_COLUMN_ZOOM = "hourly_column_zoom"
        private const val KEY_DAILY_COLUMN_ZOOM = "daily_column_zoom"
        private const val KEY_DAILY_DAYS_VISIBLE = "daily_days_visible"
        private const val KEY_CHART_SCROLL_SYNC = "chart_scroll_sync"
        private const val KEY_SOURCES_AS_TABS = "sources_as_tabs"
        private const val KEY_CHART_DEFAULTS_REV = "chart_defaults_rev"
        private const val KEY_METEOMAP_CLOCK_24H = "meteomap_clock_24h"
        private const val KEY_METEOMAP_HIDDEN_CITIES = "meteomap_hidden_cities"
        private const val KEY_METEOMAP_VALUE_SIZE = "meteomap_value_size"
        private const val KEY_METEOMAP_NAME_SIZE = "meteomap_name_size"

        const val DEFAULT_HOURLY_CHART_HEIGHT = 275
        const val DEFAULT_DAILY_CHART_HEIGHT = 384
        const val DEFAULT_HOURLY_HOURS_BACK = 3
        const val DEFAULT_HOURLY_HOURS_AHEAD = 20
        const val DEFAULT_DAILY_DAYS_VISIBLE = 9

        /**
         * Which set of shipped graph sizes the store was last brought up to.
         *
         * A default only applies to a key nobody has written, so changing one leaves every phone
         * that ever touched that slider on the old size. Bumping this drops the keys whose shipped
         * value changed, once, and lets the new default take. A slider moved AFTER the bump stays
         * moved — the revision is stored, not compared to the value.
         */
        private const val CHART_DEFAULTS_REV = 1

        /** Percent. The pinch runs from a quarter of the asked-for width to four times it. */
        const val DEFAULT_COLUMN_ZOOM = 100
        const val MINIMUM_COLUMN_ZOOM = 25
        const val MAXIMUM_COLUMN_ZOOM = 400

        const val DEFAULT_METEOMAP_VALUE_SIZE = 21
        const val DEFAULT_METEOMAP_NAME_SIZE = 13

        private const val KEY_EXPORT_DIR = "export_dir"
        private const val KEY_RECENT = "recent_colors"
    }
}
