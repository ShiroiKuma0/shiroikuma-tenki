/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.ui.common.composables

import org.breezyweather.tenki.TenkiRole

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import breezyweather.domain.source.SourceFeature
import org.breezyweather.R
import org.breezyweather.domain.source.SelectableSource
import org.breezyweather.tenki.LocalTenkiUi

/*
 * shiroikuma fork: the source dialogs in the house look, variant 2.3 of the proposal of 16 December
 * 2026 — explained rows (a dim-gold rule at the left, a bold label, a dim-gold line under it), a
 * coloured icon per feature, outlined switches instead of checkboxes, the chosen sources pinned on
 * top in their order, and the filter head of the house filter rule over a long list.
 */

/** The seven house icon colours, the ones these dialogs use. */
internal object HouseColors {
    // Each is a role of the UI page, so a colour set there reaches these dialogs too
    private fun of(role: TenkiRole) = Color(
        org.breezyweather.tenki.TenkiUiState.peek()?.role(role) ?: role.fallback
    )
    val green get() = of(TenkiRole.ICON_ADD)
    val lightBlue get() = of(TenkiRole.ICON_OPEN)
    val heavyBlue get() = of(TenkiRole.ICON_PLACE)
    val orange get() = of(TenkiRole.ICON_SHARE)
    val red get() = of(TenkiRole.DELETE)
    val rose get() = of(TenkiRole.ICON_FLASH)
    val dimGold get() = of(TenkiRole.DIM_GOLD)
    val off get() = of(TenkiRole.SWITCH_OFF)
    val switchOn get() = of(TenkiRole.SWITCH_ON)
}

/** A feature's icon and colour in the overview. The forecast is the base yellow, the accent. */
class FeatureLook(@DrawableRes val icon: Int, val color: Color?)

fun featureLook(feature: SourceFeature?, daily: Boolean = false): FeatureLook = when (feature) {
    null, SourceFeature.FORECAST -> FeatureLook(if (daily) R.drawable.ic_calendar else R.drawable.ic_schedule, null)
    SourceFeature.CURRENT -> FeatureLook(R.drawable.ic_device_thermostat, HouseColors.orange)
    SourceFeature.AIR_QUALITY -> FeatureLook(R.drawable.ic_wind, HouseColors.green)
    SourceFeature.POLLEN -> FeatureLook(R.drawable.ic_allergy, HouseColors.rose)
    SourceFeature.MINUTELY -> FeatureLook(R.drawable.ic_umbrella, HouseColors.heavyBlue)
    SourceFeature.ALERT -> FeatureLook(R.drawable.ic_warning, HouseColors.red)
    SourceFeature.NORMALS -> FeatureLook(R.drawable.ic_equal, HouseColors.lightBlue)
    SourceFeature.REVERSE_GEOCODING -> FeatureLook(R.drawable.ic_location, HouseColors.lightBlue)
}

/** What the picker says under a source's name, and in which colour. */
class SourceNote(val text: String, val kind: Kind) {
    enum class Kind { USABLE, NEEDS_KEY, NOT_HERE }
}

@Composable
private fun accent() = Color(LocalTenkiUi.current.accentColor)

@Composable
private fun ground() = Color(LocalTenkiUi.current.background)

/** The house switch: an outlined pill with a dot, right and yellow when on, left and dim when off. */
@Composable
internal fun HouseSwitch(checked: Boolean, enabled: Boolean = true) {
    val on = HouseColors.switchOn
    val off = HouseColors.off
    val color = (if (checked) on else off).copy(alpha = if (enabled) 1f else 0.4f)
    Canvas(modifier = Modifier.size(width = 40.dp, height = 22.dp)) {
        val stroke = 2.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = CornerRadius(size.height / 2),
            style = Stroke(stroke)
        )
        val r = size.height / 2 - stroke * 2.2f
        val cx = if (checked) size.width - size.height / 2 else size.height / 2
        drawCircle(color = color, radius = r, center = Offset(cx, size.height / 2))
    }
}

