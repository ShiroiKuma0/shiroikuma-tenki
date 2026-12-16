/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.ui.main.adapters.main.holder

import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import org.breezyweather.R
import org.breezyweather.tenki.TenkiLocationTabBar
import org.breezyweather.tenki.TenkiSwitchView
import org.breezyweather.tenki.TenkiUiState

/**
 * shiroikuma fork: how a card shows several sources — stacked one under the other, or as tabs with
 * one source at a time. A switch at the card’s top right flips it for that card; the default for
 * every card is on the 白い熊 天気 UI page.
 */
internal object SourceViewMode {

    /** The source shown per card while the card is tabbed, by card. */
    private val selected = mutableMapOf<String, String>()

    /** Makes [id] the tab [card] shows next time it is laid out, as when a source was just added. */
    fun select(card: String, id: String) {
        selected[card] = id
    }

    /** The tab [card] shows, or null before it was ever laid out as tabs. */
    fun selectedId(card: String): String? = selected[card]

    class Source(val id: String, val name: String, val view: View, val nameView: View)

    /**
     * Lays [sources] out in [container] the way [card] is set to, and puts the switch into [host].
     * [available] says whether a source has anything to draw for the tab chosen on the card; one
     * that has not stays hidden in both modes.
     *
     * With [onReorder], a tab held until the phone vibrates can be carried to another place; the
     * new order of ids is handed over, and the stack is laid out in it at once. With [menu], a tab
     * held without moving opens the house menu of what [menu] returns for it.
     */
    fun apply(
        card: String,
        host: ViewGroup,
        container: LinearLayout,
        sources: List<Source>,
        available: (Source) -> Boolean = { true },
        onReorder: ((List<String>) -> Boolean)? = null,
        menu: ((Source) -> List<org.breezyweather.tenki.TenkiPillMenu.Item>)? = null,
        onNew: (() -> Unit)? = null,
        onPick: ((String) -> Unit)? = null,
    ) {
        val context = container.context
        val ui = TenkiUiState.getInstance(context)
        // A source's heading in the stack: bold and underlined, in the accent — no frame, no room
        // taken beyond the line it already had
        sources.forEach { source ->
            (source.nameView as? TextView)?.apply {
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
                setTextColor(ui.accentColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            }
        }
        host.removeAllViews()
        (0 until container.childCount).map { container.getChildAt(it) }
            .filterIsInstance<TenkiLocationTabBar>()
            .forEach { container.removeView(it) }

        if (sources.size < 2) {
            host.visibility = View.GONE
            sources.forEach { it.view.visibility = if (available(it)) View.VISIBLE else View.GONE }
            return
        }

        val tabbed = ui.sourcesAsTabsFor(card)
        host.visibility = View.VISIBLE
        host.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    TextView(context).apply {
                        setText(R.string.tenki_sources_tabs)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setTextColor(ui.accentColor)
                        setPadding(0, 0, (6 * resources.displayMetrics.density).toInt(), 0)
                    }
                )
                addView(
                    TenkiSwitchView(context).apply {
                        isChecked = tabbed
                        contentDescription = context.getString(R.string.tenki_sources_tabs)
                        onChange = { on ->
                            ui.setSourcesAsTabsFor(card, on)
                            apply(card, host, container, sources, available, onReorder, menu, onNew, onPick)
                        }
                    }
                )
            }
        )

        if (!tabbed) {
            sources.forEach {
                it.view.visibility = if (available(it)) View.VISIBLE else View.GONE
                it.nameView.visibility = View.VISIBLE
                if (onReorder != null) dragHandle(it, sources, container, onReorder) else noHandle(it)
            }
            return
        }
        sources.forEach { noHandle(it) }

        val current = sources.firstOrNull { it.id == selected[card] } ?: sources.first()
        val bar = TenkiLocationTabBar(context)
        fun show(source: Source) {
            selected[card] = source.id
            sources.forEach {
                it.view.visibility = if (it === source && available(it)) View.VISIBLE else View.GONE
                // The tab already says whose chart it is
                it.nameView.visibility = View.GONE
            }
            bar.setTabs(
                tabs = sources.map { TenkiLocationTabBar.Tab(title = it.name, isSelected = it === source) },
                onSelect = { index ->
                    show(sources[index])
                    onPick?.invoke(sources[index].id)
                },
                onReorder = onReorder?.let { save ->
                    { from: Int, to: Int ->
                        val moved = sources.toMutableList().apply { add(to, removeAt(from)) }
                        // The holder may refuse a move (the hourly card keeps its main source first)
                        if (save(moved.map { it.id })) {
                            // The charts follow the tabs, so the stack is in the same order too
                            moved.forEach { source ->
                                container.removeView(source.view)
                                container.addView(source.view)
                            }
                            apply(card, host, container, moved, available, onReorder, menu, onNew, onPick)
                        } else {
                            show(source)
                        }
                    }
                },
                onMenu = menu?.let { items ->
                    { index: Int, anchor: View ->
                        items(sources[index]).takeIf { it.isNotEmpty() }
                            ?.let { org.breezyweather.tenki.TenkiPillMenu.show(anchor, it) }
                        Unit
                    }
                },
                onNew = onNew,
                newDescription = context.getString(
                    if (card.startsWith("climate")) R.string.tenki_climate_period_add else R.string.tenki_sources_add
                )
            )
        }
        container.addView(
            bar,
            0,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (42 * context.resources.displayMetrics.density).toInt()
            )
        )
        show(current)
    }

    /**
     * In the stack, each source's heading carries a drag handle at its right end: pressed, the
     * whole block follows the finger up and down, the others make way as it passes their middle,
     * and on release the new order is handed to [onReorder] — or put back if it is refused.
     */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun dragHandle(
        source: Source,
        sources: List<Source>,
        container: LinearLayout,
        onReorder: (List<String>) -> Boolean,
    ) {
        val name = source.nameView as? TextView ?: return
        val context = name.context
        val density = context.resources.displayMetrics.density
        val ui = TenkiUiState.getInstance(context)
        val icon = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.ic_drag)?.mutate()?.apply {
            setTint(ui.accentColor)
            val size = (22 * density).toInt()
            setBounds(0, 0, size, size)
        }
        name.setCompoundDrawablesRelative(null, null, icon, null)
        name.compoundDrawablePadding = (8 * density).toInt()
        name.layoutParams = name.layoutParams?.apply { width = ViewGroup.LayoutParams.MATCH_PARENT }
        name.setPaddingRelative(name.paddingStart, name.paddingTop, (16 * density).toInt(), name.paddingBottom)

        var dragging = false
        var lastRawY = 0f
        var before: List<View> = emptyList()
        name.setOnTouchListener { _, event ->
            val block = source.view
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    // Only the handle's end of the heading starts a drag
                    val handleStart = name.width - name.paddingEnd - (22 + 24) * density
                    val rtl = name.layoutDirection == View.LAYOUT_DIRECTION_RTL
                    val onHandle = if (rtl) event.x <= name.paddingStart + (22 + 24) * density else event.x >= handleStart
                    if (!onHandle) return@setOnTouchListener false
                    dragging = true
                    lastRawY = event.rawY
                    before = (0 until container.childCount).map { container.getChildAt(it) }
                    name.parent?.requestDisallowInterceptTouchEvent(true)
                    container.parent?.requestDisallowInterceptTouchEvent(true)
                    name.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    block.elevation = 8 * density
                    block.alpha = 0.85f
                    true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    if (!dragging) return@setOnTouchListener false
                    block.translationY += event.rawY - lastRawY
                    lastRawY = event.rawY
                    // A swap waits for the layout of the last one
                    if (block.isLayoutRequested) return@setOnTouchListener true
                    val index = container.indexOfChild(block)
                    val centre = block.top + block.translationY + block.height / 2f
                    // The visible neighbour above or below, passed at its middle, swaps places
                    val above = (index - 1 downTo 0).map { container.getChildAt(it) }.firstOrNull { it.visibility == View.VISIBLE }
                    val below = (index + 1 until container.childCount).map { container.getChildAt(it) }.firstOrNull { it.visibility == View.VISIBLE }
                    if (above != null && sources.any { it.view === above } && centre < above.top + above.height / 2f) {
                        val top = block.top + block.translationY
                        container.removeView(block)
                        container.addView(block, container.indexOfChild(above))
                        block.post { block.translationY = top - block.top }
                    } else if (below != null && sources.any { it.view === below } && centre > below.top + below.height / 2f) {
                        val top = block.top + block.translationY
                        container.removeView(block)
                        container.addView(block, container.indexOfChild(below) + 1)
                        block.post { block.translationY = top - block.top }
                    }
                    true
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    if (!dragging) return@setOnTouchListener false
                    dragging = false
                    block.animate().translationY(0f).setDuration(120).start()
                    block.elevation = 0f
                    block.alpha = 1f
                    container.parent?.requestDisallowInterceptTouchEvent(false)
                    val order = sources.sortedBy { container.indexOfChild(it.view) }
                    if (order.map { it.id } != sources.map { it.id } && !onReorder(order.map { it.id })) {
                        // Refused (the hourly card keeps its main source first): put it back
                        before.forEach { container.removeView(it) }
                        before.forEach { container.addView(it) }
                    }
                    true
                }
                else -> dragging
            }
        }
    }

    private fun noHandle(source: Source) {
        (source.nameView as? TextView)?.apply {
            setCompoundDrawablesRelative(null, null, null, null)
            setOnTouchListener(null)
        }
    }
}

