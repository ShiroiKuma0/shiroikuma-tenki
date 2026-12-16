/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.ui.main.adapters.main.holder

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.children
import breezyweather.domain.location.model.Location
import breezyweather.domain.source.SourceFeature
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonGroup
import org.breezyweather.R
import org.breezyweather.common.activities.BreezyActivity
import org.breezyweather.common.extensions.dpToPx
import org.breezyweather.common.extensions.getThemeColor
import org.breezyweather.common.source.getName
import org.breezyweather.domain.settings.SettingsManager
import org.breezyweather.tenki.TenkiViewTheme
import org.breezyweather.tenki.climate.TenkiClimate
import org.breezyweather.ui.common.widgets.trend.TrendLayoutManager
import org.breezyweather.ui.common.widgets.trend.TrendRecyclerView
import org.breezyweather.ui.main.MainActivity
import org.breezyweather.ui.main.adapters.trend.DailyTrendAdapter
import org.breezyweather.ui.main.widgets.TrendRecyclerViewScrollBar
import org.breezyweather.ui.theme.ThemeManager
import org.breezyweather.ui.theme.resource.providers.ResourceProvider

/**
 * shiroikuma fork: the long-term averages, a card of their own under the daily forecast and drawn
 * by the very same chart — one per averages source, stacked, a year back and a year ahead of today.
 *
 * The sources do not all have the same tabs: the monthly normals know temperatures only. So the
 * tabs are the union of what the sources have, chosen by the tab’s identity rather than its
 * position, and a source with nothing for the chosen tab steps out of the stack until another one
 * is chosen.
 */