/** The house radio: an outlined ring, with a dot in it when chosen. */
@Composable
internal fun HouseRadio(selected: Boolean, enabled: Boolean = true) {
    val color = (if (selected) HouseColors.switchOn else HouseColors.off).copy(alpha = if (enabled) 1f else 0.4f)
    Canvas(modifier = Modifier.size(22.dp)) {
        val stroke = 2.dp.toPx()
        drawCircle(color = color, radius = size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
        if (selected) drawCircle(color = color, radius = size.minDimension / 2 - stroke * 2.4f)
    }
}

/** The house pill button: outlined, never filled; the main one has the thick frame and bold label. */
@Composable
internal fun HousePill(label: String, main: Boolean, color: Color = accent(), onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .border(if (main) 3.dp else 1.25.dp, color, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 9.dp)
    ) {
        Text(text = label, color = color, fontSize = 15.sp, fontWeight = if (main) FontWeight.Bold else FontWeight.Normal)
    }
}

/**
 * A menu row in the house look: an outlined pill on the ground, its icon inside at the left, a ›
 * when it opens something. The chosen row of a chooser has the thick frame and the bold label.
 */
@Composable
fun TenkiMenuPill(
    label: String,
    @DrawableRes icon: Int?,
    modifier: Modifier = Modifier,
    chosen: Boolean = false,
    opensSomething: Boolean = false,
    onClick: () -> Unit,
) {
    val color = accent()
    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .background(ground(), RoundedCornerShape(50))
            .border(if (chosen) 3.dp else 1.25.dp, color, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = label,
            color = color,
            fontSize = 16.sp,
            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (opensSomething) {
            Spacer(Modifier.width(8.dp))
            Text(text = "›", color = color, fontSize = 20.sp)
        }
    }
}

/** A heading: an icon, then bold text in the accent, underlined across the words only. */
@Composable
internal fun HouseHeading(text: String, @DrawableRes icon: Int?, iconColor: Color, size: Int = 17) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size((size + 3).dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = accent(),
            fontSize = size.sp,
            fontWeight = FontWeight.Bold,
            textDecoration = TextDecoration.Underline
        )
    }
}

/** An explained row's left rule: a 2 dp dim-gold line down the row's height. */
private fun Modifier.leftRule(color: Color = HouseColors.dimGold) = drawBehind {
    drawRect(color, topLeft = Offset.Zero, size = Size(2.dp.toPx(), size.height))
}

/**
 * One feature in the overview: its icon in the feature's colour, the label bold, the chosen
 * sources in dim gold under it, a circled count in the feature's colour (dim at nought) and a ›.
 */
