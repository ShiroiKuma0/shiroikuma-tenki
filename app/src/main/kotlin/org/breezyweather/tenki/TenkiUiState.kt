/*
 * 白い熊 天気 (shiroikuma-tenki) fork: live Compose state for the custom UI + the derived theme.
 * SPDX-License-Identifier: LGPL-3.0-only
 */

package org.breezyweather.tenki

import android.content.Context
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Observable mirror of [TenkiUiConfig]. Every setter writes through to SharedPreferences *and*
 * updates the Compose state, so dragging a slider repaints the whole app live — which is the point
 * of "always everything with preview": the preview is the app itself.
 *
 * There is exactly one instance, held by the application object and provided through
 * [LocalTenkiUi], so every Activity's Compose tree reads the same knobs.
 */
class TenkiUiState(context: Context) {

    private val config = TenkiUiConfig(context)

    /** shiroikuma fork: the per-item colour roles, see [TenkiRole]. */
    val roles = TenkiRoleStore(context)

    fun role(role: TenkiRole): Int = roles.overrides[role.key] ?: role.default(this)

    fun isRoleSet(role: TenkiRole) = role.key in roles.overrides

    fun setRole(role: TenkiRole, value: Int) {
        roles.set(role, value)
        config.rememberColor(value)
        recentColors = config.recentColors()
    }

    fun resetRole(role: TenkiRole) = roles.reset(role)

    fun isColorSet(slot: ColorSlot) = config.isColorSet(slot)

    fun resetColor(slot: ColorSlot) {
        config.resetColor(slot)
        reload()
    }

    /** Every colour back to the house defaults — the nine foundation colours and every role. */
    fun resetAllColors() {
        ColorSlot.entries.forEach { config.resetColor(it) }
        roles.resetAll()
        reload()
    }

    var pageOrder by mutableStateOf(config.pageOrder)
        private set
    var pageOpen by mutableStateOf(config.pageOpen)
        private set

    fun updatePageOrder(v: String) {
        config.pageOrder = v
        pageOrder = v
    }

    fun updatePageOpen(v: String) {
        config.pageOpen = v
        pageOpen = v
    }
    private val appContext = context.applicationContext

    var enabled by mutableStateOf(config.enabled)
        private set

    var background by mutableIntStateOf(config.background)
        private set
    var surface by mutableIntStateOf(config.surface)
        private set
    var textColor by mutableIntStateOf(config.textColor)
        private set
    var textDimColor by mutableIntStateOf(config.textDimColor)
        private set
    var accentColor by mutableIntStateOf(config.accentColor)
        private set
    var borderColor by mutableIntStateOf(config.borderColor)
        private set
    var dividerColor by mutableIntStateOf(config.dividerColor)
        private set
    var iconColor by mutableIntStateOf(config.iconColor)
        private set
    var warnColor by mutableIntStateOf(config.warnColor)
        private set

    var fontFamilyId by mutableStateOf(config.fontFamily)
        private set
    var fontWeight by mutableIntStateOf(config.fontWeight)
        private set
    var fontItalic by mutableStateOf(config.fontItalic)
        private set
    var fontSize by mutableIntStateOf(config.fontSize)
        private set
    var headingSize by mutableIntStateOf(config.headingSize)
        private set
    var headingWeight by mutableIntStateOf(config.headingWeight)
        private set
    var labelSize by mutableIntStateOf(config.labelSize)
        private set
    var letterSpacing by mutableIntStateOf(config.letterSpacing)
        private set
    var lineHeightPct by mutableIntStateOf(config.lineHeightPct)
        private set

    var cornerRadius by mutableIntStateOf(config.cornerRadius)
        private set
    var borderWidth by mutableIntStateOf(config.borderWidth)
        private set
    var dividerWidth by mutableIntStateOf(config.dividerWidth)
        private set

    var iconSize by mutableIntStateOf(config.iconSize)
        private set
    var iconRoundness by mutableIntStateOf(config.iconRoundness)
        private set

    var rowPadding by mutableIntStateOf(config.rowPadding)
        private set
    var groupSpacing by mutableIntStateOf(config.groupSpacing)
        private set
    var indentStep by mutableIntStateOf(config.indentStep)
        private set

    var headerIntensity by mutableIntStateOf(config.headerIntensity)

