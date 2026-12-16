/*
 * 白い熊 天気 (shiroikuma-tenki) fork: the 白い熊 天気 UI page.
 * SPDX-License-Identifier: LGPL-3.0-only
 */

package org.breezyweather.ui.tenki

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.breezyweather.BuildConfig
import org.breezyweather.R
import org.breezyweather.common.utils.helpers.IntentHelper
import org.breezyweather.tenki.ColorSlot
import org.breezyweather.tenki.LocalTenkiUi
import org.breezyweather.tenki.TenkiFonts
import org.breezyweather.tenki.TenkiLanguage
import org.breezyweather.tenki.TenkiRole
import org.breezyweather.tenki.TenkiUiState
import org.breezyweather.tenki.automation.TenkiAutomationAuth
import org.breezyweather.ui.common.widgets.Material3Scaffold
import org.breezyweather.ui.common.widgets.insets.FitStatusBarTopAppBar
import org.breezyweather.ui.meteomap.MeteomapCity
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The 白い熊 天気 UI page, in the settled page grammar of every sister app:
 *
 *  * at the top, the link to the app's own settings, the search field and the chip index — one
 *    chip per section, dragged to reorder the sections;
 *  * the "About this app" block under the index;
 *  * then the sections, every one folded by default, each with its icon in one of the seven
 *    section colours; their order and fold state are kept with the colours and travel in the
 *    export;
 *  * rows: an action is a pill as wide as its label with its explanation beneath, a control row
 *    (switch, swatch, slider) is plain; every row has its icon, and every colour is a role.
 */

// ------------------------------------------------------------------------- sections

private class PageSection(
    val id: String,
    @StringRes val title: Int,
    @DrawableRes val icon: Int,
    val color: TenkiRole,
)

/** The default order: no two neighbours share a colour, App language first. */
private val SECTIONS = listOf(
    PageSection("language", R.string.tenki_ui_sec_language, R.drawable.tenki_ic_public, TenkiRole.SECTION_WORDS),
    PageSection("backup", R.string.tenki_ui_sec_backup, R.drawable.tenki_ic_share, TenkiRole.SECTION_OUTWARD),
    PageSection("foundation", R.string.tenki_ui_sec_foundation, R.drawable.ic_palette, TenkiRole.SECTION_BASE),
    PageSection("controls", R.string.tenki_ui_sec_controls, R.drawable.tenki_ic_toggle, TenkiRole.SECTION_CONTROLS),
    PageSection("text", R.string.tenki_ui_sec_text, R.drawable.tenki_ic_text, TenkiRole.SECTION_WORDS),
    PageSection("cards", R.string.tenki_ui_sec_cards, R.drawable.ic_widgets, TenkiRole.SECTION_FRAME),
    PageSection("dialogs", R.string.tenki_ui_sec_dialogs, R.drawable.ic_forum, TenkiRole.SECTION_OUTWARD),
    PageSection("icons", R.string.tenki_ui_sec_icons, R.drawable.tenki_ic_star, TenkiRole.SECTION_BASE),
    PageSection("header", R.string.tenki_ui_sec_header, R.drawable.ic_cloud, TenkiRole.SECTION_FRAME),
    PageSection("graphs", R.string.tenki_ui_sec_graphs, R.drawable.tenki_ic_chart, TenkiRole.SECTION_BASE),
    PageSection("density", R.string.tenki_ui_sec_density, R.drawable.ic_list, TenkiRole.SECTION_FRAME),
    PageSection("page", R.string.tenki_ui_sec_page, R.drawable.tenki_ic_label, TenkiRole.SECTION_BASE),
    PageSection("maintenance", R.string.tenki_ui_sec_maintenance, R.drawable.ic_replay, TenkiRole.SECTION_WARNING),
)
private val BY_ID = SECTIONS.associateBy { it.id }
private const val ABOUT = "about"

/** The sections as stored; unknown ids dropped, missing ones after, App language first unless dragged. */
private fun sectionOrder(stored: String): List<PageSection> {
    val named = stored.split(',').mapNotNull { BY_ID[it.trim()] }.distinct()
    val language = BY_ID.getValue("language")
    val head = if (language in named) emptyList() else listOf(language)
    return head + named + SECTIONS.filter { it !in named && it !== language }
}

private fun openSet(stored: String) = stored.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

// ------------------------------------------------------------------------- the index for search

/**
 * One findable item: its section, its own key (also the key its row registers its place under),
 * its label and, where it has one, its description. Every row of the page is listed here — folded
 * sections compose no rows, so the index cannot be collected from the rows themselves.
 */
private class Findable(val section: String, val key: String, @StringRes val label: Int, @StringRes val note: Int = 0)

private val SLOT_LABEL = mapOf(
    ColorSlot.BACKGROUND to R.string.tenki_ui_c_background,
    ColorSlot.SURFACE to R.string.tenki_ui_c_surface,
    ColorSlot.TEXT to R.string.tenki_ui_c_text,
    ColorSlot.TEXT_DIM to R.string.tenki_ui_c_text_dim,
    ColorSlot.ACCENT to R.string.tenki_ui_c_accent,
    ColorSlot.BORDER to R.string.tenki_ui_c_border,
    ColorSlot.DIVIDER to R.string.tenki_ui_c_divider,
    ColorSlot.ICON to R.string.tenki_ui_c_icon,
    ColorSlot.WARN to R.string.tenki_ui_c_warn,
)
private val SLOT_SECTION = mapOf(
    ColorSlot.BACKGROUND to "foundation", ColorSlot.SURFACE to "foundation", ColorSlot.ACCENT to "foundation",
    ColorSlot.WARN to "foundation", ColorSlot.TEXT to "text", ColorSlot.TEXT_DIM to "text",
    ColorSlot.BORDER to "cards", ColorSlot.DIVIDER to "cards", ColorSlot.ICON to "icons",
)
private val GROUP_SECTION = mapOf(
    TenkiRole.Group.TEXT to "text", TenkiRole.Group.CONTROLS to "controls", TenkiRole.Group.DIALOGS to "dialogs",
    TenkiRole.Group.CARDS to "cards", TenkiRole.Group.PAGE to "page", TenkiRole.Group.SECTIONS to "page",
)