class ClimateViewHolder(parent: ViewGroup) : AbstractMainCardViewHolder(
    LayoutInflater.from(parent.context).inflate(R.layout.container_main_daily_trend_card, parent, false)
) {
    private val title: TextView = itemView.findViewById(R.id.daily_block_title)
    private val titleIcon: ImageView = itemView.findViewById(R.id.daily_block_title_icon)
    private val subtitle: TextView = itemView.findViewById(R.id.daily_block_subtitle)
    private val buttonGroup: MaterialButtonGroup = itemView.findViewById(R.id.daily_block_button_group)
    private val resetView: View = itemView.findViewById(R.id.daily_block_reset_view)
    private val sourceContainer: LinearLayout = itemView.findViewById(R.id.daily_block_source_container)
    private val modeHost: android.widget.FrameLayout = itemView.findViewById(R.id.daily_block_sources_mode)
    private val charts = mutableListOf<Chart>()

    private class Chart(
        val id: String,
        val name: String,
        val nameView: View,
        val view: View,
        val adapter: DailyTrendAdapter,
        val recyclerView: TrendRecyclerView,
        val scrollBar: TrendRecyclerViewScrollBar,
        val location: Location,
    )

    private class Block(val id: String, val name: String, val tab: String, val location: Location)

    override fun onBindView(
        activity: BreezyActivity,
        location: Location,
        provider: ResourceProvider,
        listAnimationEnabled: Boolean,
        itemAnimationEnabled: Boolean,
    ) {
        super.onBindView(activity, location, provider, listAnimationEnabled, itemAnimationEnabled)
        title.setText(R.string.tenki_climate_averages)
        titleIcon.setImageResource(R.drawable.ic_calendar)

        val tables = TenkiClimate.cached(context, location)
        if (tables == null) {
            fetch(activity, location, provider, listAnimationEnabled, itemAnimationEnabled)
        }
        draw(activity, location, tables.orEmpty())
        if (tables == null) {
            subtitle.visibility = View.VISIBLE
            subtitle.text = climateStatus(
                context,
                location,
                failed = lastFailure == location.formattedId && !TenkiClimate.isFetching(location)
            )
        } else {
            // shiroikuma fork: which data the charts below are made of, said once for all of them
            subtitle.visibility = View.VISIBLE
            subtitle.setText(R.string.tenki_climate_source_note)
        }
    }

    private fun fetch(
        activity: BreezyActivity,
        location: Location,
        provider: ResourceProvider,
        listAnimationEnabled: Boolean,
        itemAnimationEnabled: Boolean,
    ) {
        fun start() {
            lastFailure = null
            subtitle.text = climateStatus(context, location, failed = false)
            // Shared with the year card: one download, and both cards hear when it ends
            TenkiClimate.ensure(
                activity,
                location,
                onProgress = {
                    if (mLocation?.formattedId == location.formattedId) {
                        subtitle.text = climateStatus(context, location, failed = false)
                    }
                }
            ) {
                if (TenkiClimate.cached(activity, location) == null) lastFailure = location.formattedId
                // Only if this card still shows the place it was fetching for — a recycled card may
                // have moved on to another one meanwhile
                if (mLocation?.formattedId == location.formattedId) {
                    rebindInPlace { onBindView(activity, mLocation!!, provider, it, itemAnimationEnabled) }
                }
            }
        }
        // A failure waits for a tap: a place the archive cannot serve is not asked again on every
        // scroll past the card
        subtitle.setOnClickListener { start() }
        if (lastFailure != location.formattedId) start()
    }

    private fun blocks(activity: BreezyActivity, location: Location, tables: List<TenkiClimate.Table>): List<Block> {
        val blocks = tables.map { table ->
            Block(
                id = table.id,
                name = climatePeriodName(context, table),
                tab = climatePeriodTab(context, table),
                location = TenkiClimate.asLocation(location, table)
            )
        }.toMutableList()
        TenkiClimate.normalsAsLocation(location)?.takeIf { TenkiClimate.showsNormals(context) }?.let { normals ->
            val sourceName = location.normalsSource?.let { id ->
                (activity as? MainActivity)?.sourceManager?.getFeatureSource(id)
                    ?.getName(context, SourceFeature.NORMALS, location)
                    ?: id
            }
            if (sourceName != null) {
                blocks.add(
                    Block(
                        NORMALS,
                        context.getString(R.string.tenki_climate_monthly_normals, sourceName),
                        sourceName,
                        normals
                    )
                )
            }
        }
        return blocks
    }

    private fun addPeriod(activity: BreezyActivity) {
        org.breezyweather.tenki.climate.TenkiPeriodDialog(activity) { added ->
            TenkiClimate.addPeriod(context, added)
            // Shown at once, in both cards: worked out from the pieces on disk, or fetched
            TenkiClimate.setYearPeriod(context, added)
            rebindAll()
        }.show()
    }

    /** Every card again: the year card shows the same periods as chips. */
    @SuppressLint("NotifyDataSetChanged")
    private fun rebindAll() {
        bindingAdapter?.notifyDataSetChanged()
    }

    /** What a held averages tab offers: drop the period (or hide the normals), add a period. */
    private fun periodMenu(activity: BreezyActivity, id: String) = buildList {
        val periods = TenkiClimate.periods(context)
        if (id == NORMALS) {
            add(
                org.breezyweather.tenki.TenkiPillMenu.Item(
                    label = context.getString(R.string.tenki_climate_normals_hide),
                    icon = R.drawable.tenki_ic_delete,
                    destructive = true
                ) {
                    TenkiClimate.setShowsNormals(context, false)
                    rebindAll()
                }
            )
        } else if (periods.size > 1) {
            add(
                org.breezyweather.tenki.TenkiPillMenu.Item(
                    label = context.getString(R.string.tenki_climate_period_remove),
                    icon = R.drawable.tenki_ic_delete,
                    destructive = true
                ) {
                    TenkiClimate.removePeriod(context, id)
                    rebindAll()
                }
            )
        }
        add(
            org.breezyweather.tenki.TenkiPillMenu.Item(
                label = context.getString(R.string.tenki_climate_period_add),
                icon = R.drawable.tenki_ic_add,
                iconColor = org.breezyweather.tenki.TenkiRole.ICON_ADD.current(),
                opensSomething = true
            ) { addPeriod(activity) }
        )
        if (!TenkiClimate.showsNormals(context)) {
            add(
                org.breezyweather.tenki.TenkiPillMenu.Item(
                    label = context.getString(R.string.tenki_climate_normals_show),
                    icon = R.drawable.tenki_ic_add,
                    iconColor = org.breezyweather.tenki.TenkiRole.ICON_ADD.current()
                ) {
                    TenkiClimate.setShowsNormals(context, true)
                    rebindAll()
                }
            )
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun draw(activity: BreezyActivity, location: Location, tables: List<TenkiClimate.Table>) {
        val blocks = blocks(activity, location, tables)
        sourceContainer.removeAllViews()
        charts.clear()

        blocks.forEach { block ->
            val sourceView = LayoutInflater.from(context)
                .inflate(R.layout.container_main_daily_trend_source, sourceContainer, false)
            val nameView: TextView = sourceView.findViewById(R.id.daily_source_name)
            val recyclerView: TrendRecyclerView = sourceView.findViewById(R.id.daily_source_trendRecyclerView)
            // Always named: an average needs to say over which years it was taken
            nameView.visibility = View.VISIBLE
            nameView.text = block.name
            recyclerView.layoutParams = recyclerView.layoutParams.apply {
                height = context.dpToPx(TenkiClimate.chartHeight(context).toFloat()).toInt()
            }
            recyclerView.zoomKind = TrendRecyclerView.ZoomKind.DAILY
            val scrollBar = TrendRecyclerViewScrollBar()
            recyclerView.setHasFixedSize(true)
            recyclerView.addItemDecoration(scrollBar)
            // shiroikuma fork: where the weeks, weekends, months and years turn
            recyclerView.addItemDecoration(
                org.breezyweather.ui.common.widgets.trend.DayDividerDecoration(block.location)
            )
            charts.add(
                Chart(
                    id = block.id,
                    name = block.tab,
                    nameView = nameView,
                    view = sourceView,
                    adapter = DailyTrendAdapter(activity, recyclerView).apply { bindData(block.location) },
                    recyclerView = recyclerView,
                    scrollBar = scrollBar,
                    location = block.location
                )
            )
            sourceContainer.addView(sourceView)
        }

        // The tabs any source has, in the order the first source to have each one lists it
        val tabs = linkedMapOf<String, String>()
        charts.forEach { chart ->
            chart.adapter.adapters.forEach { tabs.putIfAbsent(it.key, it.getDisplayName(activity)) }
        }
        val keys = tabs.keys.toList()
        if (selectedKey !in keys) selectedKey = keys.firstOrNull()

        fun select(key: String?) {
            charts.forEach { chart ->
                val index = chart.adapter.adapters.indexOfFirst { it.key == key }
                if (index >= 0 && chart.adapter.selectedIndex != index) chart.adapter.selectedIndex = index
            }
            // Stacked or tabbed; either way a source with nothing for this tab stays out of sight
            val byView = charts.associateBy { it.view }
            // The period the year card shows too — unless the normals tab is the one open here
            if (SourceViewMode.selectedId("climate") != NORMALS) {
                SourceViewMode.select("climate", TenkiClimate.yearPeriod(context))
            }
            SourceViewMode.apply(
                "climate",
                modeHost,
                sourceContainer,
                charts.map { SourceViewMode.Source(it.id, it.name, it.view, it.nameView) },
                available = { source -> byView[source.view]?.adapter?.adapters?.any { it.key == key } == true },
                onReorder = { order ->
                    // The monthly normals are not a period: they keep their place at the end
                    TenkiClimate.setPeriods(context, order.filter { it != NORMALS })
                    refreshCard(org.breezyweather.ui.main.adapters.main.ViewType.CLIMATE_YEAR)
                    true
                },
                menu = { source -> periodMenu(activity, source.id) },
                onNew = { addPeriod(activity) },
                onPick = { id ->
                    if (id != NORMALS) {
                        TenkiClimate.setYearPeriod(context, id)
                        refreshCard(org.breezyweather.ui.main.adapters.main.ViewType.CLIMATE_YEAR)
                    }
                }
            )
        }
        select(selectedKey)

        // Dirty trick inherited from the daily card: the group only redraws its styles and its
        // overflow menu correctly when every button is removed first
        while (
            buttonGroup.children
                .filter { it is MaterialButton && it.tag != MaterialButtonGroup.OVERFLOW_BUTTON_TAG }
                .count() != 0
        ) {
            buttonGroup.children
                .filter { it is MaterialButton && it.tag != MaterialButtonGroup.OVERFLOW_BUTTON_TAG }
                .forEach { buttonGroup.removeView(it) }
        }
        if (keys.size < 2) {
            buttonGroup.visibility = View.GONE
        } else {
            buttonGroup.visibility = View.VISIBLE
            buttonGroup.children
                .filter { it is MaterialButton && it.tag == MaterialButtonGroup.OVERFLOW_BUTTON_TAG }
                .forEach {
                    it.contentDescription = context.getString(R.string.action_more)
                    TenkiViewTheme.paintTabButton(context, it as? MaterialButton)
                }
            keys.forEach { key ->
                buttonGroup.addView(
                    MaterialButton(
                        context,
                        null,
                        com.google.android.material.R.attr.materialButtonStyle
                    ).apply {
                        text = tabs[key]
                        isCheckable = true
                        isChecked = key == selectedKey
                        setOnClickListener {
                            selectedKey = key
                            select(key)
                            buttonGroup.children
                                .filter { it is MaterialButton && it.tag != MaterialButtonGroup.OVERFLOW_BUTTON_TAG }
                                .forEach { button -> (button as MaterialButton).isChecked = false }
                            isChecked = true
                        }
                        TenkiViewTheme.paintTabButton(context, this)
                    }
                )
            }
        }

        val lineColor = context.getThemeColor(com.google.android.material.R.attr.colorOutline)
        val textColor = ContextCompat.getColor(
            context,
            if (ThemeManager.isLightTheme(context, location)) R.color.colorTextGrey else R.color.colorTextGrey2nd
        )
        val keyLinesEnabled = SettingsManager.getInstance(context).isTrendHorizontalLinesEnabled

        charts.forEach { chart ->
            chart.recyclerView.layoutManager = TrendLayoutManager(context)
            chart.recyclerView.setLineColor(lineColor)
            chart.recyclerView.setTextColor(textColor)
            chart.recyclerView.adapter = chart.adapter
            chart.recyclerView.setKeyLineVisibility(keyLinesEnabled)
            chart.location.weather?.todayIndex?.let { chart.recyclerView.scrollToAnchor(it) }
            chart.recyclerView.onColumnZoomChanged = {
                charts.forEach { other -> if (other !== chart) other.recyclerView.refreshColumns() }
            }
            chart.recyclerView.onVisibleColumnsChanged = { first, last -> chart.adapter.fitToVisible(first, last) }
            chart.scrollBar.resetColor(activity)
        }

        // A height of its own, apart from the daily forecast's: a vertical pinch on any chart sets it
        TrendRecyclerView.linkHeights(
            charts.map { it.recyclerView },
            get = { TenkiClimate.chartHeight(context) },
            set = { TenkiClimate.setChartHeight(context, it) }
        )

        // Every source is laid on the same calendar, so the stack always scrolls as one
        if (TenkiViewTheme.state(context).chartScrollSync) {
            TrendRecyclerView.syncScrolling(charts.map { it.recyclerView })
        }

        resetView.setOnClickListener {
            charts.forEach { chart ->
                chart.recyclerView.resetZoom()
                chart.location.weather?.todayIndex?.let { today ->
                    chart.recyclerView.post { chart.recyclerView.scrollToAnchor(today) }
                }
            }
        }
    }

    companion object {
        /** The chosen tab, kept across rebinds and places for as long as the app runs. */
        private var selectedKey: String? = null

        /** The place whose last fetch failed: its card waits for a tap rather than retrying. */
        private var lastFailure: String? = null
    }
}

/**
 * shiroikuma fork: the averages cards' status line — which piece of the history is coming, or why
 * the download failed, in the exception's own words.
 */
internal fun climateStatus(context: android.content.Context, location: Location, failed: Boolean): String {
    if (failed) {
        val reason = TenkiClimate.errorOf(location)
        return context.getString(R.string.tenki_climate_failed) + (reason?.let { "\n$it" } ?: "")
    }
    return TenkiClimate.progressOf(location)?.let {
        context.getString(
            if (it.paused) R.string.tenki_climate_loading_paused else R.string.tenki_climate_loading_progress,
            it.done + 1,
            it.total,
            it.years
        )
    } ?: context.getString(R.string.tenki_climate_loading)
}

private const val NORMALS = "normals"

/** A period's full name, as the stack heads its chart. */
internal fun climatePeriodName(context: android.content.Context, table: TenkiClimate.Table): String = when {
    table.id == TenkiClimate.ID_NORMAL -> context.getString(
        R.string.tenki_climate_period_normal,
        table.firstYear,
        table.lastYear
    )
    table.id.startsWith("latest:") -> context.getString(
        R.string.tenki_climate_period_recent,
        table.firstYear,
        table.lastYear,
        table.lastYear - table.firstYear + 1
    )
    else -> context.getString(R.string.tenki_climate_period_years, table.firstYear, table.lastYear)
}

/** A period's short name, for a tab or a chip. */
internal fun climatePeriodTab(context: android.content.Context, table: TenkiClimate.Table): String =
    if (table.id.startsWith("latest:")) {
        context.getString(R.string.tenki_climate_tab_recent, table.lastYear - table.firstYear + 1)
    } else {
        context.getString(R.string.tenki_climate_tab_years, table.firstYear, table.lastYear)
    }