    // shiroikuma fork: the trend charts' geometry
    var hourlyChartHeight by mutableIntStateOf(config.hourlyChartHeight)
    var dailyChartHeight by mutableIntStateOf(config.dailyChartHeight)
    var hourlyHoursBack by mutableIntStateOf(config.hourlyHoursBack)
    var hourlyColumnZoom by mutableIntStateOf(config.hourlyColumnZoom)
    var dailyColumnZoom by mutableIntStateOf(config.dailyColumnZoom)
    var dailyDaysVisible by mutableIntStateOf(config.dailyDaysVisible)
        private set
    var chartScrollSync by mutableStateOf(config.chartScrollSync)
    var sourcesAsTabs by mutableStateOf(config.sourcesAsTabs)
        private set
    var meteomapClock24h by mutableStateOf(config.meteomapClock24h)
    var meteomapHiddenCities by mutableStateOf(config.meteomapHiddenCities.toIdSet())
    var meteomapValueSize by mutableIntStateOf(config.meteomapValueSize)
    var meteomapNameSize by mutableIntStateOf(config.meteomapNameSize)
    var hourlyHoursAhead by mutableIntStateOf(config.hourlyHoursAhead)
        private set

    var exportDir by mutableStateOf(config.exportDir)
        private set

    var recentColors by mutableStateOf(config.recentColors())
        private set

    /** Bumped whenever a font is imported or deleted, so the pickers recompose. */
    var fontRevision by mutableIntStateOf(0)
        private set

    // ------------------------------------------------------------------ writes

    fun updateEnabled(v: Boolean) {
        config.enabled = v
        enabled = v
    }

    fun updateColor(slot: ColorSlot, value: Int) {
        when (slot) {
            ColorSlot.BACKGROUND -> {
                config.background = value
                background = value
            }
            ColorSlot.SURFACE -> {
                config.surface = value
                surface = value
            }
            ColorSlot.TEXT -> {
                config.textColor = value
                textColor = value
            }
            ColorSlot.TEXT_DIM -> {
                config.textDimColor = value
                textDimColor = value
            }
            ColorSlot.ACCENT -> {
                config.accentColor = value
                accentColor = value
            }
            ColorSlot.BORDER -> {
                config.borderColor = value
                borderColor = value
            }
            ColorSlot.DIVIDER -> {
                config.dividerColor = value
                dividerColor = value
            }
            ColorSlot.ICON -> {
                config.iconColor = value
                iconColor = value
            }
            ColorSlot.WARN -> {
                config.warnColor = value
                warnColor = value
            }
        }
        config.rememberColor(value)
        recentColors = config.recentColors()
    }

    fun colorOf(slot: ColorSlot): Int = when (slot) {
        ColorSlot.BACKGROUND -> background
        ColorSlot.SURFACE -> surface
        ColorSlot.TEXT -> textColor
        ColorSlot.TEXT_DIM -> textDimColor
        ColorSlot.ACCENT -> accentColor
        ColorSlot.BORDER -> borderColor
        ColorSlot.DIVIDER -> dividerColor
        ColorSlot.ICON -> iconColor
        ColorSlot.WARN -> warnColor
    }

    fun updateFontFamily(id: String) {
        config.fontFamily = id
        fontFamilyId = id
    }
    fun updateFontWeight(v: Int) {
        config.fontWeight = v
        fontWeight = v
    }
    fun updateFontItalic(v: Boolean) {
        config.fontItalic = v
        fontItalic = v
    }
    fun updateFontSize(v: Int) {
        config.fontSize = v
        fontSize = v
    }
    fun updateHeadingSize(v: Int) {
        config.headingSize = v
        headingSize = v
    }
    fun updateHeadingWeight(v: Int) {
        config.headingWeight = v
        headingWeight = v
    }
    fun updateLabelSize(v: Int) {
        config.labelSize = v
        labelSize = v
    }
    fun updateLetterSpacing(v: Int) {
        config.letterSpacing = v
        letterSpacing = v
    }
    fun updateLineHeightPct(v: Int) {
        config.lineHeightPct = v
        lineHeightPct = v
    }

    fun updateCornerRadius(v: Int) {
        config.cornerRadius = v
        cornerRadius = v
    }
    fun updateBorderWidth(v: Int) {
        config.borderWidth = v
        borderWidth = v
    }
    fun updateDividerWidth(v: Int) {
        config.dividerWidth = v
        dividerWidth = v
    }

    fun updateIconSize(v: Int) {
        config.iconSize = v
        iconSize = v
    }
    fun updateIconRoundness(v: Int) {
        config.iconRoundness = v
        iconRoundness = v
    }

    fun updateRowPadding(v: Int) {
        config.rowPadding = v
        rowPadding = v
    }
    fun updateGroupSpacing(v: Int) {
        config.groupSpacing = v
        groupSpacing = v
    }
    fun updateIndentStep(v: Int) {
        config.indentStep = v
        indentStep = v
    }

    fun updateHeaderIntensity(v: Int) {
        config.headerIntensity = v
        headerIntensity = v
    }