private val FINDABLES: List<Findable> = buildList {
    SECTIONS.forEach { add(Findable(it.id, "section:" + it.id, it.title)) }
    add(Findable("language", "language", R.string.tenki_ui_language_row, R.string.tenki_ui_language_note))
    add(Findable("backup", "export", R.string.tenki_ui_export_row, R.string.tenki_ui_export_note))
    add(Findable("backup", "automation", R.string.tenki_ui_automation, R.string.tenki_ui_automation_note))
    add(Findable("backup", "token_switch", R.string.tenki_ui_token_switch, R.string.tenki_ui_token_switch_note))
    add(Findable("backup", "token", R.string.tenki_ui_token))
    add(Findable("foundation", "enabled", R.string.tenki_ui_enabled, R.string.tenki_ui_enabled_note))
    SLOT_LABEL.forEach { (slot, label) -> add(Findable(SLOT_SECTION.getValue(slot), "slot:" + slot.name, label)) }
    TenkiRole.entries.forEach { add(Findable(GROUP_SECTION.getValue(it.group), "role:" + it.name, it.label)) }
    add(Findable("text", "font", R.string.tenki_ui_font))
    add(Findable("text", "body_size", R.string.tenki_ui_body_size))
    add(Findable("text", "body_weight", R.string.tenki_ui_body_weight))
    add(Findable("text", "italic", R.string.tenki_ui_italic))
    add(Findable("text", "heading_size", R.string.tenki_ui_heading_size))
    add(Findable("text", "heading_weight", R.string.tenki_ui_heading_weight))
    add(Findable("text", "label_size", R.string.tenki_ui_label_size))
    add(Findable("text", "letter_spacing", R.string.tenki_ui_letter_spacing))
    add(Findable("text", "line_height", R.string.tenki_ui_line_height))
    add(Findable("cards", "corner", R.string.tenki_ui_corner))
    add(Findable("cards", "border_width", R.string.tenki_ui_border_width))
    add(Findable("cards", "divider_width", R.string.tenki_ui_divider_width))
    add(Findable("cards", "tabs_default", R.string.tenki_sources_tabs_default))
    add(Findable("icons", "icon_size", R.string.tenki_ui_icon_size))
    add(Findable("icons", "icon_round", R.string.tenki_ui_icon_round))
    add(Findable("header", "header_intensity", R.string.tenki_ui_header_intensity, R.string.tenki_ui_header_note))
    add(Findable("graphs", "hourly_height", R.string.tenki_ui_hourly_height, R.string.tenki_ui_graphs_note))
    add(Findable("graphs", "daily_height", R.string.tenki_ui_daily_height))
    add(Findable("graphs", "hours_back", R.string.tenki_ui_hours_back))
    add(Findable("graphs", "hours_ahead", R.string.tenki_ui_hours_ahead))
    add(Findable("graphs", "days_visible", R.string.tenki_ui_days_visible))
    add(Findable("graphs", "scroll_sync", R.string.tenki_ui_scroll_sync))
    add(Findable("graphs", "meteomap_24h", R.string.tenki_ui_meteomap_24h))
    add(Findable("graphs", "meteomap_value", R.string.tenki_ui_meteomap_value, R.string.tenki_ui_meteomap_note))
    add(Findable("graphs", "meteomap_name", R.string.tenki_ui_meteomap_name))
    add(Findable("density", "row_padding", R.string.tenki_ui_row_padding))
    add(Findable("density", "group_spacing", R.string.tenki_ui_group_spacing))
    add(Findable("density", "indent", R.string.tenki_ui_indent))
    add(Findable("maintenance", "reset_order", R.string.tenki_ui_reset_order, R.string.tenki_ui_reset_order_note))
    add(Findable("maintenance", "reset_colors", R.string.tenki_ui_reset_colors, R.string.tenki_ui_reset_colors_note))
    add(Findable("maintenance", "reset_all", R.string.tenki_ui_reset_all, R.string.tenki_ui_reset_all_note))
}

/** The languages the page's own words are written in; every other one falls back to English. */
private val SEARCH_LOCALES = listOf(Locale.ENGLISH, Locale.JAPANESE, Locale.forLanguageTag("cs"))

/** Case and Latin diacritics ignored — only the Latin combining marks, so が never equals か. */
private fun fold(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("[\\u0300-\\u036f]"), "")

private class Hit(val item: Findable, val section: PageSection, val elsewhere: String?)

private fun search(context: Context, query: String): List<Hit> {
    val words = fold(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val contexts = SEARCH_LOCALES.map { locale ->
        context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(locale) })
    }
    fun matches(text: String) = fold(text).let { t -> words.all { it in t } }
    return FINDABLES.mapNotNull { item ->
        val shown = context.getString(item.label)
        val section = BY_ID[item.section] ?: return@mapNotNull null
        when {
            matches(shown) -> Hit(item, section, null)
            else -> {
                val texts = contexts.flatMap { c ->
                    listOfNotNull(c.getString(item.label), item.note.takeIf { it != 0 }?.let { c.getString(it) })
                } + listOfNotNull(item.note.takeIf { it != 0 }?.let { context.getString(it) })
                texts.firstOrNull { matches(it) }?.let { Hit(item, section, it) }
            }
        }
    }.sortedBy { hit ->
        val rank = when {
            hit.item.key.startsWith("section:") -> 0
            hit.elsewhere == null -> 1
            else -> 2
        }
        rank * 1000 + FINDABLES.indexOf(hit.item)
    }
}

// ------------------------------------------------------------------------- page context

/** Where each row stands, and which one is flashing — shared by every row of the page. */
private class PageCtx {
    val places = HashMap<String, Float>()
    var flashing by mutableStateOf<String?>(null)
    var contentTop = 0f
}

private val LocalPage = staticCompositionLocalOf { PageCtx() }

/** Registers a row's place under [key], and pulses its ground in the accent while it is flashed. */
@Composable
private fun Modifier.findable(key: String): Modifier {
    val page = LocalPage.current
    val ui = LocalTenkiUi.current
    val flashing = page.flashing == key
    val alpha = if (flashing) {
        rememberInfiniteTransition(label = "flash").animateFloat(
            0f,
            0.45f,
            infiniteRepeatable(tween(420), RepeatMode.Reverse),
            label = "flash"
        ).value
    } else {
        0f
    }
    return this
        .onGloballyPositioned { page.places[key] = it.positionInRoot().y - page.contentTop }
        .background(Color(ui.role(TenkiRole.FLASH)).copy(alpha = alpha))
}

// ------------------------------------------------------------------------- the page

