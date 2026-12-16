/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.ui.main.adapters.main.holder

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import breezyweather.domain.location.model.Location
import com.google.android.material.card.MaterialCardView
import org.breezyweather.R
import org.breezyweather.common.activities.BreezyActivity
import org.breezyweather.domain.settings.SettingsManager
import org.breezyweather.tenki.TenkiUiState
import org.breezyweather.ui.main.adapters.main.ViewType
import org.breezyweather.tenki.climate.TenkiClimate
import org.breezyweather.ui.theme.resource.providers.ResourceProvider
import java.util.Calendar

/**
 * shiroikuma fork: the whole year on one card, under the long-term averages — five ways of
 * looking at one period's normal, none of them scrolled: the lines, the band with its rain, the
 * monthly table, the ring and the calendar.
 *
 * Laid out like every other card: the tabs choose the data — the periods, the same tab row as
 * the averages card above, with the same drag, menu and + — and the pills choose the view, one of
 * the five or all of them. The chosen period is shared with the averages card.
 */
class ClimateYearViewHolder(parent: ViewGroup) : AbstractMainCardViewHolder(build(parent.context)) {

    private val parts: Parts = itemView.tag as Parts

    private class Parts(
        val subtitle: TextView,
        val views: LinearLayout,
        val modeHost: FrameLayout,
        val items: LinearLayout,
    )