    fun updateHourlyChartHeight(v: Int) {
        config.hourlyChartHeight = v
        hourlyChartHeight = v
    }

    fun updateHourlyColumnZoom(v: Int) {
        config.hourlyColumnZoom = v
        hourlyColumnZoom = v
    }

    fun updateDailyColumnZoom(v: Int) {
        config.dailyColumnZoom = v
        dailyColumnZoom = v
    }

    fun updateDailyDaysVisible(v: Int) {
        config.dailyDaysVisible = v
        dailyDaysVisible = v
    }

    fun updateChartScrollSync(v: Boolean) {
        config.chartScrollSync = v
        chartScrollSync = v
    }

    /** The default for every card; setting it forgets what each card chose for itself. */
    fun updateSourcesAsTabs(v: Boolean) {
        config.sourcesAsTabs = v
        config.clearSourcesAsTabsPerCard()
        sourcesAsTabs = v
    }

    fun sourcesAsTabsFor(card: String) = config.sourcesAsTabsFor(card)

    fun setSourcesAsTabsFor(card: String, v: Boolean) = config.setSourcesAsTabsFor(card, v)

    fun updateMeteomapClock24h(v: Boolean) {
        config.meteomapClock24h = v
        meteomapClock24h = v
    }

    fun updateMeteomapValueSize(v: Int) {
        config.meteomapValueSize = v
        meteomapValueSize = v
    }

    fun updateMeteomapNameSize(v: Int) {
        config.meteomapNameSize = v
        meteomapNameSize = v
    }

    /** Flip one city label on or off. */
    fun toggleMeteomapCity(id: String, shown: Boolean) {
        val next = if (shown) meteomapHiddenCities - id else meteomapHiddenCities + id
        config.meteomapHiddenCities = next.joinToString(",")
        meteomapHiddenCities = next
    }

    fun updateDailyChartHeight(v: Int) {
        config.dailyChartHeight = v
        dailyChartHeight = v
    }

    fun updateHourlyHoursBack(v: Int) {
        config.hourlyHoursBack = v
        hourlyHoursBack = v
    }

    fun updateHourlyHoursAhead(v: Int) {
        config.hourlyHoursAhead = v
        hourlyHoursAhead = v
    }

    fun updateExportDir(uri: String) {
        config.exportDir = uri
        exportDir = uri
    }

    fun onFontsChanged() {
        fontRevision++
    }

    fun resetToDefaults() {
        config.resetToDefaults()
        reload()
    }

    /** Re-reads everything from storage — used after an import. */
    fun reload() {
        roles.reload()
        pageOrder = config.pageOrder
        pageOpen = config.pageOpen
        enabled = config.enabled
        background = config.background
        surface = config.surface
        textColor = config.textColor
        textDimColor = config.textDimColor
        accentColor = config.accentColor
        borderColor = config.borderColor
        dividerColor = config.dividerColor
        iconColor = config.iconColor
        warnColor = config.warnColor
        fontFamilyId = config.fontFamily
        fontWeight = config.fontWeight
        fontItalic = config.fontItalic
        fontSize = config.fontSize
        headingSize = config.headingSize
        headingWeight = config.headingWeight
        labelSize = config.labelSize
        letterSpacing = config.letterSpacing
        lineHeightPct = config.lineHeightPct
        cornerRadius = config.cornerRadius
        borderWidth = config.borderWidth
        dividerWidth = config.dividerWidth
        iconSize = config.iconSize
        iconRoundness = config.iconRoundness
        rowPadding = config.rowPadding
        groupSpacing = config.groupSpacing
        indentStep = config.indentStep
        headerIntensity = config.headerIntensity
        hourlyChartHeight = config.hourlyChartHeight
        hourlyColumnZoom = config.hourlyColumnZoom
        dailyColumnZoom = config.dailyColumnZoom
        dailyDaysVisible = config.dailyDaysVisible
        chartScrollSync = config.chartScrollSync
        sourcesAsTabs = config.sourcesAsTabs
        meteomapClock24h = config.meteomapClock24h
        meteomapHiddenCities = config.meteomapHiddenCities.toIdSet()
        meteomapValueSize = config.meteomapValueSize
        meteomapNameSize = config.meteomapNameSize
        dailyChartHeight = config.dailyChartHeight
        hourlyHoursBack = config.hourlyHoursBack
        hourlyHoursAhead = config.hourlyHoursAhead
        exportDir = config.exportDir
        recentColors = config.recentColors()
        fontRevision++
    }

    // ------------------------------------------------------------- derivations

    val fontFamily: FontFamily
        @Composable get() = TenkiFonts.family(appContext, fontFamilyId)