@Composable
fun TenkiUiScreen(onNavigateBack: () -> Unit) {
    val ui = LocalTenkiUi.current
    val context = LocalContext.current
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val page = remember { PageCtx() }
    val order = remember(ui.pageOrder) { sectionOrder(ui.pageOrder) }
    val open = remember(ui.pageOpen) { openSet(ui.pageOpen) }
    var showExportImport by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var hitsShown by remember { mutableStateOf(true) }
    var pendingJump by remember { mutableStateOf<String?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current

    fun setOpen(id: String, on: Boolean) {
        val now = openSet(ui.pageOpen).toMutableSet()
        if (on) now += id else now -= id
        ui.updatePageOpen(now.joinToString(","))
    }

    // A jump waits for the section to be composed: the row's place exists only after that, and the
    // first measure may still move as rows above settle — so it is taken more than once
    LaunchedEffect(pendingJump) {
        val target = pendingJump ?: return@LaunchedEffect
        repeat(4) {
            delay(120)
            page.places[target]?.let { y -> scroll.animateScrollTo((y - 120).toInt().coerceAtLeast(0)) }
        }
        page.flashing = target
        delay(3000)
        if (page.flashing == target) page.flashing = null
        pendingJump = null
    }

    CompositionLocalProvider(LocalPage provides page) {
        Material3Scaffold(
            topBar = {
                FitStatusBarTopAppBar(
                    title = stringResource(R.string.brand_name) + " UI",
                    onBackPressed = onNavigateBack
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .padding(paddingValues)
                    .fillMaxSize()
                    .background(Color(ui.background))
                    .verticalScroll(scroll)
            ) {
                Box(Modifier.onGloballyPositioned { page.contentTop = it.positionInRoot().y + scroll.value })

                // The link to the app's own settings: not a section, never dragged
                Box(Modifier.padding(start = 16.dp, top = 10.dp, end = 16.dp)) {
                    HuggingPill(
                        label = stringResource(R.string.tenki_ui_settings_link),
                        icon = R.drawable.ic_settings,
                        iconColor = TenkiRole.SECTION_BASE,
                        main = true,
                        opens = true
                    ) { (context as? Activity)?.let { IntentHelper.startSettingsActivity(it) } }
                }

                SearchField(query, onChange = {
                    query = it
                    hitsShown = true
                }, onFocus = { if (it) hitsShown = true })
                if (query.isNotBlank() && hitsShown) {
                    val hits = remember(query, ui.pageOrder) { search(context, query) }
                    SearchHits(hits) { hit ->
                        keyboard?.hide()
                        focus.clearFocus()
                        hitsShown = false
                        if (hit.item.section !in open) setOpen(hit.item.section, true)
                        pendingJump = hit.item.key
                    }
                }

                ChipIndex(order, onJump = { id ->
                    if (id !in open) setOpen(id, true)
                    pendingJump = "section:$id"
                }) { ids -> ui.updatePageOrder(ids.joinToString(",")) }

                AboutBlock(open = ABOUT in open) { setOpen(ABOUT, ABOUT !in open) }

                order.forEach { section ->
                    key(section.id) {
                        SectionHeader(section, section.id in open) { setOpen(section.id, section.id !in open) }
                        if (section.id in open) {
                            Column(Modifier.padding(bottom = 6.dp)) {
                                SectionContent(section.id, onExport = { showExportImport = true })
                            }
                        }
                    }
                }
                Spacer(Modifier.height(48.dp))
            }
        }
    }

    if (showExportImport) {
        TenkiExportImportPanel(
            onDismiss = { showExportImport = false },
            onFinishedAndClose = {
                showExportImport = false
                onNavigateBack()
            }
        )
    }
}

@Composable
private fun SectionContent(id: String, onExport: () -> Unit) {
    val ui = LocalTenkiUi.current
    val context = LocalContext.current
    when (id) {
        "language" -> LanguageRow()
        "backup" -> {
            PillRow(
                key = "export",
                label = stringResource(R.string.tenki_ui_export_row),
                note = stringResource(
                    if (ui.exportDir.isBlank()) R.string.tenki_ui_export_no_dir else R.string.tenki_ui_export_note
                ),
                icon = R.drawable.tenki_ic_share,
                iconColor = TenkiRole.ICON_SHARE,
                main = true,
                opens = true,
                warnNote = ui.exportDir.isBlank(),
                onClick = onExport
            )
            AutomationRows()
        }
        "foundation" -> {
            SwitchRow(
                "enabled",
                stringResource(R.string.tenki_ui_enabled),
                stringResource(R.string.tenki_ui_enabled_note),
                R.drawable.ic_palette,
                TenkiRole.SECTION_BASE,
                ui.enabled
            ) { ui.updateEnabled(it) }
            SlotRows("foundation")
        }
        "controls" -> RoleRows(TenkiRole.Group.CONTROLS)
        "text" -> {
            SlotRows("text")
            RoleRows(TenkiRole.Group.TEXT)
            FontRow()
            SliderRow("body_size", R.string.tenki_ui_body_size, ui.fontSize, 8..32, "sp") { ui.updateFontSize(it) }
            SliderRow("body_weight", R.string.tenki_ui_body_weight, ui.fontWeight, 100..900, step = 100) {
                ui.updateFontWeight(it)
            }
            SwitchRow("italic", stringResource(R.string.tenki_ui_italic), null, R.drawable.tenki_ic_text,
                TenkiRole.SECTION_WORDS, ui.fontItalic) { ui.updateFontItalic(it) }
            SliderRow("heading_size", R.string.tenki_ui_heading_size, ui.headingSize, 12..40, "sp") {
                ui.updateHeadingSize(it)
            }
            SliderRow("heading_weight", R.string.tenki_ui_heading_weight, ui.headingWeight, 100..900, step = 100) {
                ui.updateHeadingWeight(it)
            }
            SliderRow("label_size", R.string.tenki_ui_label_size, ui.labelSize, 8..24, "sp") { ui.updateLabelSize(it) }
            SliderRow("letter_spacing", R.string.tenki_ui_letter_spacing, ui.letterSpacing, 0..20, "/100 em") {
                ui.updateLetterSpacing(it)
            }
            SliderRow("line_height", R.string.tenki_ui_line_height, ui.lineHeightPct, 100..200, "%") {
                ui.updateLineHeightPct(it)
            }
            TypePreview()
        }
        "cards" -> {
            SlotRows("cards")
            RoleRows(TenkiRole.Group.CARDS)
            SliderRow("corner", R.string.tenki_ui_corner, ui.cornerRadius, 0..40, "dp", icon = R.drawable.tenki_ic_rounded) {
                ui.updateCornerRadius(it)
            }
            SliderRow("border_width", R.string.tenki_ui_border_width, ui.borderWidth, 0..8, "dp") {
                ui.updateBorderWidth(it)
            }
            SliderRow("divider_width", R.string.tenki_ui_divider_width, ui.dividerWidth, 0..8, "dp") {
                ui.updateDividerWidth(it)
            }
            SwitchRow("tabs_default", stringResource(R.string.tenki_sources_tabs_default), null, R.drawable.ic_widgets,
                TenkiRole.SECTION_FRAME, ui.sourcesAsTabs) { ui.updateSourcesAsTabs(it) }
            ShapePreview()
        }
        "dialogs" -> RoleRows(TenkiRole.Group.DIALOGS)
        "icons" -> {
            SlotRows("icons")
            SliderRow("icon_size", R.string.tenki_ui_icon_size, ui.iconSize, 12..64, "dp", icon = R.drawable.tenki_ic_star) {
                ui.updateIconSize(it)
            }
            SliderRow("icon_round", R.string.tenki_ui_icon_round, ui.iconRoundness, 0..100, "%",
                icon = R.drawable.tenki_ic_rounded) { ui.updateIconRoundness(it) }
            IconPreview()
        }
        "header" -> SliderRow(
            "header_intensity",
            R.string.tenki_ui_header_intensity,
            ui.headerIntensity,
            0..100,
            "%",
            icon = R.drawable.ic_cloud,
            note = R.string.tenki_ui_header_note
        ) { ui.updateHeaderIntensity(it) }
        "graphs" -> {
            SliderRow("hourly_height", R.string.tenki_ui_hourly_height, ui.hourlyChartHeight, 200..700, "dp", step = 10,
                icon = R.drawable.tenki_ic_height, note = R.string.tenki_ui_graphs_note) { ui.updateHourlyChartHeight(it) }
            SliderRow("daily_height", R.string.tenki_ui_daily_height, ui.dailyChartHeight, 200..700, "dp", step = 10,
                icon = R.drawable.tenki_ic_height) { ui.updateDailyChartHeight(it) }
            SliderRow("hours_back", R.string.tenki_ui_hours_back, ui.hourlyHoursBack, 0..12, "h", icon = R.drawable.ic_time) {
                ui.updateHourlyHoursBack(it)
            }
            SliderRow("hours_ahead", R.string.tenki_ui_hours_ahead, ui.hourlyHoursAhead, 3..24, "h", icon = R.drawable.ic_time) {
                ui.updateHourlyHoursAhead(it)
            }
            SliderRow("days_visible", R.string.tenki_ui_days_visible, ui.dailyDaysVisible, 3..16, "d",
                icon = R.drawable.ic_calendar) { ui.updateDailyDaysVisible(it) }
            SwitchRow("scroll_sync", stringResource(R.string.tenki_ui_scroll_sync), null, R.drawable.ic_sync,
                TenkiRole.SECTION_CONTROLS, ui.chartScrollSync) { ui.updateChartScrollSync(it) }
            SwitchRow("meteomap_24h", stringResource(R.string.tenki_ui_meteomap_24h), null, R.drawable.ic_meteomap,
                TenkiRole.SECTION_CONTROLS, ui.meteomapClock24h) { ui.updateMeteomapClock24h(it) }
            SliderRow("meteomap_value", R.string.tenki_ui_meteomap_value, ui.meteomapValueSize, 10..40, "dp",
                icon = R.drawable.ic_meteomap, note = R.string.tenki_ui_meteomap_note) { ui.updateMeteomapValueSize(it) }
            SliderRow("meteomap_name", R.string.tenki_ui_meteomap_name, ui.meteomapNameSize, 7..28, "dp",
                icon = R.drawable.ic_meteomap) { ui.updateMeteomapNameSize(it) }
            MeteomapCity.entries.forEach { city ->
                SwitchRow("city:" + city.id, city.label, null, R.drawable.ic_location, TenkiRole.ICON_PLACE,
                    city.id !in ui.meteomapHiddenCities) { ui.toggleMeteomapCity(city.id, it) }
            }
        }
        "density" -> {
            SliderRow("row_padding", R.string.tenki_ui_row_padding, ui.rowPadding, 0..24, "dp", icon = R.drawable.ic_list) {
                ui.updateRowPadding(it)
            }
            SliderRow("group_spacing", R.string.tenki_ui_group_spacing, ui.groupSpacing, 0..40, "dp", icon = R.drawable.ic_list) {
                ui.updateGroupSpacing(it)
            }
            SliderRow("indent", R.string.tenki_ui_indent, ui.indentStep, 0..48, "dp", icon = R.drawable.tenki_ic_sort) {
                ui.updateIndentStep(it)
            }
        }
        "page" -> {
            RoleRows(TenkiRole.Group.PAGE)
            RoleRows(TenkiRole.Group.SECTIONS)
        }
        "maintenance" -> {
            PillRow("reset_order", stringResource(R.string.tenki_ui_reset_order), stringResource(R.string.tenki_ui_reset_order_note),
                R.drawable.tenki_ic_sort, TenkiRole.DELETE) {
                ui.updatePageOrder("")
                Toast.makeText(context, R.string.tenki_ui_done, Toast.LENGTH_SHORT).show()
            }
            PillRow("reset_colors", stringResource(R.string.tenki_ui_reset_colors), stringResource(R.string.tenki_ui_reset_colors_note),
                R.drawable.ic_palette, TenkiRole.DELETE) {
                ui.resetAllColors()
                Toast.makeText(context, R.string.tenki_ui_done, Toast.LENGTH_SHORT).show()
            }
            PillRow("reset_all", stringResource(R.string.tenki_ui_reset_all), stringResource(R.string.tenki_ui_reset_all_note),
                R.drawable.ic_replay, TenkiRole.DELETE, destructive = true) {
                ui.resetToDefaults()
                Toast.makeText(context, R.string.tenki_ui_done, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

// ------------------------------------------------------------------------- top of the page

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, onFocus: (Boolean) -> Unit) {
    val ui = LocalTenkiUi.current
    val frame = Color(ui.role(TenkiRole.FIELD_FRAME))
    val ink = Color(ui.textColor)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp)
            .border(1.25.dp, frame, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_search), null, tint = frame, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(stringResource(R.string.tenki_ui_search_hint), color = Color(ui.role(TenkiRole.DIM_GOLD)), fontSize = 15.sp)
            }
            BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = ink, fontSize = 15.sp),
                cursorBrush = SolidColor(frame),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { onFocus(it.isFocused) }
            )
        }
        if (query.isNotEmpty()) {
            Text(
                "✕",
                color = frame,
                fontSize = 16.sp,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clickable { onChange("") }
            )
        }
    }
}