@Composable
internal fun FeatureRow(
    title: String,
    look: FeatureLook,
    sources: List<String>,
    emptyText: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val accent = accent()
    val color = look.color ?: accent
    val dim = HouseColors.off
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp)
            .leftRule()
            .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(look.icon),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(text = title, color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(
                text = sources.joinToString(stringResource(R.string.dot_separator)).ifEmpty { emptyText },
                color = HouseColors.dimGold,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        val n = sources.size
        Box(
            modifier = Modifier
                .size(26.dp)
                .border(2.dp, if (n > 0) color else dim, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(text = "$n", color = if (n > 0) accent else dim, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Icon(
            painter = painterResource(R.drawable.tenki_ic_chevron),
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
    }
}

/**
 * The source picker, for one source (a radio per row) or several (a switch per row, the chosen
 * ones pinned on top in their order, dragged by the handle to rearrange).
 *
 * @param groups region heading (null for the ungrouped entries such as "None") → (id, name, usable)
 * @param minOne a multi-source feature always keeps one source
 */
@Composable
internal fun TenkiSourcePicker(
    title: String,
    look: FeatureLook,
    groups: Map<String?, List<SelectableSource>>,
    selected: List<String>,
    multi: Boolean,
    note: (id: String, usable: Boolean) -> SourceNote?,
    nameOf: (String) -> String,
    recommendedHeading: String,
    onChange: (List<String>) -> Unit,
    onClose: () -> Unit,
) {
    val accent = accent()
    var query by remember { mutableStateOf("") }
    var stateFilter by remember { mutableStateOf<String?>(null) }

    val all = groups.values.flatten().filter { it.id.isNotEmpty() }
    fun stateOf(id: String, usable: Boolean) = when {
        id in selected -> "chosen"
        usable -> "usable"
        note(id, false)?.kind == SourceNote.Kind.NEEDS_KEY -> "key"
        else -> "other"
    }
    val counts = all.groupingBy { stateOf(it.id, it.enabled) }.eachCount()
    fun passes(id: String, name: String, usable: Boolean) =
        (query.isBlank() || name.contains(query.trim(), ignoreCase = true)) &&
            (stateFilter == null || stateOf(id, usable) == stateFilter)
    val shown = all.count { passes(it.id, it.displayName, it.enabled) }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .fillMaxWidth()
                .background(ground(), RoundedCornerShape(16.dp))
                .border(1.25.dp, accent, RoundedCornerShape(16.dp))
                .padding(vertical = 16.dp)
        ) {
            Box(Modifier.padding(horizontal = 18.dp)) {
                HouseHeading(title, look.icon, look.color ?: accent, size = 19)
            }
            Spacer(Modifier.height(12.dp))
            if (all.size > 6) {
                FilterHead(
                    query = query,
                    onQuery = { query = it },
                    shown = shown,
                    total = all.size,
                    counts = counts,
                    stateFilter = stateFilter,
                    onState = { stateFilter = if (stateFilter == it) null else it }
                )
                Spacer(Modifier.height(6.dp))
            }
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = 2000.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (multi) {
                    Box(Modifier.padding(start = 18.dp, top = 8.dp, bottom = 6.dp)) {
                        HouseHeading(
                            stringResource(R.string.tenki_sources_chosen_in_order),
                            R.drawable.ic_drag,
                            HouseColors.green,
                            size = 15
                        )
                    }
                    PinnedSources(
                        ids = selected,
                        nameOf = nameOf,
                        canRemove = selected.size > 1,
                        onMove = { from, to ->
                            onChange(selected.toMutableList().apply { add(to, removeAt(from)) })
                        },
                        onRemove = { id -> onChange(selected - id) }
                    )
                }
                groups.forEach { (heading, rows) ->
                    val visible = rows.filter { (id, name, usable) ->
                        !(multi && id in selected) && (id.isEmpty() || passes(id, name, usable))
                    }
                    if (visible.isEmpty()) return@forEach
                    if (heading != null) {
                        Box(Modifier.padding(start = 18.dp, top = 14.dp, bottom = 4.dp)) {
                            val recommended = heading == recommendedHeading
                            HouseHeading(
                                heading,
                                if (recommended) R.drawable.tenki_ic_star else R.drawable.tenki_ic_public,
                                if (recommended) accent else HouseColors.heavyBlue,
                                size = 15
                            )
                        }
                    }
                    visible.forEach { (id, name, usable) ->
                        val isSelected = id in selected
                        SourceRow(
                            name = name,
                            note = if (id.isEmpty()) null else note(id, usable),
                            usable = usable || isSelected,
                            trailing = {
                                if (multi) HouseSwitch(isSelected, usable) else HouseRadio(isSelected, usable)
                            },
                            onClick = {
                                if (multi) {
                                    onChange(if (isSelected) selected - id else selected + id)
                                } else {
                                    onChange(listOf(id))
                                }
                            }
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 18.dp, top = 14.dp),
                horizontalArrangement = Arrangement.End
            ) {
                HousePill(stringResource(R.string.action_close), main = true, onClick = onClose)
            }
        }
    }
}

/** The search field with its count and ✕, then the share bar of the states, tappable to filter. */
@Composable
private fun FilterHead(
    query: String,
    onQuery: (String) -> Unit,
    shown: Int,
    total: Int,
    counts: Map<String, Int>,
    stateFilter: String?,
    onState: (String) -> Unit,
) {
    val accent = accent()
    val dim = HouseColors.off
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.25.dp, accent, RoundedCornerShape(50))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
                tint = HouseColors.lightBlue,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(stringResource(R.string.tenki_sources_search), color = dim, fontSize = 15.sp)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = TextStyle(color = accent, fontSize = 15.sp),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Text("$shown", color = accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(" / $total", color = dim, fontSize = 14.sp)
            if (query.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.tenki_sources_search_clear),
                    tint = accent,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { onQuery("") }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        val states = listOf(
            Triple("chosen", accent, R.string.tenki_sources_state_chosen),
            Triple("usable", HouseColors.green, R.string.tenki_sources_state_usable),
            Triple("key", HouseColors.orange, R.string.tenki_sources_state_key),
            Triple("other", dim, R.string.tenki_sources_state_other)
        ).filter { (counts[it.first] ?: 0) > 0 }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp).height(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            states.forEach { (key, color, _) ->
                val chosen = stateFilter == key
                Box(
                    Modifier
                        .weight((counts[key] ?: 0).toFloat())
                        .height(if (chosen) 10.dp else 7.dp)
                        // The chosen segment glows (the one place the house allows a glow: a
                        // chosen filter) — a few widening rounded halos, fading outwards
                        .drawBehind {
                            if (!chosen) return@drawBehind
                            for (i in 1..4) {
                                val g = (i * 1.5f).dp.toPx()
                                drawRoundRect(
                                    color = color.copy(alpha = 0.22f / i),
                                    topLeft = Offset(-g, -g),
                                    size = Size(size.width + 2 * g, size.height + 2 * g),
                                    cornerRadius = CornerRadius(size.height / 2 + g)
                                )
                            }
                        }
                        .background(
                            color.copy(alpha = if (stateFilter == null || stateFilter == key) 1f else 0.35f),
                            RoundedCornerShape(5.dp)
                        )
                        .clickable { onState(key) }
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            states.forEach { (key, color, label) ->
                Text(
                    text = "■ " + stringResource(label, counts[key] ?: 0),
                    color = color,
                    fontSize = 12.sp,
                    fontWeight = if (stateFilter == key) FontWeight.Bold else FontWeight.Normal,
                    textDecoration = if (stateFilter == key) TextDecoration.Underline else null,
                    modifier = Modifier.clickable { onState(key) }
                )
            }
        }
    }
}

/** One source as an explained row: the rule, the name, the note under it, the control at the right. */
@Composable
private fun SourceRow(
    name: String,
    note: SourceNote?,
    usable: Boolean,
    trailing: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val accent = accent()
    val dim = HouseColors.off
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = usable, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 5.dp)
            .leftRule()
            .padding(start = 12.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = name, color = if (usable) accent else dim, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (note != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (note.kind == SourceNote.Kind.NEEDS_KEY) {
                        Icon(
                            painter = painterResource(R.drawable.tenki_ic_key),
                            contentDescription = null,
                            tint = HouseColors.orange,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        text = note.text,
                        color = when (note.kind) {
                            SourceNote.Kind.USABLE -> HouseColors.dimGold
                            SourceNote.Kind.NEEDS_KEY -> HouseColors.orange
                            SourceNote.Kind.NOT_HERE -> dim
                        },
                        fontSize = 12.sp
                    )
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        trailing()
    }
}

private val PinnedRowHeight: Dp = 52.dp

/** The chosen sources, numbered in their order, as framed rows dragged by the handle at the right. */
@Composable
private fun PinnedSources(
    ids: List<String>,
    nameOf: (String) -> String,
    canRemove: Boolean,
    onMove: (from: Int, to: Int) -> Unit,
    onRemove: (String) -> Unit,
) {
    val accent = accent()
    val haptic = LocalHapticFeedback.current
    val rowPx = with(LocalDensity.current) { (PinnedRowHeight + 8.dp).toPx() }
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val current by rememberUpdatedState(ids)

    Column(Modifier.padding(horizontal = 16.dp)) {
        ids.forEachIndexed { index, id ->
            val isDragged = dragging == id
            Row(
                modifier = Modifier
                    .padding(vertical = 4.dp)
                    .fillMaxWidth()
                    .height(PinnedRowHeight)
                    .zIndex(if (isDragged) 1f else 0f)
                    .graphicsLayer { translationY = if (isDragged) offset else 0f }
                    .background(ground(), RoundedCornerShape(50))
                    .border(if (isDragged) 3.dp else 2.dp, accent, RoundedCornerShape(50))
                    .padding(start = 16.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${index + 1}", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(14.dp))
                Text(
                    text = nameOf(id),
                    color = accent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(Modifier.clickable(enabled = canRemove) { onRemove(id) }.padding(6.dp)) {
                    HouseSwitch(checked = true, enabled = canRemove)
                }
                Icon(
                    painter = painterResource(R.drawable.ic_drag),
                    contentDescription = stringResource(R.string.settings_weather_sources_reorder, nameOf(id)),
                    tint = HouseColors.off,
                    modifier = Modifier
                        .size(36.dp)
                        .padding(6.dp)
                        .pointerInput(id) {
                            detectDragGestures(
                                onDragStart = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    dragging = id
                                    offset = 0f
                                },
                                onDragEnd = {
                                    dragging = null
                                    offset = 0f
                                },
                                onDragCancel = {
                                    dragging = null
                                    offset = 0f
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    offset += amount.y
                                    val from = current.indexOf(id)
                                    if (from < 0) return@detectDragGestures
                                    val to = from + (offset / rowPx).toInt()
                                    if (to != from && to in current.indices) {
                                        offset -= (to - from) * rowPx
                                        onMove(from, to)
                                    }
                                }
                            )
                        }
                )
            }
        }
    }
}