    fun colorScheme(): ColorScheme {
        val bg = Color(background)
        val sf = Color(surface)
        val text = Color(textColor)
        val accent = Color(accentColor)
        val border = Color(borderColor)
        return darkColorScheme(
            primary = accent,
            onPrimary = bg,
            primaryContainer = sf,
            onPrimaryContainer = text,
            inversePrimary = accent,
            secondary = accent,
            onSecondary = bg,
            secondaryContainer = sf,
            onSecondaryContainer = text,
            tertiary = accent,
            onTertiary = bg,
            tertiaryContainer = sf,
            onTertiaryContainer = text,
            background = bg,
            onBackground = text,
            surface = sf,
            onSurface = text,
            surfaceVariant = sf,
            onSurfaceVariant = Color(textDimColor),
            surfaceTint = accent,
            inverseSurface = text,
            inverseOnSurface = bg,
            surfaceContainer = sf,
            surfaceContainerHigh = sf,
            surfaceContainerHighest = sf,
            surfaceContainerLow = sf,
            surfaceContainerLowest = sf,
            surfaceBright = sf,
            surfaceDim = sf,
            outline = border,
            outlineVariant = Color(dividerColor),
            error = Color(warnColor),
            onError = bg,
            errorContainer = sf,
            onErrorContainer = Color(warnColor),
            scrim = Color(0xFF000000)
        )
    }

    fun shapes(): Shapes {
        val corner = RoundedCornerShape(cornerRadius.dp)
        return Shapes(
            extraSmall = RoundedCornerShape((cornerRadius / 2).dp),
            small = corner,
            medium = corner,
            large = corner,
            extraLarge = corner
        )
    }

    @Composable
    fun typography(base: Typography): Typography {
        val family = fontFamily
        val weight = FontWeight(fontWeight.coerceIn(100, 900))
        val headingWeightValue = FontWeight(headingWeight.coerceIn(100, 900))
        val style = if (fontItalic) FontStyle.Italic else FontStyle.Normal
        val spacing = (letterSpacing / 100f).em

        fun TextStyle.tuned(sizeSp: Int, w: FontWeight): TextStyle = copy(
            fontFamily = family,
            fontWeight = w,
            fontStyle = style,
            fontSize = sizeSp.sp,
            lineHeight = (sizeSp * lineHeightPct / 100f).sp,
            letterSpacing = spacing
        )

        val body = fontSize
        val label = labelSize
        val heading = headingSize
        return base.copy(
            displayLarge = base.displayLarge.tuned(heading + 12, headingWeightValue),
            displayMedium = base.displayMedium.tuned(heading + 8, headingWeightValue),
            displaySmall = base.displaySmall.tuned(heading + 6, headingWeightValue),
            headlineLarge = base.headlineLarge.tuned(heading + 6, headingWeightValue),
            headlineMedium = base.headlineMedium.tuned(heading + 4, headingWeightValue),
            headlineSmall = base.headlineSmall.tuned(heading + 2, headingWeightValue),
            titleLarge = base.titleLarge.tuned(heading, headingWeightValue),
            titleMedium = base.titleMedium.tuned(body + 2, headingWeightValue),
            titleSmall = base.titleSmall.tuned(body, headingWeightValue),
            bodyLarge = base.bodyLarge.tuned(body, weight),
            bodyMedium = base.bodyMedium.tuned(body - 1, weight),
            bodySmall = base.bodySmall.tuned(label, weight),
            labelLarge = base.labelLarge.tuned(label + 1, weight),
            labelMedium = base.labelMedium.tuned(label, weight),
            labelSmall = base.labelSmall.tuned(label - 1, weight)
        )
    }

    /** The colour slots the UI page exposes, in the order they appear there. */
    enum class ColorSlot { BACKGROUND, SURFACE, TEXT, TEXT_DIM, ACCENT, BORDER, DIVIDER, ICON, WARN }

    companion object {
        @Volatile
        private var instance: TenkiUiState? = null

        /** The state if it exists — for code with no context at hand; null before the first use. */
        fun peek(): TenkiUiState? = instance

        /** The one state for the whole process — Activities come and go, the knobs do not. */
        fun getInstance(context: Context): TenkiUiState {
            return instance ?: synchronized(this) {
                instance ?: TenkiUiState(context.applicationContext).also { instance = it }
            }
        }
    }
}

typealias ColorSlot = TenkiUiState.ColorSlot

/**
 * The one [TenkiUiState] for the whole app. Provided by [org.breezyweather.ui.theme.compose
 * .BreezyWeatherTheme], read by the UI page and by any composable that wants a knob.
 */
val LocalTenkiUi = compositionLocalOf<TenkiUiState> {
    error("LocalTenkiUi accessed outside BreezyWeatherTheme")
}

private fun String.toIdSet(): Set<String> =
    split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