    override fun onBindView(
        activity: BreezyActivity,
        location: Location,
        provider: ResourceProvider,
        listAnimationEnabled: Boolean,
        itemAnimationEnabled: Boolean,
    ) {
        super.onBindView(activity, location, provider, listAnimationEnabled, itemAnimationEnabled)
        val subtitle = parts.subtitle
        val tables = TenkiClimate.cached(context, location)
        if (tables.isNullOrEmpty()) {
            parts.items.setOnHierarchyChangeListener(null)
            parts.items.removeAllViews()
            SourceViewMode.apply("climate_year", parts.modeHost, parts.items, emptyList())
            parts.views.visibility = View.GONE
            fun start() {
                failedFor = null
                subtitle.text = climateStatus(context, location, failed = false)
                TenkiClimate.ensure(
                    activity,
                    location,
                    onProgress = {
                        if (mLocation?.formattedId == location.formattedId) {
                            subtitle.text = climateStatus(context, location, failed = false)
                        }
                    }
                ) {
                    if (TenkiClimate.cached(activity, location) == null) failedFor = location.formattedId
                    if (mLocation?.formattedId == location.formattedId) {
                        rebindInPlace { onBindView(activity, mLocation!!, provider, it, itemAnimationEnabled) }
                    }
                }
            }
            // A failed download waits for a tap, rather than asking again on every bind
            subtitle.setOnClickListener { start() }
            if (failedFor == location.formattedId) {
                subtitle.text = climateStatus(context, location, failed = true)
            } else {
                start()
            }
            return
        }
        subtitle.setOnClickListener(null)

        val view = TenkiClimate.yearView(context).takeIf { it == ALL || it in VIEWS.map { v -> v.id } } ?: VIEWS.first().id
        showViews(view) { picked ->
            TenkiClimate.setYearView(context, picked)
            rebindInPlace { onBindView(activity, location, provider, it, itemAnimationEnabled) }
        }

        val today = Calendar.getInstance(location.timeZone)
        val settings = SettingsManager.getInstance(context)
        val density = context.resources.displayMetrics.density
        val accent = TenkiUiState.getInstance(context).accentColor
        parts.items.setOnHierarchyChangeListener(null)
        parts.items.removeAllViews()
        // Every copy of one kind of view on the card follows a pinch on any of them
        val charts = ArrayList<ClimateYearView>()
        val sources = tables.map { table ->
            val data = ClimateYearData(
                normal = table,
                recent = tables.firstOrNull { it.id == TenkiClimate.ID_RECENT && it.id != table.id },
                todayRow = TenkiClimate.dayIndex(today[Calendar.MONTH] + 1, today[Calendar.DAY_OF_MONTH]),
                temperatureUnit = settings.getTemperatureUnit(context),
                precipitationUnit = settings.getPrecipitationUnit(context)
            )
            val name = TextView(context).apply {
                text = climatePeriodName(context, table)
                setPadding((16 * density).toInt(), (12 * density).toInt(), (16 * density).toInt(), (2 * density).toInt())
            }
            val block = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(name)
                VIEWS.filter { view == ALL || it.id == view }.forEach { kind ->
                    if (view == ALL) {
                        addView(
                            TextView(context).apply {
                                setText(kind.title)
                                setTextColor(accent)
                                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                                typeface = Typeface.DEFAULT_BOLD
                                setPadding((16 * density).toInt(), (10 * density).toInt(), (16 * density).toInt(), (4 * density).toInt())
                            }
                        )
                    }
                    val chart = kind.make(context).also {
                        it.scaleId = kind.id
                        it.data = data
                        it.onScaleChanged = { value ->
                            charts.filter { other -> other !== it && other.scaleId == kind.id }.forEach { other -> other.applyScale(value) }
                        }
                        charts += it
                    }
                    if (chart is ClimateRingView) {
                        addView(
                            ImageButton(context).apply {
                                setImageResource(R.drawable.tenki_ic_open_in_full)
                                imageTintList = ColorStateList.valueOf(accent)
                                background = null
                                contentDescription = context.getString(R.string.tenki_climate_ring_fullscreen)
                                setOnClickListener { showRingFullscreen(activity, data, chart) }
                            },
                            LinearLayout.LayoutParams((44 * density).toInt(), (44 * density).toInt())
                                .apply { gravity = Gravity.END; marginEnd = (8 * density).toInt() }
                        )
                    }
                    addView(chart, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                }
            }
            parts.items.addView(block)
            SourceViewMode.Source(table.id, climatePeriodTab(context, table), block, name)
        }

        // The period the averages card shows too
        val chosen = TenkiClimate.yearPeriod(context)
        SourceViewMode.select(CARD, chosen)
        fun say(id: String) {
            val tabbed = TenkiUiState.getInstance(context).sourcesAsTabsFor(CARD) && tables.size > 1
            val table = tables.firstOrNull { it.id == id } ?: tables.first()
            subtitle.visibility = if (tabbed || tables.size == 1) View.VISIBLE else View.GONE
            subtitle.text = climatePeriodName(context, table)
        }
        say(chosen)
        // The switch lays the card out again, the tab bar coming or going: one name over the tabs,
        // a name over each block when stacked
        parts.items.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View?, child: View?) = say(SourceViewMode.selectedId(CARD) ?: chosen)
            override fun onChildViewRemoved(parent: View?, child: View?) = say(SourceViewMode.selectedId(CARD) ?: chosen)
        })
        SourceViewMode.apply(
            CARD,
            parts.modeHost,
            parts.items,
            sources,
            onReorder = { order ->
                TenkiClimate.setPeriods(context, order)
                refreshCard(ViewType.CLIMATE)
                true
            },
            menu = { source -> periodMenu(activity, source.id, tables.size) },
            onNew = { addPeriod(activity) },
            onPick = { id ->
                TenkiClimate.setYearPeriod(context, id)
                say(id)
                refreshCard(ViewType.CLIMATE)
            }
        )
    }

    /** Every card again: the averages card shows the same periods. */
    @android.annotation.SuppressLint("NotifyDataSetChanged")
    private fun rebindAll() {
        bindingAdapter?.notifyDataSetChanged()
    }

    private fun addPeriod(activity: BreezyActivity) {
        org.breezyweather.tenki.climate.TenkiPeriodDialog(activity) { added ->
            TenkiClimate.addPeriod(context, added)
            TenkiClimate.setYearPeriod(context, added)
            rebindAll()
        }.show()
    }

    /** What a held period tab offers: drop the period, add one. */
    private fun periodMenu(activity: BreezyActivity, id: String, count: Int) = buildList {
        if (count > 1) {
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
    }

    /**
     * One outlined pill per view, and "All"; the chosen one has the thick frame, the bold label
     * and the glow, never a fill.
     */
    private fun showViews(chosen: String, onPick: (String) -> Unit) {
        val row = parts.views
        row.removeAllViews()
        row.visibility = View.VISIBLE
        val accent = TenkiUiState.getInstance(context).accentColor
        val density = context.resources.displayMetrics.density
        (VIEWS.map { it.id to it.tab } + (ALL to R.string.tenki_climate_view_all)).forEach { (id, label) ->
            val on = id == chosen
            row.addView(
                TextView(context).apply {
                    setText(label)
                    setTextColor(accent)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    if (on) typeface = Typeface.DEFAULT_BOLD
                    val halo = (4 * density).toInt()
                    setPadding((14 * density).toInt() + halo, (5 * density).toInt() + halo, (14 * density).toInt() + halo, (5 * density).toInt() + halo)
                    background = pill(accent, density, on, halo)
                    setOnClickListener { if (!on) onPick(id) }
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { marginEnd = (2 * density).toInt() }
            )
        }
    }

    /** The house pill, its halo drawn in the margin [halo] around it when it is the chosen one. */
    private fun pill(accent: Int, density: Float, on: Boolean, halo: Int): android.graphics.drawable.Drawable {
        val layers = mutableListOf<android.graphics.drawable.Drawable>()
        if (on) {
            for (k in 1..3) {
                layers += android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 20 * density
                    setColor(Color.TRANSPARENT)
                    setStroke((k * 1.5f * density).toInt().coerceAtLeast(1), (accent and 0x00FFFFFF) or (0x30 shl 24))
                }
            }
        }
        layers += android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = 16 * density
            setColor(Color.TRANSPARENT)
            setStroke(((if (on) 3f else 1.25f) * density).toInt().coerceAtLeast(1), accent)
        }
        return android.graphics.drawable.LayerDrawable(layers.toTypedArray()).apply {
            val last = layers.size - 1
            for (i in 0 until last) {
                val inset = halo - (i + 1) * halo / 3
                setLayerInset(i, inset, inset, inset, inset)
            }
            setLayerInset(last, halo, halo, halo, halo)
        }
    }

    /** The ring alone on a black screen, the hand where the card's was; the card follows it back. */
    private fun showRingFullscreen(activity: BreezyActivity, data: ClimateYearData, cardRing: ClimateRingView) {
        val accent = TenkiUiState.getInstance(activity).accentColor
        val dialog = Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val ring = ClimateRingView(activity).apply {
            fullscreen = true
            selectedRow = cardRing.selectedRow
            this.data = data
        }
        val close = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_close)
            imageTintList = ColorStateList.valueOf(accent)
            background = null
            contentDescription = activity.getString(R.string.tenki_refresh_close)
            setOnClickListener { dialog.dismiss() }
        }
        val size = (48 * activity.resources.displayMetrics.density).toInt()
        dialog.setContentView(
            FrameLayout(activity).apply {
                setBackgroundColor(Color.BLACK)
                addView(ring, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                addView(close, FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.END))
            }
        )
        dialog.setOnDismissListener {
            cardRing.selectedRow = ring.selectedRow
            cardRing.invalidate()
        }
        dialog.show()
    }

    companion object {
        private const val CARD = "climate_year"
        private const val ALL = "all"
        private var failedFor: String? = null

        private class Kind(val id: String, val tab: Int, val title: Int, val make: (Context) -> ClimateYearView)

        private val VIEWS = listOf(
            Kind("lines", R.string.tenki_climate_tab_lines, R.string.tenki_climate_year_lines) { ClimateLineView(it) },
            Kind("band", R.string.tenki_climate_tab_band, R.string.tenki_climate_year_band) { ClimateBandView(it) },
            Kind("table", R.string.tenki_climate_tab_table, R.string.tenki_climate_year_table) { ClimateTableView(it) },
            Kind("ring", R.string.tenki_climate_tab_ring, R.string.tenki_climate_year_ring) { ClimateRingView(it) },
            Kind("calendar", R.string.tenki_climate_tab_calendar, R.string.tenki_climate_year_calendar) { ClimateHeatmapView(it) }
        )

        private fun build(context: Context): MaterialCardView {
            val accent = TenkiUiState.getInstance(context).accentColor
            fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics).toInt()
            val modeHost = FrameLayout(context).apply { visibility = View.GONE }
            val subtitle = TextView(context).apply {
                setTextColor(accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(16f), 0, dp(16f), dp(4f))
            }
            val views = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(12f), dp(2f), dp(12f), dp(2f))
                visibility = View.GONE
            }
            // The tab bar goes in at the top of this, as in every card
            val items = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val headerRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    TextView(context).apply {
                        setText(R.string.tenki_climate_year)
                        setTextColor(accent)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                        typeface = Typeface.DEFAULT_BOLD
                        setPadding(dp(16f), dp(4f), dp(16f), dp(4f))
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                )
                addView(modeHost, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(16f) })
            }
            val column = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(12f), 0, dp(12f))
                addView(headerRow)
                addView(subtitle)
                // Sideways when the views outgrow the width
                addView(
                    android.widget.HorizontalScrollView(context).apply {
                        isHorizontalScrollBarEnabled = false
                        addView(views)
                    }
                )
                addView(items)
            }
            return MaterialCardView(context).apply {
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                addView(column)
                tag = Parts(subtitle, views, modeHost, items)
            }
        }
    }
}

/** shiroikuma fork: binds the other card of [viewType] again, as when the two averages cards share a choice. */
internal fun RecyclerView.ViewHolder.refreshCard(viewType: Int) {
    val adapter = bindingAdapter ?: return
    for (i in 0 until adapter.itemCount) {
        if (i != bindingAdapterPosition && adapter.getItemViewType(i) == viewType) adapter.notifyItemChanged(i)
    }
}