@Composable
private fun SearchHits(hits: List<Hit>, onPick: (Hit) -> Unit) {
    val ui = LocalTenkiUi.current
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp)) {
        if (hits.isEmpty()) {
            Text(stringResource(R.string.tenki_ui_search_none), color = Color(ui.role(TenkiRole.DIM_GOLD)), fontSize = 13.sp)
        }
        hits.take(40).forEach { hit ->
            val sectionName = stringResource(hit.section.title)
            val label = if (hit.item.key.startsWith("section:")) sectionName else sectionName + " › " + stringResource(hit.item.label)
            Row(
                Modifier
                    .padding(vertical = 3.dp)
                    .fillMaxWidth()
                    .border(1.25.dp, Color(ui.role(TenkiRole.PILL_FRAME)), RoundedCornerShape(50))
                    .clip(RoundedCornerShape(50))
                    .clickable { onPick(hit) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(painterResource(hit.section.icon), null, tint = Color(ui.role(hit.section.color)), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(label, color = Color(ui.role(TenkiRole.PILL_LABEL)), fontSize = 15.sp, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("›", color = Color(ui.role(TenkiRole.PILL_LABEL)), fontSize = 18.sp)
            }
            hit.elsewhere?.let {
                Text(it, color = Color(ui.role(TenkiRole.DIM_GOLD)), fontSize = 12.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp, bottom = 2.dp))
            }
        }
    }
}

private val CHIP_SHAPE = RoundedCornerShape(percent = 50)

/**
 * One small outlined chip per section, each with its section's icon in its colour, as wide as its
 * content. A tap opens the section and goes to it; a long-press lifts the chip, the chips reorder
 * live under the finger, and the sections follow on drop.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipIndex(order: List<PageSection>, onJump: (String) -> Unit, onReorder: (List<String>) -> Unit) {
    val ui = LocalTenkiUi.current
    val latestOrder by rememberUpdatedState(order)
    val latestReorder by rememberUpdatedState(onReorder)
    var live by remember { mutableStateOf<List<PageSection>?>(null) }
    var dragged by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(order) { if (dragged == null) live = null }
    val bounds = remember { HashMap<String, Rect>() }
    val origin = remember { arrayOf(Offset.Zero) }
    val shown = live ?: order
    val frame = Color(ui.role(TenkiRole.CHIP_FRAME))
    val ink = Color(ui.role(TenkiRole.CHIP_LABEL))
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp)
            .onGloballyPositioned { origin[0] = it.positionInRoot() }
            .pointerInput(Unit) {
                var lastOver: String? = null
                fun chipAt(position: Offset): String? {
                    val inRoot = position + origin[0]
                    return bounds.entries.firstOrNull { it.value.contains(inRoot) }?.key
                }
                detectDragGesturesAfterLongPress(
                    onDragStart = { at ->
                        val id = chipAt(at)
                        lastOver = id
                        live = if (id != null) latestOrder else null
                        dragged = id
                        if (id != null) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    },
                    onDragEnd = {
                        val dropped = live
                        if (dragged != null && dropped != null) latestReorder(dropped.map { it.id })
                        dragged = null
                    },
                    onDragCancel = {
                        live = null
                        dragged = null
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val id = dragged
                        val now = live
                        if (id != null && now != null) {
                            val over = chipAt(change.position)
                            if (over != lastOver) {
                                lastOver = over
                                val from = now.indexOfFirst { it.id == id }
                                val to = now.indexOfFirst { it.id == over }
                                if (over != id && from >= 0 && to >= 0) {
                                    live = now.toMutableList().apply { add(to, removeAt(from)) }
                                }
                            }
                        }
                    }
                )
            },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        shown.forEach { section ->
            key(section.id) {
                val lifted = dragged == section.id
                Row(
                    Modifier
                        .onGloballyPositioned { bounds[section.id] = it.boundsInRoot() }
                        .clip(CHIP_SHAPE)
                        .border(if (lifted) 3.dp else 1.dp, frame, CHIP_SHAPE)
                        .clickable { if (dragged == null) onJump(section.id) }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painterResource(section.icon),
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(16.dp),
                        tint = Color(ui.role(section.color))
                    )
                    Text(
                        stringResource(section.title),
                        color = ink,
                        fontSize = 12.sp,
                        fontWeight = if (lifted) FontWeight.Bold else null,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** The heading of a folding section: the divider above, its icon, the underlined title, › or ⌄. */
@Composable
private fun FoldHeading(
    key: String,
    title: String,
    open: Boolean,
    icon: @Composable () -> Unit,
    onToggle: () -> Unit,
) {
    val ui = LocalTenkiUi.current
    val ink = Color(ui.role(TenkiRole.HEADING))
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .padding(top = 4.dp)
                .fillMaxWidth()
                .height(1.dp)
                .background(Color(ui.role(TenkiRole.PAGE_DIVIDER)))
        )
        Row(
            Modifier
                .fillMaxWidth()
                .findable(key)
                .clickable(onClick = onToggle)
                .padding(start = 16.dp, top = 9.dp, end = 16.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon()
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                Column(Modifier.width(IntrinsicSize.Max)) {
                    Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1,
                        softWrap = false, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(3.dp))
                    Box(Modifier.fillMaxWidth().height(2.dp).background(ink))
                }
            }
            Text(if (open) "⌄" else "›", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = ink,
                modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun SectionHeader(section: PageSection, open: Boolean, onToggle: () -> Unit) {
    val ui = LocalTenkiUi.current
    FoldHeading("section:" + section.id, stringResource(section.title), open, icon = {
        Icon(painterResource(section.icon), null, tint = Color(ui.role(section.color)), modifier = Modifier.size(24.dp))
    }, onToggle = onToggle)
}

/** "About this app": the app's own icon and label, then what is running, read from the package. */
@Composable
private fun AboutBlock(open: Boolean, onToggle: () -> Unit) {
    val ui = LocalTenkiUi.current
    val context = LocalContext.current
    val icon = remember {
        runCatching { context.packageManager.getApplicationIcon(context.packageName).toBitmap(96, 96).asImageBitmap() }.getOrNull()
    }
    FoldHeading(ABOUT, stringResource(R.string.brand_name), open, icon = {
        icon?.let { Image(it, null, Modifier.size(24.dp)) }
    }, onToggle = onToggle)
    if (!open) return
    val rows = remember { aboutRows(context) }
    val labelWidth = 150.dp
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)) {
        SelectionContainer {
            Column {
                rows.forEach { (label, value) ->
                    Row(Modifier.padding(vertical = 2.dp)) {
                        Text(stringResource(label), color = Color(ui.textDimColor), fontSize = 13.sp, modifier = Modifier.width(labelWidth))
                        Text(value, color = Color(ui.accentColor), fontSize = 14.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        HuggingPill(
            label = stringResource(R.string.tenki_ui_about_source),
            note = BuildConfig.SOURCE_CODE_LINK,
            icon = R.drawable.ic_open_in_new,
            iconColor = TenkiRole.ICON_OPEN,
            opens = true
        ) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.SOURCE_CODE_LINK)))
            } catch (_: Exception) {
                Toast.makeText(context, R.string.tenki_ui_no_browser, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

private fun aboutRows(context: Context): List<Pair<Int, String>> {
    val pm = context.packageManager
    @Suppress("DEPRECATION")
    val info = pm.getPackageInfo(context.packageName, 0)
    val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
    val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else {
        @Suppress("DEPRECATION")
        info.versionCode.toLong()
    }
    val started = if (Build.VERSION.SDK_INT >= 24) {
        System.currentTimeMillis() - (SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime())
    } else {
        null
    }
    val name = info.versionName.orEmpty()
    return buildList {
        add(R.string.tenki_ui_about_package to context.packageName)
        add(R.string.tenki_ui_about_version to name)
        add(R.string.tenki_ui_about_code to code.toString())
        add(R.string.tenki_ui_about_upstream_version to "Breezy Weather " + name.substringBefore('+'))
        add(R.string.tenki_ui_about_build to BuildConfig.FLAVOR + " · " + BuildConfig.BUILD_TYPE)
        add(R.string.tenki_ui_about_first to stamp.format(Date(info.firstInstallTime)))
        add(R.string.tenki_ui_about_this to stamp.format(Date(info.lastUpdateTime)))
        started?.let {
            val minutes = (System.currentTimeMillis() - it) / 60000
            add(
                R.string.tenki_ui_about_running to stamp.format(Date(it)) + " (" +
                    context.getString(R.string.tenki_ui_about_running_for, minutes / 1440, minutes / 60 % 24, minutes % 60) + ")"
            )
        }
        add(R.string.tenki_ui_about_author to "白い熊")
        add(R.string.tenki_ui_about_based to context.getString(R.string.tenki_ui_about_based_value))
        add(R.string.tenki_ui_about_licence to "LGPL-3.0-only")
    }
}

// ------------------------------------------------------------------------- rows

private val ROW_START = 20.dp

@Composable
private fun RowIcon(@DrawableRes icon: Int, color: Color) {
    Icon(painterResource(icon), null, tint = color, modifier = Modifier.size(20.dp))
}

/** A pill as wide as its label, its explanation beneath; › when it opens something. */
@Composable
private fun HuggingPill(
    label: String,
    @DrawableRes icon: Int,
    iconColor: TenkiRole,
    note: String? = null,
    main: Boolean = false,
    opens: Boolean = false,
    destructive: Boolean = false,
    warnNote: Boolean = false,
    onClick: () -> Unit,
) {
    val ui = LocalTenkiUi.current
    val ink = Color(if (destructive) ui.role(TenkiRole.DELETE) else ui.role(TenkiRole.PILL_LABEL))
    val frame = Color(if (destructive) ui.role(TenkiRole.DELETE) else ui.role(TenkiRole.PILL_FRAME))
    Column {
        Row(
            Modifier
                .border(if (main) 3.dp else 1.25.dp, frame, RoundedCornerShape(50))
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RowIcon(icon, Color(if (destructive) ui.role(TenkiRole.DELETE) else ui.role(iconColor)))
            Spacer(Modifier.width(8.dp))
            Text(label, color = ink, fontSize = 15.sp, fontWeight = if (main) FontWeight.Bold else FontWeight.Normal)
            if (opens) {
                Spacer(Modifier.width(8.dp))
                Text("›", color = ink, fontSize = 18.sp)
            }
        }
        note?.let {
            Text(
                it,
                color = Color(if (warnNote) ui.warnColor else ui.role(TenkiRole.DIM_GOLD)),
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 14.dp, top = 2.dp)
            )
        }
    }
}

@Composable
private fun PillRow(
    key: String,
    label: String,
    note: String?,
    @DrawableRes icon: Int,
    iconColor: TenkiRole,
    main: Boolean = false,
    opens: Boolean = false,
    destructive: Boolean = false,
    warnNote: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .findable(key)
            .padding(start = ROW_START, end = 16.dp, top = 3.dp, bottom = 3.dp)
    ) {
        HuggingPill(label, icon, iconColor, note, main, opens, destructive, warnNote, onClick)
    }
}

/** A plain row: icon, bold label, optionally a dim-gold explanation behind a gold left rule, a trailing control. */
@Composable
private fun PlainRow(
    key: String,
    label: String,
    note: String?,
    @DrawableRes icon: Int,
    iconColor: Color,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val ui = LocalTenkiUi.current
    val gold = Color(ui.role(TenkiRole.DIM_GOLD))
    Row(
        Modifier
            .fillMaxWidth()
            .findable(key)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = ROW_START, end = 16.dp, top = 2.dp, bottom = 2.dp)
            .then(
                if (note != null) {
                    Modifier.drawBehind {
                        drawRect(gold, topLeft = Offset.Zero, size = androidx.compose.ui.geometry.Size(2.dp.toPx(), size.height))
                    }
                } else {
                    Modifier
                }
            )
            .padding(start = if (note != null) 10.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon, iconColor)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(label, color = Color(ui.textColor), fontSize = 15.sp, fontWeight = FontWeight.Bold)
            note?.let { Text(it, color = gold, fontSize = 13.sp) }
        }
        trailing()
    }
}

/** The house switch: an outlined pill with a solid dot, right in the on colour, left in the off colour. */
@Composable
internal fun TenkiSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val ui = LocalTenkiUi.current
    val color = Color(ui.role(if (checked) TenkiRole.SWITCH_ON else TenkiRole.SWITCH_OFF))
    Box(
        Modifier
            .padding(start = 8.dp)
            .size(44.dp, 24.dp)
            .border(2.dp, color, RoundedCornerShape(50))
            .clip(RoundedCornerShape(50))
            .clickable { onChange(!checked) }
            .padding(horizontal = 5.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(Modifier.size(14.dp).background(color, RoundedCornerShape(50)))
    }
}

@Composable
private fun SwitchRow(
    key: String,
    label: String,
    note: String?,
    @DrawableRes icon: Int,
    iconColor: TenkiRole,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val ui = LocalTenkiUi.current
    PlainRow(key, label, note, icon, Color(ui.role(iconColor)), onClick = { onChange(!checked) }) {
        TenkiSwitch(checked, onChange)
    }
}

@Composable
private fun SliderRow(
    key: String,
    @StringRes label: Int,
    value: Int,
    range: IntRange,
    unit: String = "",
    step: Int = 1,
    @DrawableRes icon: Int = R.drawable.tenki_ic_text,
    @StringRes note: Int = 0,
    onChange: (Int) -> Unit,
) {
    val ui = LocalTenkiUi.current
    val track = Color(ui.role(TenkiRole.SLIDER))
    Column(Modifier.fillMaxWidth().findable(key)) {
        PlainRow(key + ":row", stringResource(label), note.takeIf { it != 0 }?.let { stringResource(it) }, icon,
            Color(ui.role(TenkiRole.SECTION_CONTROLS))) {
            Text("$value$unit", color = Color(ui.accentColor), fontSize = 13.sp)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange((it / step).toInt() * step) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = if (step > 1) ((range.last - range.first) / step) - 1 else 0,
            colors = SliderDefaults.colors(
                thumbColor = track,
                activeTrackColor = track,
                inactiveTrackColor = Color(ui.role(TenkiRole.SWITCH_OFF))
            ),
            modifier = Modifier.padding(start = ROW_START + 28.dp, end = 16.dp).heightIn(max = 32.dp)
        )
    }
}

/** A colour row: the swatch, ↺ when set, the picker on tap. */
@Composable
private fun SwatchRow(key: String, label: String, value: Int, isSet: Boolean, iconColor: Color, onReset: () -> Unit, onPick: (Int) -> Unit) {
    val ui = LocalTenkiUi.current
    var picker by remember { mutableStateOf(false) }
    PlainRow(key, label, null, R.drawable.ic_palette, iconColor, onClick = { picker = true }) {
        if (isSet) {
            Text(
                "↺",
                color = Color(ui.accentColor),
                fontSize = 18.sp,
                modifier = Modifier
                    .padding(end = 10.dp)
                    .clickable(onClick = onReset)
            )
        }
        Box(
            Modifier
                .size(28.dp)
                .background(Color(value), RoundedCornerShape(6.dp))
                .border(1.dp, Color(ui.role(TenkiRole.PILL_FRAME)), RoundedCornerShape(6.dp))
        )
    }
    if (picker) {
        TenkiColorPickerDialog(title = label, initial = value, onDismiss = { picker = false }, onPicked = {
            onPick(it)
            picker = false
        })
    }
}

@Composable
private fun SlotRows(section: String) {
    val ui = LocalTenkiUi.current
    SLOT_LABEL.filter { SLOT_SECTION[it.key] == section }.forEach { (slot, label) ->
        SwatchRow("slot:" + slot.name, stringResource(label), ui.colorOf(slot), ui.isColorSet(slot),
            Color(ui.colorOf(slot)), onReset = { ui.resetColor(slot) }) { ui.updateColor(slot, it) }
    }
}

@Composable
private fun RoleRows(group: TenkiRole.Group) {
    val ui = LocalTenkiUi.current
    TenkiRole.entries.filter { it.group == group }.forEach { role ->
        SwatchRow("role:" + role.name, stringResource(role.label), ui.role(role), ui.isRoleSet(role),
            Color(ui.role(role)), onReset = { ui.resetRole(role) }) { ui.setRole(role, it) }
    }
}

@Composable
private fun FontRow() {
    val ui = LocalTenkiUi.current
    val context = LocalContext.current
    var picker by remember { mutableStateOf(false) }
    PlainRow("font", stringResource(R.string.tenki_ui_font), null, R.drawable.tenki_ic_text,
        Color(ui.role(TenkiRole.SECTION_WORDS)), onClick = { picker = true }) {
        Text(
            TenkiFonts.displayName(context, ui.fontFamilyId) + "  ›",
            color = Color(ui.accentColor),
            fontSize = 13.sp,
            fontFamily = TenkiFonts.family(context, ui.fontFamilyId)
        )
    }
    if (picker) TenkiFontPickerDialog(onDismiss = { picker = false })
}

// ------------------------------------------------------------------------- App language

@Composable
private fun LanguageRow() {
    val context = LocalContext.current
    var dialog by remember { mutableStateOf(false) }
    val current = remember(dialog) { TenkiLanguage.currentName(context) }
    PillRow(
        "language",
        stringResource(R.string.tenki_ui_language_row, current),
        stringResource(R.string.tenki_ui_language_note),
        R.drawable.tenki_ic_public,
        TenkiRole.SECTION_WORDS,
        main = true,
        opens = true
    ) { dialog = true }
    if (dialog) LanguageDialog { dialog = false }
}

/**
 * The language picker: 日本語 and English pinned on top as two pills, then a framed box that
 * scrolls by itself with "System default" and every other listed language, sorted by its own name.
 */
@Composable
private fun LanguageDialog(onDismiss: () -> Unit) {
    val ui = LocalTenkiUi.current
    val context = LocalContext.current
    val current = remember { TenkiLanguage.current() }
    val pinned = remember { TenkiLanguage.pinned() }
    val others = remember { TenkiLanguage.others(context) }
    fun pick(tag: String) {
        onDismiss()
        TenkiLanguage.set(context, tag)
    }
    fun isCurrent(tag: String) = current == tag || (tag == "en" && current.startsWith("en"))
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .background(Color(ui.role(TenkiRole.DIALOG_GROUND)), RoundedCornerShape(16.dp))
                .border(1.25.dp, Color(ui.role(TenkiRole.DIALOG_FRAME)), RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RowIcon(R.drawable.tenki_ic_public, Color(ui.role(TenkiRole.SECTION_WORDS)))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.tenki_ui_sec_language), color = Color(ui.role(TenkiRole.DIALOG_TITLE)),
                    fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            pinned.forEach { entry ->
                val on = isCurrent(entry.tag)
                LanguageLine(entry, on, Modifier
                    .padding(vertical = 3.dp)
                    .border(if (on) 3.dp else 1.25.dp, Color(ui.role(TenkiRole.PILL_FRAME)), RoundedCornerShape(50))
                    .clip(RoundedCornerShape(50))
                    .clickable { pick(entry.tag) }
                    .padding(horizontal = 12.dp, vertical = 6.dp))
            }
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .border(1.dp, Color(ui.role(TenkiRole.DIALOG_FRAME)), RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(6.dp)
            ) {
                val all = listOf(TenkiLanguage.Entry("", stringResource(R.string.tenki_language_system), "", "", "")) + others
                all.forEachIndexed { i, entry ->
                    val on = if (entry.tag.isEmpty()) current.isEmpty() else current == entry.tag
                    val prevOn = i > 0 && all[i - 1].let { if (it.tag.isEmpty()) current.isEmpty() else current == it.tag }
                    if (i > 0 && !on && !prevOn) {
                        Box(Modifier.padding(horizontal = 8.dp).fillMaxWidth().height(1.dp)
                            .background(Color(ui.role(TenkiRole.MENU_DIVIDER))))
                    }
                    LanguageLine(entry, on, Modifier
                        .then(if (on) Modifier.border(3.dp, Color(ui.role(TenkiRole.PILL_FRAME)), RoundedCornerShape(50)) else Modifier)
                        .clip(RoundedCornerShape(50))
                        .clickable { pick(entry.tag) }
                        .padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.align(Alignment.End)) {
                HuggingPill(stringResource(R.string.tenki_ui_cancel), R.drawable.ic_close, TenkiRole.PILL_LABEL, onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun LanguageLine(entry: TenkiLanguage.Entry, on: Boolean, modifier: Modifier) {
    val ui = LocalTenkiUi.current
    val context = LocalContext.current
    val gold = Color(ui.role(TenkiRole.DIM_GOLD))
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // The selection mark: a ring, with a dot on the current one
        val mark = Color(ui.role(if (on) TenkiRole.SWITCH_ON else TenkiRole.SWITCH_OFF))
        Box(Modifier.size(18.dp).border(2.dp, mark, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
            if (on) Box(Modifier.size(8.dp).background(mark, RoundedCornerShape(50)))
        }
        Spacer(Modifier.width(10.dp))
        Image(painterResource(TenkiLanguage.flag(context, entry.country)), null, Modifier.size(26.dp, 20.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.name, color = Color(ui.role(TenkiRole.DIALOG_TEXT)), fontSize = 15.sp,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
            if (entry.region.isNotEmpty()) Text(entry.region, color = gold, fontSize = 12.sp)
        }
        if (entry.shownTag.isNotEmpty()) {
            Text(entry.shownTag, color = gold, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold)
        }
    }
}

// ------------------------------------------------------------------------- 保存復元 automation

/**
 * The three contract rows, in the order every sister app shows them: the master switch, 「Use
 * authorization token?」 (default off), and — only while that is on — the token itself, copied on
 * tap, regenerated by its own pill.
 */
@Composable
private fun AutomationRows() {
    val ui = LocalTenkiUi.current
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(TenkiAutomationAuth.enabled(context)) }
    var requireToken by remember { mutableStateOf(TenkiAutomationAuth.requireToken(context)) }
    var token by remember { mutableStateOf(if (requireToken) TenkiAutomationAuth.token(context) else "") }

    SwitchRow("automation", stringResource(R.string.tenki_ui_automation), stringResource(R.string.tenki_ui_automation_note),
        R.drawable.ic_running_in_background, TenkiRole.ICON_SHARE, enabled) {
        TenkiAutomationAuth.setEnabled(context, it)
        enabled = it
    }
    SwitchRow("token_switch", stringResource(R.string.tenki_ui_token_switch), stringResource(R.string.tenki_ui_token_switch_note),
        R.drawable.tenki_ic_lock, TenkiRole.ICON_SHARE, requireToken) {
        TenkiAutomationAuth.setRequireToken(context, it)
        if (it && token.isBlank()) token = TenkiAutomationAuth.token(context)
        requireToken = it
    }
    if (!requireToken) return
    PlainRow("token", stringResource(R.string.tenki_ui_token), TenkiAutomationAuth.abbreviated(token), R.drawable.tenki_ic_key,
        Color(ui.role(TenkiRole.ICON_SHARE)), onClick = {
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("token", token))
            Toast.makeText(context, R.string.tenki_ui_token_copied, Toast.LENGTH_SHORT).show()
        })
    PillRow("token_new", stringResource(R.string.tenki_ui_token_regenerate), null, R.drawable.ic_replay, TenkiRole.DELETE,
        destructive = true) {
        token = TenkiAutomationAuth.regenerate(context)
        Toast.makeText(context, R.string.tenki_ui_token_new, Toast.LENGTH_LONG).show()
    }
}

// ------------------------------------------------------------------------- previews

@Composable
private fun PreviewFrame(content: @Composable () -> Unit) {
    val ui = LocalTenkiUi.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = ROW_START, end = 16.dp, top = 4.dp, bottom = 6.dp)
            .clip(RoundedCornerShape(ui.cornerRadius.dp))
            .background(Color(ui.surface))
            .border((if (ui.borderWidth > 0) ui.borderWidth else 1).dp, Color(ui.borderColor), RoundedCornerShape(ui.cornerRadius.dp))
            .padding(10.dp)
    ) { content() }
}

@Composable
private fun TypePreview() {
    val ui = LocalTenkiUi.current
    val context = LocalContext.current
    val family = TenkiFonts.family(context, ui.fontFamilyId)
    PreviewFrame {
        Column {
            Text(stringResource(R.string.brand_name) + " — " + stringResource(R.string.tenki_ui_preview_heading),
                color = Color(ui.role(TenkiRole.HEADING)), fontSize = ui.headingSize.sp,
                fontWeight = FontWeight(ui.headingWeight.coerceIn(100, 900)), fontFamily = family)
            Text(stringResource(R.string.tenki_ui_preview_body), color = Color(ui.textColor), fontSize = ui.fontSize.sp,
                fontWeight = FontWeight(ui.fontWeight.coerceIn(100, 900)),
                fontStyle = if (ui.fontItalic) FontStyle.Italic else FontStyle.Normal, fontFamily = family)
            Text(stringResource(R.string.tenki_ui_preview_secondary), color = Color(ui.textDimColor), fontSize = ui.labelSize.sp,
                fontFamily = family)
        }
    }
}

@Composable
private fun ShapePreview() {
    val ui = LocalTenkiUi.current
    PreviewFrame {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier
                    .size(56.dp, 32.dp)
                    .clip(RoundedCornerShape(ui.cornerRadius.dp))
                    .background(Color(ui.background))
                    .border(ui.borderWidth.dp, Color(ui.borderColor), RoundedCornerShape(ui.cornerRadius.dp))
            )
            Column(Modifier.weight(1f)) {
                Text("${ui.cornerRadius} dp · ${ui.borderWidth} dp", color = Color(ui.textColor), fontSize = ui.labelSize.sp)
                Spacer(Modifier.height(4.dp))
                if (ui.dividerWidth > 0) {
                    Box(Modifier.fillMaxWidth().height(ui.dividerWidth.dp).background(Color(ui.dividerColor)))
                }
            }
        }
    }
}

@Composable
private fun IconPreview() {
    val ui = LocalTenkiUi.current
    val shape = RoundedCornerShape(percent = (ui.iconRoundness / 2).coerceIn(0, 50))
    PreviewFrame {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .size(ui.iconSize.dp)
                    .clip(shape)
                    .background(Color(ui.accentColor).copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(R.drawable.ic_settings), null, tint = Color(ui.iconColor),
                    modifier = Modifier.size((ui.iconSize * 0.75f).dp))
            }
            Text("${ui.iconSize} dp · ${ui.iconRoundness} %", color = Color(ui.textColor), fontSize = ui.labelSize.sp)
        }
    }
}

